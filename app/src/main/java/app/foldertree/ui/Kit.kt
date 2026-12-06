package app.foldertree.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The same palette as CoverRelay.
val Ground = Color(0xFF12171A)
val Panel = Color(0xFF1C2327)
val Raised = Color(0xFF2A3338)
val Ink = Color(0xFFF1F3EE)
val Muted = Color(0xFFA3AFB3)
val Caution = Color(0xFFFFD166)
val Accent = Color(0xFFF4A259)
val Soft = RoundedCornerShape(10.dp)

@Composable
fun LogTheme(content: @Composable () -> Unit) {
    MaterialTheme(darkColorScheme(primary = Accent, onPrimary = Ground, background = Ground, surface = Panel, onSurface = Ink)) {
        Surface(Modifier.fillMaxSize(), color = Ground, contentColor = Ink, content = content)
    }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = Ink, size: Int = 14, bold: Boolean = false, lines: Int = 1) =
    Text(text, modifier, color, size.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        lineHeight = (size * 1.35f).sp, maxLines = lines, overflow = TextOverflow.Ellipsis)

@Composable
fun Warning(text: String) = Row(
    Modifier.fillMaxWidth().clip(Soft).background(Caution.copy(alpha = 0.12f)).padding(12.dp, 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    Box(Modifier.size(22.dp).background(Caution, CircleShape), Alignment.Center) { Label("!", color = Ground, bold = true) }
    Label(text, Modifier.weight(1f), Caution, lines = 5)
}

/** False for everything behind a sheet, so neither touch nor gamepad can reach it. */
val LocalReachable = compositionLocalOf { true }

/** Clickable with a focus ring that reads at arm's length on a handheld. */
fun Modifier.press(shape: Shape = Soft, enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit) = composed {
    val source = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    onFocusChanged { focused = it.isFocused }.clip(shape)
        .then(if (focused) Modifier.border(3.dp, Ink, shape) else Modifier)
        .clickable(source, LocalIndication.current, enabled && LocalReachable.current, role = role, onClick = onClick)
}

/** Puts the gamepad on one control as soon as a sheet opens. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun firstFocus(key: Any): FocusRequester {
    val first = remember(key) { FocusRequester() }
    val input = LocalInputModeManager.current
    LaunchedEffect(key) {
        if (input.inputMode == InputMode.Keyboard) runCatching { first.requestFocus() }
    }
    return first
}

@Composable
fun Choice(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 40.dp).press(onClick = onClick).background(if (selected) Accent else Raised).padding(horizontal = 6.dp),
        Alignment.Center,
    ) { Label(text, color = if (selected) Ground else Ink, bold = selected) }
}

@Composable
fun Action(text: String, modifier: Modifier = Modifier, primary: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 48.dp).press(enabled = enabled, onClick = onClick).alpha(if (enabled) 1f else 0.4f)
            .background(if (primary) Accent else Raised).padding(horizontal = 20.dp),
        Alignment.Center,
    ) { Label(text, color = if (primary) Ground else Ink, size = 15, bold = true) }
}

/** A card over a dimmed screen. Tapping outside it closes it. */
@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f))
            .clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss)
            .safeDrawingPadding().padding(16.dp),
        Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel)
                .pointerInput(Unit) { detectTapGestures { } }.padding(16.dp),
            Arrangement.spacedBy(10.dp), content = content,
        )
    }
}

/** A small folder or page shape, drawn rather than an emoji so it looks the same everywhere. */
@Composable
fun Glyph(folder: Boolean, dim: Boolean = false) {
    Box(Modifier.size(18.dp), Alignment.Center) {
        if (folder) Box(Modifier.size(16.dp, 12.dp).background(if (dim) Muted else Accent, RoundedCornerShape(2.dp)))
        else Box(Modifier.size(11.dp, 14.dp).border(1.5.dp, Muted, RoundedCornerShape(2.dp)))
    }
}
