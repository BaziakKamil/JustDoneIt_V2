/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.security

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.GeneralSecurityException
import java.security.ProviderException
import javax.crypto.AEADBadTagException
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import pl.kamilbaziak.justdoneit.model.AuthTokens

class AndroidTokenStorageTest {

    private lateinit var tempDir: File

    @BeforeTest
    fun setUp() {
        tempDir = Files.createTempDirectory("jdi_token_storage_test").toFile()
    }

    @AfterTest
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun TestScope.newDataStore(name: String = "tokens.preferences_pb") =
        PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempDir, name) }
        )

    private class FakeTokenCipher(
        var failDecryptWith: Throwable? = null,
        var failEncryptOnceWith: Throwable? = null
    ) : TokenCipher {
        var resetCount = 0
        var lastEncryptAad: ByteArray? = null
        var lastDecryptAad: ByteArray? = null

        override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray {
            lastEncryptAad = associatedData.copyOf()
            val failure = failEncryptOnceWith
            if (failure != null) {
                failEncryptOnceWith = null
                throw failure
            }
            return plaintext.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        }

        override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray {
            lastDecryptAad = associatedData.copyOf()
            failDecryptWith?.let { throw it }
            return ciphertext.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        }

        override fun resetKeyset() {
            resetCount += 1
        }
    }

    @Test
    fun saveLoadAndClearRoundTripUsesExpectedAad() = runTest {
        val dataStore = newDataStore()
        val cipher = FakeTokenCipher()
        val storage = AndroidTokenStorage(
            dataStore = dataStore,
            cipher = cipher,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )
        val tokens = AuthTokens("access-123", "refresh-456", 900L)

        assertNull(storage.load())
        storage.save(tokens)
        assertContentEquals(AndroidTokenStorage.authTokensAad(), cipher.lastEncryptAad)

        val loaded = storage.load()
        assertEquals(tokens, loaded)
        assertContentEquals(AndroidTokenStorage.authTokensAad(), cipher.lastDecryptAad)
        assertEquals(0, cipher.resetCount)

        storage.clear()
        assertNull(storage.load())
    }

    @Test
    fun aeadBadTagAndProviderExceptionOnLoadWipeDataStoreAndResetKeyset() = runTest {
        val dataStore = newDataStore()
        val cipher = FakeTokenCipher()
        val storage = AndroidTokenStorage(
            dataStore = dataStore,
            cipher = cipher,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )
        storage.save(AuthTokens("at-1", "rt-1", 900L))

        cipher.failDecryptWith = AEADBadTagException("Key rotated / invalid tag")
        assertNull(storage.load())
        assertEquals(1, cipher.resetCount)

        cipher.failDecryptWith = null
        assertNull(storage.load())
        assertEquals(1, cipher.resetCount)

        storage.save(AuthTokens("at-2", "rt-2", 900L))
        cipher.failDecryptWith = ProviderException("Keystore invalidated")
        assertNull(storage.load())
        assertEquals(2, cipher.resetCount)
    }

    @Test
    fun corruptedBase64PayloadOnLoadWipesStorageAndResetsKeyset() = runTest {
        val dataStore = newDataStore()
        val cipher = FakeTokenCipher()
        val storage = AndroidTokenStorage(
            dataStore = dataStore,
            cipher = cipher,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("encrypted_auth_tokens_v1")] = "!!!not-valid-base64!!!"
        }

        assertNull(storage.load())
        assertEquals(1, cipher.resetCount)
        assertNull(storage.load())
    }

    @Test
    fun corruptedJsonPayloadAfterDecryptWipesStorageAndResetsKeyset() = runTest {
        val dataStore = newDataStore()
        val cipher = FakeTokenCipher()
        val storage = AndroidTokenStorage(
            dataStore = dataStore,
            cipher = cipher,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )
        val encryptedGarbage = cipher.encrypt(
            "{not-json".encodeToByteArray(),
            AndroidTokenStorage.authTokensAad()
        )
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("encrypted_auth_tokens_v1")] = Base64.encode(encryptedGarbage)
        }

        assertNull(storage.load())
        assertEquals(1, cipher.resetCount)
    }

    @Test
    fun keysetAndProviderFailuresOnSaveResetKeysetAndRetryOnce() = runTest {
        val dataStore = newDataStore()
        val cipher = FakeTokenCipher(failEncryptOnceWith = GeneralSecurityException("Broken keyset"))
        val storage = AndroidTokenStorage(
            dataStore = dataStore,
            cipher = cipher,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )
        val tokens = AuthTokens("at-recovered", "rt-recovered", 900L)

        storage.save(tokens)
        assertEquals(1, cipher.resetCount)
        val loaded = storage.load()
        assertNotNull(loaded)
        assertEquals(tokens, loaded)

        cipher.failEncryptOnceWith = ProviderException("TEE error")
        val second = AuthTokens("at-recovered-2", "rt-recovered-2", 900L)
        storage.save(second)
        assertEquals(2, cipher.resetCount)
        assertEquals(second, storage.load())
        assertTrue(cipher.resetCount == 2)
    }

    @Test
    fun transientIoExceptionOnLoadReturnsNullWithoutResettingKeyset() = runTest {
        val failingDataStore = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("Disk temporarily busy") }
            override suspend fun updateData(
                transform: suspend (t: Preferences) -> Preferences
            ): Preferences = error("Must not edit on transient IOException")
        }
        val cipher = FakeTokenCipher()
        val storage = AndroidTokenStorage(
            dataStore = failingDataStore,
            cipher = cipher,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )

        assertNull(storage.load())
        assertEquals(0, cipher.resetCount)
    }
}
