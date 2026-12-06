package app.lumina.tv.data

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecList
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.view.Display

/**
 * Snapshot of the Android TV's display, hardware decoders, and live network throughput,
 * used by Smart Autoplay to pick the smoothest stream without buffering or codec/HDR mismatch.
 */
data class DevicePlaybackProfile(
    val supports4K: Boolean,
    val supportsHdr: Boolean,
    val supportsDolbyVision: Boolean,
    val supportsHevc: Boolean,
    val supportsAv1: Boolean,
    val downstreamMbps: Int,
    val transportLabel: String,
) {
    fun summary(): String {
        val res = if (supports4K) "4K" else "1080p"
        val hdr = when {
            supportsDolbyVision && supportsHdr -> "DV/HDR"
            supportsHdr -> "HDR10"
            else -> "SDR"
        }
        val codecs = buildList {
            if (supportsHevc) add("HEVC")
            if (supportsAv1) add("AV1")
        }.joinToString("/")
        return listOfNotNull(
            "$res $hdr",
            "$transportLabel ~${downstreamMbps} Mbps",
            codecs.ifBlank { null },
        ).joinToString("  ·  ")
    }
}

object DeviceProfileProbe {
    @Volatile
    private var cachedCodecs: Pair<Boolean, Boolean>? = null

    fun inspect(context: Context): DevicePlaybackProfile {
        val appCtx = context.applicationContext
        val (supports4K, supportsHdr, supportsDv) = inspectDisplay(appCtx)
        val (hevc, av1) = inspectCodecs()
        val (mbps, transport) = inspectNetwork(appCtx)
        return DevicePlaybackProfile(
            supports4K = supports4K,
            supportsHdr = supportsHdr,
            supportsDolbyVision = supportsDv,
            supportsHevc = hevc,
            supportsAv1 = av1,
            downstreamMbps = mbps,
            transportLabel = transport,
        )
    }

    private fun inspectDisplay(context: Context): Triple<Boolean, Boolean, Boolean> {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY) ?: return Triple(false, false, false)
        val is4K = runCatching {
            display.supportedModes.any { it.physicalWidth >= 3840 || it.physicalHeight >= 2160 } ||
                display.mode.physicalWidth >= 3840 || display.mode.physicalHeight >= 2160
        }.getOrDefault(false)
        val hdrTypes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching { display.hdrCapabilities?.supportedHdrTypes?.toSet().orEmpty() }.getOrDefault(emptySet())
        } else {
            emptySet()
        }
        val hasHdr = Display.HdrCapabilities.HDR_TYPE_HDR10 in hdrTypes ||
            Display.HdrCapabilities.HDR_TYPE_HLG in hdrTypes ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS in hdrTypes)
        val hasDv = Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION in hdrTypes
        return Triple(is4K, hasHdr, hasDv)
    }

    private fun inspectCodecs(): Pair<Boolean, Boolean> {
        cachedCodecs?.let { return it }
        var hevc = false
        var av1 = false
        runCatching {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            for (info in list.codecInfos) {
                if (info.isEncoder) continue
                val isSoftware = info.name.startsWith("OMX.google.", true) ||
                    info.name.startsWith("c2.android.", true)
                if (isSoftware) continue
                for (mime in info.supportedTypes) {
                    if (mime.equals("video/hevc", true)) hevc = true
                    if (mime.equals("video/av01", true)) av1 = true
                }
            }
        }
        return (hevc to av1).also { cachedCodecs = it }
    }

    private fun inspectNetwork(context: Context): Pair<Int, String> {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = runCatching { cm?.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
        val transport = when {
            caps == null -> "Network"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            else -> "Network"
        }
        val reportedMbps = ((caps?.linkDownstreamBandwidthKbps ?: 0) / 1000).coerceAtLeast(0)
        val effectiveMbps = when {
            reportedMbps >= 10 -> reportedMbps
            transport == "Ethernet" -> 150
            transport == "Wi-Fi" -> 80
            else -> 40
        }
        return effectiveMbps to transport
    }
}
