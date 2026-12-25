package com.aurum.wealth.engine

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Passphrase encryption for backup files: PBKDF2 key, AES-GCM, so tampering is detected. */
object BackupCrypto {
    private val magic = "AURUM1".toByteArray()

    private fun key(passphrase: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase, salt, 210_000, 256)
        return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    }

    fun encrypt(plain: ByteArray, passphrase: CharArray): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(passphrase, salt), GCMParameterSpec(128, iv))
        return magic + salt + iv + cipher.doFinal(plain)
    }

    /** Throws if the file is not an Aurum backup, the passphrase is wrong, or the file was altered. */
    fun decrypt(data: ByteArray, passphrase: CharArray): ByteArray {
        require(data.size > 34 && data.copyOfRange(0, 6).contentEquals(magic)) { "Not an Aurum backup" }
        val salt = data.copyOfRange(6, 22)
        val iv = data.copyOfRange(22, 34)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(passphrase, salt), GCMParameterSpec(128, iv))
        return cipher.doFinal(data.copyOfRange(34, data.size))
    }
}
