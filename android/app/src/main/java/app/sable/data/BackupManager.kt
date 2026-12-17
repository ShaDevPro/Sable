package app.sable.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.util.Base64
import androidx.core.content.ContextCompat
import app.sable.db.ConversationEntity
import app.sable.db.MessageEntity
import app.sable.db.SableDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.xml.parsers.DocumentBuilderFactory

class BackupManager(
    private val context: Context,
    private val db: SableDatabase,
) {
    suspend fun exportJson(uri: Uri, passphrase: String?) {
        val json = snapshot().toString()
        write(uri, json.toByteArray(Charsets.UTF_8), passphrase)
    }

    suspend fun exportXml(uri: Uri, passphrase: String?) {
        val messages = db.messages().all()
        val conversations = db.conversations().all().associateBy { it.id }
        val xml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?>""")
            append("<smses count=\"").append(messages.size).append("\">")
            for (message in messages) {
                val address = xml(message.address.ifBlank {
                    conversations[message.conversationId]?.addressKey.orEmpty()
                })
                val type = if (message.direction == "out") 2 else 1
                append("<sms protocol=\"0\" address=\"").append(address)
                append("\" date=\"").append(message.timestamp)
                append("\" type=\"").append(type)
                append("\" body=\"").append(xml(message.body))
                append("\" read=\"").append(if (message.read) 1 else 0)
                append("\" status=\"-1\"/>")
            }
            append("</smses>")
        }
        write(uri, xml.toByteArray(Charsets.UTF_8), passphrase)
    }

    suspend fun import(uri: Uri, passphrase: String?): Int {
        val bytes = read(uri, passphrase)
        val text = bytes.toString(Charsets.UTF_8).trim()
        return if (text.startsWith("<")) importXml(text) else importJson(text)
    }

    private suspend fun snapshot(): JSONObject {
        val root = JSONObject()
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())
        val conversations = JSONArray()
        for (conversation in db.conversations().all()) {
            conversations.put(
                JSONObject()
                    .put("id", conversation.id)
                    .put("addressKey", conversation.addressKey)
                    .put("title", conversation.title)
                    .put("snippet", conversation.snippet)
                    .put("timestamp", conversation.timestamp)
                    .put("category", conversation.categoryOverride ?: conversation.category)
                    .put("pinned", conversation.pinned)
                    .put("archived", conversation.archived)
                    .put("muted", conversation.muted)
                    .put("isGroup", conversation.isGroup)
                    .put("subscriptionId", conversation.subscriptionId),
            )
        }
        val messages = JSONArray()
        for (message in db.messages().all()) {
            if (message.bodyCipher != null && message.body.isBlank()) continue
            messages.put(
                JSONObject()
                    .put("conversationId", message.conversationId)
                    .put("body", message.body)
                    .put("timestamp", message.timestamp)
                    .put("direction", message.direction)
                    .put("status", message.status)
                    .put("address", message.address)
                    .put("isMms", message.isMms)
                    .put("read", message.read)
                    .put("starred", message.starred)
                    .put("pinned", message.pinned),
            )
        }
        root.put("conversations", conversations)
        root.put("messages", messages)
        // Annuaire : contacts système (nom ↔ numéro), pour consultation et restauration.
        val contacts = JSONArray()
        for (entry in systemContacts()) {
            contacts.put(
                JSONObject()
                    .put("address", entry.first)
                    .put("name", entry.second),
            )
        }
        root.put("contacts", contacts)
        return root
    }

    private fun systemContacts(): List<Pair<String, String>> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        return runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                ),
                null,
                null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            )?.use { cursor ->
                val nameIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val seen = LinkedHashMap<String, String>()
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIndex)?.trim().orEmpty()
                    val number = cursor.getString(numberIndex)?.trim().orEmpty()
                    if (name.isBlank() || number.isBlank()) continue
                    seen.putIfAbsent(number, name)
                }
                seen.map { it.key to it.value }
            } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    private suspend fun importJson(text: String): Int {
        val root = JSONObject(text)
        val idMap = HashMap<Long, Long>()
        val conversations = root.getJSONArray("conversations")
        for (i in 0 until conversations.length()) {
            val item = conversations.getJSONObject(i)
            val key = item.getString("addressKey")
            val existing = db.conversations().byKey(key)
            val id = existing?.id ?: db.conversations().insert(
                ConversationEntity(
                    addressKey = key,
                    title = item.optString("title", key),
                    snippet = item.optString("snippet"),
                    timestamp = item.optLong("timestamp").takeIf { it > 0L } ?: System.currentTimeMillis(),
                    category = item.optString("category", "PERSONAL"),
                    pinned = item.optBoolean("pinned"),
                    archived = item.optBoolean("archived"),
                    muted = item.optBoolean("muted"),
                    isGroup = item.optBoolean("isGroup"),
                    subscriptionId = item.optInt("subscriptionId", -1),
                ),
            )
            idMap[item.getLong("id")] = id
        }
        var count = 0
        val messages = root.getJSONArray("messages")
        for (i in 0 until messages.length()) {
            val item = messages.getJSONObject(i)
            val conversationId = idMap[item.getLong("conversationId")] ?: continue
            val body = item.optString("body")
            val timestamp = item.optLong("timestamp").takeIf { it > 0L } ?: 0L
            val direction = item.optString("direction", "in")
            if (db.messages().countDuplicate(conversationId, timestamp, direction, body) > 0) continue
            val read = item.optBoolean("read", true)
            db.messages().insert(
                MessageEntity(
                    conversationId = conversationId,
                    body = body,
                    bodyNorm = app.sable.domain.ArabicNormalizer.normalize(body),
                    timestamp = timestamp,
                    direction = direction,
                    status = item.optString("status", "received"),
                    address = item.optString("address"),
                    isMms = item.optBoolean("isMms"),
                    read = read,
                    starred = item.optBoolean("starred"),
                    pinned = item.optBoolean("pinned"),
                ),
            )
            db.conversations().recordImportedMessage(
                conversationId,
                timestamp,
                body.take(120),
                if (direction == "in" && !read) 1 else 0,
            )
            count++
        }
        return count
    }

    private suspend fun importXml(text: String): Int {
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        factory.setFeature(javax.xml.XMLConstants.FEATURE_SECURE_PROCESSING, true)
        val builder = factory.newDocumentBuilder()
        val doc = builder.parse(text.byteInputStream())
        val nodes = doc.getElementsByTagName("sms")
        var count = 0
        for (i in 0 until nodes.length) {
            val node = nodes.item(i).attributes
            val address = node.getNamedItem("address")?.nodeValue ?: continue
            val body = node.getNamedItem("body")?.nodeValue.orEmpty()
            val date = node.getNamedItem("date")?.nodeValue?.toLongOrNull() ?: 0L
            val type = node.getNamedItem("type")?.nodeValue
            val key = app.sable.telephony.Addresses.key(listOf(address))
            val existing = db.conversations().byKey(key)
            val conversationId = existing?.id ?: db.conversations().insert(
                ConversationEntity(
                    addressKey = key,
                    title = address,
                    snippet = body.take(120),
                    timestamp = date,
                ),
            )
            val direction = if (type == "2") "out" else "in"
            val read = node.getNamedItem("read")?.nodeValue != "0"
            if (db.messages().countDuplicate(conversationId, date, direction, body) > 0) continue
            db.messages().insert(
                MessageEntity(
                    conversationId = conversationId,
                    body = body,
                    bodyNorm = app.sable.domain.ArabicNormalizer.normalize(body),
                    timestamp = date,
                    direction = direction,
                    status = if (type == "2") "sent" else "received",
                    address = address,
                    read = read,
                ),
            )
            db.conversations().recordImportedMessage(
                conversationId,
                date,
                body.take(120),
                if (direction == "in" && !read) 1 else 0,
            )
            count++
        }
        return count
    }

    private fun write(uri: Uri, bytes: ByteArray, passphrase: String?) {
        val output = if (passphrase.isNullOrBlank()) bytes else encrypt(bytes, passphrase)
        context.contentResolver.openOutputStream(uri)?.use { it.write(output) }
            ?: error("output")
    }

    private fun read(uri: Uri, passphrase: String?): ByteArray {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("input")
        val text = bytes.toString(Charsets.UTF_8)
        if (!text.startsWith("SABLEENC1\n")) return bytes
        if (passphrase.isNullOrBlank()) error("passphrase")
        val lines = text.split('\n')
        val salt = Base64.decode(lines[1], Base64.NO_WRAP)
        val iv = Base64.decode(lines[2], Base64.NO_WRAP)
        val payload = Base64.decode(lines[3], Base64.NO_WRAP)
        return Vault(context).decryptBytes(payload, iv, passphrase, salt)
    }

    private fun encrypt(bytes: ByteArray, passphrase: String): ByteArray {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val (iv, payload) = Vault(context).encryptBytes(bytes, passphrase, salt)
        val text = buildString {
            append("SABLEENC1\n")
            append(Base64.encodeToString(salt, Base64.NO_WRAP)).append('\n')
            append(Base64.encodeToString(iv, Base64.NO_WRAP)).append('\n')
            append(Base64.encodeToString(payload, Base64.NO_WRAP))
        }
        return text.toByteArray(Charsets.UTF_8)
    }

    private fun xml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
