package app.lumina.tv.ui.settings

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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import app.lumina.tv.data.AppState
import app.lumina.tv.data.DeviceProfileProbe
import app.lumina.tv.data.LuminaRepository
import app.lumina.tv.data.Settings
import app.lumina.tv.ui.RegisterContentEntry
import app.lumina.tv.ui.components.CardStyles
import app.lumina.tv.ui.components.ConfirmButton
import app.lumina.tv.ui.components.LuminaChip
import app.lumina.tv.ui.components.ScreenHeader
import app.lumina.tv.ui.components.TransportGlyph
import app.lumina.tv.ui.components.cardStyleFor
import app.lumina.tv.ui.requestFocusWhenReady
import app.lumina.tv.ui.theme.Amber
import app.lumina.tv.ui.theme.AmberSoft
import app.lumina.tv.ui.theme.FocusFill
import app.lumina.tv.ui.theme.Hairline
import app.lumina.tv.ui.theme.InkCard
import app.lumina.tv.ui.theme.InkRaised
import app.lumina.tv.ui.theme.LuminaType
import app.lumina.tv.ui.theme.Mist
import app.lumina.tv.ui.theme.MistDim
import app.lumina.tv.ui.theme.Motion
import app.lumina.tv.ui.theme.OnFocusFill
import app.lumina.tv.ui.theme.Overscan
import app.lumina.tv.ui.theme.Radius
import app.lumina.tv.ui.theme.Space
import app.lumina.tv.ui.tryRequestFocus
import kotlinx.coroutines.launch

private enum class SettingsCategory(
    val icon: String,
    val title: String,
    val subtitle: String,
) {
    Appearance("display", "Appearance", "Card layout, start screen & catalog filters"),
    Playback("play", "Playback", "Autoplay, buffering & stream fallback"),
    Audio("audio", "Audio", "Preferred language & volume boost"),
    Subtitles("subs", "Subtitles", "Default language, non-forced priority & style"),
    Library("list", "Library & About", "Clear watch data & app version"),
}

private val languages = listOf(
    "" to "Off",
    "en" to "English",
    "es" to "Spanish",
    "fr" to "French",
    "de" to "German",
    "hi" to "Hindi",
    "pt" to "Portuguese",
    "ja" to "Japanese",
    "ko" to "Korean",
)

