package com.luisnquin.outlay

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal

fun String.amount(): BigDecimal? = replace(',', '.').toBigDecimalOrNull()?.takeIf { it.signum() > 0 }

val SheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
val CardShape = RoundedCornerShape(24.dp)
val ControlShape = RoundedCornerShape(14.dp)
private val OptionShape = RoundedCornerShape(10.dp)

@Composable
fun Caption(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)

@Composable
fun Field(modifier: Modifier = Modifier, error: Boolean = false, content: @Composable RowScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val edge = if (error) colors.error else if (focused) colors.onSurface else Color.Transparent
    Row(
        modifier.fillMaxWidth().onFocusChanged { focused = it.hasFocus }.clip(ControlShape)
            .background(colors.surfaceContainerHighest).border(1.5.dp, edge, ControlShape).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

@Composable
fun Input(
    value: String, onValue: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    style: TextStyle = TextStyle(), placeholder: String = label, enabled: Boolean = true, keyboard: KeyboardOptions = KeyboardOptions.Default,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    val colors = MaterialTheme.colorScheme
    val text = LocalTextStyle.current.merge(style)
    BasicTextField(
        value, onValue, modifier.semantics { contentDescription = label }, enabled = enabled, singleLine = true,
        textStyle = text.copy(color = color), keyboardOptions = keyboard, cursorBrush = SolidColor(colors.onSurface),
    ) { field ->
        Box(Modifier.heightIn(min = 56.dp), if (style.textAlign == TextAlign.End) Alignment.CenterEnd else Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, Modifier.clearAndSetSemantics {}, style = text, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            field()
        }
    }
}

@Composable
fun <T> Segmented(options: List<T>, chosen: T, text: @Composable (T) -> String, modifier: Modifier = Modifier, spread: Boolean = true, onPick: (T) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.clip(ControlShape).background(colors.surfaceContainerHighest).padding(4.dp).selectableGroup()) {
        options.forEach { option ->
            val on = option == chosen
            val fill by animateColorAsState(if (on) colors.secondaryContainer else colors.secondaryContainer.copy(alpha = 0f))
            Box(
                (if (spread) Modifier.weight(1f) else Modifier).heightIn(min = 44.dp).clip(OptionShape)
                    .background(fill)
                    .selectable(on, role = Role.RadioButton) { onPick(option) }.padding(horizontal = if (spread) 4.dp else 12.dp),
                Alignment.Center,
            ) {
                Text(
                    text(option), color = if (on) colors.onSecondaryContainer else colors.onSurfaceVariant, fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun Lines(rows: List<@Composable () -> Unit>) {
    Column(Modifier.fillMaxWidth().clip(ControlShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        rows.forEachIndexed { i, row ->
            if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            row()
        }
    }
}

@Composable
fun Line(label: String, onClick: (() -> Unit)? = null, value: @Composable () -> Unit) {
    Row(
        (if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)).fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
        Box(Modifier.weight(1f), Alignment.CenterEnd) { value() }
    }
}

@Composable
fun Line(label: String, value: String, color: Color = MaterialTheme.colorScheme.onSurface, onClick: (() -> Unit)? = null) =
    Line(label, onClick) { Text(value, Modifier.padding(vertical = 12.dp), color = color, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.End) }

enum class Tone { MAIN, QUIET, DANGER }

@Composable
fun Action(text: String, modifier: Modifier = Modifier, tone: Tone = Tone.MAIN, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick, modifier.heightIn(min = 52.dp), enabled, ControlShape,
        when (tone) {
            Tone.MAIN -> ButtonDefaults.buttonColors()
            Tone.QUIET -> ButtonDefaults.buttonColors(colors.surfaceContainerHighest, colors.onSurface)
            Tone.DANGER -> ButtonDefaults.buttonColors(colors.surfaceContainerHighest, colors.error)
        },
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
}
