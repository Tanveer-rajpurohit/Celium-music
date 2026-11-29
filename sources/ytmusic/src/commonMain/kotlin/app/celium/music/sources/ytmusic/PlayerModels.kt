package app.celium.music.sources.ytmusic

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Only the fields of the InnerTube `player` response that Celium uses. */
@Serializable
data class PlayerResponse(
    val playabilityStatus: PlayabilityStatus? = null,
    val streamingData: StreamingData? = null,
    val videoDetails: VideoDetails? = null,
    val playerConfig: PlayerConfig? = null,
) {
    @Serializable
    data class PlayabilityStatus(val status: String? = null, val reason: String? = null)

    @Serializable
    data class StreamingData(
        val expiresInSeconds: String? = null,
        val adaptiveFormats: List<Format> = emptyList(),
    )

    @Serializable
    data class Format(
        val itag: Int,
        val url: String? = null,
        val mimeType: String = "",
        val bitrate: Int = 0,
        val contentLength: String? = null,
        val audioTrack: AudioTrack? = null,
    ) {
        val isAudio get() = mimeType.startsWith("audio/")
        val isOpus get() = mimeType.startsWith("audio/webm")
        /** False for dubbed or auto-translated tracks; true when there is only one track. */
        val isOriginal get() = audioTrack == null || audioTrack.audioIsDefault == true
    }

    @Serializable
    data class AudioTrack(val displayName: String? = null, val audioIsDefault: Boolean? = null)

    @Serializable
    data class VideoDetails(
        val videoId: String? = null,
        val title: String? = null,
        val author: String? = null,
        val lengthSeconds: String? = null,
    )

    @Serializable
    data class PlayerConfig(val audioConfig: AudioConfig? = null)

    @Serializable
    data class AudioConfig(val loudnessDb: Double? = null)
}

@Serializable
internal data class PlayerBody(
    val context: GuestContext,
    val videoId: String,
    val contentCheckOk: Boolean = true,
    val racyCheckOk: Boolean = true,
)

/**
 * Request context for the guest lane. It has no `user` block, so `onBehalfOfUser`
 * (the account id) cannot be sent from here.
 */
@Serializable
internal data class GuestContext(val client: Client) {
    @Serializable
    data class Client(
        val clientName: String,
        val clientVersion: String,
        val hl: String,
        val gl: String,
        val visitorData: String,
        val osName: String? = null,
        val osVersion: String? = null,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        @SerialName("androidSdkVersion") val androidSdkVersion: Int? = null,
    )
}

internal fun YouTubeClient.guestContext(visitorData: String, hl: String, gl: String) = GuestContext(
    GuestContext.Client(
        clientName = clientName,
        clientVersion = clientVersion,
        hl = hl,
        gl = gl,
        visitorData = visitorData,
        osName = osName,
        osVersion = osVersion,
        deviceMake = deviceMake,
        deviceModel = deviceModel,
        androidSdkVersion = androidSdkVersion,
    ),
)
