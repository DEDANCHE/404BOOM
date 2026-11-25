package com.dedanche.sp404companion.core.audio
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
fun main() {
    if (Runtime.getRuntime().availableProcessors() < 4) error("Requires four cores")
    val entered = CountDownLatch(1)
    val release = CountDownLatch(1)
    val exited = AtomicBoolean(false)
    val next = AtomicBoolean(false)
    val failed = AtomicBoolean(false)
    val first = Thread {
        try { AudioRenderWorkers.mapIndexed((0..3).toList()) { i, _ ->
            if (i == 1) {
                entered.countDown()
                while (true) { try { release.await(); break } catch (_: InterruptedException) {} }
                exited.set(true)
            } else if (i == 0) { check(entered.await(5, TimeUnit.SECONDS)); error("cancel batch") }
            i
        } } catch (_: IllegalStateException) { failed.set(true) }
    }
    first.start(); check(entered.await(5, TimeUnit.SECONDS))
    val second = Thread { AudioRenderWorkers.mapIndexed(listOf(1)) { _, v -> check(exited.get()); next.set(true); v } }
    second.start()
    try { Thread.sleep(150); check(!next.get()); check(first.isAlive) } finally { release.countDown() }
    first.join(5000); second.join(5000)
    check(!first.isAlive && !second.isAlive && failed.get() && next.get())
    println("WorkerCancellationTest OK")
}
