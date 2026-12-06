package app.lumina.tv.ui.addons

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import app.lumina.tv.LuminaApp
import app.lumina.tv.data.AppState
import app.lumina.tv.data.CatalogDef
import app.lumina.tv.data.InstallResult
import app.lumina.tv.data.InstalledAddon
import app.lumina.tv.data.LuminaRepository
import app.lumina.tv.ui.RegisterContentEntry
import app.lumina.tv.ui.components.ConfirmButton
import app.lumina.tv.ui.components.LuminaButton
import app.lumina.tv.ui.components.PhoneQr
import app.lumina.tv.ui.components.ScreenHeader
import app.lumina.tv.ui.components.SectionTitle
import app.lumina.tv.ui.components.TvField
import app.lumina.tv.ui.components.clipboardText
import app.lumina.tv.ui.requestFocusWhenReady
import app.lumina.tv.ui.tryRequestFocus
import app.lumina.tv.ui.theme.Amber
import app.lumina.tv.ui.theme.Hairline
import app.lumina.tv.ui.theme.InkRaised
import app.lumina.tv.ui.theme.LuminaType
import app.lumina.tv.ui.theme.Mist
import app.lumina.tv.ui.theme.MistDim
import app.lumina.tv.ui.theme.Overscan
import app.lumina.tv.ui.theme.Radius
import app.lumina.tv.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun AddonsScreen(repo: LuminaRepository, state: AppState) {
    var url by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var confirmUrl by remember { mutableStateOf<String?>(null) }
    var openIds by remember { mutableStateOf(emptySet<String>()) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val bridge = (context.applicationContext as LuminaApp).bridge
    val phone by bridge.pageUrl.collectAsState()
    val pasteFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { pasteFocus.requestFocusWhenReady() }
    RegisterContentEntry { pasteFocus.tryRequestFocus() }

    fun install(target: String, confirmed: Boolean) {
        scope.launch {
            status = "Installing…"
            when (val result = repo.install(target, confirmed)) {
                InstallResult.Installed -> {
                    status = "Installed."
                    url = ""
                    confirmUrl = null
                }
                is InstallResult.Confirm -> {
                    status = result.message
                    confirmUrl = result.url
                }
                is InstallResult.Failed -> {
                    status = result.message
                    confirmUrl = null
                }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = Overscan.Start, end = Overscan.Horizontal, top = Overscan.Vertical, bottom = Overscan.Vertical),
        verticalArrangement = Arrangement.spacedBy(Space.Md),
    ) {
        ScreenHeader(
            "Add-ons",
            subtitle = "Cinemeta supplies artwork and details. Add-ons you install supply the video.",
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.Lg),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Sm)) {
                if (phone.isNotBlank()) {
                    Text(
                        "Or type it on your phone: $phone",
                        color = Amber,
                        style = LuminaType.BodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                TvField(
                    value = url,
                    onValueChange = { url = it },
                    hint = "https://example.com/manifest.json",
                    onSubmit = { if (url.isNotBlank()) install(url, false) },
                    autofocus = false,
                    uri = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Space.Sm)) {
                    LuminaButton(
                        "Paste",
                        icon = "paste",
                        modifier = Modifier.focusRequester(pasteFocus),
                        onClick = {
                            val pasted = clipboardText(context)
                            if (pasted.isNullOrBlank()) status = "The clipboard is empty."
                            else url = pasted.trim()
                        },
                    )
                    LuminaButton(
                        "Install",
                        icon = "check",
                        primary = url.isNotBlank(),
                        enabled = url.isNotBlank(),
                        onClick = { install(url, false) },
                    )
                    LuminaButton(
                        "Check for updates",
                        onClick = {
                            repo.refreshAddons()
                            status = "Checking add-ons for updates."
                        },
                    )
                }
                if (confirmUrl != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.Sm)) {
                        LuminaButton("Install anyway", danger = true, onClick = { confirmUrl?.let { install(it, true) } })
                        LuminaButton("Cancel", onClick = { confirmUrl = null; status = null })
                    }
                }
                status?.let { Text(it, color = Amber, style = LuminaType.BodySmall) }
            }
            if (phone.isNotBlank()) {
                Column(
                    Modifier.width(176.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Space.Xs),
                ) {
                    PhoneQr(phone)
                    Text(
                        "Scan to manage add-ons from your phone",
                        color = MistDim,
                        style = LuminaType.Caption,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        SectionTitle("Installed", Modifier.padding(top = Space.Xs))
        state.addons().forEach { addon ->
            val manifest = runCatching { addon.manifest() }.getOrNull()
            val id = manifest?.id ?: addon.transportUrl
            key(id) {
                AddonBox(
                    addon = addon,
                    name = manifest?.name ?: "Add-on",
                    detail = listOfNotNull(
                        manifest?.version?.let { "v$it" },
                        if (addon.enabled) null else "Off",
                        manifest?.description?.takeIf { it.isNotBlank() },
                    ).joinToString("   ·   "),
                    catalogs = manifest?.catalogs.orEmpty().sortedBy { catalog ->
                        addon.catalogs.firstOrNull { it.key == catalog.key }?.order ?: 0
                    },
                    open = id in openIds,
                    onToggle = {
                        openIds = if (id in openIds) openIds - id else openIds + id
                    },
                    onRemoved = { scope.launch { pasteFocus.requestFocusWhenReady(attempts = 6) } },
                    scope = scope,
                    repo = repo,
                    id = id,
                )
            }
        }
    }
}

@Composable
private fun AddonBox(
    addon: InstalledAddon,
    name: String,
    detail: String,
    catalogs: List<CatalogDef>,
    open: Boolean,
    onToggle: () -> Unit,
    onRemoved: () -> Unit,
    scope: CoroutineScope,
    repo: LuminaRepository,
    id: String,
) {
    val shape = RoundedCornerShape(Radius.Panel)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(InkRaised)
            .border(1.dp, Hairline, shape)
            .padding(Space.Md),
        verticalArrangement = Arrangement.spacedBy(Space.Sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Md)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Xxs)) {
                Text(
                    name,
                    color = if (addon.enabled) Mist else MistDim,
                    style = LuminaType.Title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                )
                if (detail.isNotBlank()) {
                    Text(
                        detail,
                        color = MistDim,
                        style = LuminaType.BodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                    )
                }
            }
            LuminaButton(
                if (open) "Hide options" else "Options",
                accent = open,
                onClick = onToggle,
            )
        }
        if (open) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.Xs)) {
                LuminaButton(
                    if (addon.enabled) "Turn off" else "Turn on",
                    icon = "power",
                    compact = true,
                    accent = addon.enabled,
                    onClick = { scope.launch { repo.setAddonEnabled(id, !addon.enabled) } },
                )
                LuminaButton("Move up", icon = "up", compact = true, onClick = { scope.launch { repo.moveAddon(id, -1) } })
                LuminaButton("Move down", icon = "down", compact = true, onClick = { scope.launch { repo.moveAddon(id, 1) } })
                ConfirmButton("Remove", "Press again to remove") {
                    scope.launch {
                        repo.removeAddon(id)
                        onRemoved()
                    }
                }
            }
            catalogs.forEach { catalog ->
                val pref = addon.catalogs.firstOrNull { it.key == catalog.key }
                val hidden = pref?.hidden == true
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.Xs),
                ) {
                    Text(
                        "${catalog.name}  ·  ${catalog.type}",
                        color = if (hidden) MistDim else Mist,
                        style = LuminaType.Subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                        modifier = Modifier.weight(1f),
                    )
                    LuminaButton(
                        if (hidden) "Show on Home" else "Hide from Home",
                        icon = if (hidden) "list" else "check",
                        compact = true,
                        accent = !hidden,
                        onClick = { scope.launch { repo.setCatalogHidden(id, catalog.key, !hidden) } },
                    )
                    LuminaButton("Up", icon = "up", compact = true, onClick = { scope.launch { repo.moveCatalog(id, catalog.key, -1) } })
                    LuminaButton("Down", icon = "down", compact = true, onClick = { scope.launch { repo.moveCatalog(id, catalog.key, 1) } })
                }
            }
        }
    }
}
