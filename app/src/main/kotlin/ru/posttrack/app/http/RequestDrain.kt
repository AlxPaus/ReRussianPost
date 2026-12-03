package ru.posttrack.app.http

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.response.respond
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

internal class RequestDrain {
    private var active = 0
    private var stopping = false
    private val drained = CompletableDeferred<Unit>()

    fun install(application: Application) {
        application.intercept(ApplicationCallPipeline.Setup) {
            if (beginRequest()) {
                try {
                    proceed()
                } finally {
                    endRequest()
                }
            } else {
                call.respond(HttpStatusCode.ServiceUnavailable, ProblemResponse(503, "Service Unavailable", "Server is stopping"))
                finish()
            }
        }
    }

    @Synchronized
    private fun beginRequest(): Boolean {
        if (stopping) return false
        active++
        return true
    }

    @Synchronized
    private fun endRequest() {
        active--
        if (stopping && active == 0) drained.complete(Unit)
    }

    suspend fun awaitCompletion() {
        synchronized(this) {
            stopping = true
            if (active == 0) drained.complete(Unit)
        }
        withTimeoutOrNull(65_000) { drained.await() }
    }
}
