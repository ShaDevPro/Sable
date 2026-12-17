package com.dualphone.app.core.companion

import android.content.Context
import android.net.Uri
import android.os.Bundle
import com.dualphone.app.core.common.AppLanguage
import com.dualphone.app.core.common.BlockMode
import com.dualphone.app.core.common.ThemeMode
import com.dualphone.app.core.common.decodeBlockMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SharedAppearance(val theme: String, val language: String)

data class SharedContactSim(
    val providerAvailable: Boolean,
    val found: Boolean,
    val subscriptionId: Int? = null,
)

data class SharedBlocks(
    val providerAvailable: Boolean,
    val numbers: Set<String> = emptySet(),
)

data class SharedBlockPolicy(
    val providerAvailable: Boolean,
    val mode: BlockMode = BlockMode.BLACKLIST,
    val silentEnabled: Boolean = false,
    val silentStartMin: Int = 22 * 60,
    val silentEndMin: Int = 7 * 60,
)

data class SharedCallerInfo(
    val providerAvailable: Boolean,
    val found: Boolean = false,
    val name: String? = null,
    val category: String? = null,
    val isSpam: Boolean = false,
    val clueSource: String? = null,
)

object CompanionBridge {
    private const val AUTHORITY = "app.sable.companion"
    private const val KEY_THEME = "theme"
    private const val KEY_LANGUAGE = "language"
    private const val KEY_CONTACT_ID = "contact_id"
    private const val KEY_SUBSCRIPTION_ID = "subscription_id"
    private const val KEY_FOUND = "found"
    private const val KEY_OK = "ok"
    private const val KEY_NUMBER = "number"
    private const val KEY_NUMBERS = "numbers"
    private const val KEY_BLOCKED = "blocked"
    private const val KEY_MODE = "mode"
    private const val KEY_SILENT_ENABLED = "silent_enabled"
    private const val KEY_SILENT_START = "silent_start_min"
    private const val KEY_SILENT_END = "silent_end_min"
    private const val KEY_NAME = "name"
    private const val KEY_CATEGORY = "category"
    private const val KEY_IS_SPAM = "is_spam"
    private const val KEY_CLUE_SOURCE = "clue_source"

    val APPEARANCE_URI: Uri by lazy { Uri.parse("content://$AUTHORITY/appearance") }
    val BLOCKED_URI: Uri by lazy { Uri.parse("content://$AUTHORITY/blocked") }
    val ALLOWED_URI: Uri by lazy { Uri.parse("content://$AUTHORITY/allowed") }
    val POLICY_URI: Uri by lazy { Uri.parse("content://$AUTHORITY/block-policy") }
    private val CONTACT_SIMS_URI: Uri by lazy { Uri.parse("content://$AUTHORITY/contact-sims") }
    private val CALLER_URI: Uri by lazy { Uri.parse("content://$AUTHORITY/caller") }

    suspend fun readAppearance(
        context: Context,
        seedTheme: ThemeMode,
        seedLanguage: AppLanguage,
    ): SharedAppearance? = withContext(Dispatchers.IO) {
        runCatching {
            val result = context.contentResolver.call(
                APPEARANCE_URI,
                "get_appearance",
                null,
                Bundle().apply {
                    putString(KEY_THEME, seedTheme.toWire())
                    putString(KEY_LANGUAGE, seedLanguage.toWire())
                },
            )
            if (result?.getBoolean(KEY_OK) != true) null
            else SharedAppearance(
                theme = result.getString(KEY_THEME).orEmpty(),
                language = result.getString(KEY_LANGUAGE).orEmpty(),
            )
        }.getOrNull()
    }

