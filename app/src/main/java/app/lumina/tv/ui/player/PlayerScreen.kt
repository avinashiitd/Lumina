package app.lumina.tv.ui.player

import android.app.Activity
import android.content.Intent
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.extractor.DefaultExtractorsFactory
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import androidx.tv.material3.Text
import app.lumina.tv.data.DeviceProfileProbe
import app.lumina.tv.data.LuminaRepository
import app.lumina.tv.data.PlaybackRequest
import app.lumina.tv.data.StreamOffer
import app.lumina.tv.data.streamDeviceScore
import app.lumina.tv.data.streamEstimatedBytes
import app.lumina.tv.data.streamHeading
import app.lumina.tv.data.streamPropertyLabels
import app.lumina.tv.data.streamReleaseName
import app.lumina.tv.data.streamResolutionRank
import app.lumina.tv.data.ProgressEntry
import app.lumina.tv.data.VideoRef
import app.lumina.tv.data.upcomingAfter
import app.lumina.tv.ui.asClock
import app.lumina.tv.ui.components.EmptyState
import app.lumina.tv.ui.components.LuminaButton
import app.lumina.tv.ui.components.LuminaChip
import app.lumina.tv.ui.components.PlayerToolPill
import app.lumina.tv.ui.components.Spinner
import app.lumina.tv.ui.components.TransportButton
import app.lumina.tv.ui.components.TransportGlyph
import app.lumina.tv.ui.matches
import app.lumina.tv.ui.requestFocusWhenReady
import app.lumina.tv.ui.subtitleMime
import app.lumina.tv.ui.theme.Amber
import app.lumina.tv.ui.theme.AmberSoft
import app.lumina.tv.ui.theme.ChipGlass
import app.lumina.tv.ui.theme.Danger
import app.lumina.tv.ui.theme.Dims
import app.lumina.tv.ui.theme.FocusFill
import app.lumina.tv.ui.theme.GlassPanel
import app.lumina.tv.ui.theme.Hairline
import app.lumina.tv.ui.theme.LuminaType
import app.lumina.tv.ui.theme.Mist
import app.lumina.tv.ui.theme.MistDim
import app.lumina.tv.ui.theme.Motion
import app.lumina.tv.ui.theme.OnFocusFill
import app.lumina.tv.ui.theme.Overscan
import app.lumina.tv.ui.theme.Radius
import app.lumina.tv.ui.theme.Space
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DrawerTab(val label: String) {
    Audio("Audio"),
    Subs("Subtitles"),
    Sources("Sources"),
    Playback("Playback"),
    Episodes("Episodes"),
}

