package com.rs.russiaradio.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.min

/**
 * Folk-embroidery decorative geometry — the cultural signature of
 * this app. The diamond-and-cross unit of Slavic embroidery: a
 * rhombus (the sown field, fertility, protection) with a cross
 * stitched inside it, repeated in bands on shirts, towels and
 * pottery across Russian folk ornament.
 * Here it is drawn as hairline strokes at very low alpha — a whisper
 * of pattern behind the header, the player and the paywall hero.
 * Tasteful, never busy: if you notice it before the station names,
 * it's too strong. (The motif belongs to the icon and this whisper
 * layer only — never UI chrome, per the prep report.)
 *
 * The public composable names (SunBand / SunMedallion) are the fleet
 * template's API and are kept so screen code compiles unchanged;
 * what they DRAW is the embroidery motif, not a sun.
 */

/** One embroidery unit as a [Path]: a diamond outline with a cross
 *  stitched inside it, centred on [center] with half-height [r]. */
private fun embroideryUnitPath(center: Offset, r: Float): Path {
    val path = Path()
    // diamond outline (wider than tall, like the stitched rhombus)
    path.moveTo(center.x, center.y - r)
    path.lineTo(center.x + r * 1.25f, center.y)
    path.lineTo(center.x, center.y + r)
    path.lineTo(center.x - r * 1.25f, center.y)
    path.close()
    // the cross inside
    val cx = r * 0.45f
    path.moveTo(center.x - cx, center.y)
    path.lineTo(center.x + cx, center.y)
    path.moveTo(center.x, center.y - cx)
    path.lineTo(center.x, center.y + cx)
    return path
}

/** A small four-point diamond, the filler between embroidery units. */
private fun diamondPath(center: Offset, r: Float): Path {
    val path = Path()
    path.moveTo(center.x, center.y - r)
    path.lineTo(center.x + r, center.y)
    path.lineTo(center.x, center.y + r)
    path.lineTo(center.x - r, center.y)
    path.close()
    return path
}

/**
 * A horizontal band of repeating embroidery units with hairline
 * rails — used behind the list header and the paywall hero. [color]
 * should be [Palette.Pattern]; alpha stays whisper-low.
 */
@Composable
fun SunBand(
    modifier: Modifier = Modifier,
    color: Color = Palette.Pattern,
    alpha: Float = 0.10f
) {
    Canvas(modifier = modifier) {
        val stroke = 1.1f * density
        val cy = size.height / 2f
        val r = size.height * 0.30f
        val step = r * 3.1f
        val strokeColor = color.copy(alpha = alpha)
        // hairline rails above and below the embroidery row
        drawLine(strokeColor, Offset(0f, cy - r * 1.55f), Offset(size.width, cy - r * 1.55f), stroke)
        drawLine(strokeColor, Offset(0f, cy + r * 1.55f), Offset(size.width, cy + r * 1.55f), stroke)
        var x = step * 0.4f
        while (x - r * 2f < size.width) {
            drawPath(
                embroideryUnitPath(Offset(x, cy), r),
                strokeColor,
                style = Stroke(width = stroke)
            )
            // small filler diamond between units
            drawPath(
                diamondPath(Offset(x + step / 2f, cy), r * 0.30f),
                strokeColor,
                style = Stroke(width = stroke)
            )
            x += step
        }
    }
}

/**
 * A single large medallion — a big embroidery diamond with its cross
 * inside concentric rings with diamond points — drawn faintly behind
 * the player's station artwork.
 */
@Composable
fun SunMedallion(
    modifier: Modifier = Modifier,
    color: Color = Palette.Pattern,
    alpha: Float = 0.08f
) {
    Canvas(modifier = modifier) {
        val stroke = 1.2f * density
        val center = Offset(size.width / 2f, size.height / 2f)
        val r = min(size.width, size.height) / 2f * 0.92f
        val strokeColor = color.copy(alpha = alpha)
        drawCircle(strokeColor, radius = r, center = center, style = Stroke(width = stroke))
        drawCircle(strokeColor, radius = r * 0.86f, center = center, style = Stroke(width = stroke))
        // The embroidery unit at the centre (the medallion's face).
        drawPath(
            embroideryUnitPath(center, r * 0.52f),
            strokeColor,
            style = Stroke(width = stroke)
        )
        drawPath(
            diamondPath(center, r * 0.10f),
            strokeColor,
            style = Stroke(width = stroke)
        )
        // diamond points on the ring, cardinal directions
        val d = r * 0.16f
        val ringR = r * 0.63f
        drawPath(diamondPath(Offset(center.x, center.y - ringR), d), strokeColor, style = Stroke(width = stroke))
        drawPath(diamondPath(Offset(center.x, center.y + ringR), d), strokeColor, style = Stroke(width = stroke))
        drawPath(diamondPath(Offset(center.x - ringR, center.y), d), strokeColor, style = Stroke(width = stroke))
        drawPath(diamondPath(Offset(center.x + ringR, center.y), d), strokeColor, style = Stroke(width = stroke))
    }
}
