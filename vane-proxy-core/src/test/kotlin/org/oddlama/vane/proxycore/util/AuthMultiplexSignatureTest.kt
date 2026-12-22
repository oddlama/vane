package org.oddlama.vane.proxycore.util

import kotlin.test.Test
import kotlin.test.assertEquals

class AuthMultiplexSignatureTest {
    /** The same values are used in vane-core's test, so both sides stay compatible. */
    @Test
    fun `appends the signature backends expect`() {
        val signed = AuthMultiplexSignature.sign(byteArrayOf(1, 2, 3), "secret".toByteArray())
        assertEquals("0102030267ed10c9eb358661a00fab4f3625fe12cc775dbceb6224bd6ba2a0619c6c05", signed.toHexString())
    }
}
