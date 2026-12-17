package app.sable.widget

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import app.sable.SableApp
import app.sable.ui.SableTheme
import app.sable.ui.assistant.AssistantDialog

/**
 * Overlay du widget « Sable Assistant IA » : ouvre le dialogue vocal
 * directement sur l'écran d'accueil, sans passer par l'app. La popup se
 * referme seule dès qu'une action confirmée est exécutée.
 */
class AssistantWidgetActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = (applicationContext as SableApp).graph
        setContent {
            SableTheme {
                AssistantDialog(graph = graph, onDismiss = { finish() })
            }
        }
    }
}
