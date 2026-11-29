package app.celium.music.sources.ytmusic

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class VisitorDataTest {
    // Same shape as the real response: XSSI prefix, then nested arrays; visitorData starts with "Cg".
    private val visitor = "CgtGQUtFVklTSVRPUiiAgICABjIKCgJVUxIEGgAgOA%3D%3D"
    private val body = """)]}'
[[["yt.sw.adr",null,[[[]],"AIzaSyFAKEKEY",null,null,"","QUlxb01IWTF",
"$visitor"]],null]]"""

    @Test
    fun parsesVisitorData() = assertEquals(visitor, VisitorData.parse(body))

    @Test
    fun rejectsBodyWithoutVisitorData() {
        assertFailsWith<VisitorDataException> { VisitorData.parse(""")]}'
[[["x",null,["a","b"]]]]""") }
    }

    @Test
    fun rejectsGarbage() {
        assertFailsWith<VisitorDataException> { VisitorData.parse("<html>blocked</html>") }
    }

    @Test
    fun fetchUsesGuestClient() = runTest {
        val client = createGuestHttpClient(MockEngine { respond(body) })
        assertEquals(visitor, VisitorData.fetch(client))
    }

    @Test
    fun fetchReportsHttpErrors() = runTest {
        val client = createGuestHttpClient(MockEngine { respondError(HttpStatusCode.TooManyRequests) })
        assertFailsWith<VisitorDataException> { VisitorData.fetch(client) }
    }
}
