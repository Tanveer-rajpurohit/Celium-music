/*
 * Client definitions adapted from Echo Music (github.com/EchoMusicApp/Echo-Music),
 * innertube/models/YouTubeClient.kt, GPL-3.0. Changed: trimmed to the clients Celium uses,
 * split into account-lane and guest-lane lists.
 */
package app.celium.music.sources.ytmusic

/**
 * The ONLY place YouTube client names and versions live (CLAUDE.md). YouTube gates clients by
 * version on the server, so expect to update these every few weeks.
 */
data class YouTubeClient(
    val clientName: String,
    val clientVersion: String,
    /** Numeric id sent in the X-YouTube-Client-Name header. */
    val clientId: String,
    val userAgent: String,
    val osName: String? = null,
    val osVersion: String? = null,
    val deviceMake: String? = null,
    val deviceModel: String? = null,
    val androidSdkVersion: Int? = null,
)

object ClientConfig {
    const val ORIGIN = "https://music.youtube.com"
    const val API_BASE = "$ORIGIN/youtubei/v1/"
    const val SW_JS_DATA_URL = "$ORIGIN/sw.js_data"

    /** Browser user agent used for guest page fetches such as sw.js_data. */
    const val WEB_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

    /** Web client of music.youtube.com. Used for browse, search and account-lane calls. */
    val WEB_REMIX = YouTubeClient(
        clientName = "WEB_REMIX",
        clientVersion = "1.20260213.01.00",
        clientId = "67",
        userAgent = WEB_USER_AGENT,
    )

    /** Measured by Echo Music to serve whole files to guests. Needs a visitorData. */
    val VISIONOS = YouTubeClient(
        clientName = "VISIONOS",
        clientVersion = "0.1",
        clientId = "101",
        userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15",
        osName = "visionOS",
        osVersion = "1.3.21O771",
        deviceMake = "Apple",
        deviceModel = "RealityDevice14,1",
    )

    /** Current ANDROID_VR pin (matches yt-dlp / YouTube.js). Older versions are bot-gated. */
    val ANDROID_VR = YouTubeClient(
        clientName = "ANDROID_VR",
        clientVersion = "1.65.10",
        clientId = "28",
        userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
        osName = "Android",
        osVersion = "12L",
        deviceMake = "Oculus",
        deviceModel = "Quest 3",
        androidSdkVersion = 32,
    )

    val TVHTML5 = YouTubeClient(
        clientName = "TVHTML5",
        clientVersion = "7.20260213.00.00",
        clientId = "7",
        userAgent = "Mozilla/5.0(SMART-TV; Linux; Tizen 4.0.0.2) AppleWebkit/605.1.15 (KHTML, like Gecko) SamsungBrowser/9.2 TV Safari/605.1.15",
    )

    /** Serves only about a 1 MiB preview (~60 s). Last resort. */
    val IOS = YouTubeClient(
        clientName = "IOS",
        clientVersion = "21.03.1",
        clientId = "5",
        userAgent = "com.google.ios.youtube/21.03.1 (iPhone16,2; U; CPU iOS 18_2 like Mac OS X;)",
        osName = "iPhone",
        osVersion = "18.2.22C152",
        deviceMake = "Apple",
        deviceModel = "iPhone16,2",
    )

    /** Guest-lane stream clients, in the order the resolver tries them (SPEC §5). */
    val GUEST_STREAM_CLIENTS: List<YouTubeClient> = listOf(VISIONOS, ANDROID_VR, TVHTML5, IOS)

    /** A guest session is replaced after this long even if it still works. */
    const val GUEST_SESSION_MAX_AGE_MS: Long = 24L * 60 * 60 * 1000
}
