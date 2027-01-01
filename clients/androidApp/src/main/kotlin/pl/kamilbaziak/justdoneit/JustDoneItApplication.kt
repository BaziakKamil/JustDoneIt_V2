/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit

import android.app.Application
import android.util.Log
import java.net.URI
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import org.koin.core.logger.Level
import pl.kamilbaziak.justdoneit.di.sharedKmpModules
import pl.kamilbaziak.justdoneit.files.AndroidPlatformFileBridge
import pl.kamilbaziak.justdoneit.network.ApiClientConfig
import pl.kamilbaziak.justdoneit.security.AndroidCompanySlugStorage
import pl.kamilbaziak.justdoneit.security.AndroidTokenStorage
import pl.kamilbaziak.justdoneit.theme.AndroidThemePreferenceStorage
import pl.kamilbaziak.justdoneit.ui.di.projectDetailUiModule
import pl.kamilbaziak.justdoneit.ui.di.sharedUiModule
import pl.kamilbaziak.justdoneit.ui.platform.AndroidTestTagsConfig

class JustDoneItApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AndroidTestTagsConfig.enabled = BuildConfig.DEBUG
        val tokenStorage = AndroidTokenStorage.create(this)
        val themePreferenceStorage = AndroidThemePreferenceStorage.create(this)
        val companySlugStorage = AndroidCompanySlugStorage.create(this)
        val platformFileBridge = AndroidPlatformFileBridge(this)
        val apiConfig = ApiClientConfig(
            baseUrl = BuildConfig.API_BASE_URL,
            allowCleartextHttp = BuildConfig.ALLOW_CLEARTEXT_HTTP
        )
        startKoin {
            if (BuildConfig.ENABLE_LOGGING) {
                androidLogger(Level.DEBUG)
            }
            androidContext(this@JustDoneItApplication)
            modules(
                sharedKmpModules(
                    config = apiConfig,
                    tokenStorage = tokenStorage
                ) + sharedUiModule(
                    themePreferenceStorage = themePreferenceStorage,
                    companySlugStorage = companySlugStorage
                ) + projectDetailUiModule(platformFileBridge = platformFileBridge)
            )
        }
        if (BuildConfig.ENABLE_LOGGING) {
            val apiUri = URI(BuildConfig.API_BASE_URL)
            val portSuffix = if (apiUri.port != -1) ":${apiUri.port}" else ""
            Log.d(
                TAG,
                "Initialized Koin for debug build (apiHost=${apiUri.host}$portSuffix)"
            )
        }
    }

    private companion object {
        const val TAG = "JustDoneItApp"
    }
}
