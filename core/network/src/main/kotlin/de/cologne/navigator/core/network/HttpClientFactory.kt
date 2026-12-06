package de.cologne.navigator.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/** Basis-Adresse des Transitous-API. */
const val TRANSITOUS_BASE_URL = "https://api.transitous.org/"

/** Kontakt für Betreiber der genutzten Dienste (Nutzungsbedingungen von Transitous). */
const val CONTACT = "https://github.com/timothysinger/cologne-navigator; timsinger@gmx.net"

/** Kennung, mit der sich die App bei Diensten meldet: Name, Version und Kontakt. */
val USER_AGENT = "CologneNavigator/${BuildConfig.APP_VERSION} (Android; +$CONTACT)"

internal val NetworkJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

/** Erstellt den gemeinsamen HTTP-Client für Transitous. */
fun createTransitousClient(engine: HttpClientEngine): HttpClient = HttpClient(engine) {
    expectSuccess = true
    install(ContentNegotiation) { json(NetworkJson) }
    install(HttpTimeout) {
        connectTimeoutMillis = 10_000
        requestTimeoutMillis = 20_000
    }
    defaultRequest {
        url(TRANSITOUS_BASE_URL)
        header(HttpHeaders.UserAgent, USER_AGENT)
    }
}
