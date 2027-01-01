package com.simhasage.shape.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
fun LocalDate.long(): String = format(dayFormat)
fun clock(seconds: Int): String = "%d:%02d".format(Locale.US, seconds / 60, seconds % 60)

@Composable
fun Ic(@DrawableRes res: Int, description: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    Icon(painterResource(res), description, modifier, tint)

/** The one main action of a screen. */
@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, quiet: Boolean = false, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .97f else 1f, spring(stiffness = 900f), label = "press")
    Button(
        onClick, modifier.heightIn(min = 68.dp).scale(scale), enabled,
        shape = RoundedCornerShape(22.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (quiet) PanelHigh else Green, contentColor = Color.White,
            disabledContainerColor = PanelHigh, disabledContentColor = Soft,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        interactionSource = source,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
}

@Composable
fun RoundButton(
    @DrawableRes icon: Int, description: String, modifier: Modifier = Modifier, size: Dp = 60.dp,
    enabled: Boolean = true, color: Color = PanelHigh, onClick: () -> Unit,
) = Box(
    modifier.size(size).clip(CircleShape).background(if (enabled) color else Color.Transparent)
        .clickable(enabled, role = Role.Button, onClick = onClick),
    Alignment.Center,
) { Ic(icon, description, Modifier.size(size * .5f), if (enabled) Cream else Line) }

/** Minus and plus. Hold a button to go faster. */
@Composable
fun Stepper(value: String, unit: String, what: String, modifier: Modifier = Modifier, onMinus: () -> Unit, onPlus: () -> Unit) =
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HoldButton(com.simhasage.shape.R.drawable.ic_minus, "Less $what", onMinus)
            Text(
                value, Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1,
                style = if (value.length > 5) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleLarge,
            )
            HoldButton(com.simhasage.shape.R.drawable.ic_plus, "More $what", onPlus)
        }
        Text(unit, color = Soft, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
    }

@Composable
private fun HoldButton(@DrawableRes icon: Int, description: String, onStep: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val step by rememberUpdatedState(onStep)
    val haptics = LocalHapticFeedback.current
    var repeated by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) {
        if (!pressed) return@LaunchedEffect
        repeated = false
        delay(450)
        repeated = true
        while (true) { step(); delay(110) }
    }
    Box(
        Modifier.size(58.dp).clip(RoundedCornerShape(18.dp)).background(Green)
            .clickable(source, ripple(), role = Role.Button) {
                if (!repeated) step()
                repeated = false
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            },
        Alignment.Center,
    ) { Ic(icon, description, Modifier.size(32.dp), Color.White) }
}

@Composable
fun Card(modifier: Modifier = Modifier, color: Color = Panel, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(color).padding(18.dp),
    Arrangement.spacedBy(8.dp), content = content,
)

/** A ring that empties while the time runs. */
@Composable
fun Ring(left: Float, modifier: Modifier = Modifier, width: Dp = 12.dp, color: Color = LightGreen, content: @Composable () -> Unit) =
    Box(modifier, Alignment.Center) {
        Canvas(Modifier.matchParentSize().padding(width / 2)) {
            val stroke = Stroke(width.toPx(), cap = StrokeCap.Round)
            drawArc(Line, 0f, 360f, false, style = stroke)
            if (left > 0f) drawArc(color, -90f, 360f * left.coerceIn(0f, 1f), false, style = stroke)
        }
        content()
    }

/** A tick that pops in. */
@Composable
fun DoneMark(done: Boolean, modifier: Modifier = Modifier, size: Dp = 32.dp) {
    val scale by animateFloatAsState(if (done) 1f else 0f, spring(dampingRatio = .5f, stiffness = 500f), label = "tick")
    Box(modifier.size(size).clip(CircleShape).background(if (done) Green else PanelHigh), Alignment.Center) {
        if (done) Ic(com.simhasage.shape.R.drawable.ic_check, "Done", Modifier.size(size * .7f).scale(scale), Color.White)
    }
}
