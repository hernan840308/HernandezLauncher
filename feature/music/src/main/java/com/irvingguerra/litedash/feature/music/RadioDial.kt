package com.irvingguerra.litedash.feature.music

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.irvingguerra.litedash.core.ui.LocalColors
import kotlin.math.cos
import kotlin.math.sin

/** Una emisora de la radio de fábrica, leída del título o del artista («FM 91.1», «AM 1220»). */
internal data class RadioStation(val am: Boolean, val value: Float)

private val STATION = Regex("""\b(FM|AM)\s*([0-9]{2,4}(?:[.,][0-9])?)""", RegexOption.IGNORE_CASE)

internal fun parseRadioStation(text: String): RadioStation? {
    val m = STATION.find(text) ?: return null
    val am = m.groupValues[1].equals("AM", ignoreCase = true)
    val value = m.groupValues[2].replace(',', '.').toFloatOrNull() ?: return null
    return RadioStation(am, value).takeIf { if (it.am) it.value in 520f..1710f else it.value in 87.5f..108f }
}

/**
 * Dial pequeño para la radio de fábrica: la emisora se ve en la línea de la canción, sin abrir su app.
 * Es adorno: no cambia nada ni pide permisos.
 */
@Composable
internal fun RadioDial(station: RadioStation) {
    val c = LocalColors.current
    val min = if (station.am) 520f else 87.5f
    val max = if (station.am) 1710f else 108f
    val at = ((station.value - min) / (max - min)).coerceIn(0f, 1f)
    Spacer(Modifier.height(4.dp))
    Canvas(Modifier.fillMaxWidth().height(30.dp)) {
        val pad = 8.dp.toPx()
        val arcSize = Size(size.width - pad * 2, (size.height - pad) * 2)
        drawArc(
            color = c.line,
            startAngle = 200f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(pad, pad),
            size = arcSize,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
        )
        val angle = Math.toRadians((200f + 140f * at).toDouble())
        val cx = pad + arcSize.width / 2
        val cy = pad + arcSize.height / 2
        val r = arcSize.width / 2 - 2.dp.toPx()
        val end = Offset(cx + (cos(angle) * r).toFloat(), cy + (sin(angle) * r).toFloat())
        drawLine(c.accent, Offset(cx, cy), end, 3.dp.toPx(), StrokeCap.Round)
        drawCircle(c.accent, 3.dp.toPx(), Offset(cx, cy))
    }
}
