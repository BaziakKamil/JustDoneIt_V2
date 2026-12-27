package pl.kamilbaziak.justdoneit.security

actual fun createPlatformTokenStorage(): TokenStorage = InMemoryTokenStorage()
