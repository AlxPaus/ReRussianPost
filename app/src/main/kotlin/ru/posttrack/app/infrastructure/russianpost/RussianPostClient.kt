package ru.posttrack.app.infrastructure.russianpost

import java.net.http.HttpClient
import java.time.Duration

fun russianPostClient(): HttpClient =
    HttpClient
        .newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .followRedirects(HttpClient.Redirect.NEVER)
        .build()
