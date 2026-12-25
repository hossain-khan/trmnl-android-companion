package us.trmnl.companion.core.security

import androidx.datastore.core.DataStore
import kotlinx.coroutines.flow.Flow
import us.trmnl.companion.core.model.PairingCredentials

/**
 * Encrypted credential storage for the paired TRMNL Companion device token.
 * Backed by Jetpack DataStore + Google Tink (`AeadSerializer`) with Android Keystore
 * master key and corruption recovery.
 */
interface CredentialStore {
    val credentials: Flow<PairingCredentials?>

    suspend fun save(credentials: PairingCredentials)

    suspend fun clear()

    /**
     * Atomically clears credentials only if the currently stored pairing still matches [expected].
     * Returns `true` if cleared, or `false` if credentials were already cleared or replaced.
     */
    suspend fun clearIfMatching(expected: PairingCredentials): Boolean
}

internal class DataStoreCredentialStore(
    private val dataStore: DataStore<PairingCredentials?>,
) : CredentialStore {
    override val credentials: Flow<PairingCredentials?> = dataStore.data

    override suspend fun save(credentials: PairingCredentials) {
        dataStore.updateData { credentials }
    }

    override suspend fun clear() {
        dataStore.updateData { null }
    }

    override suspend fun clearIfMatching(expected: PairingCredentials): Boolean {
        var cleared = false
        dataStore.updateData { current ->
            if (
                current != null &&
                current.deviceId == expected.deviceId &&
                current.ingestToken == expected.ingestToken &&
                current.baseUrl == expected.baseUrl
            ) {
                cleared = true
                null
            } else {
                cleared = false
                current
            }
        }
        return cleared
    }
}
