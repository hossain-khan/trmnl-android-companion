package us.trmnl.companion.core.security

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import us.trmnl.companion.core.model.PairingCredentials
import java.io.InputStream
import java.io.OutputStream

/**
 * DataStore serializer for nullable [PairingCredentials], wrapped by Tink `AeadSerializer` at rest.
 */
internal object PairingCredentialsSerializer : Serializer<PairingCredentials?> {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    override val defaultValue: PairingCredentials? = null

    override suspend fun readFrom(input: InputStream): PairingCredentials? {
        val bytes = input.readBytes()
        if (bytes.isEmpty()) return null
        val text = bytes.decodeToString()
        if (text.isBlank()) return null
        return try {
            json.decodeFromString<PairingCredentials>(text)
        } catch (e: SerializationException) {
            throw CorruptionException("Unable to deserialize PairingCredentials", e)
        }
    }

    override suspend fun writeTo(
        t: PairingCredentials?,
        output: OutputStream,
    ) {
        if (t == null) {
            output.write(ByteArray(0))
        } else {
            val encoded = json.encodeToString(PairingCredentials.serializer(), t)
            output.write(encoded.encodeToByteArray())
        }
    }
}