@Composable
fun PlayerScreen(repo: LuminaRepository, onExit: () -> Unit) {
    val initial = repo.armedPlayback
    if (initial == null) {
        EmptyState(
            title = "Nothing is queued",
            message = "Pick something to watch first.",
            actionLabel = "Go back",
            onAction = onExit,
        )
        return
    }
    var request by remember { mutableStateOf(initial) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rootFocus = remember { FocusRequester() }
    val seekFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    val errorRetryFocus = remember { FocusRequester() }
    var subOffsetMs by remember(request.videoId) { mutableStateOf(0L) }
    val subOffsetRef = remember { AtomicLong(0L) }
    LaunchedEffect(subOffsetMs) { subOffsetRef.set(subOffsetMs) }
    val audioOffsetRef = remember { AtomicLong(repo.state.value.settings().audioOffsetMs.toLong()) }
    val lastKnownPosRef = remember { AtomicLong(request.resumeMs.coerceAtLeast(0L)) }
    val lastKnownDurRef = remember { AtomicLong(0L) }
    val exo = remember {
        val appCtx = context.applicationContext
        // Fast first-frame startup (500ms) + 64MB RAM cap + 30-45s back-buffer for instant rewind.
        val loadControl = if (repo.state.value.settings().bufferProfile == "long") {
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(45_000, 150_000, 800, 2_000)
                .setTargetBufferBytes(64 * 1024 * 1024)
                .setBackBuffer(45_000, true)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
        } else {
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(20_000, 60_000, 500, 1_500)
                .setTargetBufferBytes(64 * 1024 * 1024)
                .setBackBuffer(30_000, true)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
        }
        // Synchronous MediaCodec queueing avoids Realtek RTD1325 / MS12 A/V lip-sync drift; wraps video & text for live sync trim.
        val renderersFactory = object : DefaultRenderersFactory(appCtx) {
            override fun buildVideoRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                eventHandler: Handler,
                eventListener: VideoRendererEventListener,
                allowedVideoJoiningTimeMs: Long,
                out: ArrayList<Renderer>,
            ) {
                val start = out.size
                super.buildVideoRenderers(
                    context,
                    extensionRendererMode,
                    mediaCodecSelector,
                    enableDecoderFallback,
                    eventHandler,
                    eventListener,
                    allowedVideoJoiningTimeMs,
                    out,
                )
                for (i in start until out.size) {
                    out[i] = OffsetVideoRenderer(out[i]) { audioOffsetRef.get() * 1_000L }
                }
            }

            override fun buildTextRenderers(
                context: Context,
                output: TextOutput,
                outputLooper: Looper,
                extensionRendererMode: Int,
                out: ArrayList<Renderer>,
            ) {
                out.add(OffsetTextRenderer(TextRenderer(output, outputLooper)) { subOffsetRef.get() * 1_000L })
            }
        }.setEnableDecoderFallback(true)
        val trackSelector = DefaultTrackSelector(appCtx).apply {
            parameters = buildUponParameters()
                .setTunnelingEnabled(repo.state.value.settings().tunneledPlayback)
                .build()
        }
        val movieAudio = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        ExoPlayer.Builder(appCtx, renderersFactory)
            .setTrackSelector(trackSelector)
            .setAudioAttributes(movieAudio, true)
            .setHandleAudioBecomingNoisy(true)
            .setLoadControl(loadControl)
            .setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS)
            .build()
            .apply {
                setSeekBackIncrementMs(10_000)
                setSeekForwardIncrementMs(10_000)
            }
    }
    val gain = remember(exo) { AudioGain(exo) }
    val playbackState by repo.state.collectAsState()
    val gainDb = playbackState.settings().audioGainDb.coerceIn(0, 10)
    val audioOffsetMs = playbackState.settings().audioOffsetMs.coerceIn(-500, 500)
    LaunchedEffect(audioOffsetMs) { audioOffsetRef.set(audioOffsetMs.toLong()) }
    var showControls by remember { mutableStateOf(true) }
    var activeDrawer by remember { mutableStateOf<DrawerTab?>(null) }
    var playing by remember { mutableStateOf(false) }
    var waiting by remember { mutableStateOf(true) }
    var certificate by remember(request.videoId) { mutableStateOf(request.contentRating) }
    var showCertificate by remember { mutableStateOf(false) }
    var certificateArm by remember { mutableStateOf<String?>(null) }
    var position by remember { mutableStateOf(0L) }
    var buffered by remember { mutableStateOf(0L) }
    var pendingSeekMs by remember { mutableStateOf<Long?>(null) }
    var seekOriginMs by remember { mutableStateOf<Long?>(null) }
    var seekCommitJob by remember { mutableStateOf<Job?>(null) }
    var duration by remember { mutableStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }
    var countdown by remember { mutableIntStateOf(-1) }
    var cue by remember { mutableIntStateOf(0) }
    var cueSeconds by remember { mutableIntStateOf(8) }
    var upNextPromptVisible by remember(request.videoId) { mutableStateOf(false) }
    var upNextDismissed by remember(request.videoId) { mutableStateOf(false) }
    var prefetchedNextId by remember(request.videoId) { mutableStateOf<String?>(null) }
    var prefetchedNextResolvedId by remember(request.videoId) { mutableStateOf<String?>(null) }
    var prefetchedNextOffers by remember(request.videoId) { mutableStateOf<List<StreamOffer>>(emptyList()) }
    var prefetchingNext by remember(request.videoId) { mutableStateOf(false) }
    var loadingNextEpisode by remember(request.videoId) { mutableStateOf(false) }
    var loadingNextHint by remember(request.videoId) { mutableStateOf<String?>(null) }
    var nextEpisodeJob by remember { mutableStateOf<Job?>(null) }
    var tracks by remember { mutableStateOf<Tracks?>(null) }
    var autoPickedSubForUrl by remember { mutableStateOf<String?>(null) }
    var subFallbackTries by remember(request.videoId) { mutableIntStateOf(0) }
    var initialAutoRequest by remember(request.videoId) { mutableStateOf<PlaybackRequest?>(if (request.autoSelected) request else null) }
    var subtitleCheckHint by remember(request.videoId) { mutableStateOf<String?>(null) }
    var sourceOffers by remember(request.videoId) { mutableStateOf<List<StreamOffer>>(emptyList()) }
    var loadingSources by remember(request.videoId) { mutableStateOf(false) }
    var sourcesLoadedFor by remember(request.videoId) { mutableStateOf<String?>(null) }
    var fit by remember { mutableStateOf(repo.state.value.settings().resizeMode) }
    var speed by remember { mutableStateOf(repo.state.value.settings().playbackSpeed) }
    var subScale by remember { mutableStateOf(repo.state.value.settings().subtitleScale) }
    var subBottomPercent by remember { mutableIntStateOf(repo.state.value.settings().subtitleBottomPercent.coerceIn(0, 30)) }
    var controlHint by remember { mutableStateOf("") }
    var hold by remember { mutableIntStateOf(0) }
    var endedHandledForVideoId by remember { mutableStateOf<String?>(null) }
    var ioRetryCount by remember(request.url) { mutableIntStateOf(0) }
    var quickScrubVisible by remember { mutableStateOf(false) }
    var quickScrubHideJob by remember { mutableStateOf<Job?>(null) }

    fun save(current: PlaybackRequest, ended: Boolean = false, useCachedPos: Boolean = false) {
        val pos = if (useCachedPos) {
            lastKnownPosRef.get().coerceAtLeast(0L)
        } else {
            runCatching { exo.currentPosition.coerceAtLeast(0L) }.getOrElse { lastKnownPosRef.get().coerceAtLeast(0L) }
        }
        val dur = if (useCachedPos) {
            lastKnownDurRef.get().coerceAtLeast(0L)
        } else {
            runCatching { exo.duration.coerceAtLeast(0L) }.getOrElse { lastKnownDurRef.get().coerceAtLeast(0L) }
        }
        if (!ended && pos < 3_000L && dur <= 0L) return
        val finished = ended || (dur > 0L && pos >= (dur * 0.9).toLong())
        repo.saveProgress(
            ProgressEntry(
                metaId = current.metaId,
                type = current.type,
                name = current.title,
                poster = current.poster,
                background = current.background,
                videoId = current.videoId,
                videoTitle = current.videoTitle,
                season = current.season,
                episode = current.episode,
                positionMs = if (ended && dur > 0L) dur else pos,
                durationMs = dur.coerceAtLeast(0L),
                updatedAt = System.currentTimeMillis(),
                lastUrl = current.url,
                watched = finished,
            ),
        )
        if (finished && current.upcoming.isNotEmpty()) {
            repo.queueUpNext(current, current.upcoming.first())
        }
    }

    fun stillWaiting(): Boolean =
        exo.playWhenReady &&
            !exo.isPlaying &&
            exo.playbackState != Player.STATE_ENDED &&
            exo.playbackState != Player.STATE_IDLE

    fun play(current: PlaybackRequest) {
        error = null
        countdown = -1
        waiting = true
        val settings = repo.state.value.settings()
        val headers = current.headers
        val userAgent = headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value
            ?: "LuminaTV/1.0 (Linux; Android TV) AppleWebKit/537.36"
        val rest = headers.filterKeys { !it.equals("User-Agent", true) }
        val dataSource = OkHttpDataSource.Factory(StreamHttpClient)
            .setUserAgent(userAgent)
            .setDefaultRequestProperties(rest)
        val subtitles = current.subtitles.filterNot { subtitle ->
            isForcedSubtitleLabel(subtitle.label) || isForcedSubtitleLabel(subtitle.lang)
        }.filter { subtitle ->
            if (!settings.cleanSdh) return@filter true
            val label = subtitle.label.lowercase()
            !label.contains("sdh") && !label.contains("cc") && !label.contains("hearing")
        }.map { subtitle ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle.url))
                .setMimeType(subtitleMime(subtitle.url))
                .setLanguage(subtitle.lang.ifBlank { null })
                .setLabel(subtitle.label)
                .setSelectionFlags(
                    if (settings.openSubtitles && subtitle.matches(settings.subtitleLang)) C.SELECTION_FLAG_DEFAULT else 0,
                )
                .build()
        }
        val item = MediaItem.Builder()
            .setUri(current.url)
            .setSubtitleConfigurations(subtitles)
            .build()
        val extractors = DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)
        val source = DefaultMediaSourceFactory(dataSource, extractors)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(4))
            .createMediaSource(item)
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setPreferredTextLanguage(settings.subtitleLang.ifBlank { null })
            .setPreferredAudioLanguage(settings.audioLang.ifBlank { null })
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !settings.openSubtitles || settings.subtitleLang.isBlank())
            .build()
        val spd = settings.playbackSpeed.coerceIn(0.5f, 2f)
        if (spd != 1f) exo.playbackParameters = PlaybackParameters(spd)
        exo.setMediaSource(source, current.resumeMs.coerceAtLeast(0L))
        exo.prepare()
        exo.playWhenReady = true
        waiting = true
        gain.apply(settings.audioGainDb)
    }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                if (isPlaying) ioRetryCount = 0
                waiting = stillWaiting()
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                waiting = stillWaiting()
            }
            override fun onTracksChanged(trackGroup: Tracks) {
                tracks = trackGroup
                // Wait until the container's media tracks are loaded.
                val hasMedia = trackGroup.groups.any { it.type == C.TRACK_TYPE_VIDEO || it.type == C.TRACK_TYPE_AUDIO }
                if (!hasMedia) return
                if (autoPickedSubForUrl == request.url) return

                val settings = repo.state.value.settings()
                val textTracks = trackGroup.groups
                    .filter { it.type == C.TRACK_TYPE_TEXT }
                    .flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it) }.map { g to it } }
                val selected = textTracks.firstOrNull { (g, i) -> g.isTrackSelected(i) }

                // If subtitles are off, make sure no forced track snuck on.
                if (!settings.openSubtitles || settings.subtitleLang.isBlank()) {
                    if (selected != null && isForcedSubtitle(selected.first.getTrackFormat(selected.second))) {
                        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                            .build()
                    }
                    autoPickedSubForUrl = request.url
                    subtitleCheckHint = null
                    return
                }

                val preferred = pickNonForcedSubtitle(textTracks, settings.subtitleLang, settings.cleanSdh)
                if (preferred != null) {
                    autoPickedSubForUrl = request.url
                    subtitleCheckHint = null
                    val (group, idx) = preferred
                    val alreadyChosen = selected != null && selected.first.mediaTrackGroup == group.mediaTrackGroup && selected.second == idx
                    if (!alreadyChosen) {
                        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, listOf(idx)))
                            .build()
                    }
                    return
                }

                // No non-forced track in preferred language: never leave a forced or wrong-language track on.
                if (selected != null) {
                    exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                        .build()
                }

                // If Autoplay chose this stream and auto-switch is on, try up to 3 next-best streams
                // to find one with non-forced subtitles in the preferred language.
                val nextFallback = request.fallbacks.firstOrNull()
                if (
                    request.autoSelected &&
                    settings.autoSwitchForSubtitles &&
                    subFallbackTries < 3 &&
                    nextFallback != null &&
                    exo.currentPosition < 15_000L
                ) {
                    subFallbackTries += 1
                    subtitleCheckHint = "Checking next stream for ${subtitleLangName(settings.subtitleLang)} subtitles…"
                    val advanced = request.copy(
                        url = nextFallback.url,
                        headers = nextFallback.headers,
                        fallbacks = request.fallbacks.drop(1),
                        resumeMs = exo.currentPosition.coerceAtLeast(request.resumeMs),
                    )
                    repo.armedPlayback = advanced
                    request = advanced
                    play(advanced)
                } else if (request.autoSelected && subFallbackTries > 0 && initialAutoRequest != null && initialAutoRequest?.url != request.url) {
                    // None of the checked fallbacks had embedded preferred subtitles; return to the #1 best stream.
                    val best = initialAutoRequest!!.copy(autoSelected = false)
                    autoPickedSubForUrl = best.url
                    subtitleCheckHint = null
                    repo.armedPlayback = best
                    request = best
                    play(best)
                } else {
                    autoPickedSubForUrl = request.url
                    subtitleCheckHint = null
                }
            }
            override fun onPlayerError(playbackError: PlaybackException) {
                val transientIo = playbackError.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    playbackError.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                    playbackError.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                    playbackError.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
                val resumeAt = lastKnownPosRef.get().coerceAtLeast(request.resumeMs)
                if (transientIo && ioRetryCount < 1) {
                    ioRetryCount += 1
                    error = "Reconnecting…"
                    play(request.copy(resumeMs = resumeAt))
                    return
                }
                val next = request.fallbacks.firstOrNull()
                val fallback = repo.state.value.settings().streamFallback
                if (next != null && fallback) {
                    error = "Trying the next source…"
                    val advanced = request.copy(
                        url = next.url,
                        headers = next.headers,
                        fallbacks = request.fallbacks.drop(1),
                        resumeMs = resumeAt,
                    )
                    request = advanced
                    play(advanced)
                } else {
                    error = playbackError.message ?: "Playback failed (${playbackError.errorCodeName})."
                    waiting = false
                    showControls = true
                }
            }
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                gain.apply(repo.state.value.settings().audioGainDb)
            }
            override fun onPlaybackStateChanged(state: Int) {
                waiting = stillWaiting()
                if (state == Player.STATE_ENDED && endedHandledForVideoId != request.videoId) {
                    endedHandledForVideoId = request.videoId
                    save(request, ended = true)
                    if (
                        countdown < 0 &&
                        request.upcoming.isNotEmpty() &&
                        repo.state.value.settings().autoplayNext
                    ) {
                        cueSeconds = repo.state.value.settings().bingeSeconds.coerceIn(3, 60)
                        cue += 1
                    }
                }
            }
        }
        exo.addListener(listener)
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            nextEpisodeJob?.cancel()
            // Save progress BEFORE releasing ExoPlayer so last position is never lost.
            save(request, useCachedPos = true)
            exo.removeListener(listener)
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            gain.release()
            exo.release()
        }
    }
    // Pause playback and save position when the user presses TV Home or switches apps.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, request.videoId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                pendingSeekMs?.let { target ->
                    seekCommitJob?.cancel()
                    pendingSeekMs = null
                    seekOriginMs = null
                    exo.seekTo(target)
                }
                if (exo.isPlaying) exo.pause()
                save(request)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    LaunchedEffect(gainDb) { gain.apply(gainDb) }
    // Hydrate upcoming episodes when resumed directly from Continue Watching so Autoplay Next works.
    LaunchedEffect(request.videoId) {
        if (request.type == "series" && request.upcoming.isEmpty()) {
            val meta = runCatching { repo.meta(request.type, request.metaId) }.getOrNull()
            val hydrated = meta?.upcomingAfter(request.videoId).orEmpty()
            if (hydrated.isNotEmpty() && request.upcoming.isEmpty()) {
                val updated = request.copy(upcoming = hydrated)
                request = updated
                repo.armedPlayback = updated
            }
        }
    }
    LaunchedEffect(showControls) {
        if (showControls) {
            position = lastKnownPosRef.get().coerceAtLeast(0L)
            buffered = runCatching { exo.bufferedPosition.coerceAtLeast(0L) }.getOrDefault(buffered)
            duration = lastKnownDurRef.get().coerceAtLeast(0L)
        }
    }
    LaunchedEffect(request.videoId) {
        pendingSeekMs = null
        seekOriginMs = null
        seekCommitJob?.cancel()
        endedHandledForVideoId = null
        ioRetryCount = 0
        lastKnownPosRef.set(request.resumeMs.coerceAtLeast(0L))
        lastKnownDurRef.set(0L)
        play(request)
        var ticks = 0
        while (true) {
            val curPos = exo.currentPosition.coerceAtLeast(0L)
            val curDur = exo.duration.coerceAtLeast(0L)
            lastKnownPosRef.set(curPos)
            if (curDur > 0L) lastKnownDurRef.set(curDur)
            val settings = repo.state.value.settings()
            if (
                request.upcoming.isNotEmpty() &&
                settings.autoplayNext &&
                !upNextDismissed &&
                !upNextPromptVisible &&
                countdown < 0 &&
                !loadingNextEpisode &&
                curDur > 60_000L &&
                curPos > 10_000L
            ) {
                val triggered = if (settings.nextEpisodeTriggerMode == "percent") {
                    val pct = settings.nextEpisodeTriggerValue.coerceIn(50, 99)
                    (curPos.toDouble() / curDur.toDouble()) * 100.0 >= pct.toDouble()
                } else {
                    val remSec = ((curDur - curPos) / 1000L).coerceAtLeast(0L)
                    remSec <= settings.nextEpisodeTriggerValue.coerceIn(10, 300).toLong()
                }
                if (triggered) {
                    upNextPromptVisible = true
                }
            }
            // Only push Compose state updates when chrome or quick-scrub is visible to keep 4K playback jank-free.
            if (showControls || activeDrawer != null || countdown >= 0 || quickScrubVisible || pendingSeekMs != null) {
                if (pendingSeekMs == null) position = curPos
                buffered = exo.bufferedPosition.coerceAtLeast(0L)
                duration = curDur
            }
            val nowPlaying = exo.isPlaying
            if (playing != nowPlaying) playing = nowPlaying
            delay(500)
            ticks += 1
            // Persist progress every 15s (plus on pause/stop/exit) to avoid periodic disk GC during 4K playback.
            if (ticks % 30 == 0) save(request)
        }
    }
    val showErrorDialog = error != null && !waiting && activeDrawer == null
    val showUpNextCard = (upNextPromptVisible || countdown >= 0) && request.upcoming.isNotEmpty() && activeDrawer == null && !showErrorDialog && !loadingNextEpisode
    LaunchedEffect(showControls, activeDrawer, showUpNextCard, showErrorDialog) {
        val chrome = showControls || activeDrawer != null || showUpNextCard || showErrorDialog
        if (!chrome) {
            runCatching { rootFocus.requestFocus() }
            return@LaunchedEffect
        }
        delay(80)
        when {
            activeDrawer != null -> Unit
            showErrorDialog -> errorRetryFocus.requestFocusWhenReady(attempts = 8)
            showUpNextCard && !showControls -> nextFocus.requestFocusWhenReady(attempts = 8)
            showControls -> seekFocus.requestFocusWhenReady(attempts = 8)
        }
    }
    val nextEpisode = request.upcoming.firstOrNull()
    LaunchedEffect(request.videoId, nextEpisode?.videoId, upNextPromptVisible) {
        val next = nextEpisode ?: return@LaunchedEffect
        if (!upNextPromptVisible) return@LaunchedEffect
        if (prefetchedNextId == next.videoId && (prefetchedNextOffers.isNotEmpty() || prefetchingNext)) return@LaunchedEffect
        prefetchedNextId = next.videoId
        prefetchingNext = true
        repo.prefetchSubtitles(request.type, next.videoId)
        val device = DeviceProfileProbe.inspect(context)
        val settings = repo.state.value.settings()
        val preferredSubLang = if (settings.openSubtitles) settings.subtitleLang else ""
        val (resolvedId, playable) = resolveNextEpisodeOffers(
            repo = repo,
            type = request.type,
            metaId = request.metaId,
            currentVideoId = request.videoId,
            next = next,
            device = device,
            preferredSubLang = preferredSubLang,
            cleanSdh = settings.cleanSdh,
        )
        if (prefetchedNextId == next.videoId) {
            prefetchedNextResolvedId = resolvedId
            prefetchedNextOffers = playable
            if (resolvedId != next.videoId) repo.prefetchSubtitles(request.type, resolvedId)
        }
        prefetchingNext = false
    }
    LaunchedEffect(request.videoId, request.contentRating) {
        certificate = request.contentRating
        if (!certificate.isNullOrBlank()) return@LaunchedEffect
        certificate = repo.certificateFor(request.type, request.title, request.year, request.metaId)
    }
    LaunchedEffect(request.videoId, certificate, playing) {
        if (certificate.isNullOrBlank() || !playing) return@LaunchedEffect
        if (certificateArm == request.videoId) return@LaunchedEffect
        certificateArm = request.videoId
    }
    LaunchedEffect(certificateArm) {
        val armed = certificateArm ?: return@LaunchedEffect
        showCertificate = true
        delay(8_000)
        if (certificateArm == armed) showCertificate = false
    }
    LaunchedEffect(showControls, activeDrawer, countdown, playing, hold) {
        if (!showControls || activeDrawer != null || countdown >= 0 || !playing) return@LaunchedEffect
        delay(ControlsHideMs)
        if (exo.isPlaying && activeDrawer == null && countdown < 0) showControls = false
    }
    fun playNextEpisodeNow(targetUpcoming: List<VideoRef> = request.upcoming) {
        val next = targetUpcoming.firstOrNull() ?: return
        nextEpisodeJob?.cancel()
        countdown = -1
        upNextPromptVisible = false
        activeDrawer = null
        error = null
        loadingNextEpisode = true
        val epLabel = listOfNotNull(
            if (next.season != null && next.episode != null) "S${next.season} E${next.episode}" else null,
            next.title?.takeIf { it.isNotBlank() },
        ).joinToString(" · ").ifBlank { "next episode" }
        loadingNextHint = "Finding stream for $epLabel…"
        waiting = true
        if (exo.isPlaying) exo.pause()
        nextEpisodeJob = scope.launch {
            val device = DeviceProfileProbe.inspect(context)
            val settings = repo.state.value.settings()
            val preferredSubLang = if (settings.openSubtitles) settings.subtitleLang else ""
            val cleanSdh = settings.cleanSdh
            val (resolvedId, playable) = if (prefetchedNextId == next.videoId && prefetchedNextOffers.isNotEmpty()) {
                (prefetchedNextResolvedId ?: next.videoId) to prefetchedNextOffers
            } else {
                resolveNextEpisodeOffers(
                    repo = repo,
                    type = request.type,
                    metaId = request.metaId,
                    currentVideoId = request.videoId,
                    next = next,
                    device = device,
                    preferredSubLang = preferredSubLang,
                    cleanSdh = cleanSdh,
                )
            }
            val offer = playable.firstOrNull()
            if (offer == null) {
                loadingNextEpisode = false
                loadingNextHint = null
                waiting = false
                error = "No direct stream found for $epLabel."
                showControls = true
                return@launch
            }
            loadingNextHint = "Starting $epLabel…"
            val nextRequest = runCatching {
                repo.playbackFrom(
                    offer = offer,
                    type = request.type,
                    metaId = request.metaId,
                    name = request.title,
                    poster = request.poster,
                    background = request.background,
                    videoId = resolvedId,
                    videoTitle = next.title,
                    season = next.season,
                    episode = next.episode,
                    resumeMs = 0L,
                    upcoming = targetUpcoming.drop(1),
                    fallbacks = playable.drop(1).mapNotNull { candidate ->
                        candidate.source.directUrl?.let { app.lumina.tv.data.DirectSource(it, candidate.source.headers) }
                    },
                    contentRating = request.contentRating,
                    year = request.year,
                    autoSelected = true,
                )
            }.getOrNull()
            loadingNextEpisode = false
            loadingNextHint = null
            if (nextRequest == null) {
                waiting = false
                error = "Couldn't start $epLabel."
                showControls = true
                return@launch
            }
            save(request, ended = true)
            prefetchedNextId = null
            prefetchedNextResolvedId = null
            prefetchedNextOffers = emptyList()
            repo.armedPlayback = nextRequest
            request = nextRequest
        }
    }
    LaunchedEffect(cue) {
        if (cue == 0) return@LaunchedEffect
        var left = cueSeconds
        while (left > 0) {
            countdown = left
            delay(1000)
            if (countdown < 0) return@LaunchedEffect
            left -= 1
        }
        playNextEpisodeNow()
    }

    fun commitPendingSeek() {
        val target = pendingSeekMs ?: return
        seekCommitJob?.cancel()
        seekCommitJob = null
        pendingSeekMs = null
        seekOriginMs = null
        exo.seekTo(target)
        position = target
    }

    fun togglePlayback() {
        if (pendingSeekMs != null) {
            commitPendingSeek()
            if (!exo.isPlaying) exo.play()
            return
        }
        if (exo.isPlaying) exo.pause() else exo.play()
    }

    // Progressive TV remote scrub with debounced commit: previews at 60fps and flushes hardware decoder once.
    fun seekBy(direction: Int, repeat: Int) {
        val step = when {
            repeat < 2 -> 10_000L
            repeat < 7 -> 30_000L
            repeat < 15 -> 60_000L
            else -> 120_000L
        }
        val limit = exo.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val base = pendingSeekMs ?: exo.currentPosition.coerceAtLeast(0L).also { seekOriginMs = it }
        val target = (base + direction * step).coerceIn(0L, limit)
        pendingSeekMs = target
        position = target
        val deltaSec = ((target - (seekOriginMs ?: base)) / 1000L)
        val sign = if (deltaSec >= 0) "+" else "-"
        val absSec = kotlin.math.abs(deltaSec)
        controlHint = if (absSec >= 60) "Seek $sign${absSec / 60}m ${absSec % 60}s" else "Seek $sign${absSec}s"
        seekCommitJob?.cancel()
        seekCommitJob = scope.launch {
            delay(260)
            commitPendingSeek()
        }
    }

    fun openExternalPlayer() {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(request.url), "video/*")
            putExtra(Intent.EXTRA_TITLE, request.title)
            val headers = Bundle()
            request.headers.forEach { (key, value) -> headers.putString(key, value) }
            if (!headers.isEmpty) {
                putExtra("android.media.intent.extra.HTTP_HEADERS", headers)
            }
            val pos = exo.currentPosition.coerceAtLeast(0L)
            if (pos > 0L) putExtra("position", pos.toInt())
        }
        exo.pause()
        if (runCatching { context.startActivity(intent) }.isFailure) {
            error = "No external player is installed."
        }
    }

    BackHandler(enabled = showControls || activeDrawer != null || showUpNextCard || quickScrubVisible) {
        when {
            activeDrawer != null -> activeDrawer = null
            showUpNextCard -> {
                countdown = -1
                upNextPromptVisible = false
                upNextDismissed = true
            }
            showControls -> showControls = false
            quickScrubVisible -> quickScrubVisible = false
        }
    }

    fun triggerQuickScrub(direction: Int, repeat: Int) {
        val curDur = exo.duration.takeIf { it > 0L } ?: lastKnownDurRef.get()
        if (curDur > 0L) duration = curDur
        seekBy(direction, repeat)
        quickScrubVisible = true
        quickScrubHideJob?.cancel()
        quickScrubHideJob = scope.launch {
            delay(1_400L)
            quickScrubVisible = false
        }
    }

    val barsVisible = showControls && !showErrorDialog && activeDrawer == null
    val remaining = (duration - position).coerceAtLeast(0L)
    val endsAt = remember(remaining, speed, duration) {
        if (duration <= 0L) null else {
            val scaledMs = (remaining / speed.coerceAtLeast(0.5f)).toLong()
            SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(System.currentTimeMillis() + scaledMs))
        }
    }
    val subsActive = remember(tracks) {
        tracks?.groups?.any { g ->
            g.type == C.TRACK_TYPE_TEXT && (0 until g.length).any { g.isTrackSelected(it) }
        } == true
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .then(
                if (showControls || activeDrawer != null || showUpNextCard || showErrorDialog) Modifier
                else Modifier.focusable(),
            )
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val chrome = showControls || activeDrawer != null || showUpNextCard || showErrorDialog
                if (chrome) hold += 1
                val repeat = event.nativeKeyEvent.repeatCount
                when (event.key) {
                    Key.MediaPlayPause -> {
                        togglePlayback()
                        showControls = true
                        true
                    }
                    Key.MediaPlay -> {
                        exo.play()
                        showControls = true
                        true
                    }
                    Key.MediaPause -> {
                        exo.pause()
                        showControls = true
                        true
                    }
                    Key.MediaRewind -> {
                        if (chrome) seekBy(-1, repeat) else triggerQuickScrub(-1, repeat)
                        true
                    }
                    Key.MediaFastForward -> {
                        if (chrome) seekBy(1, repeat) else triggerQuickScrub(1, repeat)
                        true
                    }
                    Key.DirectionLeft -> if (chrome) false else {
                        triggerQuickScrub(-1, repeat)
                        true
                    }
                    Key.DirectionRight -> if (chrome) false else {
                        triggerQuickScrub(1, repeat)
                        true
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> if (chrome) false else {
                        togglePlayback()
                        showControls = true
                        true
                    }
                    Key.DirectionUp -> if (chrome) false else {
                        showControls = true
                        true
                    }
                    Key.DirectionDown -> if (chrome) false else {
                        showControls = true
                        true
                    }
                    else -> false
                }
            },
    ) {
        AndroidView(
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    player = exo
                    useController = false
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { view ->
                view.isFocusable = false
                view.player = exo
                val targetMode = when (fit) {
                    "fill" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    "zoom", "cinema" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
                if (view.resizeMode != targetMode) {
                    view.resizeMode = targetMode
                    view.requestLayout()
                }
                // Scale only the video surface so letterboxed 16:9 encodes visibly zoom while subtitles stay crisp.
                val videoScale = when (fit) {
                    "zoom" -> 1.15f
                    "cinema" -> 1.33f
                    else -> 1f
                }
                view.videoSurfaceView?.let { surface ->
                    if (surface.scaleX != videoScale) surface.scaleX = videoScale
                    if (surface.scaleY != videoScale) surface.scaleY = videoScale
                }
                view.subtitleView?.apply {
                    setApplyEmbeddedStyles(false)
                    setApplyEmbeddedFontSizes(false)
                    setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * subScale.coerceIn(0.6f, 2f))
                    setBottomPaddingFraction(subBottomPercent.coerceIn(0, 30) / 100f)
                    setStyle(subtitleStyle(playbackState.settings().subtitleBackground))
                }
            },
            modifier = Modifier.fillMaxSize().clipToBounds(),
        )
        if (waiting) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.Sm),
            ) {
                Spinner(diameter = 54.dp)
                (loadingNextHint ?: subtitleCheckHint)?.let { hint ->
                    StatusPill(hint, accent = true)
                }
            }
        }
        if (showCertificate) {
            certificate?.takeIf { it.isNotBlank() }?.let { label ->
                RatingBadge(
                    label,
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(
                            start = Overscan.Horizontal,
                            top = if (barsVisible) Overscan.Vertical + 76.dp else Overscan.Vertical,
                        ),
                )
            }
        }
        val fraction = if (duration > 0) (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
        val bufferedFraction = if (duration > 0) (buffered.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
        val episode = when {
            request.season != null && request.episode != null ->
                "S${request.season} · E${request.episode}" + (request.videoTitle?.let { "   —   $it" } ?: "")
            !request.videoTitle.isNullOrBlank() -> request.videoTitle
            else -> null
        }

        // Top cinema header bar
        AnimatedVisibility(
            visible = barsVisible,
            enter = fadeIn(tween(Motion.Normal)),
            exit = fadeOut(tween(Motion.Normal)),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.86f),
                            0.7f to Color.Black.copy(alpha = 0.35f),
                            1f to Color.Transparent,
                        ),
                    )
                    .padding(start = Overscan.Horizontal, end = Overscan.Horizontal, top = Overscan.Vertical, bottom = Space.Xl),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!episode.isNullOrBlank()) {
                        Text(
                            episode,
                            color = Amber,
                            style = LuminaType.Label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            softWrap = false,
                        )
                    }
                    Text(
                        request.title,
                        color = Mist,
                        style = LuminaType.Headline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.Xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (speed != 1f) StatusPill("${speed}×", accent = true)
                    if (fit != "fit") StatusPill(fit.uppercase(), accent = true)
                    if (gainDb > 0) StatusPill("+$gainDb dB", accent = true)
                    if (subsActive) StatusPill("CC", accent = false)
                    if (!endsAt.isNullOrBlank()) {
                        StatusPill("Ends $endsAt", accent = false)
                    }
                }
            }
        }

        // Bottom cinema playback dock
        AnimatedVisibility(
            visible = barsVisible,
            enter = fadeIn(tween(Motion.Normal)),
            exit = fadeOut(tween(Motion.Normal)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.35f to Color.Black.copy(alpha = 0.55f),
                            1f to Color.Black.copy(alpha = 0.94f),
                        ),
                    )
                    .padding(start = Overscan.Horizontal, end = Overscan.Horizontal, top = Space.Xl, bottom = Overscan.Vertical),
                verticalArrangement = Arrangement.spacedBy(Space.Xs),
            ) {
                error?.let {
                    Text(it, color = Danger, style = LuminaType.BodySmall, maxLines = 2)
                }

                Box(Modifier.fillMaxWidth()) {
                    Text(
                        position.asClock(),
                        color = Mist,
                        style = LuminaType.Clock,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.align(Alignment.CenterStart),
                    )
                    if (controlHint.isNotBlank()) {
                        val isScrub = pendingSeekMs != null
                        Text(
                            controlHint,
                            color = if (isScrub) Amber else Mist.copy(alpha = 0.82f),
                            style = if (isScrub) LuminaType.Label else LuminaType.Caption,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    Text(
                        if (duration > 0) "-${remaining.asClock()}" else duration.asClock(),
                        color = MistDim,
                        style = LuminaType.Clock,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
                SeekControl(
                    fraction = fraction,
                    bufferedFraction = bufferedFraction,
                    onSeek = ::seekBy,
                    onToggle = ::togglePlayback,
                    onFocused = {
                        if (it && pendingSeekMs == null) {
                            controlHint = "Left / Right to scrub  ·  OK to ${if (playing) "pause" else "play"}"
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(seekFocus)
                        .focusProperties { down = playFocus },
                )
                // Flagship uncluttered single-row dock: core transport left, organized glass drawers right.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = Space.Xxs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Space.Xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TransportButton(
                            "back",
                            "Rewind 10s",
                            size = 44.dp,
                            onFocused = { if (it) controlHint = "Rewind 10s" },
                            onClick = { seekBy(-1, 0) },
                        )
                        TransportButton(
                            kind = if (playing) "pause" else "play",
                            label = if (playing) "Pause" else "Play",
                            primary = true,
                            size = 54.dp,
                            modifier = Modifier.focusRequester(playFocus),
                            onFocused = { if (it) controlHint = if (playing) "Pause" else "Play" },
                            onClick = ::togglePlayback,
                        )
                        TransportButton(
                            "forward",
                            "Forward 10s",
                            size = 44.dp,
                            onFocused = { if (it) controlHint = "Forward 10s" },
                            onClick = { seekBy(1, 0) },
                        )
                        if (request.upcoming.isNotEmpty()) {
                            TransportButton(
                                "next",
                                "Next episode",
                                size = 44.dp,
                                onFocused = { if (it) controlHint = "Next episode" },
                                onClick = { playNextEpisodeNow() },
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Space.Xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (request.upcoming.isNotEmpty()) {
                            PlayerToolPill(
                                kind = "list",
                                label = "Episodes",
                                onFocused = { if (it) controlHint = "${request.upcoming.size} upcoming episodes" },
                                onClick = { activeDrawer = DrawerTab.Episodes },
                            )
                        }
                        PlayerToolPill(
                            kind = "list",
                            label = "Sources",
                            onFocused = { if (it) controlHint = "Switch stream source" },
                            onClick = { activeDrawer = DrawerTab.Sources },
                        )
                        PlayerToolPill(
                            kind = "audio",
                            label = "Audio",
                            accent = gainDb > 0,
                            onFocused = { if (it) controlHint = if (gainDb > 0) "Audio  ·  +$gainDb dB boost" else "Audio tracks & boost" },
                            onClick = { activeDrawer = DrawerTab.Audio },
                        )
                        PlayerToolPill(
                            kind = "subs",
                            label = "Subtitles",
                            accent = subsActive,
                            onFocused = { if (it) controlHint = "Subtitles, size & style" },
                            onClick = { activeDrawer = DrawerTab.Subs },
                        )
                        PlayerToolPill(
                            kind = "settings",
                            label = "Options",
                            accent = speed != 1f || fit != "fit",
                            onFocused = { if (it) controlHint = "Speed ${speed}×  ·  Aspect ${fit.replaceFirstChar { c -> c.uppercase() }}  ·  External" },
                            onClick = { activeDrawer = DrawerTab.Playback },
                        )
                    }
                }
            }
        }

        // Load available streams on demand when the Sources drawer tab opens.
        LaunchedEffect(activeDrawer, request.videoId) {
            if (activeDrawer != DrawerTab.Sources || sourcesLoadedFor == request.videoId) return@LaunchedEffect
            loadingSources = true
            val device = DeviceProfileProbe.inspect(context)
            val settings = repo.state.value.settings()
            val preferredSubLang = if (settings.openSubtitles) settings.subtitleLang else ""
            val cleanSdh = settings.cleanSdh
            runCatching {
                repo.streamsFlow(request.type, request.videoId).collect { batch ->
                    sourceOffers = batch
                        .filter { it.source.directUrl != null }
                        .sortedWith(
                            compareByDescending<StreamOffer> {
                                streamDeviceScore(it.source, device, preferredSubLang, cleanSdh)
                            }
                                .thenByDescending { streamResolutionRank(it.source) }
                                .thenByDescending { streamEstimatedBytes(it.source) },
                        )
                }
            }
            loadingSources = false
            sourcesLoadedFor = request.videoId
        }

        // Unified flagship right-side glass options drawer
        AnimatedVisibility(
            visible = activeDrawer != null,
            enter = fadeIn(tween(Motion.Normal)),
            exit = fadeOut(tween(Motion.Normal)),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            val tab = activeDrawer ?: DrawerTab.Audio
            PlayerOptionsDrawer(
                tab = tab,
                hasEpisodes = request.upcoming.isNotEmpty(),
                onSelectTab = { activeDrawer = it },
                tracks = tracks,
                gainDb = gainDb,
                audioOffsetMs = audioOffsetMs,
                onAudioOffset = { delta ->
                    val next = if (delta == 0) 0 else (audioOffsetMs + delta).coerceIn(-500, 500)
                    scope.launch { repo.updateSettings { it.copy(audioOffsetMs = next) } }
                },
                subScale = subScale,
                subBottomPercent = subBottomPercent,
                subBg = playbackState.settings().subtitleBackground,
                subOffsetMs = subOffsetMs,
                onSubOffset = { delta -> subOffsetMs = if (delta == 0L) 0L else (subOffsetMs + delta).coerceIn(-10_000L, 10_000L) },
                speed = speed,
                fit = fit,
                upcoming = request.upcoming,
                currentUrl = request.url,
                sources = sourceOffers,
                loadingSources = loadingSources,
                onPickSource = { chosen ->
                    if (chosen.source.directUrl == request.url) {
                        activeDrawer = null
                    } else {
                        val resumePos = exo.currentPosition.coerceAtLeast(0L)
                        activeDrawer = null
                        waiting = true
                        scope.launch {
                            val switched = runCatching {
                                repo.playbackFrom(
                                    offer = chosen,
                                    type = request.type,
                                    metaId = request.metaId,
                                    name = request.title,
                                    poster = request.poster,
                                    background = request.background,
                                    videoId = request.videoId,
                                    videoTitle = request.videoTitle,
                                    season = request.season,
                                    episode = request.episode,
                                    resumeMs = resumePos,
                                    upcoming = request.upcoming,
                                    fallbacks = sourceOffers
                                        .filter { it.source.directUrl != null && it.source.directUrl != chosen.source.directUrl }
                                        .mapNotNull { cand -> cand.source.directUrl?.let { app.lumina.tv.data.DirectSource(it, cand.source.headers) } },
                                    contentRating = request.contentRating,
                                    year = request.year,
                                )
                            }.getOrNull()
                            if (switched != null) {
                                autoPickedSubForUrl = null
                                subtitleCheckHint = null
                                repo.armedPlayback = switched
                                request = switched
                                play(switched)
                            } else {
                                error = "Couldn't switch to that source."
                                waiting = false
                            }
                        }
                    }
                },
                preferredSubLang = playbackState.settings().subtitleLang,
                streamStats = buildStreamStats(exo, buffered, position),
                onPickTrack = { trackType, group, index ->
                    exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(trackType, false)
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, listOf(index)))
                        .build()
                },
                onDisableSubs = {
                    exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build()
                },
                onGain = { db -> scope.launch { repo.updateSettings { it.copy(audioGainDb = db) } } },
                onSubScale = { scale ->
                    subScale = scale
                    scope.launch { repo.updateSettings { it.copy(subtitleScale = scale) } }
                },
                onSubBottom = { pct ->
                    subBottomPercent = pct
                    scope.launch { repo.updateSettings { it.copy(subtitleBottomPercent = pct) } }
                },
                onSubBg = { bg -> scope.launch { repo.updateSettings { it.copy(subtitleBackground = bg) } } },
                onSpeed = { next ->
                    speed = next
                    exo.playbackParameters = PlaybackParameters(next)
                    scope.launch { repo.updateSettings { it.copy(playbackSpeed = next) } }
                },
                onFit = { next ->
                    fit = next
                    scope.launch { repo.updateSettings { it.copy(resizeMode = next) } }
                },
                onPickEpisode = { index ->
                    playNextEpisodeNow(request.upcoming.drop(index))
                },
                onExternal = {
                    activeDrawer = null
                    openExternalPlayer()
                },
            )
        }

        // Floating non-intrusive Up Next card (appears early per user setting or at end of episode).
        AnimatedVisibility(
            visible = showUpNextCard,
            enter = fadeIn(tween(Motion.Normal)),
            exit = fadeOut(tween(Motion.Normal)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = Overscan.Horizontal,
                    bottom = if (barsVisible) 184.dp else Overscan.Vertical,
                ),
        ) {
            val next: VideoRef? = request.upcoming.firstOrNull()
            val statusText = when {
                countdown >= 0 -> "UP NEXT IN ${countdown}S"
                prefetchedNextOffers.isNotEmpty() -> "UP NEXT  ·  READY"
                prefetchingNext -> "UP NEXT  ·  PREPARING STREAM…"
                else -> "UP NEXT"
            }
            val cardShape = remember { RoundedCornerShape(Radius.Panel) }
            Column(
                Modifier
                    .width(380.dp)
                    .clip(cardShape)
                    .background(GlassPanel)
                    .border(1.dp, Amber.copy(alpha = 0.45f), cardShape)
                    .padding(Space.Md),
                verticalArrangement = Arrangement.spacedBy(Space.Sm),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(statusText, color = Amber, style = LuminaType.Overline)
                    Text(
                        listOfNotNull(
                            next?.let { "S${it.season ?: "?"} E${it.episode ?: "?"}" },
                            next?.title?.takeIf { it.isNotBlank() },
                        ).joinToString("  ·  ").ifBlank { "Next episode" },
                        color = Mist,
                        style = LuminaType.Subtitle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.Xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LuminaButton(
                        "Play now",
                        primary = true,
                        icon = "next",
                        compact = true,
                        modifier = Modifier.focusRequester(nextFocus),
                        onClick = { playNextEpisodeNow() },
                    )
                    LuminaButton(
                        "Stay",
                        compact = true,
                        onClick = {
                            countdown = -1
                            upNextPromptVisible = false
                            upNextDismissed = true
                        },
                    )
                }
            }
        }

        // Distraction-free quick-scrub pill when pressing Left/Right with HUD hidden.
        AnimatedVisibility(
            visible = quickScrubVisible && !barsVisible && activeDrawer == null && !showErrorDialog,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = Overscan.Vertical),
        ) {
            val pillShape = remember { RoundedCornerShape(Radius.Panel) }
            Column(
                Modifier
                    .width(340.dp)
                    .clip(pillShape)
                    .background(GlassPanel)
                    .border(1.dp, Hairline, pillShape)
                    .padding(horizontal = Space.Md, vertical = Space.Sm),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        controlHint.ifBlank { "Seek" },
                        color = Amber,
                        style = LuminaType.Label,
                        maxLines = 1,
                    )
                    Text(
                        "${position.asClock()} / ${duration.asClock()}",
                        color = Mist,
                        style = LuminaType.Clock,
                        maxLines = 1,
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color.White.copy(alpha = 0.22f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction.coerceIn(0f, 1f))
                            .height(4.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Amber),
                    )
                }
            }
        }

        // Centered D-pad Error Recovery overlay when playback fails.
        if (showErrorDialog) {
            val panelShape = remember { RoundedCornerShape(Radius.Panel) }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier
                        .width(460.dp)
                        .clip(panelShape)
                        .background(GlassPanel)
                        .border(1.dp, Hairline, panelShape)
                        .padding(Space.Lg),
                    verticalArrangement = Arrangement.spacedBy(Space.Md),
                ) {
                    Text("Playback error", color = Mist, style = LuminaType.Title)
                    Text(
                        error.orEmpty(),
                        color = MistDim,
                        style = LuminaType.BodySmall,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Space.Sm),
                    ) {
                        LuminaButton(
                            "Retry",
                            primary = true,
                            modifier = Modifier.focusRequester(errorRetryFocus),
                            onClick = {
                                ioRetryCount = 0
                                error = null
                                play(request.copy(resumeMs = lastKnownPosRef.get().coerceAtLeast(request.resumeMs)))
                            },
                        )
                        LuminaButton(
                            "Switch Source",
                            onClick = {
                                error = null
                                activeDrawer = DrawerTab.Sources
                            },
                        )
                        LuminaButton(
                            "Back",
                            onClick = onExit,
                        )
                    }
                }
            }
        }
    }
}

