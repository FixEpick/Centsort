package com.centsort.app.data.family

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyCryptoTest {

    @Test
    fun `encrypt decrypt roundtrip`() {
        val plain = "family budget data".toByteArray()
        val encrypted = FamilyCrypto.encrypt("secret-password", plain)
        assertFalse(encrypted.contentEquals(plain))
        val decrypted = FamilyCrypto.decrypt("secret-password", encrypted)
        assertArrayEquals(plain, decrypted)
    }

    @Test(expected = Exception::class)
    fun `decrypt with wrong password fails`() {
        val encrypted = FamilyCrypto.encrypt("right", "data".toByteArray())
        FamilyCrypto.decrypt("wrong", encrypted)
    }

    @Test
    fun `hmac verifies handshake`() {
        val nonce = FamilyCrypto.randomNonce()
        val tag = FamilyCrypto.hmac("pw", nonce)
        val expected = FamilyCrypto.hmac("pw", nonce)
        assertTrue(FamilyCrypto.constantTimeEquals(tag, expected))
        val wrong = FamilyCrypto.hmac("other", nonce)
        assertFalse(FamilyCrypto.constantTimeEquals(tag, wrong))
    }

    @Test
    fun `constantTimeEquals handles different lengths`() {
        assertFalse(FamilyCrypto.constantTimeEquals(byteArrayOf(1), byteArrayOf(1, 2)))
        assertTrue(FamilyCrypto.constantTimeEquals(byteArrayOf(1, 2), byteArrayOf(1, 2)))
    }
}
