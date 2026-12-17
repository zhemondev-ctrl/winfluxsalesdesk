package space.trendflux.winflux.agent

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException

data class HttpResponse(val status: Int, val body: String)

// One HTTPS request. Throws IOException when the phone cannot reach the server.
fun interface Transport {
    @Throws(IOException::class)
    fun send(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse
}

class UrlTransport : Transport {
    override fun send(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
        val endpoint = try {
            URI(url)
        } catch (_: URISyntaxException) {
            throw IOException("Invalid endpoint")
        }
        if (endpoint.scheme != "https" || endpoint.host == null || endpoint.rawUserInfo != null)
            throw IOException("Expected a secure API endpoint")
        val connection = endpoint.toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 15_000
            connection.readTimeout = 45_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Cache-Control", "no-store")
            connection.setRequestProperty("Accept", "application/json")
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                val bytes = body.toByteArray(Charsets.UTF_8)
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            return HttpResponse(status, text)
        } finally {
            connection.disconnect()
        }
    }
}
