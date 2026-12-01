package app.celium.music.account

/** Lower-case hex SHA-1 (SAPISIDHASH for the account lane). */
expect fun sha1Hex(text: String): String

expect fun sha256(bytes: ByteArray): ByteArray

/** Cryptographically secure random bytes (PKCE verifier, OAuth state). */
expect fun secureRandomBytes(count: Int): ByteArray

/**
 * Encrypted storage for credentials: the YouTube cookie and Spotify tokens (SPEC §8). Values never
 * go to the database, settings or logs. Android: AES-GCM with a key held in the Android Keystore.
 * Desktop: AES-GCM file in the app data folder, readable only by the current user.
 */
interface SecretStore {
    suspend fun get(key: String): String?
    suspend fun put(key: String, value: String)
    suspend fun remove(key: String)
}

/** In-memory store for tests and previews. */
class MemorySecretStore : SecretStore {
    private val map = mutableMapOf<String, String>()
    override suspend fun get(key: String) = map[key]
    override suspend fun put(key: String, value: String) { map[key] = value }
    override suspend fun remove(key: String) { map.remove(key) }
}
