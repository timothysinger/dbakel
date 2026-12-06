package de.cologne.navigator.core.network

import io.ktor.client.call.body
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpClientFactoryTest {

    @Serializable
    private data class Sample(val name: String)

    @Test
    fun `setzt Basis-URL und User-Agent und ignoriert unbekannte Felder`() = runTest {
        var requestedUrl = ""
        var userAgent: String? = null
        val engine = MockEngine { request ->
            requestedUrl = request.url.toString()
            userAgent = request.headers[HttpHeaders.UserAgent]
            respond(
                content = """{"name":"Köln Neumarkt","unbekannt":42}""",
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result: Sample = createTransitousClient(engine).get("api/v1/geocode").body()

        assertEquals("https://api.transitous.org/api/v1/geocode", requestedUrl)
        assertEquals(USER_AGENT, userAgent)
        // Transitous verlangt Name, Version und Kontakt
        assertTrue(userAgent!!.startsWith("CologneNavigator/${BuildConfig.APP_VERSION} "))
        assertTrue("@" in userAgent!!)
        assertEquals("Köln Neumarkt", result.name)
    }
}
