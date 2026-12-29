/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.security

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.google.crypto.tink.shaded.protobuf.InvalidProtocolBufferException
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import kotlin.io.encoding.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import pl.kamilbaziak.justdoneit.model.AuthTokens
import pl.kamilbaziak.justdoneit.network.DefaultApiJson

private val Context.authTokenDataStore: DataStore<Preferences> by preferencesDataStore(
    name = AndroidTokenStorage.DATASTORE_NAME,
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

interface TokenCipher {
    fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray
    fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray
    fun resetKeyset()
}

class TinkAndroidKeystoreTokenCipher(
    context: Context,
    private val keysetName: String = KEYSET_NAME,
    private val keysetPrefFile: String = KEYSET_PREF_FILE,
    private val keyAlias: String = MASTER_KEY_ALIAS
) : TokenCipher {

    private val appContext = context.applicationContext
    private val lock = Any()
    private var cachedAead: Aead? = null

    override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray =
        synchronized(lock) {
            getOrCreateAead().encrypt(plaintext, associatedData)
        }

    override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray =
        synchronized(lock) {
            getOrCreateAead().decrypt(ciphertext, associatedData)
        }

    override fun resetKeyset() {
        synchronized(lock) {
            cachedAead = null
            appContext.getSharedPreferences(keysetPrefFile, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit()
            try {
                val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                if (keyStore.containsAlias(keyAlias)) {
                    keyStore.deleteEntry(keyAlias)
                }
            } catch (_: GeneralSecurityException) {
                // Best effort: next AndroidKeysetManager initialization will regenerate cleanly.
            } catch (_: ProviderException) {
                // Best effort: avoid crashing during corrupted Keystore recovery.
            } catch (_: IOException) {
                // Best effort: avoid crashing during corrupted keyset recovery.
            }
        }
    }

    private fun getOrCreateAead(): Aead {
        cachedAead?.let { return it }
        AeadConfig.register()
        val keysetHandle = AndroidKeysetManager.Builder()
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withSharedPref(appContext, keysetName, keysetPrefFile)
            .withMasterKeyUri("$ANDROID_KEYSTORE_SCHEME$keyAlias")
            .build()
            .keysetHandle
        return keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java).also {
            cachedAead = it
        }
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val ANDROID_KEYSTORE_SCHEME = "android-keystore://"
        const val KEYSET_NAME = "justdoneit_auth_tokens_keyset"
        const val KEYSET_PREF_FILE = "justdoneit_auth_tokens_keyset_prefs"
        const val MASTER_KEY_ALIAS = "justdoneit_auth_tokens_master_key"
    }
}

class AndroidTokenStorage(
    private val dataStore: DataStore<Preferences>,
    private val cipher: TokenCipher,
    private val json: Json = DefaultApiJson,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : TokenStorage {

    private val mutex = Mutex()

    override suspend fun load(): AuthTokens? = withContext(ioDispatcher) {
        mutex.withLock {
            val encodedPayload = try {
                dataStore.data
                    .catch { throwable ->
                        when (throwable) {
                            is CorruptionException -> emit(emptyPreferences())
                            else -> throw throwable
                        }
                    }
                    .first()[TOKEN_PAYLOAD_KEY]
            } catch (e: CancellationException) {
                throw e
            } catch (_: CorruptionException) {
                wipeCorruptedState()
                return@withLock null
            } catch (_: IOException) {
                // Transient disk error: do not destroy a valid keyset or tokens.
                return@withLock null
            } ?: return@withLock null

            var plaintext: ByteArray? = null
            try {
                val ciphertext = Base64.decode(encodedPayload)
                plaintext = cipher.decrypt(ciphertext, AUTH_TOKENS_AAD)
                json.decodeFromString<AuthTokens>(plaintext.decodeToString())
            } catch (e: CancellationException) {
                throw e
            } catch (_: GeneralSecurityException) {
                wipeCorruptedState()
                null
            } catch (_: ProviderException) {
                wipeCorruptedState()
                null
            } catch (_: InvalidProtocolBufferException) {
                wipeCorruptedState()
                null
            } catch (_: IllegalArgumentException) {
                wipeCorruptedState()
                null
            } catch (_: SerializationException) {
                wipeCorruptedState()
                null
            } finally {
                plaintext?.fill(0)
            }
        }
    }

    override suspend fun save(tokens: AuthTokens): Unit = withContext(ioDispatcher) {
        mutex.withLock {
            val plaintext = json.encodeToString(tokens).encodeToByteArray()
            try {
                val ciphertext = try {
                    cipher.encrypt(plaintext, AUTH_TOKENS_AAD)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: GeneralSecurityException) {
                    wipeCorruptedState()
                    cipher.encrypt(plaintext, AUTH_TOKENS_AAD)
                } catch (_: ProviderException) {
                    wipeCorruptedState()
                    cipher.encrypt(plaintext, AUTH_TOKENS_AAD)
                } catch (_: InvalidProtocolBufferException) {
                    wipeCorruptedState()
                    cipher.encrypt(plaintext, AUTH_TOKENS_AAD)
                }
                val encoded = Base64.encode(ciphertext)
                dataStore.edit { preferences ->
                    preferences[TOKEN_PAYLOAD_KEY] = encoded
                }
            } finally {
                plaintext.fill(0)
            }
        }
    }

    override suspend fun clear(): Unit = withContext(ioDispatcher) {
        mutex.withLock {
            try {
                dataStore.edit { preferences ->
                    preferences.remove(TOKEN_PAYLOAD_KEY)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: CorruptionException) {
                wipeCorruptedState()
            }
        }
    }

    private suspend fun wipeCorruptedState() {
        try {
            dataStore.edit { preferences ->
                preferences.remove(TOKEN_PAYLOAD_KEY)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Proceed to reset keyset so the next login starts from a clean state.
        }
        cipher.resetKeyset()
    }

    companion object {
        const val DATASTORE_NAME = "justdoneit_auth_tokens"
        private val TOKEN_PAYLOAD_KEY = stringPreferencesKey("encrypted_auth_tokens_v1")
        private val AUTH_TOKENS_AAD: ByteArray = "justdoneit.auth.tokens.v1".encodeToByteArray()

        fun authTokensAad(): ByteArray = AUTH_TOKENS_AAD.copyOf()

        fun create(context: Context, json: Json = DefaultApiJson): AndroidTokenStorage {
            val appContext = context.applicationContext
            return AndroidTokenStorage(
                dataStore = appContext.authTokenDataStore,
                cipher = TinkAndroidKeystoreTokenCipher(appContext),
                json = json
            )
        }
    }
}
