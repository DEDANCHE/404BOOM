package com.dedanche.sp404companion.core.audio
fun main() {
    val items = (0..15).toList()
    for (rate in listOf(48000,96000)) OfflineRenderRate.at(rate) {
        check(AudioRenderWorkers.mapIndexed(items) { i, _ -> check(OfflineRenderRate.current == rate); i } == items)
        check(AudioRenderWorkers.mapIndexed(listOf(1)) { _, _ -> AudioRenderWorkers.mapIndexed(items) { _, v -> v } }.single() == items)
    }
    val threads = (0..7).map { n -> Thread { repeat(10) { OfflineRenderRate.at(if(n%2==0) 96000 else 48000) { val rate=OfflineRenderRate.current; check(AudioRenderWorkers.mapIndexed(items) { _, _ -> OfflineRenderRate.current }.all { it==rate }) } } } }
    val errors=java.util.concurrent.ConcurrentLinkedQueue<Throwable>()
    threads.forEach { it.setUncaughtExceptionHandler { _, e -> errors.add(e) }; it.start() }; threads.forEach { it.join(10000); check(!it.isAlive) }; check(errors.isEmpty())
    println("WorkerTest OK")
}
