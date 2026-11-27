package org.example.personalagent.platform

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.example.personalagent.platform.security.ApiKeyCipher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ApiKeyCipherTest {
    @Test
    fun roundTripKeepsPlainTextOutOfCipherText() {
        val cipher = ApiKeyCipher()
        val plain = "sk-test-123456"
        val encrypted = cipher.encrypt(plain)
        assertNotEquals(plain, encrypted)
        assertFalse(encrypted.contains(plain))
        assertEquals(plain, cipher.decrypt(encrypted))
    }

    @Test
    fun samePlainTextProducesDifferentCipherText() {
        val cipher = ApiKeyCipher()
        assertNotEquals(cipher.encrypt("sk-test"), cipher.encrypt("sk-test"))
    }

    @Test
    fun invalidPayloadIsRejected() {
        val cipher = ApiKeyCipher()
        assertThrows(IllegalArgumentException::class.java) {
            cipher.decrypt("not-a-valid-payload")
        }
    }
}