package com.dualphone.app.feature.phone

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.dualphone.app.core.telecom.TelecomGateway
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Appels délégués par Sable (permission signature : seul le composeur SMS
 * signé du même développeur peut invoquer ce récepteur). L'assistant Sable
 * trouve un numéro sur internet, obtient l'accord, et c'est DualPhone —
 * détenteur des comptes Telecom — qui compose, avec un handle explicite :
 * jamais de sélecteur système « Appel à l'aide de ».
 */
@AndroidEntryPoint
class SableCallReceiver : BroadcastReceiver() {

    @Inject lateinit var telecom: TelecomGateway

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val number = intent.getStringExtra(EXTRA_NUMBER)?.trim().orEmpty()
        if (number.isEmpty()) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val sub = telecom.simLines().firstOrNull { it.active }?.subscriptionId
                val result = telecom.dial(number, sub)
                Log.d(TAG, "appel délégué $number sub=$sub → $result")
            } catch (error: Exception) {
                Log.d(TAG, "appel délégué refusé=${error.javaClass.simpleName}")
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "SableCall"
        const val ACTION = "com.dualphone.app.action.PLACE_CALL"
        const val EXTRA_NUMBER = "number"
    }
}
