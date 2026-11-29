package app.celium.music.data

import app.celium.music.db.CeliumDatabase
import app.celium.music.sources.ytmusic.ArtistIdCache
import app.celium.music.sources.ytmusic.Languages
import app.celium.music.sources.ytmusic.MusicLanguage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Settings persisted in the `setting` table. */
class SettingsStore(private val db: CeliumDatabase, private val io: CoroutineDispatcher) {
    private val q get() = db.settingQueries

    suspend fun get(key: String): String? = withContext(io) { q.get(key).executeAsOneOrNull() }
    suspend fun put(key: String, value: String) = withContext(io) { q.put(key, value); Unit }

    suspend fun onboardingDone(): Boolean = get(ONBOARDING_DONE) == "true"
    suspend fun setOnboardingDone() = put(ONBOARDING_DONE, "true")

    /** Picked languages, or the region defaults when the user hasn't picked (or skipped). */
    suspend fun languages(region: String): List<MusicLanguage> =
        get(LANGUAGES)?.split(',')?.mapNotNull(Languages::byCode)?.ifEmpty { null } ?: Languages.defaultsFor(region)

    suspend fun setLanguages(codes: List<String>) = put(LANGUAGES, codes.joinToString(","))

    /** Artist name -> id cache for language mixes. */
    val artistIds: ArtistIdCache = object : ArtistIdCache {
        override suspend fun get(name: String) = this@SettingsStore.get("artist_id:${name.lowercase()}")
        override suspend fun put(name: String, id: String) = this@SettingsStore.put("artist_id:${name.lowercase()}", id)
    }

    private companion object {
        const val ONBOARDING_DONE = "onboarding_done"
        const val LANGUAGES = "languages"
    }
}
