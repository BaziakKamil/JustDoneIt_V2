package pl.kamilbaziak.justdoneit

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
