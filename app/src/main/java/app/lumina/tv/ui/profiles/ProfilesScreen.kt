package app.lumina.tv.ui.profiles

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import app.lumina.tv.data.AppState
import app.lumina.tv.data.LuminaRepository
import app.lumina.tv.data.Profile
import app.lumina.tv.ui.RegisterContentEntry
import app.lumina.tv.ui.components.ConfirmButton
import app.lumina.tv.ui.components.LuminaButton
import app.lumina.tv.ui.components.TvField
import app.lumina.tv.ui.requestFocusWhenReady
import app.lumina.tv.ui.tryRequestFocus
import app.lumina.tv.ui.theme.Amber
import app.lumina.tv.ui.theme.AmberBright
import app.lumina.tv.ui.theme.ControlFill
import app.lumina.tv.ui.theme.Danger
import app.lumina.tv.ui.theme.FocusFill
import app.lumina.tv.ui.theme.FocusStyle
import app.lumina.tv.ui.theme.Hairline
import app.lumina.tv.ui.theme.InkRaised
import app.lumina.tv.ui.theme.LuminaType
import app.lumina.tv.ui.theme.Mist
import app.lumina.tv.ui.theme.MistDim
import app.lumina.tv.ui.theme.Motion
import app.lumina.tv.ui.theme.OnAmber
import app.lumina.tv.ui.theme.OnFocusFill
import app.lumina.tv.ui.theme.Overscan
import app.lumina.tv.ui.theme.Radius
import app.lumina.tv.ui.theme.Space
import app.lumina.tv.ui.theme.asColor
import app.lumina.tv.ui.theme.luminaFocus
import kotlinx.coroutines.launch

private enum class PinMode { Unlock, Set, Remove }

