/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.di

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import org.koin.dsl.onClose
import pl.kamilbaziak.justdoneit.auth.SessionManager
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentImageLoaderHolder
import pl.kamilbaziak.justdoneit.ui.platform.PlatformFileBridge
import pl.kamilbaziak.justdoneit.ui.platform.UnsupportedPlatformFileBridge
import pl.kamilbaziak.justdoneit.ui.viewmodel.ProjectDetailViewModel

/**
 * Provides project-detail media/file collaborators and [ProjectDetailViewModel].
 * Both attachment disk caches and Coil 3 in-memory image caches are cleared automatically
 * whenever the user logs out or the session is invalidated.
 */
fun projectDetailUiModule(
    platformFileBridge: PlatformFileBridge? = null
): Module = module {
    single<PlatformFileBridge>(createdAtStart = true) {
        val sessionManager: SessionManager = get()
        (platformFileBridge ?: UnsupportedPlatformFileBridge).also { bridge ->
            sessionManager.addOnSessionClearedListener { bridge.clearCachedAttachments() }
        }
    }

    single<AttachmentImageLoaderHolder> {
        val sessionManager: SessionManager = get()
        AttachmentImageLoaderHolder(baseHttpClient = get()).also { holder ->
            sessionManager.addOnSessionClearedListener { holder.clearCache() }
        }
    } onClose { holder ->
        holder?.close()
    }

    viewModel { (projectId: String) ->
        ProjectDetailViewModel(
            stateHolder = get { parametersOf(projectId) },
            teamStateHolder = get(),
            platformFileBridge = get(),
            apiClientConfig = get()
        )
    }
}
