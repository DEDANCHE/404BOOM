package com.dedanche.sp404companion.core.audio
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicInteger
fun main() {
 val active=AtomicInteger(); val pool=Executors.newFixedThreadPool(6)
 val tasks=(1..60).map { pool.submit { OfflineFloatAdmission.run { check(active.incrementAndGet()==1); try { OfflineFloatAdmission.run { check(active.get()==1) }; Thread.sleep(1) } finally { active.decrementAndGet() } } } }
 tasks.forEach { it.get(10,TimeUnit.SECONDS) }; pool.shutdown()
 try { OfflineFloatAdmission.run { error("test") } } catch (_:IllegalStateException) {}
 check(OfflineFloatAdmission.run { 42 }==42)
 val entered=CountDownLatch(1); val done=CountDownLatch(1)
 OfflineFloatAdmission.run { val t=Thread { entered.countDown(); try { OfflineFloatAdmission.run { error("unexpected entry") } } catch (_:CancellationException) { check(Thread.currentThread().isInterrupted); done.countDown() } }; t.start(); entered.await(); t.interrupt(); check(done.await(2,TimeUnit.SECONDS)); t.join() }
 println("PASS: 60 concurrent operations, nesting, exception release, interrupted waiter")
}
