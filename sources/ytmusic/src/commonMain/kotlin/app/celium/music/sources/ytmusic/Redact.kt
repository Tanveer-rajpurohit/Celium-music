package app.celium.music.sources.ytmusic

/** Strips secrets from text before it reaches logs or crash reports (SPEC §8). */
object Redact {
    private val SECRET_QUERY_KEYS = setOf("sig", "signature", "lsig", "pot", "n", "key", "sparams", "lsparams")
    private val COOKIE_PAIR = Regex("""(?i)\b(SAPISID|__Secure-[\w-]+|SID|HSID|SSID|APISID|LOGIN_INFO)=[^;\s]+""")
    private val AUTH_HEADER = Regex("""(?i)(SAPISIDHASH|Bearer)\s+\S+""")

    /** Replaces the values of secret query parameters with "REDACTED". */
    fun url(url: String): String {
        val q = url.indexOf('?')
        if (q < 0) return url
        val params = url.substring(q + 1).split('&').joinToString("&") { part ->
            val key = part.substringBefore('=')
            if (key in SECRET_QUERY_KEYS && part.contains('=')) "$key=REDACTED" else part
        }
        return url.substring(0, q + 1) + params
    }

    /** Redacts cookies, auth headers and secret URL parameters anywhere in free text. */
    fun text(text: String): String {
        val noCookies = COOKIE_PAIR.replace(text) { "${it.groupValues[1]}=REDACTED" }
        val noAuth = AUTH_HEADER.replace(noCookies) { "${it.groupValues[1]} REDACTED" }
        return Regex("""https?://\S+""").replace(noAuth) { url(it.value) }
    }
}
