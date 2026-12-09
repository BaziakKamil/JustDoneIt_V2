package pl.justdoneit.shared

import com.github.benmanes.caffeine.cache.Ticker
import java.time.Clock
import java.time.Duration

fun Clock.toCaffeineTicker(): Ticker {
    val start = instant()
    return Ticker { Duration.between(start, instant()).toNanos() }
}
