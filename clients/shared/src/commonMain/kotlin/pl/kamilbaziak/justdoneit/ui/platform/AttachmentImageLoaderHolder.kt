/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.runtime.staticCompositionLocalOf
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.annotation.ExperimentalCoilApi
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import io.ktor.client.HttpClient
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.accept
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * Owns a dedicated Ktor client configured with `Accept: any` (`ContentType.Any`, avoiding
 * `406 Not Acceptable` from Spring Boot binary attachment endpoints while sharing the
 * authenticated engine and Bearer refresh `Mutex`) and lazily builds a memory-only Coil 3
 * [ImageLoader].
 *
 * Disk cache is explicitly disabled so private construction photos are never stored in
 * plaintext on disk; memory cache is wiped on logout / session invalidation.
 */
@OptIn(ExperimentalAtomicApi::class, ExperimentalCoilApi::class)
class AttachmentImageLoaderHolder(
    baseHttpClient: HttpClient
) : AutoCloseable {

    val mediaHttpClient: HttpClient = baseHttpClient.config {
        defaultRequest {
            headers.remove(HttpHeaders.Accept)
            accept(ContentType.Any)
        }
    }

    private val imageLoaderRef = AtomicReference<ImageLoader?>(null)

    fun getOrCreate(platformContext: PlatformContext): ImageLoader {
        imageLoaderRef.load()?.let { return it }
        val candidate = ImageLoader.Builder(platformContext)
            .components {
                add(KtorNetworkFetcherFactory(mediaHttpClient))
            }
            .diskCache(null)
            .crossfade(true)
            .build()
        return if (imageLoaderRef.compareAndSet(expectedValue = null, newValue = candidate)) {
            candidate
        } else {
            candidate.shutdown()
            imageLoaderRef.load() ?: candidate
        }
    }

    fun clearCache() {
        imageLoaderRef.load()?.memoryCache?.clear()
    }

    override fun close() {
        val existing = imageLoaderRef.exchange(null)
        existing?.memoryCache?.clear()
        existing?.shutdown()
        mediaHttpClient.close()
    }
}

val LocalAttachmentImageLoader = staticCompositionLocalOf<ImageLoader?> { null }
