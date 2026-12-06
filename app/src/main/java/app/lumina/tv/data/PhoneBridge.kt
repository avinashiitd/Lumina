package app.lumina.tv.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import kotlin.concurrent.thread

private const val PHONE_CODE_LENGTH = 4
private const val PHONE_ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789"

/** Four easy characters. No 0, 1, i, l, or o, so the code can be read off the TV and typed. */
private fun phoneCode(): String {
    val random = SecureRandom()
    return buildString(PHONE_CODE_LENGTH) {
        repeat(PHONE_CODE_LENGTH) { append(PHONE_ALPHABET[random.nextInt(PHONE_ALPHABET.length)]) }
    }
}

/**
 * A page on the TV's LAN address so a phone can paste an add-on URL.
 * The path is a short code shown on the TV, new each time Lumina starts.
 */
class PhoneBridge(
    private val repo: LuminaRepository,
    private val scope: CoroutineScope,
) {
    val pageUrl = MutableStateFlow("")
    private val token = phoneCode()

    fun start() {
        thread(name = "lumina-phone", isDaemon = true) {
            val server = ServerSocket()
            server.reuseAddress = true
            runCatching { server.bind(InetSocketAddress("0.0.0.0", PORT)) }.onFailure {
                pageUrl.value = ""
                return@thread
            }
            pageUrl.value = "http://${lanAddress()}:$PORT/$token"
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                thread(name = "lumina-phone-client", isDaemon = true) {
                    runCatching { handle(socket) }
                    runCatching { socket.close() }
                }
            }
        }
    }

    private fun handle(socket: Socket) {
        socket.soTimeout = 8_000
        val input = socket.getInputStream().bufferedReader()
        val request = input.readLine() ?: return
        val headers = mutableMapOf<String, String>()
        while (true) {
            val line = input.readLine() ?: break
            if (line.isEmpty()) break
            val split = line.indexOf(':')
            if (split > 0) headers[line.substring(0, split).lowercase()] = line.substring(split + 1).trim()
        }
        val parts = request.split(" ")
        if (parts.size < 2) return
        val method = parts[0]
        val target = parts[1]
        val path = target.substringBefore("?")
        val query = target.substringAfter("?", "")
        if (!path.startsWith("/$token")) {
            write(socket, 404, "Not found")
            return
        }
        val body = if (method == "POST") {
            val length = headers["content-length"]?.toIntOrNull() ?: 0
            if (length <= 0 || length > 100_000) "" else {
                val chars = CharArray(length)
                var read = 0
                while (read < length) {
                    val n = input.read(chars, read, length - read)
                    if (n < 0) break
                    read += n
                }
                String(chars, 0, read)
            }
        } else {
            ""
        }
        val form = decodeForm(query) + decodeForm(body)
        val action = path.removePrefix("/$token").trim('/')
        val message = when {
            method == "POST" && action == "install" -> install(form["url"].orEmpty(), form["confirmed"] == "1")
            method == "POST" && action == "addon" -> toggleAddon(form["id"].orEmpty(), form["enabled"] == "1")
            method == "POST" && action == "catalog" -> toggleCatalog(form["id"].orEmpty(), form["key"].orEmpty(), form["hidden"] == "1")
            method == "POST" && action == "remove" -> remove(form["id"].orEmpty())
            else -> null
        }
        write(socket, 200, page(message))
    }

    private fun install(raw: String, confirmed: Boolean): String {
        if (raw.isBlank()) return "Paste a manifest URL first."
        val result = runBlocking {
            withTimeoutOrNull(25_000) { repo.install(raw, confirmed) }
        } ?: return "The add-on did not answer in time."
        return when (result) {
            InstallResult.Installed -> "Installed on the TV."
            is InstallResult.Confirm -> result.message + " Tick the box and install again to confirm."
            is InstallResult.Failed -> result.message
        }
    }

    private fun toggleAddon(id: String, enabled: Boolean): String {
        if (id.isBlank()) return "Missing add-on."
        scope.launch { repo.setAddonEnabled(id, enabled) }
        return if (enabled) "Add-on on." else "Add-on off."
    }

    private fun toggleCatalog(id: String, key: String, hidden: Boolean): String {
        if (id.isBlank() || key.isBlank()) return "Missing catalog."
        scope.launch { repo.setCatalogHidden(id, key, hidden) }
        return if (hidden) "Catalog hidden on the TV." else "Catalog shown on the TV."
    }

    private fun remove(id: String): String {
        if (id.isBlank()) return "Missing add-on."
        scope.launch { repo.removeAddon(id) }
        return "Add-on removed on the TV."
    }

    private fun page(message: String?): String {
        val addons = repo.state.value.addons()
        val rows = buildString {
            addons.forEach { addon ->
                val manifest = runCatching { addon.manifest() }.getOrNull()
                val id = manifest?.id ?: addon.transportUrl
                append("<section><h2>").append(escape(manifest?.name ?: "Add-on")).append("</h2>")
                append("<p>").append(escape(manifest?.description.orEmpty())).append("</p>")
                append("<form method=\"post\" action=\"/$token/addon\">")
                append("<input type=\"hidden\" name=\"id\" value=\"").append(escape(id)).append("\">")
                append("<input type=\"hidden\" name=\"enabled\" value=\"").append(if (addon.enabled) "0" else "1").append("\">")
                append("<button>").append(if (addon.enabled) "Turn off" else "Turn on").append("</button></form>")
                append("<form method=\"post\" action=\"/$token/remove\">")
                append("<input type=\"hidden\" name=\"id\" value=\"").append(escape(id)).append("\">")
                append("<button>Remove</button></form>")
                manifest?.catalogs?.forEach { catalog ->
                    val hidden = addon.catalogs.firstOrNull { it.key == catalog.key }?.hidden == true
                    append("<form method=\"post\" action=\"/$token/catalog\">")
                    append("<input type=\"hidden\" name=\"id\" value=\"").append(escape(id)).append("\">")
                    append("<input type=\"hidden\" name=\"key\" value=\"").append(escape(catalog.key)).append("\">")
                    append("<input type=\"hidden\" name=\"hidden\" value=\"").append(if (hidden) "0" else "1").append("\">")
                    append("<button>").append(escape(catalog.name)).append(if (hidden) " · show" else " · hide").append("</button></form>")
                }
                append("</section>")
            }
        }
        val library = buildString {
            val state = repo.state.value
            append("<section><h2>Library · ").append(escape(state.profile()?.name ?: "Profile")).append("</h2>")
            val watching = state.continueWatching().take(12)
            if (watching.isEmpty()) append("<p>Nothing is in continue watching.</p>")
            watching.forEach { entry ->
                val episode = if (entry.season != null && entry.episode != null) "S${entry.season} E${entry.episode}" else entry.videoTitle.orEmpty()
                append("<p>").append(escape(entry.name))
                if (episode.isNotBlank()) append(" · ").append(escape(episode))
                append("</p>")
            }
            state.watchlist().groupBy { it.listName.ifBlank { "Watchlist" } }.forEach { (name, items) ->
                append("<p><strong>").append(escape(name)).append("</strong> · ")
                append(escape(items.take(8).joinToString(", ") { it.name }))
                append("</p>")
            }
        }
        val note = if (message.isNullOrBlank()) "" else "<p class=\"note\">${escape(message)}</p>"
        return """
            <!doctype html>
            <html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
            <title>Lumina</title>
            <style>
            body{font-family:sans-serif;background:#0b0d12;color:#e8e6e1;margin:0;padding:24px}
            h1{font-size:28px} textarea,button,input{font-size:18px}
            textarea{width:100%;min-height:88px;border-radius:12px;border:0;padding:12px;background:#222836;color:#e8e6e1}
            button{background:#e6b15a;color:#1a1204;border:0;border-radius:999px;padding:12px 18px;margin:8px 8px 0 0}
            section{margin-top:22px;padding-top:12px;border-top:1px solid #2c3342}
            .note{color:#e6b15a} p{color:#a7a396}
            </style></head><body>
            <h1>Lumina on this TV</h1>
            <p>Paste a Stremio manifest URL. It installs on the television. This page only works on your home network.</p>
            $note
            <form method="post" action="/$token/install">
            <textarea name="url" autofocus placeholder="https://example.com/manifest.json"></textarea>
            <label><input type="checkbox" name="confirmed" value="1"> Confirm install if the add-on mentions peer-to-peer or asks for a configured URL.</label><br>
            <button>Install on TV</button>
            </form>
            $library
            $rows
            </body></html>
        """.trimIndent()
    }

    private fun write(socket: Socket, code: Int, html: String) {
        val bytes = html.toByteArray()
        val status = if (code == 200) "OK" else "Not Found"
        val head = "HTTP/1.1 $code $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(head.toByteArray())
        out.write(bytes)
        out.flush()
    }

    private fun decodeForm(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return raw.split("&").mapNotNull { pair ->
            val key = pair.substringBefore("=")
            if (key.isBlank()) return@mapNotNull null
            val value = URLDecoder.decode(pair.substringAfter("=", ""), "UTF-8")
            URLDecoder.decode(key, "UTF-8") to value
        }.toMap()
    }

    private fun escape(value: String): String = buildString(value.length) {
        value.forEach { char ->
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                else -> append(char)
            }
        }
    }

    private fun lanAddress(): String {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
        while (interfaces.hasMoreElements()) {
            val iface = interfaces.nextElement()
            if (!iface.isUp || iface.isLoopback) continue
            val addresses = iface.inetAddresses
            while (addresses.hasMoreElements()) {
                val address = addresses.nextElement()
                if (address is Inet4Address && !address.isLoopbackAddress) return address.hostAddress ?: continue
            }
        }
        return "127.0.0.1"
    }

    companion object {
        const val PORT = 8765
    }
}