@Composable
fun SettingsScreen(repo: LuminaRepository, state: AppState) {
    val settings = state.settings()
    val profileName = state.profile()?.name ?: "Admin"
    val context = LocalContext.current
    val appVersion = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "2.8.0"
    }
    val deviceSummary = remember { DeviceProfileProbe.inspect(context).summary() }
    val scope = rememberCoroutineScope()
    fun edit(block: (Settings) -> Settings) {
        scope.launch { repo.updateSettings(block) }
    }

    var selected by rememberSaveable { mutableStateOf(SettingsCategory.Appearance) }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { firstFocus.requestFocusWhenReady() }
    RegisterContentEntry { firstFocus.tryRequestFocus() }

    Column(
        Modifier
            .fillMaxSize()
            .padding(start = Overscan.Start, end = Overscan.Horizontal, top = Overscan.Vertical, bottom = Overscan.Vertical),
        verticalArrangement = Arrangement.spacedBy(Space.Sm),
    ) {
        ScreenHeader("Settings", subtitle = "Profile: $profileName  ·  Saved locally on this TV")
        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.Md),
        ) {
            // Compact left category sidebar
            Column(
                Modifier.width(228.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SettingsCategory.entries.forEachIndexed { index, category ->
                    CategoryItem(
                        category = category,
                        selected = selected == category,
                        onSelect = { selected = category },
                        modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "Lumina TV  ·  v$appVersion",
                    color = MistDim,
                    style = LuminaType.Caption,
                    modifier = Modifier.padding(start = Space.Sm, bottom = Space.Xxs),
                )
            }

            // Compact right detail panel
            val panelShape = remember { RoundedCornerShape(Radius.Panel) }
            val detailScroll = rememberScrollState()
            LaunchedEffect(selected) { detailScroll.scrollTo(0) }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(panelShape)
                    .background(InkRaised.copy(alpha = 0.90f))
                    .border(1.dp, Hairline, panelShape)
                    .verticalScroll(detailScroll)
                    .padding(Space.Md),
                verticalArrangement = Arrangement.spacedBy(Space.Sm),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(selected.title.uppercase(), color = Amber, style = LuminaType.Overline)
                    Text(selected.subtitle, color = MistDim, style = LuminaType.Caption)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))

                when (selected) {
                    SettingsCategory.Appearance -> {
                        val activeCard = cardStyleFor(settings.posterScale)
                        SettingCard(
                            title = "Card view",
                            description = "Poster & row style across Home, Discover, and Library. Active: ${activeCard.label} (${activeCard.gridColumns} cols).",
                        ) {
                            CardStyles.forEach { style ->
                                LuminaChip(style.label, settings.posterScale == style.key, { edit { it.copy(posterScale = style.key) } }, small = true)
                            }
                        }
                        SettingCard(
                            title = "Ask who is watching at start",
                            description = "Show the profile picker when Lumina opens instead of launching straight into $profileName.",
                        ) {
                            LuminaChip("On", settings.askWhoOnStart, { edit { it.copy(askWhoOnStart = true) } }, small = true)
                            LuminaChip("Off", !settings.askWhoOnStart, { edit { it.copy(askWhoOnStart = false) } }, small = true)
                        }
                        SettingCard(
                            title = "Adult add-ons",
                            description = "Allow installing and displaying catalogs marked as adult content.",
                        ) {
                            LuminaChip("Show", settings.allowAdult, { edit { it.copy(allowAdult = true) } }, small = true)
                            LuminaChip("Hide", !settings.allowAdult, { edit { it.copy(allowAdult = false) } }, small = true)
                        }
                    }

                    SettingsCategory.Playback -> {
                        SettingCard(
                            title = "Autoplay best stream",
                            description = "Plays the smoothest stream for this TV & connection ($deviceSummary), prioritizing non-forced default subtitles.",
                        ) {
                            LuminaChip("Off (Manual)", !settings.autoplayFirstStream, { edit { it.copy(autoplayFirstStream = false) } }, small = true)
                            LuminaChip("On (Best for TV)", settings.autoplayFirstStream, { edit { it.copy(autoplayFirstStream = true) } }, small = true)
                        }
                        SettingCard(
                            title = "Automatic stream fallback",
                            description = "Try the next available source automatically if playback fails.",
                        ) {
                            LuminaChip("On", settings.streamFallback, { edit { it.copy(streamFallback = true) } }, small = true)
                            LuminaChip("Off", !settings.streamFallback, { edit { it.copy(streamFallback = false) } }, small = true)
                        }
                        SettingCard(
                            title = "Autoplay next episode",
                            description = "Show the Up Next popup early and queue the next episode automatically when the current one finishes.",
                        ) {
                            LuminaChip("On", settings.autoplayNext, { edit { it.copy(autoplayNext = true) } }, small = true)
                            LuminaChip("Off", !settings.autoplayNext, { edit { it.copy(autoplayNext = false) } }, small = true)
                        }
                        val isPercentMode = settings.nextEpisodeTriggerMode == "percent"
                        SettingCard(
                            title = "Next-episode popup trigger",
                            description = "Choose whether the Up Next card appears by time remaining (up to 5 min) or percentage of the episode watched.",
                        ) {
                            LuminaChip(
                                "Time left",
                                !isPercentMode,
                                {
                                    edit {
                                        it.copy(
                                            nextEpisodeTriggerMode = "time",
                                            nextEpisodeTriggerValue = if (it.nextEpisodeTriggerMode == "time") it.nextEpisodeTriggerValue else 120,
                                        )
                                    }
                                },
                                small = true,
                            )
                            LuminaChip(
                                "% played",
                                isPercentMode,
                                {
                                    edit {
                                        it.copy(
                                            nextEpisodeTriggerMode = "percent",
                                            nextEpisodeTriggerValue = if (it.nextEpisodeTriggerMode == "percent") it.nextEpisodeTriggerValue else 90,
                                        )
                                    }
                                },
                                small = true,
                            )
                        }
                        SettingCard(
                            title = if (isPercentMode) "Show Up Next at % played" else "Show Up Next before end",
                            description = if (isPercentMode) {
                                "Display the Next Episode card and pre-fetch streams once this much of the episode has played."
                            } else {
                                "Display the Next Episode card and pre-fetch streams when this much time remains."
                            },
                        ) {
                            if (isPercentMode) {
                                listOf(80, 85, 90, 92, 95).forEach { pct ->
                                    LuminaChip(
                                        "$pct%",
                                        settings.nextEpisodeTriggerValue == pct,
                                        { edit { it.copy(nextEpisodeTriggerMode = "percent", nextEpisodeTriggerValue = pct) } },
                                        small = true,
                                    )
                                }
                            } else {
                                listOf(30 to "30s", 60 to "1m", 120 to "2m", 180 to "3m", 240 to "4m", 300 to "5m").forEach { (sec, label) ->
                                    LuminaChip(
                                        label,
                                        settings.nextEpisodeTriggerValue == sec,
                                        { edit { it.copy(nextEpisodeTriggerMode = "time", nextEpisodeTriggerValue = sec) } },
                                        small = true,
                                    )
                                }
                            }
                        }
                        SettingCard(
                            title = "End-of-episode countdown",
                            description = "Seconds to wait after the episode finishes before starting the next one automatically.",
                        ) {
                            listOf(5, 8, 15, 30).forEach { seconds ->
                                LuminaChip("${seconds}s", settings.bingeSeconds == seconds, { edit { it.copy(bingeSeconds = seconds) } }, small = true)
                            }
                        }

                        SettingCard(
                            title = "Buffer profile",
                            description = "Standard keeps 30s back-buffer for instant rewind; Long buffers more ahead for slower links.",
                        ) {
                            listOf("standard" to "Standard", "long" to "Long").forEach { (value, label) ->
                                LuminaChip(label, settings.bufferProfile == value, { edit { it.copy(bufferProfile = value) } }, small = true)
                            }
                        }
                        SettingCard(
                            title = "Tunneled 4K playback",
                            description = "Routes A/V sync through Android TV hardware decoders (leave Off if your TV has lip-sync delay).",
                        ) {
                            LuminaChip("On", settings.tunneledPlayback, { edit { it.copy(tunneledPlayback = true) } }, small = true)
                            LuminaChip("Off", !settings.tunneledPlayback, { edit { it.copy(tunneledPlayback = false) } }, small = true)
                        }
                    }

                    SettingsCategory.Audio -> {
                        SettingCard(
                            title = "Preferred audio language",
                            description = "Automatically select this language track when available in a stream.",
                        ) {
                            listOf("" to "Any", "en" to "English", "hi" to "Hindi", "es" to "Spanish", "fr" to "French").forEach { (code, label) ->
                                LuminaChip(label, settings.audioLang == code, { edit { it.copy(audioLang = code) } }, small = true)
                            }
                        }
                        SettingCard(
                            title = "Volume boost",
                            description = "Amplify quiet movie mixes using Android's loudness enhancer.",
                        ) {
                            LuminaChip("Off", settings.audioGainDb == 0, { edit { it.copy(audioGainDb = 0) } }, small = true)
                            listOf(2, 4, 6, 8, 10).forEach { db ->
                                LuminaChip("+$db dB", settings.audioGainDb == db, { edit { it.copy(audioGainDb = db) } }, small = true)
                            }
                        }
                    }

                    SettingsCategory.Subtitles -> {
                        SettingCard(
                            title = "Enable subtitles automatically",
                            description = "Turn on non-forced matching subtitles whenever playback starts (always avoids forced tracks).",
                        ) {
                            LuminaChip("On", settings.openSubtitles, { edit { it.copy(openSubtitles = true) } }, small = true)
                            LuminaChip("Off", !settings.openSubtitles, { edit { it.copy(openSubtitles = false) } }, small = true)
                        }
                        SettingCard(
                            title = "Preferred language",
                            description = "Default non-forced subtitle language to select automatically.",
                        ) {
                            languages.forEach { (code, label) ->
                                LuminaChip(label, settings.subtitleLang == code, { edit { it.copy(subtitleLang = code) } }, small = true)
                            }
                        }
                        SettingCard(
                            title = "Auto-switch stream if subtitle missing",
                            description = "When Autoplay is on, automatically try the next top stream if the first lacks your non-forced subtitle language.",
                        ) {
                            LuminaChip("On", settings.autoSwitchForSubtitles, { edit { it.copy(autoSwitchForSubtitles = true) } }, small = true)
                            LuminaChip("Off", !settings.autoSwitchForSubtitles, { edit { it.copy(autoSwitchForSubtitles = false) } }, small = true)
                        }
                        SettingCard(
                            title = "Skip SDH / hearing-impaired tracks",
                            description = "Prefer standard subtitle tracks without sound-effect cues.",
                        ) {
                            LuminaChip("On", settings.cleanSdh, { edit { it.copy(cleanSdh = true) } }, small = true)
                            LuminaChip("Off", !settings.cleanSdh, { edit { it.copy(cleanSdh = false) } }, small = true)
                        }
                        SettingCard(
                            title = "Text size",
                            description = "Adjust subtitle readability for your viewing distance.",
                        ) {
                            listOf(0.8f to "Small", 1f to "Normal", 1.35f to "Large").forEach { (value, label) ->
                                LuminaChip(
                                    label,
                                    kotlin.math.abs(settings.subtitleScale - value) < 0.05f,
                                    { edit { it.copy(subtitleScale = value) } },
                                    small = true,
                                )
                            }
                        }
                        SettingCard(
                            title = "Vertical position",
                            description = "Distance above the bottom edge of the TV screen (default 5%).",
                        ) {
                            listOf(2 to "2% (Very low)", 5 to "5% (Low)", 8 to "8% (Default)", 12 to "12% (Raised)", 16 to "16% (High)").forEach { (pct, label) ->
                                LuminaChip(label, settings.subtitleBottomPercent == pct, { edit { it.copy(subtitleBottomPercent = pct) } }, small = true)
                            }
                        }
                        SettingCard(
                            title = "Subtitle background",
                            description = "Choose contrast behind captions over bright scenes.",
                        ) {
                            listOf("none" to "None", "dim" to "Dim", "black" to "Black").forEach { (value, label) ->
                                LuminaChip(label, settings.subtitleBackground == value, { edit { it.copy(subtitleBackground = value) } }, small = true)
                            }
                        }
                    }

                    SettingsCategory.Library -> {
                        SettingCard(
                            title = "Continue watching & history",
                            description = "Clear all saved playback positions for $profileName.",
                        ) {
                            ConfirmButton("Clear history", "Press again to confirm") { scope.launch { repo.clearProgress() } }
                        }
                        SettingCard(
                            title = "Watchlist",
                            description = "Remove all saved titles from $profileName's watchlist.",
                        ) {
                            ConfirmButton("Clear watchlist", "Press again to confirm") { scope.launch { repo.clearWatchlist() } }
                        }
                        SettingCard(
                            title = "About Lumina TV",
                            description = "Version $appVersion  ·  All profiles, add-ons, and watch history are stored locally with power-loss protection.",
                        ) {}
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryItem(
    category: SettingsCategory,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) onSelect() }
    val shape = remember { RoundedCornerShape(Radius.Card) }
    val container by animateColorAsState(
        when {
            focused -> FocusFill
            selected -> AmberSoft
            else -> InkCard.copy(alpha = 0.65f)
        },
        tween(Motion.Fast),
        label = "settings-cat-bg",
    )
    val ink = when {
        focused -> OnFocusFill
        selected -> Amber
        else -> Mist
    }
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(container)
            .then(
                when {
                    focused -> Modifier
                    selected -> Modifier.border(1.25.dp, Amber.copy(alpha = 0.6f), shape)
                    else -> Modifier.border(1.dp, Hairline, shape)
                },
            )
            .clickable(interactionSource = interaction, indication = null, role = Role.Tab, onClick = onSelect)
            .padding(horizontal = Space.Sm, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Xs),
    ) {
        TransportGlyph(category.icon, ink, 18.dp)
        Column(Modifier.weight(1f)) {
            Text(
                category.title,
                color = ink,
                style = LuminaType.BodySmall.copy(fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingCard(
    title: String,
    description: String,
    options: @Composable () -> Unit,
) {
    val shape = remember { RoundedCornerShape(Radius.Card) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(InkCard.copy(alpha = 0.55f))
            .border(1.dp, Hairline, shape)
            .padding(horizontal = Space.Md, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, color = Mist, style = LuminaType.BodySmall.copy(fontWeight = FontWeight.SemiBold))
        Text(description, color = MistDim, style = LuminaType.Caption)
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options()
        }
    }
}
