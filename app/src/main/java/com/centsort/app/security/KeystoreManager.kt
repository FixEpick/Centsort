package com.centsort.app.security

interface KeystoreManager {
    fun getOrCreateDbKey(): ByteArray
}