private const val ControlsHideMs = 5_000L

/** Shared HTTP/2 pooled OkHttp client for faster TLS handshake & redirect resolution on streams. */
private val StreamHttpClient: OkHttpClient by lazy {
    val dispatcher = Dispatcher().apply {
        maxRequests = 16
        maxRequestsPerHost = 8
    }
    OkHttpClient.Builder()
        .dispatcher(dispatcher)
        .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}
private val StatusPillShape = RoundedCornerShape(6.dp)

@Composable
private fun StatusPill(text: String, accent: Boolean) {
    Text(
        text,
        color = if (accent) Amber else Mist.copy(alpha = 0.90f),
        style = LuminaType.Caption.copy(fontWeight = FontWeight.SemiBold),
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .background(if (accent) AmberSoft else ChipGlass, StatusPillShape)
            .border(1.dp, if (accent) Amber.copy(alpha = 0.5f) else Hairline, StatusPillShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/**
 * Slim cinema scrub bar with live hardware buffer indicator behind the amber playhead.
 */
@Composable
private fun SeekControl(
    fraction: Float,
    bufferedFraction: Float,
    onSeek: (direction: Int, repeat: Int) -> Unit,
    onToggle: () -> Unit,
    onFocused: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { onFocused(focused) }
    val emphasis by animateFloatAsState(if (focused) 1f else 0f, tween(Motion.Fast), label = "seek-emphasis")
    val shown by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(Motion.Fast), label = "seek-fraction")
    val buf = bufferedFraction.coerceIn(shown, 1f)
    Canvas(
        modifier
            .height(SeekHeight)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> {
                        onSeek(-1, event.nativeKeyEvent.repeatCount)
                        true
                    }
                    Key.DirectionRight -> {
                        onSeek(1, event.nativeKeyEvent.repeatCount)
                        true
                    }
                    else -> false
                }
            }
            .semantics { contentDescription = "Seek bar" }
            .clickable(interactionSource = interaction, indication = null, onClick = onToggle),
    ) {
        val track = (4f + 3f * emphasis).dp.toPx()
        val thumb = (6f + 4f * emphasis).dp.toPx()
        val inset = thumb
        val width = size.width - inset * 2f
        val centerY = size.height / 2f
        drawRoundRect(
            color = Color.White.copy(alpha = 0.18f),
            topLeft = Offset(inset, centerY - track / 2f),
            size = Size(width, track),
            cornerRadius = CornerRadius(track / 2f),
        )
        if (buf > shown) {
            drawRoundRect(
                color = Color.White.copy(alpha = 0.30f),
                topLeft = Offset(inset, centerY - track / 2f),
                size = Size((width * buf).coerceAtLeast(track), track),
                cornerRadius = CornerRadius(track / 2f),
            )
        }
        drawRoundRect(
            color = Amber,
            topLeft = Offset(inset, centerY - track / 2f),
            size = Size((width * shown).coerceAtLeast(track), track),
            cornerRadius = CornerRadius(track / 2f),
        )
        drawCircle(
            color = Color.White,
            radius = thumb,
            center = Offset(inset + width * shown, centerY),
        )
        if (emphasis > 0f) {
            drawCircle(
                color = Amber.copy(alpha = 0.32f * emphasis),
                radius = thumb + 5.dp.toPx() * emphasis,
                center = Offset(inset + width * shown, centerY),
            )
        }
    }
}

