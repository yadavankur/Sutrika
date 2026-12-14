package app.sutrika.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Sk {
    val Ink = Color(0xFF0E1014)
    val Bar = Color(0xFF14171D)
    val Surface = Color(0xFF181B22)
    val Surface2 = Color(0xFF222631)
    val Line = Color(0xFF2C313D)
    val Text = Color(0xFFF1F2F4)
    val Muted = Color(0xFFA3A9B6)
    val Dim = Color(0xFF5B6270)
    val Food = Color(0xFFF5B748)
    val Protein = Color(0xFF8FA8FF)
    val Move = Color(0xFF3FD0B3)
    val Sleep = Color(0xFFC3A6FF)
    val Over = Color(0xFFE8735A)
}

private val scheme = darkColorScheme(
    primary = Sk.Food, onPrimary = Sk.Ink,
    secondary = Sk.Protein, onSecondary = Sk.Ink,
    tertiary = Sk.Move, onTertiary = Sk.Ink,
    secondaryContainer = Sk.Surface2, onSecondaryContainer = Sk.Text,
    background = Sk.Ink, onBackground = Sk.Text,
    surface = Sk.Ink, onSurface = Sk.Text,
    surfaceVariant = Sk.Surface2, onSurfaceVariant = Sk.Muted,
    surfaceContainerLowest = Sk.Ink, surfaceContainerLow = Sk.Surface,
    surfaceContainer = Sk.Surface, surfaceContainerHigh = Sk.Surface,
    surfaceContainerHighest = Sk.Surface2,
    outline = Sk.Line, outlineVariant = Sk.Line,
    error = Sk.Over, onError = Sk.Ink,
)

@Composable
fun SutrikaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val base = modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Sk.Surface)
    Column(
        (if (onClick != null) base.clickable(onClick = onClick) else base).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
fun PanelTitle(title: String, trailing: String? = null, trailingColor: Color = Sk.Muted) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, fontSize = 13.sp, color = trailingColor, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Ring(fraction: Float, color: Color, size: Dp, stroke: Dp, modifier: Modifier = Modifier, center: @Composable () -> Unit = {}) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val w = stroke.toPx()
            val d = this.size.minDimension - w
            val tl = Offset(w / 2, w / 2)
            drawArc(Sk.Line, 0f, 360f, false, tl, Size(d, d), style = Stroke(w))
            val f = fraction.coerceIn(0f, 1f)
            if (f > 0f) drawArc(color, -90f, 360f * f, false, tl, Size(d, d), style = Stroke(w, cap = StrokeCap.Round))
        }
        center()
    }
}

@Composable
fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Sk.Line)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(8.dp).clip(CircleShape).background(color))
    }
}

@Composable
fun ScreenTitle(title: String, sub: String? = null, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        if (sub != null) Text(sub, fontSize = 13.sp, color = Sk.Muted)
    }
}
