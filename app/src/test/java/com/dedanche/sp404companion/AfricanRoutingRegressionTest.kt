package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import kotlin.math.*
import kotlin.random.Random

class AfricanRoutingRegressionTest {
    private fun render(p: AfricanPercPatch) = AfricanPercSynth.renderPad(p)
    private fun activeDb(x: ShortArray): Double {
        val peak = x.maxOf { abs(it.toInt()) }; var sum = 0.0; var n = 0
        for (s in x) if (abs(s.toInt()) >= maxOf(2.0, peak * .01)) { sum += s.toDouble() * s; n++ }
        return 20 * log10(sqrt(sum / n.coerceAtLeast(1)) / 32767)
    }
    private fun amplitude(x: ShortArray, hz: Double, from: Int, n: Int): Double {
        var re = 0.0; var im = 0.0
        for (j in 0 until n) { val i = from+j; val s = if(i < x.size) x[i].toDouble() else 0.0; val w = .5-.5*cos(2*PI*j/(n-1)); re += s*w*cos(2*PI*hz*i/48000); im += s*w*sin(2*PI*hz*i/48000) }
        return hypot(re,im)
    }
    @Test fun visibleControlsAffectEveryAfricanVoice() {
        for(v in AfricanPercVoice.entries) {
            val p = AfricanPercPatch(voiceType=v, decayMs=140f, buzzAmount=.2f)
            val ref = render(p)
            assertFalse("RES ignored: "+v, ref.contentEquals(render(p.copy(resonanceQ=5f))))
            assertFalse("PNC ignored: "+v, ref.contentEquals(render(p.copy(buzzAmount=.8f))))
            assertFalse("Upper PNC range ignored: "+v, render(p.copy(buzzAmount=.7f)).contentEquals(render(p.copy(buzzAmount=1f))))
            assertFalse("Cavity frequency ignored: "+v, ref.contentEquals(render(p.copy(cavityHz=700f))))
        }
    }
    @Test fun bendsPreserveZeroSignTimeAndDirection() {
        for(v in AfricanPercVoice.entries) {
            val p=AfricanPercPatch(voiceType=v, decayMs=220f, pitchBendSemi=0f)
            val zero=render(p)
            assertFalse("Zero equals four: "+v,zero.contentEquals(render(p.copy(pitchBendSemi=4f))))
            val positive=p.copy(pitchBendSemi=6f)
            val reference=render(positive)
            assertFalse("Sign ignored: "+v,reference.contentEquals(render(positive.copy(pitchBendSemi=-6f))))
            assertFalse("Time ignored: "+v,reference.contentEquals(render(positive.copy(pitchBendMs=240f))))
            assertFalse("Direction ignored: "+v,reference.contentEquals(render(positive.copy(pitchBendUp=true))))
        }
    }
    @Test fun tamaUpwardSweepReachesItsDestination() {
        val p=AfricanPercPatch(voiceType=AfricanPercVoice.TAMA_TALKING,fundamentalHz=180f,decayMs=1000f,pitchBendSemi=12f,pitchBendMs=100f,pitchBendUp=true,cavityMix=0f,buzzAmount=0f,rattleDensity=0f,drive=0f,cutoffHz=14000f)
        val x=render(p)
        assertTrue("Upward sweep returned to base",amplitude(x,360.0,30000,4800)>amplitude(x,180.0,30000,4800)*5)
        val steady=render(p.copy(pitchBendSemi=0f,pitchBendUp=false))
        assertTrue("Zero bend has droop",amplitude(steady,180.0,4800,4800)>amplitude(steady,200.0,4800,4800)*3)
    }
    @Test fun skinPitchRangeIsRenderedInsteadOfClamped() {
        for(v in listOf(AfricanPercVoice.DUNUN_BASS,AfricanPercVoice.KEBERO_SKIN)) {
            val p=AfricanPercPatch(voiceType=v,fundamentalHz=1000f,pitchBendSemi=0f,decayMs=180f,drive=0f,cutoffHz=14000f)
            val a=render(p); val b=render(p.copy(fundamentalHz=1500f))
            assertFalse(a.contentEquals(b))
            assertTrue(amplitude(a,1000.0,2400,4800)>amplitude(a,920.0,2400,4800)*4)
            assertTrue(amplitude(b,1500.0,2400,4800)>amplitude(b,920.0,2400,4800)*4)
        }
    }
    @Test fun djembePitchCrossingDoesNotChangeInstrument() {
        val p=AfricanPercPatch(voiceType=AfricanPercVoice.DJEMBE_SLAP,fundamentalHz=319.99f,pitchBendSemi=0f,drive=0f)
        val a=render(p);val b=render(p.copy(fundamentalHz=320.01f));var aa=0.0;var bb=0.0;var ab=0.0
        for(i in 0 until minOf(4800,a.size,b.size)){aa+=a[i].toDouble()*a[i];bb+=b[i].toDouble()*b[i];ab+=a[i].toDouble()*b[i]}
        assertTrue("Djembe changed body at 320 Hz",ab/sqrt(aa*bb)>.995)
    }
    @Test fun shekereCavityAndDensityAreIndependentControls() {
        val p=AfricanPercPatch(voiceType=AfricanPercVoice.SHEKERE_RATTLE,decayMs=150f,cavityMix=.5f,rattleDensity=.699f)
        val a=render(p)
        assertFalse(a.contentEquals(render(p.copy(cavityHz=700f))))
        assertFalse(a.contentEquals(render(p.copy(cavityMix=0f))))
        val b=render(p.copy(rattleDensity=.701f))
        assertTrue("Density changed stroke length",abs(a.size.toDouble()/b.size-1)<.05)
        assertTrue("Density changed loudness abruptly",abs(activeDb(a)-activeDb(b))<3)
    }
    @Test fun allVoicesCancelAndPreserveSilenceAndDeterminism() {
        for(v in AfricanPercVoice.entries) {
            val p=AfricanPercPatch(voiceType=v,decayMs=100f)
            assertArrayEquals(render(p),render(p))
            assertTrue(render(p.copy(level=0f)).all{it.toInt()==0})
            try { Thread.currentThread().interrupt();render(p);fail("Interrupted render completed: "+v) }
            catch(_:CancellationException) { } finally { Thread.interrupted() }
            var checks=0
            try { AfricanPercSynth.renderPad(p,checkCancelled={if(++checks==3)throw CancellationException()});fail("Callback ignored: "+v) }
            catch(_:CancellationException) { assertEquals(3,checks) }
            var progress=0
            try {
                AfricanPercSynth.renderPad(p,checkCancelled={if(++progress==3)Thread.currentThread().interrupt()})
                fail("Mid-render interruption ignored: "+v)
            } catch(_:CancellationException) { assertEquals(3,progress) } finally { Thread.interrupted() }
        }
    }
    @Test fun completeKitsMeetTheirIntendedLevelAndHeadroom() {
        for(g in AfricanPercGenre.entries.filter{it!=AfricanPercGenre.ANY}) {
            val raw=AfricanPercSynth.generateRandomAfricanPercKit(g,random=Random(404))
            val kit=KitShaper.shapeKit(raw,KitDynamicsMode.HARD_127,TailLimitMode.FULL,404)
            for(p in kit) {
                val patch = p.africanPercPatch!!
                val target=(if(patch.voiceType==AfricanPercVoice.SHEKERE_RATTLE)-18.0 else -14.5)+20*log10(patch.level.toDouble())
                val db=activeDb(p.pcm)
                assertTrue(g.toString()+" "+p.name+" unbalanced "+db+" target "+target,abs(db-target)<3)
                assertTrue(abs(p.pcm.first().toInt())<=2);assertTrue(abs(p.pcm.last().toInt())<=2)
                assertTrue(p.pcm.maxOf{abs(it.toInt())}<=27570)
            }
        }
    }
    @Test fun selectiveAndParallelGenerationKeepSeededPads() {
        val full=AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.ETHIO_GROOVE,random=Random(404))
        val selected=setOf(0,5,9)
        val partial=AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.ETHIO_GROOVE,random=Random(404),activePadIndices=selected)
        val metadata=AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.ETHIO_GROOVE,random=Random(404),activePadIndices=emptySet())
        for(i in full.indices) {
            assertEquals(full[i].africanPercPatch,partial[i].africanPercPatch)
            assertEquals(full[i].africanPercPatch,metadata[i].africanPercPatch)
            assertTrue(metadata[i].pcm.isEmpty())
            if(i in selected)assertArrayEquals(full[i].pcm,partial[i].pcm) else assertTrue(partial[i].pcm.isEmpty())
        }
    }
    @Test fun quietModePruningPreservesTheFullModalAttackAndTail() {
        for(geometry in listOf(ModalGeometry.BELL_BRONZE,ModalGeometry.PLATE_METAL,ModalGeometry.BAR_MARIMBA,ModalGeometry.MEMBRANE_CIRCULAR,ModalGeometry.TUBE_HOLLOW)) {
            val cfg=AfricanRenderConfig(440f,6f,70f,false,12000f,1.4f,150f,.3f,outputGain=32.0)
            val p=ModalDrumPatch(voice=DrumVoice.PERC,fundamentalHz=440f,decayMs=400f,geometry=geometry,pitchBendSemi=6f,wireMix=.08f,seed=73)
            val optimized=ModalDrumSynth.renderAfrican(p,127,{},cfg)
            val reference=ModalDrumSynth.renderAfrican(p,127,{},cfg.copy(pruneSilentModes=false))
            assertEquals(reference.size,optimized.size)
            var maxDifference=0
            for(i in reference.indices)maxDifference=maxOf(maxDifference,abs(reference[i].toInt()-optimized[i].toInt()))
            assertTrue("Pruning changed audible modes: "+geometry+" difference "+maxDifference,maxDifference<=2)
        }
    }
    @Test fun keberoPitchCrossingSoukousLokoleAmapianoLockAndSympatheticMbiraBuzzHold() {
        // 1. KEBERO_SKIN transitions smoothly across 250 Hz with no discrete jump
        val keb = AfricanPercPatch(voiceType = AfricanPercVoice.KEBERO_SKIN, fundamentalHz = 249.99f, pitchBendSemi = 0f, drive = 0f)
        val a = render(keb); val b = render(keb.copy(fundamentalHz = 250.01f))
        var aa = 0.0; var bb = 0.0; var ab = 0.0
        for (i in 0 until minOf(4800, a.size, b.size)) {
            aa += a[i].toDouble() * a[i]; bb += b[i].toDouble() * b[i]; ab += a[i].toDouble() * b[i]
        }
        assertTrue("Kebero jumped timbre across 250 Hz", ab / sqrt(aa * bb) > 0.995)

        // 2. CONGOLESE_SOUKOUS Lokole slit-log pads route to LOG_DRUM
        val soukous = AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.CONGOLESE_SOUKOUS, random = Random(404), activePadIndices = emptySet())
        assertEquals(AfricanPercVoice.LOG_DRUM, soukous[0].africanPercPatch!!.voiceType)
        assertEquals(AfricanPercVoice.LOG_DRUM, soukous[1].africanPercPatch!!.voiceType)

        // 3. AMAPIANO_LOG Pad 0 stays locked within 15 cents of the root sub note
        val rootSubHz = Sub808Synth.midiToHz(MusicalScale.subKickMidiNote(36))
        val amapiano = AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.AMAPIANO_LOG, rootNote = 36, random = Random(404), activePadIndices = emptySet())
        val centsOff = abs(1200.0 * log2(amapiano[0].africanPercPatch!!.fundamentalHz / rootSubHz))
        assertTrue("Amapiano Log Drum Lo drifted $centsOff cents off root", centsOff < 15.0)

        // 4. MBIRA_TINE sympathetic dezze buzz modulates cleanly without drowning the tine's harmonic peak
        val mbiraClean = render(AfricanPercPatch(voiceType = AfricanPercVoice.MBIRA_TINE, fundamentalHz = 523.25f, decayMs = 420f, pitchBendSemi = 0f, buzzAmount = 0f, drive = 0f))
        val mbiraBuzz = render(AfricanPercPatch(voiceType = AfricanPercVoice.MBIRA_TINE, fundamentalHz = 523.25f, decayMs = 420f, pitchBendSemi = 0f, buzzAmount = 0.6f, drive = 0f))
        assertFalse("Mbira dezze buzz had no effect", mbiraClean.contentEquals(mbiraBuzz))
        assertTrue("Mbira tine fundamental drowned by buzz", amplitude(mbiraBuzz, 523.25, 2400, 4800) > amplitude(mbiraBuzz, 420.0, 2400, 4800) * 3.0)
    }

}
