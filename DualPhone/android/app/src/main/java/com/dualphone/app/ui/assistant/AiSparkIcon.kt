package com.dualphone.app.ui.assistant

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Étincelle IA signature des deux apps (Sable et DualPhone) : étoile à quatre
 * branches au dégradé Gemini (bleu → violet → rose), semi-transparente, avec
 * un petit éclat secondaire. Dessinée en Canvas pur — aucun asset, s'adapte
 * aux thèmes sombre et clair.
 */
@Composable
fun AiSparkIcon(
    size: Dp = 24.dp,
    modifier: Modifier = Modifier,
    alpha: Float = 0.92f,
) {
    val brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF4285F4), // bleu
            Color(0xFF9B72CB), // violet
            Color(0xFFD96570), // rose corail
        ),
        start = Offset.Zero,
        end = Offset.Infinite,
    )
    Canvas(modifier = modifier.then(Modifier.size(size))) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val r = w * 0.42f

        // Étoile à 4 branches : points cardinaux pincés vers le centre.
        val main = Path().apply {
            moveTo(cx, cy - r)
            cubicTo(cx + r * 0.10f, cy - r * 0.28f, cx + r * 0.28f, cy - r * 0.10f, cx + r, cy)
            cubicTo(cx + r * 0.28f, cy + r * 0.10f, cx + r * 0.10f, cy + r * 0.28f, cx, cy + r)
            cubicTo(cx - r * 0.10f, cy + r * 0.28f, cx - r * 0.28f, cy + r * 0.10f, cx - r, cy)
            cubicTo(cx - r * 0.28f, cy - r * 0.10f, cx - r * 0.10f, cy - r * 0.28f, cx, cy - r)
            close()
        }
        drawPath(main, brush, alpha = alpha, style = Fill)

        // Éclat secondaire en haut à droite, plus petit et translucide.
        val r2 = r * 0.30f
        val sx = cx + r * 0.78f
        val sy = cy - r * 0.78f
        val spark = Path().apply {
            moveTo(sx, sy - r2)
            cubicTo(sx + r2 * 0.18f, sy - r2 * 0.30f, sx + r2 * 0.30f, sy - r2 * 0.18f, sx + r2, sy)
            cubicTo(sx + r2 * 0.30f, sy + r2 * 0.18f, sx + r2 * 0.18f, sy + r2 * 0.30f, sx, sy + r2)
            cubicTo(sx - r2 * 0.18f, sy + r2 * 0.30f, sx - r2 * 0.30f, sy + r2 * 0.18f, sx - r2, sy)
            cubicTo(sx - r2 * 0.30f, sy - r2 * 0.18f, sx - r2 * 0.18f, sy - r2 * 0.30f, sx, sy - r2)
            close()
        }
        drawPath(spark, brush, alpha = alpha * 0.75f, style = Fill)
    }
}
