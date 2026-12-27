package pl.kamilbaziak.justdoneit.network

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.okhttp.OkHttp

actual fun createPlatformHttpClientEngineFactory(): HttpClientEngineFactory<*> = OkHttp
