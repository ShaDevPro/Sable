package com.dualphone.app.core.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Sphère 3D colorée en rotation, utilisée à la place des initiales quand un contact
 * n'a pas de photo (écrans d'appel). Dessinée 100 % au Canvas : aucun bitmap, aucun
 * shader GPU, une seule animation infinie et une douzaine d'opérations de tracé par
 * frame — fluide et sobre même sur les téléphones à faible RAM. Les couleurs sont
 * dérivées de manière stable du nom du contact.
 */
@Composable
fun SphereAvatar(name: String, size: Dp, modifier: Modifier = Modifier) {
    val palette = remember(name) { spherePalette(name) }
    val transition = rememberInfiniteTransition(label = "sphereRotation")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 9_000, easing = LinearEasing)),
        label = "sphereSpin",
    )
    Canvas(
        modifier
            .size(size)
            .semantics { contentDescription = name },
    ) {
        drawSphere(palette, spin)
    }
}

/** Palet dérivé du nom : teinte stable, reflet et bandes en teinte voisine. */
private data class SpherePalette(val deep: Color, val mid: Color, val hi: Color, val band: Color)

private fun spherePalette(seed: String): SpherePalette {
    val hash = seed.fold(7L) { acc, c -> acc * 31L + c.code }
    val hue = (((hash % 360L) + 360L) % 360L).toFloat()
    val hue2 = (hue + 26f) % 360f
    return SpherePalette(
        deep = Color.hsl(hue, 0.62f, 0.24f),
        mid = Color.hsl(hue, 0.58f, 0.42f),
        hi = Color.hsl(hue2, 0.66f, 0.60f),
        band = Color.hsl(hue2, 0.70f, 0.78f),
    )
}

private fun DrawScope.drawSphere(p: SpherePalette, spinDeg: Float) {
    val r = size.minDimension / 2f
    val c = Offset(size.width / 2f, size.height / 2f)
    val spin = Math.toRadians(spinDeg.toDouble())

    // 1. Corps de la sphère : dégradé radial décalé vers la lumière (haut-gauche).
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(p.hi, p.mid, p.deep),
            center = c + Offset(-r * 0.32f, -r * 0.42f),
            radius = r * 1.55f,
        ),
        radius = r,
        center = c,
    )

    // 2. Méridiens en rotation (ellipses dont la largeur suit l'angle) + parallèles discrets,
    //    confinés au disque.
    val circle = Path().apply { addOval(Rect(center = c, radius = r)) }
    clipPath(circle) {
        for (k in 0 until 3) {
            val phase = spin + k * PI / 3
            val rx = (abs(sin(phase)) * r).toFloat().coerceAtLeast(0.6f)
            val alpha = 0.10f + 0.30f * (rx / r)
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        p.band.copy(alpha = 0f),
                        p.band.copy(alpha = alpha),
                        p.band.copy(alpha = 0f),
                    ),
                ),
                topLeft = Offset(c.x - rx, c.y - r),
                size = Size(rx * 2f, r * 2f),
                style = Stroke(width = (r * 0.055f).coerceAtLeast(1f)),
            )
        }
        for (f in listOf(-0.42f, 0.28f)) {
            val cy = c.y + r * f
            val half = r * sqrt(1f - f * f)
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        p.band.copy(alpha = 0f),
                        p.band.copy(alpha = 0.22f),
                        p.band.copy(alpha = 0f),
                    ),
                ),
                start = Offset(c.x - half, cy),
                end = Offset(c.x + half, cy),
                strokeWidth = (r * 0.045f).coerceAtLeast(1f),
            )
        }
    }

    // 3. Reflet spéculaire en orbite lente : donne la sensation de rotation.
    val hx = c.x + (cos(spin) * r * 0.40).toFloat()
    val hy = c.y - r * 0.40f + (sin(spin) * r * 0.08).toFloat()
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.50f), Color.White.copy(alpha = 0f)),
            center = Offset(hx, hy),
            radius = r * 0.52f,
        ),
        radius = r * 0.52f,
        center = Offset(hx, hy),
    )

    // 4. Assombrissement du bord opposé à la lumière : volume final.
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.34f)),
            center = c + Offset(-r * 0.22f, -r * 0.28f),
            radius = r * 1.42f,
        ),
        radius = r,
        center = c,
    )
}
