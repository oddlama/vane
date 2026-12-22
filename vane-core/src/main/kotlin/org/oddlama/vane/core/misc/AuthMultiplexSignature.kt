package org.oddlama.vane.core.misc

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Verifies that auth multiplex messages come from the proxy.
 *
 * Must match `AuthMultiplexSignature` in vane-proxy-core, which signs them.
 */
internal object AuthMultiplexSignature {
    /** Keeps signatures apart from other uses of the same secret, such as player info forwarding. */
    private val CONTEXT = "vane:auth_multiplex:v1\u0000".toByteArray()

    /** Bytes of an HMAC-SHA256. */
    private const val LENGTH = 32

    /** Returns the payload of [message], or null unless it ends with a valid signature under [secret]. */
    fun open(message: ByteArray, secret: ByteArray): ByteArray? {
        if (secret.isEmpty() || message.size < LENGTH) return null
        val payload = message.copyOf(message.size - LENGTH)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret, "HmacSHA256"))
        mac.update(CONTEXT)
        val signature = message.copyOfRange(message.size - LENGTH, message.size)
        return payload.takeIf { MessageDigest.isEqual(mac.doFinal(payload), signature) }
    }
}
