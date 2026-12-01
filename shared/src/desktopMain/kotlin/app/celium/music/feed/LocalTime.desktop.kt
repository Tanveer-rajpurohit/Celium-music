package app.celium.music.feed

actual fun localHourOf(epochMs: Long): Int =
    java.time.Instant.ofEpochMilli(epochMs).atZone(java.time.ZoneId.systemDefault()).hour
