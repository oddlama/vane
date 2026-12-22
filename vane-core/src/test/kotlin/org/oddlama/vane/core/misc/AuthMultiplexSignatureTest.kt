package org.oddlama.vane.core.misc

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNull

class AuthMultiplexSignatureTest {
    private val secret = "secret".toByteArray()

    /** The same values are used in vane-proxy-core's test, so both sides stay compatible. */
    private val signed = "0102030267ed10c9eb358661a00fab4f3625fe12cc775dbceb6224bd6ba2a0619c6c05".hexToByteArray()

    @Test
    fun `opens messages signed by the proxy`() {
        assertContentEquals(byteArrayOf(1, 2, 3), AuthMultiplexSignature.open(signed, secret))
    }

    @Test
    fun `refuses changed, unsigned and foreign messages`() {
        for (i in signed.indices) {
            val changed = signed.copyOf().also { it[i] = (it[i] + 1).toByte() }
            assertNull(AuthMultiplexSignature.open(changed, secret))
        }
        assertNull(AuthMultiplexSignature.open(byteArrayOf(1, 2, 3), secret))
        assertNull(AuthMultiplexSignature.open(signed, "other".toByteArray()))
        assertNull(AuthMultiplexSignature.open(signed, ByteArray(0)))
    }
}
