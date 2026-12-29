/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.di

import org.koin.core.module.Module
import org.koin.dsl.module
import pl.kamilbaziak.justdoneit.data.AttachmentsApi
import pl.kamilbaziak.justdoneit.data.AttachmentsRepository
import pl.kamilbaziak.justdoneit.data.DefaultAttachmentsRepository
import pl.kamilbaziak.justdoneit.data.DefaultMaterialsAndCommentsRepository
import pl.kamilbaziak.justdoneit.data.DefaultNotificationsRepository
import pl.kamilbaziak.justdoneit.data.DefaultProjectsRepository
import pl.kamilbaziak.justdoneit.data.DefaultUsersRepository
import pl.kamilbaziak.justdoneit.data.KtorAttachmentsApi
import pl.kamilbaziak.justdoneit.data.KtorMaterialsAndCommentsApi
import pl.kamilbaziak.justdoneit.data.KtorNotificationsApi
import pl.kamilbaziak.justdoneit.data.KtorProjectsApi
import pl.kamilbaziak.justdoneit.data.KtorUsersApi
import pl.kamilbaziak.justdoneit.data.MaterialsAndCommentsApi
import pl.kamilbaziak.justdoneit.data.MaterialsAndCommentsRepository
import pl.kamilbaziak.justdoneit.data.NotificationsApi
import pl.kamilbaziak.justdoneit.data.NotificationsRepository
import pl.kamilbaziak.justdoneit.data.ProjectsApi
import pl.kamilbaziak.justdoneit.data.ProjectsRepository
import pl.kamilbaziak.justdoneit.data.UsersApi
import pl.kamilbaziak.justdoneit.data.UsersRepository

/**
 * Provides all `/api/v1` Ktor API clients and domain repositories.
 */
val sharedDataModule: Module = module {
    single<ProjectsApi> { KtorProjectsApi(httpClient = get(), json = get()) }
    single<MaterialsAndCommentsApi> { KtorMaterialsAndCommentsApi(httpClient = get(), json = get()) }
    single<NotificationsApi> { KtorNotificationsApi(httpClient = get(), json = get()) }
    single<AttachmentsApi> { KtorAttachmentsApi(httpClient = get(), json = get()) }
    single<UsersApi> { KtorUsersApi(httpClient = get(), json = get()) }

    single<ProjectsRepository> { DefaultProjectsRepository(projectsApi = get()) }
    single<MaterialsAndCommentsRepository> { DefaultMaterialsAndCommentsRepository(api = get()) }
    single<NotificationsRepository> { DefaultNotificationsRepository(api = get()) }
    single<AttachmentsRepository> { DefaultAttachmentsRepository(api = get()) }
    single<UsersRepository> { DefaultUsersRepository(api = get()) }
}
