package space.trendflux.winflux.agent

import java.io.IOException
import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class HttpResponse(val status: Int, val body: String)

// One HTTPS request. Throws IOException when the phone cannot reach the server.
fun interface Transport {
    @Throws(IOException::class)
    fun send(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse
}

class UrlTransport : Transport {
    override fun send(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
        if (!url.startsWith("https://")) throw IOException("Only https is allowed")
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 15_000
            connection.readTimeout = 45_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { readBoundedUtf8(it) } ?: ""
            return HttpResponse(status, text)
        } finally {
            connection.disconnect()
        }
    }
}

/** Bound response memory even when a server omits or misstates Content-Length. */
internal fun readBoundedUtf8(input: InputStream, maxBytes: Int = 4 * 1024 * 1024): String {
    require(maxBytes > 0)
    val buffer = ByteArray(8192)
    val output = ByteArrayOutputStream(minOf(maxBytes, buffer.size))
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        if (count == 0) continue
        if (count > maxBytes - output.size()) throw IOException("Response exceeds size limit")
        output.write(buffer, 0, count)
    }
    return output.toString(Charsets.UTF_8.name())
}
