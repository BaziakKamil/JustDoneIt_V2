/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.di

import org.koin.core.module.Module
import org.koin.dsl.module
import pl.kamilbaziak.justdoneit.auth.SessionManager
import pl.kamilbaziak.justdoneit.domain.NotificationsStateHolder
import pl.kamilbaziak.justdoneit.domain.ProjectDetailsStateHolder
import pl.kamilbaziak.justdoneit.domain.ProjectsListStateHolder
import pl.kamilbaziak.justdoneit.domain.TeamStateHolder

/**
 * Provides shared UI-agnostic `StateFlow` state holders wired to repositories and [SessionManager].
 */
val sharedDomainModule: Module = module {
    factory {
        val sessionManager: SessionManager = get()
        ProjectsListStateHolder(
            projectsRepository = get(),
            currentUserProvider = { sessionManager.sessionState.value.authenticatedUserOrNull },
            sessionGenerationProvider = sessionManager::currentAppliedGeneration,
            onPasswordChangeRequired = sessionManager::onPasswordChangeRequired
        )
    }

    factory { (projectId: String) ->
        val sessionManager: SessionManager = get()
        ProjectDetailsStateHolder(
            projectId = projectId,
            projectsRepository = get(),
            materialsAndCommentsRepository = get(),
            attachmentsRepository = get(),
            idempotencyKeyGenerator = get(),
            currentUserProvider = { sessionManager.sessionState.value.authenticatedUserOrNull },
            sessionGenerationProvider = sessionManager::currentAppliedGeneration,
            onPasswordChangeRequired = sessionManager::onPasswordChangeRequired
        )
    }

    single {
        val sessionManager: SessionManager = get()
        NotificationsStateHolder(
            notificationsRepository = get(),
            sessionGenerationProvider = sessionManager::currentAppliedGeneration,
            onPasswordChangeRequired = sessionManager::onPasswordChangeRequired
        ).also { holder ->
            sessionManager.addOnSessionClearedListener { holder.reset() }
        }
    }

    single {
        val sessionManager: SessionManager = get()
        TeamStateHolder(
            usersRepository = get(),
            currentUserProvider = { sessionManager.sessionState.value.authenticatedUserOrNull },
            sessionGenerationProvider = sessionManager::currentAppliedGeneration,
            onPasswordChangeRequired = sessionManager::onPasswordChangeRequired
        ).also { holder ->
            sessionManager.addOnSessionClearedListener { holder.reset() }
        }
    }
}
