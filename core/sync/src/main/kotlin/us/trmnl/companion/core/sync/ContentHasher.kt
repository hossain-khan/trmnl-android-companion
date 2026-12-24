package us.trmnl.companion.core.sync

import java.security.MessageDigest

object ContentHasher {
    fun sha256Hex(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(content.encodeToByteArray())
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }
}
