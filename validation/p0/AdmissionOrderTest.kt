package com.dedanche.sp404companion.core.audio
import java.util.concurrent.*
fun main() {
 val pool = Executors.newFixedThreadPool(2) { r -> Thread(r).apply { isDaemon = true } }
 val held = CountDownLatch(1); val batch = CountDownLatch(1)
 try {
  val a = pool.submit<List<Int>> { OfflineFloatAdmission.run {
   held.countDown(); check(batch.await(3, TimeUnit.SECONDS))
   OfflineRenderRate.at(96000) { AudioRenderWorkers.mapIndexed((0..15).toList()) { i, _ ->
    check(OfflineRenderRate.current == 96000); OfflineFloatAdmission.run { i }
   } }
  } }
  val b = pool.submit<List<Int>> { check(held.await(3, TimeUnit.SECONDS)); AudioRenderWorkers.mapIndexed((0..15).toList()) { i, _ ->
   batch.countDown(); OfflineFloatAdmission.run { i }
  } }
  check(a.get(5, TimeUnit.SECONDS) == (0..15).toList()); check(b.get(5, TimeUnit.SECONDS) == (0..15).toList())
  println("PASS: opposing lock order, nested admission, render rate and result order")
 } finally { pool.shutdownNow() }
}
