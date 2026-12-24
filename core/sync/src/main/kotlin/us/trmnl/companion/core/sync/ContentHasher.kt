package us.trmnl.companion.core.sync

import java.security.MessageDigest

/**
 * Computes lowercase hex SHA-256 digests used for payload deduplication before uploading.
 */
object ContentHasher {
    fun sha256Hex(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(content.encodeToByteArray())
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }
}
