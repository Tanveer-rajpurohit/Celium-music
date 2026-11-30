package app.celium.music.data

import java.io.File
import java.io.FileOutputStream

actual object LocalFiles {
    actual fun mkdirs(dir: String) { File(dir).mkdirs() }
    actual fun append(path: String, bytes: ByteArray) { FileOutputStream(path, true).use { it.write(bytes) } }
    actual fun rename(from: String, to: String): Boolean = File(from).renameTo(File(to))
    actual fun delete(path: String) { File(path).delete() }
    actual fun exists(path: String): Boolean = File(path).exists()
    actual fun size(path: String): Long = File(path).length()
}
