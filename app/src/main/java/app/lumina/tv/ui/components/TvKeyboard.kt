package app.lumina.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import app.lumina.tv.ui.theme.Amber
import app.lumina.tv.ui.theme.FocusFill
import app.lumina.tv.ui.theme.FocusStyle
import app.lumina.tv.ui.theme.InkCard
import app.lumina.tv.ui.theme.LuminaType
import app.lumina.tv.ui.theme.Mist
import app.lumina.tv.ui.theme.MistDim
import app.lumina.tv.ui.theme.OnFocusFill
import app.lumina.tv.ui.theme.Radius
import app.lumina.tv.ui.theme.luminaFocus

@Composable
fun TvKeyboard(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    symbols: Boolean = false,
    onSubmit: (() -> Unit)? = null,
    submitLabel: String = "Done",
    modifier: Modifier = Modifier,
) {
    var cursor by remember { mutableIntStateOf(value.length) }
    var caps by remember { mutableStateOf(false) }
    LaunchedEffect(value) {
        if (cursor > value.length) cursor = value.length
    }

    fun insert(text: String) {
        val at = cursor.coerceIn(0, value.length)
        val next = value.substring(0, at) + text + value.substring(at)
        onValueChange(next.take(240))
        cursor = (at + text.length).coerceAtMost(next.length)
    }

    fun delete() {
        val at = cursor.coerceIn(0, value.length)
        if (at == 0) return
        val next = value.removeRange(at - 1, at)
        onValueChange(next)
        cursor = at - 1
    }

    val shown = buildString {
        val at = cursor.coerceIn(0, value.length)
        append(value.substring(0, at))
        append('|')
        append(value.substring(at))
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = if (value.isEmpty()) hint else shown,
            color = if (value.isEmpty()) MistDim else Mist,
            style = LuminaType.Title,
            maxLines = 2,
            modifier = Modifier
                .fillMaxWidth()
                .background(InkCard, RoundedCornerShape(10.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
        letterRow("abcdefghijklm") { key -> insert(if (caps) key.uppercase() else key) }
        letterRow("nopqrstuvwxyz") { key -> insert(if (caps) key.uppercase() else key) }
        letterRow("0123456789") { key -> insert(key) }
        if (symbols) {
            letterRow(".-_:/=?&") { key -> insert(key) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                KeyButton("https://", Modifier.weight(1f)) { insert("https://") }
                KeyButton("manifest.json", Modifier.weight(1f)) { insert("manifest.json") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            KeyButton(if (caps) "ABC" else "abc", Modifier.weight(1f)) { caps = !caps }
            KeyButton("space", Modifier.weight(2f)) { insert(" ") }
            KeyButton("◀", Modifier.weight(1f)) { cursor = (cursor - 1).coerceAtLeast(0) }
            KeyButton("▶", Modifier.weight(1f)) { cursor = (cursor + 1).coerceAtMost(value.length) }
            KeyButton("delete", Modifier.weight(1.4f)) { delete() }
            KeyButton("clear", Modifier.weight(1.2f)) {
                onValueChange("")
                cursor = 0
            }
            if (onSubmit != null) {
                KeyButton(submitLabel, Modifier.weight(1.4f), accent = true) { onSubmit() }
            }
        }
    }
}

@Composable
private fun letterRow(chars: String, onKey: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        chars.forEach { char ->
            KeyButton(char.toString(), Modifier.weight(1f)) { onKey(char.toString()) }
        }
    }
}

@Composable
private fun KeyButton(
    label: String,
    modifier: Modifier,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(Radius.Button)
    Box(
        modifier
            .height(KeyHeight)
            .luminaFocus(focused, Radius.Button, FocusStyle.ButtonScale, ring = false, glow = false)
            .clip(shape)
            .background(
                when {
                    focused -> FocusFill
                    accent -> Amber
                    else -> InkCard
                },
            )
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (focused || accent) OnFocusFill else Mist,
            style = LuminaType.Label,
            maxLines = 1,
        )
    }
}

private val KeyHeight = 44.dp
