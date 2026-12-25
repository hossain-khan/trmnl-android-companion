package us.trmnl.companion.core.security

import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.tink.AeadSerializer
import com.google.common.truth.Truth.assertThat
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.PairingCredentials

class DataStoreCredentialStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var aead: Aead

    @Before
    fun setUp() {
        AeadConfig.register()
        aead =
            KeysetHandle
                .generateNew(KeyTemplates.get("AES256_GCM"))
                .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    @Test
    fun `saves encrypts reads and clears credentials`() =
        runTest {
            val file = tempFolder.newFile("credentials.enc").apply { delete() }
            val dataStore =
                DataStoreFactory.create(
                    serializer = AeadSerializer(aead, PairingCredentialsSerializer),
                    corruptionHandler = ReplaceFileCorruptionHandler { null },
                    scope = backgroundScope,
                    produceFile = { file },
                )
            val store = DataStoreCredentialStore(dataStore)

            assertThat(store.credentials.first()).isNull()

            val expected =
                PairingCredentials(
                    deviceId = "dev-123",
                    ingestToken = "tc_live_secret_token",
                    baseUrl = CompanionDefaults.DEFAULT_BASE_URL,
                    pairedAtEpochMs = 1_700_000_000_000L,
                )
            store.save(expected)

            assertThat(store.credentials.first()).isEqualTo(expected)
            // Verify ciphertext on disk does not contain plaintext token
            assertThat(file.readBytes().decodeToString()).doesNotContain("tc_live_secret_token")

            store.clear()
            assertThat(store.credentials.first()).isNull()
        }

    @Test
    fun `recovers cleanly to null when encrypted file is corrupted`() =
        runTest {
            val file = tempFolder.newFile("corrupted.enc")
            file.writeBytes("not-valid-tink-ciphertext".encodeToByteArray())

            val dataStore =
                DataStoreFactory.create(
                    serializer = AeadSerializer(aead, PairingCredentialsSerializer),
                    corruptionHandler = ReplaceFileCorruptionHandler { null },
                    scope = backgroundScope,
                    produceFile = { file },
                )
            val store = DataStoreCredentialStore(dataStore)

            assertThat(store.credentials.first()).isNull()
        }

    @Test
    fun `clearIfMatching clears only when active pairing matches expected`() =
        runTest {
            val file = tempFolder.newFile("matching.enc").apply { delete() }
            val dataStore =
                DataStoreFactory.create(
                    serializer = AeadSerializer(aead, PairingCredentialsSerializer),
                    corruptionHandler = ReplaceFileCorruptionHandler { null },
                    scope = backgroundScope,
                    produceFile = { file },
                )
            val store = DataStoreCredentialStore(dataStore)
            val oldPairing =
                PairingCredentials(
                    deviceId = "dev-old",
                    ingestToken = "tc_live_old",
                    baseUrl = CompanionDefaults.DEFAULT_BASE_URL,
                    pairedAtEpochMs = 1_000L,
                )
            val newPairing =
                PairingCredentials(
                    deviceId = "dev-new",
                    ingestToken = "tc_live_new",
                    baseUrl = CompanionDefaults.DEFAULT_BASE_URL,
                    pairedAtEpochMs = 2_000L,
                )

            store.save(newPairing)
            assertThat(store.clearIfMatching(oldPairing)).isFalse()
            assertThat(store.credentials.first()).isEqualTo(newPairing)

            assertThat(store.clearIfMatching(newPairing)).isTrue()
            assertThat(store.credentials.first()).isNull()
        }
}
