package ru.posttrack.shared

import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.CountDownLatch

fun runUntilShutdown(service: (awaitShutdown: suspend () -> Unit) -> Unit) {
    val stopping = CompletableDeferred<Unit>()
    val stopped = CountDownLatch(1)
    val hook =
        Thread {
            stopping.complete(Unit)
            stopped.await()
        }
    Runtime.getRuntime().addShutdownHook(hook)
    try {
        service { stopping.await() }
    } finally {
        stopped.countDown()
        try {
            Runtime.getRuntime().removeShutdownHook(hook)
        } catch (_: IllegalStateException) {
        }
    }
}
