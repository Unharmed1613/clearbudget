package eu.clearbudget.app.data

import com.google.crypto.tink.subtle.AesGcmHkdfStreaming
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** The password does not fit; damage at the very beginning of the file looks the same. */
class WrongPasswordException : IOException("Wrong password or damaged file")

/**
 * Encrypts a Backup with a password. The file begins with a mark, the number of PBKDF2 rounds and the salt;
 * then follows a stream of Tink, which notices every change and every cut (docs/adr/0006).
 */
object BackupCrypto {
    const val MIN_PASSWORD_LENGTH = 8

    private val mark = "CLRBUDG1".toByteArray(Charsets.US_ASCII)
    private const val ROUNDS = 600_000

    /** What a file may ask for: a changed number must neither weaken the key nor block the phone for minutes. */
    private val allowedRounds = 100_000..10_000_000
    private const val SALT_SIZE = 16
    private const val KEY_SIZE = 32
    private const val SEGMENT_SIZE = 1 shl 20

    /** [start] is at least the first 8 bytes of a file. */
    fun isEncrypted(start: ByteArray): Boolean = start.size >= mark.size && start.copyOf(mark.size).contentEquals(mark)

    /** Writes the head to [out] and returns the stream for the content; closing it closes [out]. */
    fun encrypting(out: OutputStream, password: String): OutputStream {
        val salt = ByteArray(SALT_SIZE).also(SecureRandom()::nextBytes)
        val head = ByteBuffer.allocate(mark.size + Int.SIZE_BYTES + SALT_SIZE).put(mark).putInt(ROUNDS).put(salt).array()
        out.write(head)
        return try {
            streaming(password, salt, ROUNDS).newEncryptingStream(out, head)
        } catch (e: GeneralSecurityException) {
            throw IOException(e)
        }
    }

    /**
     * The content of the encrypted [input]. Throws [WrongPasswordException] at once if the first block cannot be
     * read; later reads throw [IOException] if the file was changed or cut. Only a stream read to its end is complete.
     */
    fun decrypting(input: InputStream, password: String): InputStream {
        val head = ByteArray(mark.size + Int.SIZE_BYTES + SALT_SIZE)
        DataInputStream(input).readFully(head)
        if (!isEncrypted(head)) throw IOException("Not an encrypted backup")
        val rounds = ByteBuffer.wrap(head, mark.size, Int.SIZE_BYTES).int
        if (rounds !in allowedRounds) throw IOException("Damaged head")
        val content = try {
            BufferedInputStream(streaming(password, head.copyOfRange(head.size - SALT_SIZE, head.size), rounds).newDecryptingStream(input, head))
        } catch (e: GeneralSecurityException) {
            throw IOException(e)
        }
        content.mark(1)
        try {
            content.read()
        } catch (_: IOException) {
            throw WrongPasswordException()
        }
        content.reset()
        return content
    }

    private fun streaming(password: String, salt: ByteArray, rounds: Int): AesGcmHkdfStreaming {
        // The same letter can be typed as one character or as two, depending on the keyboard.
        val chars = Normalizer.normalize(password, Normalizer.Form.NFC).toCharArray()
        val spec = PBEKeySpec(chars, salt, rounds, KEY_SIZE * 8)
        val key = SecretKeyFactory.getInstance("PBKDF2withHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return AesGcmHkdfStreaming(key, "HmacSha256", KEY_SIZE, SEGMENT_SIZE, 0)
    }
}