private val SeekHeight = 28.dp

/** Unified glass drawer organizing Audio, Subtitles, Sources, Playback options, and Episodes with clean dropdowns. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerOptionsDrawer(
    tab: DrawerTab,
    hasEpisodes: Boolean,
    onSelectTab: (DrawerTab) -> Unit,
    tracks: Tracks?,
    gainDb: Int,
    audioOffsetMs: Int,
    onAudioOffset: (Int) -> Unit,
    subScale: Float,
    subBottomPercent: Int,
    subBg: String,
    subOffsetMs: Long,
    onSubOffset: (Long) -> Unit,
    speed: Float,
    fit: String,
    upcoming: List<VideoRef>,
    currentUrl: String,
    sources: List<StreamOffer>,
    loadingSources: Boolean,
    onPickSource: (StreamOffer) -> Unit,
    preferredSubLang: String,
    streamStats: List<String>,
    onPickTrack: (Int, Tracks.Group, Int) -> Unit,
    onDisableSubs: () -> Unit,
    onGain: (Int) -> Unit,
    onSubScale: (Float) -> Unit,
    onSubBottom: (Int) -> Unit,
    onSubBg: (String) -> Unit,
    onSpeed: (Float) -> Unit,
    onFit: (String) -> Unit,
    onPickEpisode: (Int) -> Unit,
    onExternal: () -> Unit,
) {
    val contentFocus = remember { FocusRequester() }
    var openMenu by remember(tab) { mutableStateOf<String?>(null) }
    BackHandler(enabled = openMenu != null) { openMenu = null }
    val tabs = remember(hasEpisodes) {
        if (hasEpisodes) listOf(DrawerTab.Audio, DrawerTab.Subs, DrawerTab.Sources, DrawerTab.Playback, DrawerTab.Episodes)
        else listOf(DrawerTab.Audio, DrawerTab.Subs, DrawerTab.Sources, DrawerTab.Playback)
    }
    LaunchedEffect(tab, sources.size) {
        contentFocus.requestFocusWhenReady(attempts = 8)
    }
    val drawerShape = remember { RoundedCornerShape(Radius.Panel) }
    Column(
        Modifier
            .padding(end = Overscan.Horizontal, top = Overscan.Vertical, bottom = Overscan.Vertical)
            .width(430.dp)
            .fillMaxHeight()
            .clip(drawerShape)
            .background(GlassPanel)
            .border(1.dp, Hairline, drawerShape)
            .padding(Space.Md),
        verticalArrangement = Arrangement.spacedBy(Space.Xs),
    ) {
        // Compact segmented top tab bar
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            tabs.forEach { item ->
                LuminaChip(
                    label = item.label,
                    selected = tab == item,
                    small = true,
                    onClick = { onSelectTab(item) },
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = Space.Xxs),
            verticalArrangement = Arrangement.spacedBy(Space.Xs),
        ) {
            when (tab) {
                DrawerTab.Audio -> {
                    val entries = tracks?.groups
                        ?.filter { it.type == C.TRACK_TYPE_AUDIO }
                        .orEmpty()
                        .flatMap { group -> (0 until group.length).filter { group.isTrackSupported(it) }.map { group to it } }
                    val audioOptions = entries.mapIndexed { idx, (group, index) ->
                        val format = group.getTrackFormat(index)
                        val ch = when (format.channelCount) {
                            2 -> "Stereo"
                            6 -> "5.1"
                            8 -> "7.1"
                            else -> null
                        }
                        val base = format.label ?: format.language?.uppercase() ?: "Track ${idx + 1}"
                        val label = listOfNotNull(base, ch).distinct().joinToString("  ·  ")
                        DropdownChoice(
                            key = "audio-$idx",
                            label = label,
                            selected = group.isTrackSelected(index),
                            onSelect = { onPickTrack(C.TRACK_TYPE_AUDIO, group, index) },
                        )
                    }
                    val activeAudio = audioOptions.firstOrNull { it.selected }?.label ?: "Default audio"
                    item(key = "audio-track-dd") {
                        DrawerDropdown(
                            label = "Audio track",
                            value = activeAudio,
                            expanded = openMenu == "audio-track",
                            onToggle = { openMenu = if (openMenu == "audio-track") null else "audio-track" },
                            options = audioOptions,
                            emptyText = "Default audio track",
                            onDismiss = { openMenu = null },
                            modifier = Modifier.focusRequester(contentFocus),
                        )
                    }
                    val gainChoices = listOf(0, 2, 4, 6, 8, 10).map { db ->
                        DropdownChoice(
                            key = "gain-$db",
                            label = if (db == 0) "Off" else "+$db dB",
                            selected = gainDb == db,
                            onSelect = { onGain(db) },
                        )
                    }
                    item(key = "audio-gain-dd") {
                        DrawerDropdown(
                            label = "Volume boost",
                            value = if (gainDb == 0) "Off" else "+$gainDb dB",
                            expanded = openMenu == "audio-gain",
                            onToggle = { openMenu = if (openMenu == "audio-gain") null else "audio-gain" },
                            options = gainChoices,
                            onDismiss = { openMenu = null },
                        )
                    }
                    item {
                        val syncLabel = if (audioOffsetMs == 0) "AUDIO SYNC  ·  0 ms" else String.format(Locale.US, "AUDIO SYNC  ·  %+d ms", audioOffsetMs)
                        DrawerSectionLabel(syncLabel, Modifier.padding(top = Space.Xs))
                    }
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            LuminaChip("-100ms", false, { onAudioOffset(-100) }, small = true)
                            LuminaChip("-25ms", false, { onAudioOffset(-25) }, small = true)
                            LuminaChip("Reset", audioOffsetMs == 0, { onAudioOffset(0) }, small = true)
                            LuminaChip("+25ms", false, { onAudioOffset(25) }, small = true)
                            LuminaChip("+100ms", false, { onAudioOffset(100) }, small = true)
                        }
                    }
                }
                DrawerTab.Subs -> {
                    val rawEntries = tracks?.groups
                        ?.filter { it.type == C.TRACK_TYPE_TEXT }
                        .orEmpty()
                        .flatMap { group -> (0 until group.length).filter { group.isTrackSupported(it) }.map { group to it } }
                    // Sort preferred non-forced tracks first, other non-forced next, forced tracks last.
                    val entries = rawEntries.sortedWith(
                        compareBy<Pair<Tracks.Group, Int>> { (g, i) ->
                            val fmt = g.getTrackFormat(i)
                            when {
                                isForcedSubtitle(fmt) -> 2
                                preferredSubLang.isNotBlank() && formatMatchesLanguage(fmt, preferredSubLang) -> 0
                                else -> 1
                            }
                        },
                    )
                    val offSelected = entries.none { (group, index) -> group.isTrackSelected(index) }
                    val subOptions = buildList {
                        add(
                            DropdownChoice(
                                key = "sub-off",
                                label = "Off",
                                selected = offSelected,
                                onSelect = onDisableSubs,
                            ),
                        )
                        entries.forEachIndexed { idx, (group, index) ->
                            val format = group.getTrackFormat(index)
                            val langName = format.language?.takeIf { it.isNotBlank() }?.let { subtitleLangName(it) }
                            val rawLabel = format.label?.takeIf { it.isNotBlank() }
                            val base = when {
                                langName != null && rawLabel != null && !rawLabel.contains(langName, ignoreCase = true) -> "$langName · $rawLabel"
                                rawLabel != null -> rawLabel
                                langName != null -> langName
                                else -> "Track ${idx + 1}"
                            }
                            val forced = isForcedSubtitle(format)
                            val label = if (forced && !base.contains("forced", ignoreCase = true)) "$base · Forced" else base
                            add(
                                DropdownChoice(
                                    key = "sub-$idx",
                                    label = label,
                                    selected = group.isTrackSelected(index),
                                    onSelect = { onPickTrack(C.TRACK_TYPE_TEXT, group, index) },
                                ),
                            )
                        }
                    }
                    val activeSub = subOptions.firstOrNull { it.selected }?.label ?: "Off"
                    item(key = "sub-track-dd") {
                        DrawerDropdown(
                            label = "Subtitle track (${entries.size})",
                            value = activeSub,
                            expanded = openMenu == "sub-track",
                            onToggle = { openMenu = if (openMenu == "sub-track") null else "sub-track" },
                            options = subOptions,
                            onDismiss = { openMenu = null },
                            modifier = Modifier.focusRequester(contentFocus),
                        )
                    }
                    val sizeChoices = listOf(0.8f to "Small", 1f to "Normal", 1.35f to "Large").map { (value, label) ->
                        DropdownChoice(
                            key = "sub-size-$label",
                            label = label,
                            selected = kotlin.math.abs(subScale - value) < 0.05f,
                            onSelect = { onSubScale(value) },
                        )
                    }
                    item(key = "sub-size-dd") {
                        DrawerDropdown(
                            label = "Text size",
                            value = sizeChoices.firstOrNull { it.selected }?.label ?: "Normal",
                            expanded = openMenu == "sub-size",
                            onToggle = { openMenu = if (openMenu == "sub-size") null else "sub-size" },
                            options = sizeChoices,
                            onDismiss = { openMenu = null },
                        )
                    }
                    val posChoices = listOf(2 to "2% (Very low)", 5 to "5% (Low)", 8 to "8% (Default)", 12 to "12% (Raised)", 16 to "16% (High)").map { (pct, label) ->
                        DropdownChoice(
                            key = "sub-pos-$pct",
                            label = label,
                            selected = subBottomPercent == pct,
                            onSelect = { onSubBottom(pct) },
                        )
                    }
                    item(key = "sub-pos-dd") {
                        DrawerDropdown(
                            label = "Position",
                            value = posChoices.firstOrNull { it.selected }?.label ?: "${subBottomPercent}%",
                            expanded = openMenu == "sub-pos",
                            onToggle = { openMenu = if (openMenu == "sub-pos") null else "sub-pos" },
                            options = posChoices,
                            onDismiss = { openMenu = null },
                        )
                    }
                    val bgChoices = listOf("none" to "None", "dim" to "Dim", "black" to "Black").map { (value, label) ->
                        DropdownChoice(
                            key = "sub-bg-$value",
                            label = label,
                            selected = subBg == value,
                            onSelect = { onSubBg(value) },
                        )
                    }
                    item(key = "sub-bg-dd") {
                        DrawerDropdown(
                            label = "Background",
                            value = bgChoices.firstOrNull { it.selected }?.label ?: "Black",
                            expanded = openMenu == "sub-bg",
                            onToggle = { openMenu = if (openMenu == "sub-bg") null else "sub-bg" },
                            options = bgChoices,
                            onDismiss = { openMenu = null },
                        )
                    }
                    item {
                        val sec = subOffsetMs / 1000.0
                        val offsetLabel = if (subOffsetMs == 0L) "SUBTITLE SYNC  ·  0.0s" else String.format(Locale.US, "SUBTITLE SYNC  ·  %+.1fs", sec)
                        DrawerSectionLabel(offsetLabel, Modifier.padding(top = Space.Xs))
                    }
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            LuminaChip("-1.0s", false, { onSubOffset(-1_000L) }, small = true)
                            LuminaChip("-0.5s", false, { onSubOffset(-500L) }, small = true)
                            LuminaChip("Reset", subOffsetMs == 0L, { onSubOffset(0L) }, small = true)
                            LuminaChip("+0.5s", false, { onSubOffset(500L) }, small = true)
                            LuminaChip("+1.0s", false, { onSubOffset(1_000L) }, small = true)
                        }
                    }
                }
                DrawerTab.Playback -> {
                    val speedChoices = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f).map { value ->
                        DropdownChoice(
                            key = "speed-$value",
                            label = "${value}×",
                            selected = kotlin.math.abs(speed - value) < 0.02f,
                            onSelect = { onSpeed(value) },
                        )
                    }
                    item(key = "speed-dd") {
                        DrawerDropdown(
                            label = "Playback speed",
                            value = "${speed}×",
                            expanded = openMenu == "speed",
                            onToggle = { openMenu = if (openMenu == "speed") null else "speed" },
                            options = speedChoices,
                            onDismiss = { openMenu = null },
                            modifier = Modifier.focusRequester(contentFocus),
                        )
                    }
                    val fitChoices = listOf(
                        "fit" to "Fit",
                        "fill" to "Fill (Stretch)",
                        "zoom" to "Zoom (1.15×)",
                        "cinema" to "Cinema (1.33×)",
                    ).map { (value, label) ->
                        DropdownChoice(
                            key = "fit-$value",
                            label = label,
                            selected = fit == value,
                            onSelect = { onFit(value) },
                        )
                    }
                    item(key = "fit-dd") {
                        DrawerDropdown(
                            label = "Screen aspect",
                            value = fitChoices.firstOrNull { it.selected }?.label ?: "Fit",
                            expanded = openMenu == "fit",
                            onToggle = { openMenu = if (openMenu == "fit") null else "fit" },
                            options = fitChoices,
                            onDismiss = { openMenu = null },
                        )
                    }
                    item { DrawerSectionLabel("EXTERNAL", Modifier.padding(top = Space.Xs)) }
                    item {
                        LuminaButton(
                            "Open in external player",
                            icon = "external",
                            small = true,
                            onClick = onExternal,
                        )
                    }
                    if (streamStats.isNotEmpty()) {
                        item { DrawerSectionLabel("STREAM INFO", Modifier.padding(top = Space.Xs)) }
                        item {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(Radius.Button))
                                    .background(Color.White.copy(alpha = 0.05f))
                                    .border(1.dp, Hairline, RoundedCornerShape(Radius.Button))
                                    .padding(Space.Sm),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                streamStats.forEach { line ->
                                    Text(line, color = MistDim, style = LuminaType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                DrawerTab.Sources -> {
                    item {
                        val countLabel = if (sources.isNotEmpty()) "STREAM SOURCES  ·  ${sources.size}" else "STREAM SOURCES"
                        DrawerSectionLabel(countLabel)
                    }
                    if (loadingSources && sources.isEmpty()) {
                        item {
                            Row(
                                Modifier.padding(vertical = Space.Md),
                                horizontalArrangement = Arrangement.spacedBy(Space.Sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Spinner(diameter = 22.dp)
                                Text("Finding stream sources…", color = MistDim, style = LuminaType.BodySmall)
                            }
                        }
                    } else if (sources.isEmpty()) {
                        item { Text("No direct sources available.", color = MistDim, style = LuminaType.BodySmall) }
                    } else {
                        itemsIndexed(sources.take(30)) { idx, offer ->
                            val heading = streamHeading(offer.addonName, offer.source.name)
                            val tags = streamPropertyLabels(
                                name = offer.source.name,
                                title = offer.source.title,
                                description = offer.source.description,
                                filename = offer.source.filename,
                                videoSizeBytes = offer.source.videoSizeBytes,
                                addonName = offer.addonName,
                            )
                            val detail = tags.joinToString("  ·  ").ifBlank {
                                streamReleaseName(offer.source.title, offer.source.description, offer.source.filename).orEmpty()
                            }
                            val isActive = offer.source.directUrl == currentUrl
                            SourceDrawerRow(
                                title = if (idx == 0) "$heading  ·  Best" else heading,
                                subtitle = detail,
                                selected = isActive,
                                onClick = { onPickSource(offer) },
                                modifier = if (idx == 0) Modifier.focusRequester(contentFocus) else Modifier,
                            )
                        }
                    }
                }
                DrawerTab.Episodes -> {
                    item { DrawerSectionLabel("UPCOMING EPISODES") }
                    itemsIndexed(upcoming.take(20)) { idx, ep ->
                        val code = "S${ep.season ?: "?"} E${ep.episode ?: "?"}"
                        val label = listOfNotNull(code, ep.title?.takeIf { it.isNotBlank() }).joinToString("  ·  ")
                        PanelRow(
                            label = label,
                            selected = false,
                            onClick = { onPickEpisode(idx) },
                            modifier = if (idx == 0) Modifier.focusRequester(contentFocus) else Modifier,
                        )
                    }
                }
            }
        }
    }
}

private data class DropdownChoice(
    val key: String,
    val label: String,
    val selected: Boolean,
    val onSelect: () -> Unit,
)

/** Compact, TV-remote-friendly collapsible dropdown selector for Player Options. */
@Composable
private fun DrawerDropdown(
    label: String,
    value: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    options: List<DropdownChoice>,
    onDismiss: () -> Unit,
    emptyText: String = "None available",
    modifier: Modifier = Modifier,
) {
    val headerInteraction = remember { MutableInteractionSource() }
    val headerFocused by headerInteraction.collectIsFocusedAsState()
    val headerFocus = remember { FocusRequester() }
    val firstOptFocus = remember { FocusRequester() }
    val focusIdx = options.indexOfFirst { it.selected }.coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = focusIdx)
    var wasExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (expanded && options.isNotEmpty()) {
            wasExpanded = true
            listState.scrollToItem(focusIdx)
            firstOptFocus.requestFocusWhenReady(attempts = 6)
        } else if (!expanded && wasExpanded) {
            wasExpanded = false
            headerFocus.requestFocusWhenReady(attempts = 4)
        }
    }
    val shape = remember { RoundedCornerShape(Radius.Button) }
    val headerBg by animateColorAsState(
        when {
            headerFocused -> FocusFill
            expanded -> AmberSoft
            else -> Color.White.copy(alpha = 0.06f)
        },
        tween(Motion.Fast),
        label = "dd-header",
    )
    val labelInk = if (headerFocused) OnFocusFill else MistDim
    val valueInk = when {
        headerFocused -> OnFocusFill
        expanded -> Amber
        else -> Mist
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier
                .focusRequester(headerFocus)
                .fillMaxWidth()
                .height(44.dp)
                .clip(shape)
                .background(headerBg)
                .border(1.dp, if (expanded && !headerFocused) Amber.copy(alpha = 0.55f) else Hairline, shape)
                .clickable(interactionSource = headerInteraction, indication = null, role = Role.Button, onClick = onToggle)
                .padding(horizontal = Space.Sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.Xs),
        ) {
            Text(
                label,
                color = labelInk,
                style = LuminaType.BodySmall,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.weight(1f))
            Text(
                value,
                color = valueInk,
                style = LuminaType.BodySmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                if (expanded) "▴" else "▾",
                color = valueInk,
                style = LuminaType.BodySmall,
                maxLines = 1,
                softWrap = false,
            )
        }
        if (expanded) {
            if (options.isEmpty()) {
                Text(
                    emptyText,
                    color = MistDim,
                    style = LuminaType.Caption,
                    modifier = Modifier.padding(horizontal = Space.Sm, vertical = 4.dp),
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 216.dp)
                        .clip(shape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .border(1.dp, Hairline, shape)
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(options, key = { _, opt -> opt.key }) { idx, opt ->
                        DropdownOptionRow(
                            label = opt.label,
                            selected = opt.selected,
                            onClick = {
                                opt.onSelect()
                                onDismiss()
                            },
                            modifier = if (idx == focusIdx) Modifier.focusRequester(firstOptFocus) else Modifier,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DropdownOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val container by animateColorAsState(
        when {
            focused -> FocusFill
            selected -> AmberSoft
            else -> Color.Transparent
        },
        tween(Motion.Fast),
        label = "dd-opt",
    )
    val ink = when {
        focused -> OnFocusFill
        selected -> Amber
        else -> Mist
    }
    val shape = remember { RoundedCornerShape(8.dp) }
    Row(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(shape)
            .background(container)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.Sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Xs),
    ) {
        Text(
            label,
            color = ink,
            style = LuminaType.BodySmall.copy(fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Normal),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) TransportGlyph("check", ink, 16.dp)
    }
}

@Composable
private fun SourceDrawerRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val container by animateColorAsState(
        when {
            focused -> FocusFill
            selected -> AmberSoft
            else -> Color.White.copy(alpha = 0.04f)
        },
        tween(Motion.Fast),
        label = "source-row",
    )
    val ink = if (focused) OnFocusFill else if (selected) Amber else Mist
    val subInk = if (focused) OnFocusFill.copy(alpha = 0.78f) else MistDim
    val shape = remember { RoundedCornerShape(Radius.Button) }
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(container)
            .then(if (selected && !focused) Modifier.border(1.dp, Amber.copy(alpha = 0.5f), shape) else Modifier)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.Md, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Sm),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                color = ink,
                style = LuminaType.BodySmall.copy(fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    color = subInk,
                    style = LuminaType.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) TransportGlyph("check", ink, 18.dp)
    }
}

