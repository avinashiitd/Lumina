package app.lumina.tv.data

import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

class AddonException(message: String) : Exception(message)

class AddonClient(
    cacheDir: File? = null,
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 32
                maxRequestsPerHost = 12
            },
        )
        .apply {
            if (cacheDir != null) {
                cache(Cache(File(cacheDir, "addon_http_cache"), 24L * 1024L * 1024L))
                addNetworkInterceptor(cacheRewriteInterceptor())
            }
        }
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build(),
) {
    fun newClientBuilder(): OkHttpClient.Builder = http.newBuilder()

    fun get(url: String, forceNetwork: Boolean = false): String {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json,text/plain,*/*")
            .header("User-Agent", USER_AGENT)
        if (forceNetwork) {
            builder.cacheControl(CacheControl.FORCE_NETWORK)
        }
        val request = builder.build()
        try {
            http.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw AddonException("The add-on returned HTTP ${response.code}.")
                }
                if (body.isBlank()) throw AddonException("The add-on returned an empty response.")
                if (body.length > MAX_BODY) throw AddonException("The add-on response was too large.")
                return body
            }
        } catch (error: AddonException) {
            throw error
        } catch (error: Exception) {
            throw AddonException(error.message?.takeIf { it.isNotBlank() } ?: "Couldn't reach the add-on.")
        }
    }

    companion object {
        const val USER_AGENT = "LuminaTV/1.0 (Android TV)"
        private const val MAX_BODY = 5_000_000

        private fun cacheRewriteInterceptor() = Interceptor { chain ->
            val request = chain.request()
            val response = chain.proceed(request)
            if (request.method != "GET" || !response.isSuccessful) return@Interceptor response
            val path = request.url.encodedPath
            val maxAgeSeconds = when {
                path.contains("/meta/") -> 3600
                path.contains("/catalog/") -> 900
                else -> return@Interceptor response
            }
            response.newBuilder()
                .removeHeader("Pragma")
                .removeHeader("Expires")
                .header("Cache-Control", "public, max-age=$maxAgeSeconds")
                .build()
        }
    }
}