    suspend fun writeTheme(context: Context, mode: ThemeMode) = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.call(
                APPEARANCE_URI,
                "set_appearance",
                null,
                Bundle().apply { putString(KEY_THEME, mode.toWire()) },
            )?.getBoolean(KEY_OK) == true
        }.getOrDefault(false)
    }

    suspend fun writeLanguage(context: Context, language: AppLanguage) = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.call(
                APPEARANCE_URI,
                "set_appearance",
                null,
                Bundle().apply { putString(KEY_LANGUAGE, language.toWire()) },
            )?.getBoolean(KEY_OK) == true
        }.getOrDefault(false)
    }

    suspend fun readContactSim(context: Context, contactId: Long): SharedContactSim =
        withContext(Dispatchers.IO) {
            runCatching {
                val result = context.contentResolver.call(
                    CONTACT_SIMS_URI,
                    "get_contact_sim",
                    null,
                    Bundle().apply { putLong(KEY_CONTACT_ID, contactId) },
                )
                if (result?.getBoolean(KEY_OK) != true) SharedContactSim(providerAvailable = false, found = false)
                else SharedContactSim(
                    providerAvailable = true,
                    found = result.getBoolean(KEY_FOUND),
                    subscriptionId = if (result.containsKey(KEY_SUBSCRIPTION_ID)) {
                        result.getInt(KEY_SUBSCRIPTION_ID)
                    } else null,
                )
            }.getOrElse { SharedContactSim(providerAvailable = false, found = false) }
        }

    suspend fun writeContactSim(context: Context, contactId: Long, subscriptionId: Int): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.call(
                    CONTACT_SIMS_URI,
                    "set_contact_sim",
                    null,
                    Bundle().apply {
                        putLong(KEY_CONTACT_ID, contactId)
                        putInt(KEY_SUBSCRIPTION_ID, subscriptionId)
                    },
                )?.getBoolean(KEY_OK) == true
            }.getOrDefault(false)
        }

    suspend fun readSharedBlocks(context: Context): SharedBlocks = withContext(Dispatchers.IO) {
        runCatching {
            val result = context.contentResolver.call(BLOCKED_URI, "get_shared_blocks", null, null)
            if (result?.getBoolean(KEY_OK) != true) SharedBlocks(providerAvailable = false)
            else SharedBlocks(
                providerAvailable = true,
                numbers = result.getStringArrayList(KEY_NUMBERS).orEmpty().toSet(),
            )
        }.getOrElse { SharedBlocks(providerAvailable = false) }
    }

    suspend fun writeSharedBlock(context: Context, number: String, blocked: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.call(
                    BLOCKED_URI,
                    "set_shared_block",
                    null,
                    Bundle().apply {
                        putString(KEY_NUMBER, number)
                        putBoolean(KEY_BLOCKED, blocked)
                    },
                )?.getBoolean(KEY_OK) == true
            }.getOrDefault(false)
        }

    suspend fun seedLegacyBlocks(context: Context, numbers: List<String>): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.call(
                    BLOCKED_URI,
                    "seed_shared_blocks",
                    null,
                    Bundle().apply { putStringArrayList(KEY_NUMBERS, ArrayList(numbers)) },
                )?.getBoolean(KEY_OK) == true
            }.getOrDefault(false)
        }

    suspend fun readSharedAllowed(context: Context): SharedBlocks = withContext(Dispatchers.IO) {
        runCatching {
            val result = context.contentResolver.call(ALLOWED_URI, "get_shared_allowed", null, null)
            if (result?.getBoolean(KEY_OK) != true) SharedBlocks(providerAvailable = false)
            else SharedBlocks(
                providerAvailable = true,
                numbers = result.getStringArrayList(KEY_NUMBERS).orEmpty().toSet(),
            )
        }.getOrElse { SharedBlocks(providerAvailable = false) }
    }

    suspend fun writeSharedAllowed(context: Context, number: String, allowed: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.call(
                    ALLOWED_URI,
                    "set_shared_allowed",
                    null,
                    Bundle().apply {
                        putString(KEY_NUMBER, number)
                        putBoolean(KEY_BLOCKED, allowed)
                    },
                )?.getBoolean(KEY_OK) == true
            }.getOrDefault(false)
        }

    suspend fun seedSharedAllowed(context: Context, numbers: List<String>): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.call(
                    ALLOWED_URI,
                    "seed_shared_allowed",
                    null,
                    Bundle().apply { putStringArrayList(KEY_NUMBERS, ArrayList(numbers)) },
                )?.getBoolean(KEY_OK) == true
            }.getOrDefault(false)
        }

    suspend fun readBlockPolicy(context: Context): SharedBlockPolicy = withContext(Dispatchers.IO) {
        runCatching {
            val result = context.contentResolver.call(POLICY_URI, "get_block_policy", null, null)
            if (result?.getBoolean(KEY_OK) != true) SharedBlockPolicy(providerAvailable = false)
            else SharedBlockPolicy(
                providerAvailable = true,
                mode = decodeBlockMode(result.getString(KEY_MODE)) ?: BlockMode.BLACKLIST,
                silentEnabled = result.getBoolean(KEY_SILENT_ENABLED, false),
                silentStartMin = result.getInt(KEY_SILENT_START, 22 * 60),
                silentEndMin = result.getInt(KEY_SILENT_END, 7 * 60),
            )
        }.getOrElse { SharedBlockPolicy(providerAvailable = false) }
    }

    suspend fun writeBlockPolicy(context: Context, policy: SharedBlockPolicy): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.call(
                    POLICY_URI,
                    "set_block_policy",
                    null,
                    Bundle().apply {
                        putString(KEY_MODE, policy.mode.name)
                        putBoolean(KEY_SILENT_ENABLED, policy.silentEnabled)
                        putInt(KEY_SILENT_START, policy.silentStartMin)
                        putInt(KEY_SILENT_END, policy.silentEndMin)
                    },
                )?.getBoolean(KEY_OK) == true
            }.getOrDefault(false)
        }

    suspend fun lookupCaller(context: Context, number: String): SharedCallerInfo = withContext(Dispatchers.IO) {
        if (number.isBlank()) return@withContext SharedCallerInfo(providerAvailable = false)
        runCatching {
            val result = context.contentResolver.call(
                CALLER_URI,
                "get_caller_info",
                null,
                Bundle().apply { putString(KEY_NUMBER, number) },
            )
            if (result?.getBoolean(KEY_OK) != true) {
                SharedCallerInfo(providerAvailable = false)
            } else {
                SharedCallerInfo(
                    providerAvailable = true,
                    found = result.getBoolean(KEY_FOUND),
                    name = result.getString(KEY_NAME)?.takeIf { it.isNotBlank() },
                    category = result.getString(KEY_CATEGORY)?.takeIf { it.isNotBlank() },
                    isSpam = result.getBoolean(KEY_IS_SPAM, false),
                    clueSource = result.getString(KEY_CLUE_SOURCE)?.takeIf { it.isNotBlank() },
                )
            }
        }.getOrElse { SharedCallerInfo(providerAvailable = false) }
    }

    private fun ThemeMode.toWire(): String = when (this) {
        ThemeMode.LIGHT -> "light"
        ThemeMode.DARK -> "dark"
        ThemeMode.SYSTEM -> ""
    }

    private fun AppLanguage.toWire(): String = when (this) {
        AppLanguage.SYSTEM -> ""
        AppLanguage.FR -> "fr"
        AppLanguage.EN -> "en"
        AppLanguage.AR -> "ar"
    }

    private val AGENT_URI: Uri by lazy { Uri.parse("content://$AUTHORITY/agent") }
    private const val KEY_TOOL = "tool"
    private const val KEY_ARGS = "args"
    private const val KEY_JSON = "json"

    /**
     * Exécute un outil de l'assistant Sable via le provider signature
     * (SMS : envoi, lecture, recherche). Null = Sable indisponible ou
     * réponse refusée — l'appelant renvoie une erreur explicite au cerveau.
     */
    suspend fun runSableTool(context: Context, tool: String, argsJson: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val result = context.contentResolver.call(
                    AGENT_URI,
                    "run_agent_tool",
                    null,
                    Bundle().apply {
                        putString(KEY_TOOL, tool)
                        putString(KEY_ARGS, argsJson)
                    },
                )
                if (result?.getBoolean(KEY_OK) == true) result.getString(KEY_JSON) else null
            }.getOrNull()
        }
}
