package com.anandgaur.healthfitnessai.data.crypto

import android.content.Context
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Supplies the SQLCipher passphrase for the shared encrypted Room database.
 *
 * A random 256-bit passphrase is generated once, then persisted inside
 * [EncryptedSharedPreferences] whose master key lives in the Android Keystore (AES-256-GCM,
 * hardware-backed where available). The raw passphrase therefore never touches disk in
 * plaintext, satisfying "key stored in Android Keystore (AES-256)".
 */
@Singleton
class DatabaseKeyProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val securePrefs by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    /** Returns the SQLCipher passphrase as bytes, generating and persisting it on first use. */
    @Synchronized
    fun getOrCreatePassphrase(): ByteArray {
        securePrefs.getString(KEY_PASSPHRASE, null)?.let {
            return Base64.decode(it, Base64.NO_WRAP)
        }
        val passphrase = ByteArray(KEY_SIZE_BYTES).also { SecureRandom().nextBytes(it) }
        securePrefs.edit()
            .putString(KEY_PASSPHRASE, Base64.encodeToString(passphrase, Base64.NO_WRAP))
            .apply()
        return passphrase
    }

    private companion object {
        const val PREFS_NAME = "vitalai_db_key"
        const val KEY_PASSPHRASE = "db_passphrase"
        const val KEY_SIZE_BYTES = 32 // 256-bit
    }
}
