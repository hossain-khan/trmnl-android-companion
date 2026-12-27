package us.trmnl.companion.core.security

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import us.trmnl.companion.core.model.PairingCredentials

/** In-memory credential storage for unit tests. */
class FakeCredentialStore(
    initial: PairingCredentials? = null,
) : CredentialStore {
    private val state = MutableStateFlow(initial)
    override val credentials: Flow<PairingCredentials?> = state.asStateFlow()

    override suspend fun save(credentials: PairingCredentials) {
        state.value = credentials
    }

    override suspend fun clear() {
        state.value = null
    }

    override suspend fun clearIfMatching(expected: PairingCredentials): Boolean {
        while (true) {
            val current = state.value ?: return false
            if (
                current.deviceId != expected.deviceId ||
                current.ingestToken != expected.ingestToken ||
                current.baseUrl != expected.baseUrl
            ) {
                return false
            }
            if (state.compareAndSet(current, null)) return true
        }
    }
}
