package pl.kamilbaziak.justdoneit.network

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.js.Js

actual fun createPlatformHttpClientEngineFactory(): HttpClientEngineFactory<*> = Js
