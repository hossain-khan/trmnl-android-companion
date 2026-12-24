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
}
