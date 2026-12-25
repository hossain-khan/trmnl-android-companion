package us.trmnl.companion.core.security

import android.content.Context
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import androidx.datastore.tink.AeadSerializer
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import us.trmnl.companion.core.di.ApplicationContext
import java.security.GeneralSecurityException

/**
 * Metro bindings providing a Tink AES-256-GCM encrypted DataStore-backed [CredentialStore].
 */
@ContributesTo(AppScope::class)
@BindingContainer
object SecurityModule {
    private const val KEYSET_NAME = "trmnl_companion_keyset"
    private const val KEYSET_PREF_FILE = "trmnl_companion_tink_prefs"
    private const val MASTER_KEY_URI = "android-keystore://trmnl_companion_master_key"
    private const val CREDENTIALS_FILE_NAME = "companion_credentials.enc"
    private val ASSOCIATED_DATA = "us.trmnl.companion.credentials.v1".encodeToByteArray()

    @Provides
    @SingleIn(AppScope::class)
    fun provideCredentialStore(
        @ApplicationContext context: Context,
    ): CredentialStore {
        AeadConfig.register()
        val keysetHandle = buildKeysetHandleWithRecovery(context)
        val aead = keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
        val dataStore =
            DataStoreFactory.create(
                serializer =
                    AeadSerializer(
                        aead = aead,
                        wrappedSerializer = PairingCredentialsSerializer,
                        associatedData = ASSOCIATED_DATA,
                    ),
                corruptionHandler = ReplaceFileCorruptionHandler { null },
                produceFile = { context.dataStoreFile(CREDENTIALS_FILE_NAME) },
            )
        return DataStoreCredentialStore(dataStore)
    }

    /**
     * Builds the Tink Android Keystore-backed keyset, recovering cleanly to an unpaired state
     * if the Keystore master key was invalidated or wiped while the keyset prefs file remained.
     */
    private fun buildKeysetHandleWithRecovery(context: Context) =
        try {
            buildKeysetHandle(context)
        } catch (_: GeneralSecurityException) {
            context.deleteSharedPreferences(KEYSET_PREF_FILE)
            context.dataStoreFile(CREDENTIALS_FILE_NAME).delete()
            buildKeysetHandle(context)
        }

    private fun buildKeysetHandle(context: Context) =
        AndroidKeysetManager
            .Builder()
            .withSharedPref(context, KEYSET_NAME, KEYSET_PREF_FILE)
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()
            .keysetHandle
}
