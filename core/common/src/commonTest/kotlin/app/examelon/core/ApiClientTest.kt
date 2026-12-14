package app.examelon.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable

class ApiClientTest {
    private fun client(token: String? = "tok", handler: suspend io.ktor.client.engine.mock.MockRequestHandleScope.(io.ktor.client.request.HttpRequestData) -> io.ktor.client.request.HttpResponseData): Pair<ApiClient, MutableList<io.ktor.client.request.HttpRequestData>> {
        val seen = mutableListOf<io.ktor.client.request.HttpRequestData>()
        val http = HttpClient(MockEngine { request -> seen += request; handler(request) }) { install(ContentNegotiation) { json(ApiJson) } }
        return ApiClient("https://api.test", { token }, http) to seen
    }

    @Test
    fun addsTheTokenInOnePlaceAndBuildsTheUrlFromTheBase() = runTest {
        val (api, seen) = client { respond("ok") }
        assertEquals("ok", api.get("/v1/x").bodyAsText())
        assertEquals("https://api.test/v1/x", seen.single().url.toString())
        assertEquals("Bearer tok", seen.single().headers[HttpHeaders.Authorization])
        assertEquals(HttpMethod.Get, seen.single().method)
    }

    @Test
    fun theCallersBodyHeadersAndQueryReachTheServer() = runTest {
        val (api, seen) = client { respond("ok") }
        val wav = ByteArray(2000) { it.toByte() }
        api.post("/v1/attempt") {
            contentType(io.ktor.http.ContentType.parse("audio/wav"))
            setBody(wav)
        }
        val sent = seen.single()
        assertEquals("audio/wav", sent.body.contentType.toString())
        assertEquals(2000L, sent.body.contentLength)
        assertEquals("Bearer tok", sent.headers[HttpHeaders.Authorization])

        api.get("/v1/tests") { parameter("exam", "ielts"); parameter("exam", "toefl") }
        assertEquals(listOf("ielts", "toefl"), seen.last().url.parameters.getAll("exam"))
    }

    @Test
    fun theStatusIsKeptSoARejectedSignInCanBeTold() = runTest {
        val (unauthorized, _) = client { respondError(HttpStatusCode.Unauthorized) }
        val e = assertFailsWith<ApiException> { unauthorized.get("/v1/me/profile") }
        assertEquals(401, e.status)
        assertEquals(true, e.sessionEnded)
        val (broken, _) = client { respondError(HttpStatusCode.InternalServerError) }
        assertEquals(false, assertFailsWith<ApiException> { broken.get("/v1/me/profile") }.sessionEnded)
    }

    @Test
    fun thePlansLimitsAreToldApartFromFailures() = runTest {
        for ((status, limit) in listOf(403 to true, 429 to true, 401 to false, 500 to false, 404 to false)) {
            val (api, _) = client { respondError(HttpStatusCode.fromValue(status)) }
            assertEquals(limit, assertFailsWith<ApiException> { api.post("/v1/placement/start") }.planLimit, "status $status")
        }
    }

    @Serializable
    private class Thing(val name: String, val count: Int)

    @Test
    fun anAnswerTheAppCannotReadIsAnApiExceptionNotACrashOrAnEndlessWait() = runTest {
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        // a field the app needs is missing, the text is not JSON, and the reply is cut off
        for (body in listOf("""{"name":"x"}""", "<html>not json</html>", """{"name":"x","cou""")) {
            val (api, _) = client { respond(body, HttpStatusCode.OK, json) }
            val e = assertFailsWith<ApiException> { api.get("/v1/thing").read<Thing>() }
            assertEquals(UNREADABLE_ANSWER, e.message)
        }
        val (ok, _) = client { respond("""{"name":"x","count":2,"extra":true}""", HttpStatusCode.OK, json) }
        assertEquals(2, ok.get("/v1/thing").read<Thing>().count, "a field the app does not know is ignored")
    }

    @Test
    fun publicCallsCarryNoToken() = runTest {
        val (api, seen) = client { respond("ok") }
        api.get("/v1/public", auth = false)
        assertNull(seen.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun withoutASessionASignedInCallFailsBeforeTheNetwork() = runTest {
        val (api, seen) = client(token = null) { respond("ok") }
        val e = assertFailsWith<ApiException> { api.post("/v1/x") }
        assertEquals("Your session has expired. Sign in again.", e.message)
        assertEquals(0, seen.size)
    }

    @Test
    fun theServersMessageIsWhatTheLearnerSees() = runTest {
        val (api, _) = client {
            respond("""{"error":"Unknown test"}""", HttpStatusCode.NotFound, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        assertEquals("Unknown test", assertFailsWith<ApiException> { api.get("/v1/x") }.message)
    }

    @Test
    fun anErrorWithoutAMessageStillSaysWhatHappened() = runTest {
        val (api, _) = client { respondError(HttpStatusCode.BadGateway) }
        assertEquals("Something went wrong (502). Try again.", assertFailsWith<ApiException> { api.get("/v1/x") }.message)
    }

    @Test
    fun anUnreachableServerIsReportedInPlainWords() = runTest {
        val (api, _) = client { throw RuntimeException("boom") }
        assertEquals("Can't reach the Examelon server. Check your connection and try again.", assertFailsWith<ApiException> { api.get("/v1/x") }.message)
    }
}