@Composable
fun ProfilesScreen(repo: LuminaRepository, state: AppState, gate: Boolean, onEntered: () -> Unit = {}) {
    var creating by rememberFlag(state.profiles.isEmpty())
    var name by rememberText()
    var message by rememberText()
    var lockFor by rememberNullable()
    var pinMode by remember { mutableStateOf(PinMode.Unlock) }
    var pin by rememberText()
    var pinError by rememberText()
    val scope = rememberCoroutineScope()
    val active = state.profile()
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    fun requesterFor(id: String) = requesters.getOrPut(id) { FocusRequester() }
    var lastProfile by remember { mutableStateOf(state.activeProfileId) }

    fun openPin(profile: Profile, mode: PinMode, prompt: String) {
        lockFor = profile
        pinMode = mode
        pin = ""
        pinError = ""
        message = prompt
    }

    fun submitPin(entered: String) {
        val profile = lockFor ?: return
        scope.launch {
            if (pinMode == PinMode.Set) {
                if (entered.length == 4) {
                    if (profile.id != state.activeProfileId) repo.switchProfile(profile.id)
                    repo.setPin(entered)
                    message = "PIN saved."
                    lockFor = null
                    pin = ""
                }
            } else if (repo.pinMatches(profile, entered)) {
                if (pinMode == PinMode.Remove) {
                    if (profile.id != state.activeProfileId) repo.switchProfile(profile.id)
                    repo.setPin(null)
                    message = "PIN removed."
                } else {
                    repo.switchProfile(profile.id)
                    message = ""
                    onEntered()
                }
                lockFor = null
                pin = ""
            } else {
                pinError = "That PIN doesn't match. Try again."
                pin = ""
            }
        }
    }

    fun createProfile() {
        if (name.isBlank()) return
        scope.launch {
            repo.createProfile(name)
            creating = false
            name = ""
            onEntered()
        }
    }

    // Back closes whatever is on top: the PIN pad, then the new-profile form.
    BackHandler(enabled = lockFor != null || (creating && state.profiles.isNotEmpty())) {
        if (lockFor != null) {
            lockFor = null
            pin = ""
            message = ""
        } else {
            creating = false
        }
    }

    val dialog = lockFor
    if (dialog != null) {
        PinDialog(
            title = when (pinMode) {
                PinMode.Set -> "Choose a 4-digit PIN"
                PinMode.Remove -> "Enter the current PIN"
                PinMode.Unlock -> "Enter the PIN for ${dialog.name}"
            },
            error = pinError,
            pin = pin,
            autoSubmit = pinMode != PinMode.Set,
            submitLabel = "Save PIN",
            onPin = { pin = it; pinError = "" },
            onSubmit = ::submitPin,
            onCancel = {
                lockFor = null
                pin = ""
                message = ""
            },
        )
        return
    }

    // Focus lands on the current profile, and returns to the one just used after the PIN pad closes.
    val firstProfileId = active?.id ?: state.profiles.firstOrNull()?.id
    LaunchedEffect(state.profiles.size, creating) {
        if (creating) return@LaunchedEffect
        val id = lastProfile?.takeIf { wanted -> state.profiles.any { it.id == wanted } } ?: firstProfileId ?: return@LaunchedEffect
        requesterFor(id).requestFocusWhenReady()
    }
    RegisterContentEntry {
        val id = firstProfileId ?: return@RegisterContentEntry false
        requesterFor(id).tryRequestFocus()
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = Overscan.Horizontal, vertical = Overscan.Vertical),
        horizontalAlignment = if (gate) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = if (gate) Arrangement.Center else Arrangement.spacedBy(Space.Md),
    ) {
        Text(
            if (gate) "Who's watching?" else "Profiles",
            color = Mist,
            style = if (gate) LuminaType.Display else LuminaType.Headline,
        )
        Text(
            "Profiles stay on this TV. No account needed.",
            color = MistDim,
            style = LuminaType.Body,
            modifier = Modifier.padding(top = Space.Xxs, bottom = if (gate) Space.Xl else 0.dp),
        )
        if (message.isNotBlank()) {
            Text(message, color = Amber, style = LuminaType.BodySmall, modifier = Modifier.padding(bottom = Space.Sm))
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(Space.Xl, if (gate) Alignment.CenterHorizontally else Alignment.Start),
            contentPadding = PaddingValues(horizontal = Space.Md, vertical = Space.Md),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(state.profiles, key = { it.id }) { profile ->
                ProfileAvatar(
                    name = profile.name,
                    color = runCatching { profile.colorHex.asColor() }.getOrDefault(Amber),
                    current = profile.id == state.activeProfileId,
                    locked = profile.pinHash != null,
                    modifier = Modifier.focusRequester(requesterFor(profile.id)),
                    onFocused = { if (it) lastProfile = profile.id },
                    onClick = {
                        if (profile.pinHash == null || (!gate && profile.id == state.activeProfileId)) {
                            scope.launch {
                                repo.switchProfile(profile.id)
                                onEntered()
                            }
                        } else {
                            openPin(profile, PinMode.Unlock, "")
                        }
                    },
                )
            }
            item(key = "add") {
                ProfileAvatar(
                    name = "Add profile",
                    color = ControlFill,
                    current = false,
                    locked = false,
                    glyph = "+",
                    onFocused = {},
                    onClick = {
                        creating = true
                        name = ""
                        message = ""
                    },
                )
            }
        }
        if (creating) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.Sm), modifier = Modifier.fillMaxWidth(if (gate) 0.5f else 0.6f)) {
                Text("Name the new profile", color = Mist, style = LuminaType.Subtitle)
                TvField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    hint = "Name",
                    onSubmit = ::createProfile,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Space.Sm)) {
                    LuminaButton("Create", primary = true, onClick = ::createProfile)
                    if (state.profiles.isNotEmpty()) {
                        LuminaButton("Cancel", onClick = { creating = false })
                    }
                }
            }
        }
        if (!gate && active != null && !creating) {
            var draft by remember(active.id) { mutableStateOf(active.name) }
            val panelShape = remember { RoundedCornerShape(Radius.Panel) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(panelShape)
                    .background(InkRaised.copy(alpha = 0.90f))
                    .border(1.dp, Hairline, panelShape)
                    .padding(Space.Lg),
                verticalArrangement = Arrangement.spacedBy(Space.Sm),
            ) {
                Text("Manage ${active.name}", color = Amber, style = LuminaType.Title)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.Sm), verticalAlignment = Alignment.CenterVertically) {
                    TvField(
                        value = draft,
                        onValueChange = { draft = it.take(24) },
                        hint = "Profile name",
                        onSubmit = { scope.launch { repo.renameProfile(draft) } },
                        autofocus = false,
                        expand = false,
                        modifier = Modifier.width(320.dp),
                    )
                    LuminaButton("Save name", onClick = { scope.launch { repo.renameProfile(draft) } })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.Sm)) {
                    if (active.pinHash == null) {
                        LuminaButton("Set a 4-digit PIN", onClick = { openPin(active, PinMode.Set, "") })
                    } else {
                        LuminaButton("Remove PIN", onClick = { openPin(active, PinMode.Remove, "") })
                    }
                    if (state.profiles.size > 1) {
                        ConfirmButton(
                            label = "Remove ${active.name}",
                            confirmLabel = "Press again to remove",
                            compact = false,
                        ) {
                            scope.launch { repo.removeProfile(active.id) }
                        }
                    }
                }
            }
        }
    }
}

