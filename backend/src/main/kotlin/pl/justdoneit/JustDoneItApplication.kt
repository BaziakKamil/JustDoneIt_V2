package pl.justdoneit

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@SpringBootApplication
class JustDoneItApplication

fun main(args: Array<String>) {
    runApplication<JustDoneItApplication>(*args)
}
