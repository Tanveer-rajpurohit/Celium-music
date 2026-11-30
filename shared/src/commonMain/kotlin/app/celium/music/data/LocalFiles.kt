package app.celium.music.data

/** Minimal file access for downloads (both platforms are JVM; implemented with java.io). */
expect object LocalFiles {
    fun mkdirs(dir: String)
    fun append(path: String, bytes: ByteArray)
    fun rename(from: String, to: String): Boolean
    fun delete(path: String)
    fun exists(path: String): Boolean
    fun size(path: String): Long
}