/** Round avatar with the profile's color and initial. Focus grows it and rings it in white. */
@Composable
private fun ProfileAvatar(
    name: String,
    color: Color,
    current: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
    onFocused: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    glyph: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { onFocused(focused) }
    val onColor = if (color.luminance() > 0.45f) OnAmber else Color.White
    Column(
        modifier
            .width(AvatarSize + Space.Lg)
            .semantics { contentDescription = if (locked) "$name, PIN protected" else name }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(AvatarSize)
                .luminaFocus(focused, Radius.Pill, scale = 1.1f)
                .clip(CircleShape)
                .background(color),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                glyph ?: name.trim().take(1).uppercase().ifBlank { "?" },
                color = if (glyph != null) Mist else onColor,
                style = LuminaType.Display.copy(fontWeight = FontWeight.Bold),
            )
        }
        Text(
            name,
            color = if (focused) Color.White else MistDim,
            style = LuminaType.Subtitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Space.Sm),
        )
        val note = when {
            locked && current -> "Current  ·  PIN"
            locked -> "PIN"
            current -> "Current"
            else -> null
        }
        if (note != null) {
            Text(note, color = if (current) Amber else MistDim, style = LuminaType.Caption, maxLines = 1)
        }
    }
}

private val AvatarSize = 112.dp

/**
 * Full-screen PIN entry. A 3 x 4 keypad the D-pad can walk, four dots for progress, and nothing else on screen.
 * Entering a PIN to unlock submits on the fourth digit. Choosing a new one waits for a press on Save.
 */
@Composable
private fun PinDialog(
    title: String,
    error: String,
    pin: String,
    autoSubmit: Boolean,
    submitLabel: String,
    onPin: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val start = remember { FocusRequester() }
    val save = remember { FocusRequester() }
    LaunchedEffect(Unit) { start.requestFocusWhenReady() }
    // After the last digit of a new PIN, move to Save so one more press finishes the job.
    LaunchedEffect(pin.length) {
        if (!autoSubmit && pin.length == 4) save.requestFocusWhenReady(attempts = 6)
    }
    fun digit(value: String) {
        if (pin.length >= 4) return
        val next = pin + value
        onPin(next)
        if (autoSubmit && next.length == 4) onSubmit(next)
    }
    Column(
        Modifier.fillMaxSize().padding(horizontal = Overscan.Horizontal, vertical = Overscan.Vertical),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, color = Mist, style = LuminaType.Headline, textAlign = TextAlign.Center)
        Row(
            Modifier.padding(vertical = Space.Md).semantics { contentDescription = "${pin.length} of 4 digits entered" },
            horizontalArrangement = Arrangement.spacedBy(Space.Md),
        ) {
            repeat(4) { index ->
                Box(
                    Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(if (index < pin.length) Amber else Color.White.copy(alpha = 0.22f)),
                )
            }
        }
        Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) {
            if (error.isNotBlank()) Text(error, color = Danger, style = LuminaType.BodySmall)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Space.Xs), modifier = Modifier.padding(top = Space.Xs)) {
            listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9")).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(Space.Xs)) {
                    row.forEach { key ->
                        PinKey(key, onClick = { digit(key) }, modifier = if (key == "5") Modifier.focusRequester(start) else Modifier)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.Xs)) {
                PinKey("Delete", onClick = { if (pin.isNotEmpty()) onPin(pin.dropLast(1)) }, small = true)
                PinKey("0", onClick = { digit("0") })
                if (autoSubmit) {
                    PinKey("Cancel", onClick = onCancel, small = true)
                } else {
                    PinKey(submitLabel, onClick = { onSubmit(pin) }, small = true, primary = true, enabled = pin.length == 4, modifier = Modifier.focusRequester(save))
                }
            }
        }
        if (!autoSubmit) {
            LuminaButton("Cancel", onClick = onCancel, modifier = Modifier.padding(top = Space.Md))
        }
    }
}

@Composable
private fun PinKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val container by animateColorAsState(
        when {
            !enabled -> ControlFill.copy(alpha = 0.04f)
            focused && primary -> AmberBright
            focused -> FocusFill
            primary -> Amber
            else -> ControlFill
        },
        tween(Motion.Fast),
        label = "pin-key",
    )
    val content = when {
        !enabled -> Mist.copy(alpha = 0.38f)
        focused || primary -> if (primary) OnAmber else OnFocusFill
        else -> Mist
    }
    Box(
        modifier
            .size(width = 96.dp, height = 60.dp)
            .luminaFocus(focused && enabled, Radius.Button, FocusStyle.ButtonScale, ring = primary, glow = false)
            .clip(RoundedCornerShape(Radius.Button))
            .background(container)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = content,
            style = if (small) LuminaType.Label else LuminaType.Headline,
            maxLines = 1,
        )
    }
}

@Composable
private fun rememberFlag(initial: Boolean = false): MutableState<Boolean> =
    remember { mutableStateOf(initial) }

@Composable
private fun rememberText(): MutableState<String> =
    remember { mutableStateOf("") }

@Composable
private fun rememberNullable(): MutableState<Profile?> =
    remember { mutableStateOf(null) }
