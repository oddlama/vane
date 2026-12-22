package org.oddlama.vane.proxycore.util

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Signs auth multiplex messages, so backends can tell them from forged ones.
 *
 * Must match `AuthMultiplexSignature` in vane-core, which verifies them.
 */
object AuthMultiplexSignature {
    /** Keeps signatures apart from other uses of the same secret, such as player info forwarding. */
    private val CONTEXT = "vane:auth_multiplex:v1\u0000".toByteArray()

    /** Returns [payload] followed by its HMAC-SHA256 under [secret], which must not be empty. */
    fun sign(payload: ByteArray, secret: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret, "HmacSHA256"))
        mac.update(CONTEXT)
        return payload + mac.doFinal(payload)
    }
}
