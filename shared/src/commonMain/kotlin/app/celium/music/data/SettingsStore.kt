package app.celium.music.data

import app.celium.music.db.CeliumDatabase
import app.celium.music.sources.ytmusic.ArtistIdCache
import app.celium.music.sources.ytmusic.Languages
import app.celium.music.sources.ytmusic.MusicLanguage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Stream quality choice (F102). [maxKbps] caps the audio bitrate. */
enum class AudioQuality(val label: String, val maxKbps: Int) {
    High("High (best available)", Int.MAX_VALUE),
    Normal("Normal (about 128 kbps)", 135),
    Low("Data saver (about 64 kbps)", 72),
}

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

    /** Favourite artists picked in onboarding / Settings (names), used for "Made for you". */
    suspend fun favouriteArtists(): List<String> = get(FAV_ARTISTS)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
    suspend fun setFavouriteArtists(names: List<String>) = put(FAV_ARTISTS, names.joinToString("\n"))

    /** Recent searches, newest first, max 10 (F037). */
    suspend fun recentSearches(): List<String> = get(RECENT)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
    suspend fun addRecentSearch(q: String) = put(RECENT, (listOf(q) + recentSearches().filterNot { it.equals(q, true) }).take(10).joinToString("\n"))
    suspend fun removeRecentSearch(q: String) = put(RECENT, recentSearches().filterNot { it == q }.joinToString("\n"))
    suspend fun clearRecentSearches() = put(RECENT, "")

    /** Songs and artists the user said "Not interested" to (F086); never recommended again. */
    suspend fun notInterested(): Set<String> = get(NOT_INTERESTED)?.split('\n')?.filter { it.isNotBlank() }?.toSet().orEmpty()
    suspend fun addNotInterested(key: String) = put(NOT_INTERESTED, (notInterested() + key).joinToString("\n"))
    suspend fun clearNotInterested() = put(NOT_INTERESTED, "")

    suspend fun speed(): Float = get(SPEED)?.toFloatOrNull()?.coerceIn(0.5f, 2f) ?: 1f
    suspend fun setSpeed(v: Float) = put(SPEED, v.toString())
    suspend fun skipSilence(): Boolean = get(SKIP_SILENCE) == "true"
    suspend fun setSkipSilence(on: Boolean) = put(SKIP_SILENCE, on.toString())

    /** ListenBrainz user token (secret; never logged), or null. */
    suspend fun listenBrainzToken(): String? = get(LB_TOKEN)?.takeIf { it.isNotBlank() }
    suspend fun setListenBrainzToken(t: String?) = put(LB_TOKEN, t.orEmpty())
    suspend fun listenBrainzUser(): String? = get(LB_USER)?.takeIf { it.isNotBlank() }
    suspend fun setListenBrainzUser(u: String?) = put(LB_USER, u.orEmpty())

    suspend fun fadeMs(): Long = get(FADE)?.toLongOrNull() ?: 0L
    suspend fun setFadeMs(v: Long) = put(FADE, v.toString())

    /** Equaliser preset index, or null = off. */
    suspend fun equalizer(): Int? = get(EQ)?.toIntOrNull()
    suspend fun setEqualizer(preset: Int?) = put(EQ, preset?.toString().orEmpty())
    suspend fun bassBoost(): Int = get(BASS)?.toIntOrNull() ?: 0
    suspend fun setBassBoost(v: Int) = put(BASS, v.toString())

    suspend fun regionOverride(): String? = get(REGION)
    suspend fun setRegion(code: String?) = put(REGION, code.orEmpty())

    suspend fun quality(metered: Boolean): AudioQuality =
        get(if (metered) QUALITY_MOBILE else QUALITY_WIFI)?.let { runCatching { AudioQuality.valueOf(it) }.getOrNull() }
            ?: if (metered) AudioQuality.Normal else AudioQuality.High
    suspend fun setQuality(metered: Boolean, q: AudioQuality) = put(if (metered) QUALITY_MOBILE else QUALITY_WIFI, q.name)

    suspend fun normalize(): Boolean = get(NORMALIZE) != "false"
    suspend fun setNormalize(on: Boolean) = put(NORMALIZE, on.toString())

    suspend fun autoplay(): Boolean = get(AUTOPLAY) != "false"
    suspend fun setAutoplay(on: Boolean) = put(AUTOPLAY, on.toString())

    /** Artist name -> id cache for language mixes. */
    val artistIds: ArtistIdCache = object : ArtistIdCache {
        override suspend fun get(name: String) = this@SettingsStore.get("artist_id:${name.lowercase()}")
        override suspend fun put(name: String, id: String) = this@SettingsStore.put("artist_id:${name.lowercase()}", id)
    }

    private companion object {
        const val ONBOARDING_DONE = "onboarding_done"
        const val LANGUAGES = "languages"
        const val REGION = "region"
        const val RECENT = "recent_searches"
        const val FAV_ARTISTS = "favourite_artists"
        const val QUALITY_WIFI = "quality_wifi"
        const val QUALITY_MOBILE = "quality_mobile"
        const val NORMALIZE = "normalize"
        const val AUTOPLAY = "autoplay"
        const val NOT_INTERESTED = "not_interested"
        const val SPEED = "speed"
        const val SKIP_SILENCE = "skip_silence"
        const val EQ = "equalizer"
        const val FADE = "fade_ms"
        const val LB_TOKEN = "listenbrainz_token"
        const val LB_USER = "listenbrainz_user"
        const val BASS = "bass_boost"
    }
}
