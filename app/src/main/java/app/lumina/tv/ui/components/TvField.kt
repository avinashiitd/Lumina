package app.lumina.tv.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun TvField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    autofocus: Boolean = true,
    uri: Boolean = false,
    expand: Boolean = true,
) {
    val context = LocalContext.current
    val latestValue by rememberUpdatedState(value)
    val latestChange by rememberUpdatedState(onValueChange)
    val latestSubmit by rememberUpdatedState(onSubmit)
    val focusRequester = remember { FocusRequester() }
    var field by remember { mutableStateOf<EditText?>(null) }

    AndroidView(
        modifier = modifier
            .then(if (expand) Modifier.fillMaxWidth() else Modifier)
            .height(if (expand) 60.dp else 48.dp)
            .focusRequester(focusRequester)
            .onFocusChanged { state ->
                if (state.isFocused) {
                    field?.requestFocus()
                    showKeyboard(context, field)
                }
            }
            .focusable(),
        factory = { ctx ->
            EditText(ctx).apply {
                setSingleLine(true)
                isFocusable = true
                isFocusableInTouchMode = true
                imeOptions = EditorInfo.IME_ACTION_DONE
                inputType = if (uri) {
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                } else {
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                }
                this.hint = hint
                setHintTextColor(0xFF9A968B.toInt())
                setTextColor(0xFFE8E6E1.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                val density = resources.displayMetrics.density
                fun frame(focused: Boolean) = GradientDrawable().apply {
                    setColor(if (focused) 0xFF2C3342.toInt() else 0xFF1D2330.toInt())
                    cornerRadius = 12f * density
                    setStroke((3 * density).toInt(), if (focused) 0xFFFFFFFF.toInt() else 0x1FFFFFFF)
                }
                background = frame(false)
                onFocusChangeListener = android.view.View.OnFocusChangeListener { _, hasFocus ->
                    background = frame(hasFocus)
                }
                val pad = (20 * density).toInt()
                setPadding(pad, 0, pad, 0)
                setText(value)
                setSelection(text.length)
                setOnEditorActionListener { _, actionId, _ ->
                    if (actionId == EditorInfo.IME_ACTION_DONE ||
                        actionId == EditorInfo.IME_ACTION_GO ||
                        actionId == EditorInfo.IME_ACTION_SEARCH
                    ) {
                        latestSubmit()
                        true
                    } else {
                        false
                    }
                }
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                    override fun afterTextChanged(s: Editable?) {
                        val next = s?.toString().orEmpty()
                        if (next != latestValue) latestChange(next)
                    }
                })
                setOnKeyListener { _, keyCode, event ->
                    if (event.action == KeyEvent.ACTION_DOWN &&
                        (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER)
                    ) {
                        showKeyboard(ctx, this)
                        true
                    } else {
                        false
                    }
                }
                field = this
            }
        },
        update = { edit ->
            edit.hint = hint
            if (edit.text.toString() != value) {
                edit.setText(value)
                edit.setSelection(edit.text.length)
            }
        },
    )
    if (autofocus) {
        LaunchedEffect(Unit) {
            runCatching { focusRequester.requestFocus() }
            field?.requestFocus()
            showKeyboard(context, field)
        }
    }
}

fun clipboardText(context: Context): String? {
    val manager = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()?.takeIf { it.isNotBlank() }
}

private fun showKeyboard(context: Context, field: EditText?) {
    val target = field ?: return
    val imm = context.getSystemService(InputMethodManager::class.java) ?: return
    target.post { imm.showSoftInput(target, InputMethodManager.SHOW_IMPLICIT) }
}