@Composable
private fun DrawerSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Amber,
        style = LuminaType.Overline,
        modifier = modifier.padding(bottom = 2.dp),
    )
}

@Composable
private fun PanelRow(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val container by animateColorAsState(
        when {
            focused -> FocusFill
            selected -> AmberSoft
            else -> Color.White.copy(alpha = 0.04f)
        },
        tween(Motion.Fast),
        label = "panel-row",
    )
    val ink = if (focused) OnFocusFill else if (selected) Amber else Mist
    val shape = remember { RoundedCornerShape(Radius.Button) }
    Row(
        modifier
            .fillMaxWidth()
            .height(Dims.ListRow - 8.dp)
            .clip(shape)
            .background(container)
            .then(if (selected && !focused) Modifier.border(1.dp, Amber.copy(alpha = 0.5f), shape) else Modifier)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.Md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = ink,
            style = LuminaType.BodySmall.copy(fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) TransportGlyph("check", ink, 18.dp)
    }
}

@Composable
private fun RatingBadge(label: String, modifier: Modifier = Modifier) {
    Text(
        label,
        color = Color.White,
        style = LuminaType.Headline.copy(fontWeight = FontWeight.Bold),
        modifier = modifier
            .semantics { contentDescription = "Rated $label" }
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
            .border(2.dp, Color.White, RoundedCornerShape(8.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

private fun buildStreamStats(exo: ExoPlayer, bufferedMs: Long, positionMs: Long): List<String> = buildList {
    exo.videoFormat?.let { v ->
        val res = if (v.width > 0 && v.height > 0) "${v.width}×${v.height}" else null
        val fps = if (v.frameRate > 0f) String.format(Locale.US, "%.2f fps", v.frameRate) else null
        val codec = v.sampleMimeType?.substringAfter("/")?.uppercase()
        val hdr = when (v.colorInfo?.colorTransfer) {
            C.COLOR_TRANSFER_ST2084 -> "HDR10"
            C.COLOR_TRANSFER_HLG -> "HLG"
            else -> null
        }
        val videoLine = listOfNotNull(res, codec, hdr, fps).joinToString("  ·  ")
        if (videoLine.isNotBlank()) add("Video: $videoLine")
    }
    exo.audioFormat?.let { a ->
        val codec = a.sampleMimeType?.substringAfter("/")?.uppercase()
        val ch = when (a.channelCount) {
            2 -> "Stereo"
            6 -> "5.1"
            8 -> "7.1"
            else -> if (a.channelCount > 0) "${a.channelCount}ch" else null
        }
        val rate = if (a.sampleRate > 0) "${a.sampleRate / 1000} kHz" else null
        val audioLine = listOfNotNull(codec, ch, rate).joinToString("  ·  ")
        if (audioLine.isNotBlank()) add("Audio: $audioLine")
    }
    val aheadSec = ((bufferedMs - positionMs) / 1000L).coerceAtLeast(0L)
    add("Buffer: +${aheadSec}s ahead")
}

/** Wraps Media3's VideoRenderer via Kotlin delegation to fine-tune A/V lip-sync in real time. */
private class OffsetVideoRenderer(
    private val inner: Renderer,
    private val offsetUs: () -> Long,
) : Renderer by inner {
    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        inner.render((positionUs + offsetUs()).coerceAtLeast(0L), elapsedRealtimeUs)
    }
}

/** Wraps Media3's final TextRenderer via Kotlin delegation to shift subtitle timing in real time. */
private class OffsetTextRenderer(
    private val inner: TextRenderer,
    private val offsetUs: () -> Long,
) : Renderer by inner {
    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        inner.render((positionUs - offsetUs()).coerceAtLeast(0L), elapsedRealtimeUs)
    }
}

private val FORCED_SUB_REGEX = Regex("(?<![a-z0-9])(forced|signs|songs|foreign|non-english)(?![a-z0-9])", RegexOption.IGNORE_CASE)

private val SUB_LANG_CODES = mapOf(
    "en" to listOf("en", "eng", "english"),
    "es" to listOf("es", "spa", "spanish", "espanol", "español", "latino", "castellano"),
    "fr" to listOf("fr", "fre", "fra", "french", "francais", "français"),
    "de" to listOf("de", "ger", "deu", "german", "deutsch"),
    "hi" to listOf("hi", "hin", "hindi"),
    "pt" to listOf("pt", "por", "portuguese", "portugues", "português"),
    "ja" to listOf("ja", "jpn", "japanese"),
    "ko" to listOf("ko", "kor", "korean"),
)

private val SUB_LANG_NAMES = mapOf(
    "en" to "English",
    "es" to "Spanish",
    "fr" to "French",
    "de" to "German",
    "hi" to "Hindi",
    "pt" to "Portuguese",
    "ja" to "Japanese",
    "ko" to "Korean",
)

private fun subtitleLangName(code: String): String {
    val clean = code.trim().lowercase(Locale.US).substringBefore('-').substringBefore('_')
    return SUB_LANG_NAMES[clean] ?: code.uppercase(Locale.US)
}

private fun isForcedSubtitleLabel(text: String?): Boolean =
    !text.isNullOrBlank() && FORCED_SUB_REGEX.containsMatchIn(text)

private fun isForcedSubtitle(format: androidx.media3.common.Format): Boolean {
    val flagForced = (format.selectionFlags and C.SELECTION_FLAG_FORCED) != 0
    return flagForced || isForcedSubtitleLabel(format.label)
}

private val WORD_SPLIT_REGEX = Regex("[^a-z0-9\\p{L}]+")

private fun formatMatchesLanguage(format: androidx.media3.common.Format, preferredLang: String): Boolean {
    val want = preferredLang.trim().lowercase(Locale.US)
    if (want.isEmpty()) return false
    val tokens = SUB_LANG_CODES[want] ?: listOf(want)
    val code = format.language?.trim()?.lowercase(Locale.US).orEmpty()
    if (code.isNotEmpty()) {
        val base = code.substringBefore('-').substringBefore('_').substringBefore('.')
        if (base in tokens) return true
    }
    val label = format.label?.trim()?.lowercase(Locale.US).orEmpty()
    if (label.isNotEmpty()) {
        // Match whole words only so "en" never matches "french" or "slovenian".
        val words = label.split(WORD_SPLIT_REGEX).filter { it.isNotEmpty() }
        if (tokens.any { tok -> tok in words }) return true
    }
    return false
}

private fun pickNonForcedSubtitle(
    tracks: List<Pair<Tracks.Group, Int>>,
    preferredLang: String,
    cleanSdh: Boolean,
): Pair<Tracks.Group, Int>? {
    val nonForced = tracks.filterNot { (g, i) -> isForcedSubtitle(g.getTrackFormat(i)) }
    if (nonForced.isEmpty()) return null
    fun isSdh(format: androidx.media3.common.Format): Boolean {
        val label = format.label?.lowercase(Locale.US).orEmpty()
        return label.contains("sdh") || label.contains("cc") || label.contains("hearing")
    }
    val langPool = nonForced.filter { (g, i) -> formatMatchesLanguage(g.getTrackFormat(i), preferredLang) }
    if (langPool.isEmpty()) return null
    return if (cleanSdh) {
        langPool.firstOrNull { (g, i) -> !isSdh(g.getTrackFormat(i)) } ?: langPool.first()
    } else {
        langPool.first()
    }
}

private fun subtitleStyle(background: String): CaptionStyleCompat = when (background) {
    "none" -> CaptionStyleCompat(
        android.graphics.Color.WHITE,
        android.graphics.Color.TRANSPARENT,
        android.graphics.Color.TRANSPARENT,
        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
        android.graphics.Color.BLACK,
        null,
    )
    "dim" -> CaptionStyleCompat(
        android.graphics.Color.WHITE,
        0x99000000.toInt(),
        android.graphics.Color.TRANSPARENT,
        CaptionStyleCompat.EDGE_TYPE_NONE,
        android.graphics.Color.WHITE,
        null,
    )
    else -> CaptionStyleCompat.DEFAULT
}

private class AudioGain(private val player: ExoPlayer) {
    private var enhancer: LoudnessEnhancer? = null
    private var sessionId: Int = 0

    fun apply(decibels: Int) {
        val db = decibels.coerceIn(0, 10)
        if (db == 0) {
            release()
            return
        }
        val session = player.audioSessionId
        if (session <= 0) return
        val effect = effectFor(session) ?: return
        val applied = runCatching {
            effect.setTargetGain(db * 100)
            effect.enabled = true
        }.isSuccess
        if (!applied) release()
    }

    fun release() {
        runCatching { enhancer?.release() }
        enhancer = null
        sessionId = 0
    }

    private fun effectFor(session: Int): LoudnessEnhancer? {
        if (enhancer != null && sessionId == session) return enhancer
        runCatching { enhancer?.release() }
        enhancer = runCatching { LoudnessEnhancer(session) }.getOrNull()
        sessionId = session
        return enhancer
    }
}

private suspend fun resolveNextEpisodeOffers(
    repo: LuminaRepository,
    type: String,
    metaId: String,
    currentVideoId: String,
    next: VideoRef,
    device: app.lumina.tv.data.DevicePlaybackProfile,
    preferredSubLang: String,
    cleanSdh: Boolean,
): Pair<String, List<StreamOffer>> {
    val candidates = buildList {
        if (next.videoId.isNotBlank()) add(next.videoId)
        val s = next.season
        val e = next.episode
        if (s != null && e != null) {
            if (metaId.isNotBlank()) add("$metaId:$s:$e")
            val prefix = currentVideoId.substringBefore(":")
            if (prefix.isNotBlank() && prefix != currentVideoId) add("$prefix:$s:$e")
        }
    }.distinct()

    for (candidateId in candidates) {
        var best = emptyList<StreamOffer>()
        withTimeoutOrNull(18_000L) {
            coroutineScope {
                var collectJob: Job? = null
                var settleJob: Job? = null
                collectJob = launch {
                    runCatching {
                        repo.streamsFlow(type, candidateId).collect { batch ->
                            val playable = batch
                                .filter { it.source.directUrl != null }
                                .sortedWith(
                                    compareByDescending<StreamOffer> {
                                        streamDeviceScore(it.source, device, preferredSubLang, cleanSdh)
                                    }
                                        .thenByDescending { streamResolutionRank(it.source) }
                                        .thenByDescending { streamEstimatedBytes(it.source) },
                                )
                            if (playable.isNotEmpty()) {
                                best = playable
                                if (settleJob == null) {
                                    settleJob = this@coroutineScope.launch {
                                        delay(1_200L)
                                        collectJob?.cancel()
                                    }
                                }
                            }
                        }
                    }
                    settleJob?.cancel()
                }
                collectJob.join()
            }
        }
        if (best.isNotEmpty()) return candidateId to best
    }
    return next.videoId to emptyList()
}
