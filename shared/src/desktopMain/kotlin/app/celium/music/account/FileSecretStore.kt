package app.celium.music.account

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.Properties
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Desktop credentials: AES-GCM encrypted file in the app data folder, key in a separate file. Both
 * are restricted to the current user where the OS supports it. This keeps tokens out of the
 * database, settings and logs; it is not as strong as an OS keychain.
 */
class FileSecretStore(dir: File) : SecretStore {
    private val keyFile = File(dir, "secrets.key")
    private val dataFile = File(dir, "secrets.bin")
    private val lock = Mutex()

    private fun ownerOnly(f: File) {
        runCatching { Files.setPosixFilePermissions(f.toPath(), PosixFilePermissions.fromString("rw-------")) }
            .onFailure { f.setReadable(false, false); f.setReadable(true, true); f.setWritable(false, false); f.setWritable(true, true) }
    }

    private fun key(): SecretKeySpec {
        if (!keyFile.exists()) { keyFile.parentFile?.mkdirs(); keyFile.writeBytes(secureRandomBytes(32)); ownerOnly(keyFile) }
        return SecretKeySpec(keyFile.readBytes(), "AES")
    }

    private fun load(): Properties = Properties().apply {
        if (!dataFile.exists()) return@apply
        val raw = dataFile.readBytes()
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12)) }
        load(c.doFinal(raw, 12, raw.size - 12).inputStream())
    }

    private fun save(p: Properties) {
        val bytes = java.io.ByteArrayOutputStream().also { p.store(it, null) }.toByteArray()
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        dataFile.writeBytes(c.iv + c.doFinal(bytes))
        ownerOnly(dataFile)
    }

    override suspend fun get(key: String): String? = withContext(Dispatchers.IO) { lock.withLock { load().getProperty(key) } }
    override suspend fun put(key: String, value: String) = withContext(Dispatchers.IO) { lock.withLock { save(load().apply { setProperty(key, value) }) } }
    override suspend fun remove(key: String) = withContext(Dispatchers.IO) { lock.withLock { save(load().apply { remove(key) }) } }
}
