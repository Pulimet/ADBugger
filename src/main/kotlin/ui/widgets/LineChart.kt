package ui.widgets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import ui.theme.Dimensions
import ui.theme.MyColors

/** One line of a [LineChart]; null values leave a gap. */
data class ChartSeries(val name: String, val color: Color, val values: List<Double?>)

/** A small live chart. [maxValue] fixes the top of the scale, otherwise the largest value is used. */
@Composable
fun LineChart(
    title: String,
    unit: String,
    series: List<ChartSeries>,
    modifier: Modifier = Modifier,
    maxValue: Double? = null,
) {
    val all = series.flatMap { it.values }.filterNotNull()
    val top = maxValue ?: (all.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0)
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = MyColors.textPrimary, fontSize = Dimensions.helpFontSize)
            series.forEach { s ->
                val last = s.values.lastOrNull { it != null }
                Text(
                    "  ${s.name} ${last?.let { "%.1f".format(java.util.Locale.ROOT, it) + unit } ?: "n/a"}",
                    color = s.color, fontSize = Dimensions.helpFontSize
                )
            }
        }
        Canvas(Modifier.fillMaxWidth().height(80.dp).padding(top = 4.dp)) {
            drawLine(MyColors.border, Offset(0f, size.height), Offset(size.width, size.height))
            drawLine(MyColors.border, Offset(0f, 0f), Offset(size.width, 0f))
            series.forEach { s ->
                val n = s.values.size
                if (n < 2) return@forEach
                val path = Path()
                var open = false
                s.values.forEachIndexed { i, v ->
                    if (v == null) {
                        open = false
                        return@forEachIndexed
                    }
                    val x = size.width * i / (n - 1)
                    val y = size.height - (size.height * (v / top).coerceIn(0.0, 1.0)).toFloat()
                    if (open) path.lineTo(x, y) else path.moveTo(x, y)
                    open = true
                }
                drawPath(path, s.color, style = Stroke(width = 2f))
            }
        }
    }
}
