package space.trendflux.winflux.agent

import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class HttpTest {
    @Test fun emptyResponse() {
        assertEquals("", readBoundedUtf8(ByteArrayInputStream(byteArrayOf()), 8))
    }
    @Test fun exactLimitAndUtf8() {
        val value = "বাংলা"
        val bytes = value.toByteArray(Charsets.UTF_8)
        assertEquals(value, readBoundedUtf8(ByteArrayInputStream(bytes), bytes.size))
    }
    @Test(expected = IOException::class) fun oversizedResponseRejected() {
        readBoundedUtf8(ByteArrayInputStream(ByteArray(8193)), 8192)
    }
    @Test(expected = IllegalArgumentException::class) fun invalidLimitRejected() {
        readBoundedUtf8(ByteArrayInputStream(byteArrayOf()), 0)
    }
}
