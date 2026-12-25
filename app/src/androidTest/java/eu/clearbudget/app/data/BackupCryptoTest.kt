package eu.clearbudget.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** On a device, because the key derivation of Android is the one that counts. */
@RunWith(AndroidJUnit4::class)
class BackupCryptoTest {
    private val password = "test-passwort"

    private fun lock(data: ByteArray, password: String = this.password): ByteArray =
        ByteArrayOutputStream().also { out -> BackupCrypto.encrypting(out, password).use { it.write(data) } }.toByteArray()

    private fun unlock(file: ByteArray, password: String = this.password): ByteArray =
        BackupCrypto.decrypting(file.inputStream(), password).use { it.readBytes() }

    private fun assertRefused(what: String, file: ByteArray) {
        val error = runCatching { unlock(file) }.exceptionOrNull()
        assertTrue("$what gave $error", error is IOException)
    }

    private val threeMiB = Random(1).nextBytes(3 * 1024 * 1024)

    @Test fun bigAndEmptyStreamsComeBack() {
        for (data in listOf(threeMiB + ByteArray(7) { 1 }, ByteArray(0))) {
            val file = lock(data)
            assertTrue(BackupCrypto.isEncrypted(file.copyOf(8)))
            assertArrayEquals(data, unlock(file))
        }
        assertFalse(BackupCrypto.isEncrypted("PK\u0003\u0004abcd".toByteArray()))
        assertFalse(BackupCrypto.isEncrypted(ByteArray(3)))
    }

    @Test fun aWrongPasswordIsSaidAtOnce() {
        val file = lock(threeMiB)
        val error = runCatching { BackupCrypto.decrypting(file.inputStream(), "anderes-passwort") }.exceptionOrNull()
        assertTrue("$error", error is WrongPasswordException)
    }

    @Test fun everyCutIsNoticed() {
        val file = lock(threeMiB)
        for (length in listOf(file.size - 1, 2 * 1024 * 1024, 28 + 1024 * 1024, 28, 20, 0)) assertRefused("Cut to $length", file.copyOf(length))
    }

    @Test fun aChangedByteIsNoticed() {
        val file = lock(threeMiB)
        // Mark, rounds, salt, header of the stream, middle, end.
        for (at in listOf(0, 8, 11, 15, 30, file.size / 2, file.size - 1)) {
            assertRefused("Byte $at", file.copyOf().also { it[at] = (it[at].toInt() xor 1).toByte() })
        }
    }

    @Test fun composedAndDecomposedUmlautsAreTheSame() {
        val data = byteArrayOf(1, 2, 3)
        assertArrayEquals(data, unlock(lock(data, "pass\u00fcwort"), "passu\u0308wort"))
    }

    @Test fun sameContentLooksDifferentEachTime() {
        val data = ByteArray(100)
        assertFalse(lock(data).contentEquals(lock(data)))
    }
}
