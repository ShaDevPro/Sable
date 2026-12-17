package com.dualphone.app.feature.widget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dualphone.app.core.common.ThemeMode
import com.dualphone.app.core.designsystem.DualPhoneTheme
import com.dualphone.app.feature.phone.ShellViewModel
import com.dualphone.app.ui.assistant.AssistantDialog
import dagger.hilt.android.AndroidEntryPoint

/**
 * Overlay flottant lancé par le widget : l'app n'apparaît jamais, seul le
 * dialogue de l'assistant se pose sur l'écran d'accueil (thème translucide,
 * hors récents). Le panneau referme seul la fenêtre dès qu'une action
 * confirmée part (appel, SMS, crédit) — même comportement que dans l'app.
 */
@AndroidEntryPoint
class AssistantWidgetActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val shell: ShellViewModel = hiltViewModel()
            val prefs by shell.preferencesFlow.collectAsStateWithLifecycle(initialValue = null)
            DualPhoneTheme(prefs?.themeMode ?: ThemeMode.SYSTEM) {
                AssistantDialog(onDismiss = { finish() })
            }
        }
    }
}
