package com.dedanche.sp404companion

import android.content.SharedPreferences
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqChainRepeat
import com.dedanche.sp404companion.core.seq.SeqMix
import com.dedanche.sp404companion.core.seq.SeqPattern
import com.dedanche.sp404companion.core.seq.SeqPatternChain
import com.dedanche.sp404companion.core.seq.SeqProjectStorage
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SeqProjectStorageTest {
    @Test
    fun failedMetadataCommitRetriesWithTheLatestProjectEdits() = runBlocking {
        val disk = TestPreferences()
        val storage = SeqProjectStorage(disk.prefs) { _, _ -> }
        val address = SeqAddress(1, 2)
        val chain = SeqPatternChain(listOf(address), SeqChainRepeat.OFF)
        val mix = SeqMix(108, true, -24)
        val pattern = SeqPattern(bpm = 113)

        storage.saveSoundBank(1, 5)
        withTimeout(5_000) { storage.projectSaveFailed.first { it } }
        storage.saveSoundBank(1, 7)
        storage.saveChain(0, chain)
        storage.saveBankProtection(setOf(1))
        storage.saveMix(address, mix)
        storage.savePattern(address, pattern)

        val recreated = SeqProjectStorage(disk.prefs) { _, _ -> }
        val duringFailure = recreated.load()
        assertEquals(7, duringFailure.collectorBank(1))
        assertEquals(chain, duringFailure.chains[0])
        assertEquals(setOf(1), duringFailure.protectedBanks)
        assertEquals(mix, duringFailure.mix[address])
        assertEquals(pattern, duringFailure.patterns[address])
        assertFalse(disk.prefs.all.containsKey("sound_bank_1"))

        disk.canCommit.set(true)
        withTimeout(5_000) { recreated.projectSaveFailed.first { !it } }
        assertEquals(duringFailure, recreated.load())
        assertEquals(7, disk.prefs.all["sound_bank_1"])
        assertEquals(-24, disk.prefs.all["pan_${address.index}"])
    }

    private class TestPreferences {
        val canCommit = AtomicBoolean(false)
        private val saved = mutableMapOf<String, Any>()

        val prefs: SharedPreferences = proxy(SharedPreferences::class.java) { instance, name, args ->
            when (name) {
                "hashCode" -> System.identityHashCode(instance)
                "equals" -> instance === args.single()
                "getAll" -> synchronized(saved) { saved.toMap() }
                "edit" -> editor()
                else -> error("Unexpected SharedPreferences method $name")
            }
        }

        private fun editor(): SharedPreferences.Editor {
            val edited = mutableMapOf<String, Any?>()
            return proxy(SharedPreferences.Editor::class.java) { instance, name, args ->
                when (name) {
                    "putInt", "putString", "remove" -> {
                        edited[args[0] as String] = args.getOrNull(1)
                        instance
                    }
                    "commit" -> {
                        val commit = canCommit.get()
                        if (commit) synchronized(saved) {
                            for ((key, value) in edited) {
                                if (value == null) saved.remove(key) else saved[key] = value
                            }
                        }
                        commit
                    }
                    else -> error("Unexpected Editor method $name")
                }
            }
        }

        private fun <T> proxy(
            type: Class<T>,
            call: (Any, String, Array<out Any?>) -> Any?
        ): T = type.cast(Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { instance, method, args ->
            call(instance, method.name, args ?: emptyArray())
        })!!
    }
}
