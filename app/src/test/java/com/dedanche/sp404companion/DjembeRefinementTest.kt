package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.audio.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
import kotlin.random.Random

class DjembeRefinementTest {
    private val patch = AfricanPercPatch(fundamentalHz=180f, decayMs=300f, pitchBendSemi=0f, drive=0f, buzzAmount=0f, rattleDensity=.4f, cutoffHz=14000f, seed=404)
    private fun render(v: AfricanPercVoice) = AfricanPercSynth.renderPad(patch.copy(voiceType=v))
    private fun energy(x: ShortArray, fromMs: Int, toMs: Int): Double = (fromMs*48 until minOf(toMs*48,x.size)).sumOf { x[it].toDouble()*x[it] }.coerceAtLeast(1.0)
    private fun brightness(x: ShortArray): Double {
        var diff=0.0; var sum=0.0
        for(i in 48 until minOf(2400,x.size)) { val d=x[i].toDouble()-x[i-1];diff+=d*d;sum+=x[i].toDouble()*x[i] }
        return diff/sum
    }
    @Test fun strokesHaveDistinctSpectraAtTheSamePitch() {
        val bass=brightness(render(AfricanPercVoice.DJEMBE_BASS))
        val tone=brightness(render(AfricanPercVoice.DJEMBE_OPEN))
        val slap=brightness(render(AfricanPercVoice.DJEMBE_SLAP))
        assertTrue("Bass/tone brightness: $bass $tone",bass<tone)
        assertTrue("Tone/slap brightness: $tone $slap",tone<slap)
    }
    @Test fun muteDampsTheTailInsteadOfJustLoweringTheLevel() {
        val tone=render(AfricanPercVoice.DJEMBE_OPEN); val mute=render(AfricanPercVoice.DJEMBE_MUTE)
        val toneRatio=energy(tone,180,280)/energy(tone,5,105)
        val muteRatio=energy(mute,180,280)/energy(mute,5,105)
        assertTrue("Mute has no shorter tail: $toneRatio $muteRatio",muteRatio<toneRatio*.4)
    }
    @Test fun flamPreservesFirstStrikeAndReexcitesAfterItsGap() {
        val slap=render(AfricanPercVoice.DJEMBE_SLAP);val flam=render(AfricanPercVoice.DJEMBE_FLAM)
        for(i in 0 until 16*48) assertEquals("First strike changed at $i",slap[i],flam[i])
        assertTrue("Missing second strike",energy(flam,24,45)>energy(slap,24,45)*1.15)
    }
    @Test fun velocityProducesMonotonicEnergyForEveryStroke() {
        for(v in listOf(AfricanPercVoice.DJEMBE_BASS,AfricanPercVoice.DJEMBE_OPEN,AfricanPercVoice.DJEMBE_SLAP,AfricanPercVoice.DJEMBE_MUTE,AfricanPercVoice.DJEMBE_FLAM)) {
            val levels=listOf(16,64,127).map { vel ->
                energy(AfricanPercSynth.renderPad(patch.copy(voiceType=v),vel),0,500)
            }
            assertTrue("Velocity energy is not monotonic: $v $levels",levels.zipWithNext().all{it.second>it.first})
        }
    }
    @Test fun generatorUsesExplicitBassAndFlamVoices() {
        for(g in AfricanPercGenre.entries.filter{it!=AfricanPercGenre.ANY&&it!=AfricanPercGenre.AMAPIANO_LOG&&it!=AfricanPercGenre.AFRO_HOUSE_TRIBAL&&it !in setOf(AfricanPercGenre.SHATTA,AfricanPercGenre.BELE,AfricanPercGenre.GWO_KA)}) {
            val kit=AfricanPercSynth.generateRandomAfricanPercKit(g,random=Random(404),activePadIndices=emptySet())
            assertEquals(AfricanPercVoice.DJEMBE_BASS,kit[3].africanPercPatch!!.voiceType)
            assertEquals(AfricanPercVoice.DJEMBE_FLAM,kit[6].africanPercPatch!!.voiceType)
        }
    }
    @Test fun pruningOnlySkipsInaudibleDjembeModes() {
        for(stroke in DjembeStroke.entries) {
            val cfg=AfricanRenderConfig(180f,0f,55f,false,14000f,1.4f,92f,.42f,djembeStroke=stroke)
            val p=HandPercPatch(body=HandPercBody.CONGA,articulation=if(stroke==DjembeStroke.MUTE)HandPercArticulation.MUFFLED else if(stroke==DjembeStroke.SLAP||stroke==DjembeStroke.FLAM)HandPercArticulation.SLAP else HandPercArticulation.OPEN,decayMs=300f,drive=0f,seed=404)
            val a=HandPercSynth.renderAfrican(p,127,{},cfg)
            val b=HandPercSynth.renderAfrican(p,127,{},cfg.copy(pruneSilentModes=false))
            assertEquals(b.size,a.size)
            assertTrue("Pruning changed $stroke",a.indices.maxOf{abs(a[it].toInt()-b[it].toInt())}<=2)
        }
    }
    @Test fun decayControlKeepsWorkingAboveTheOldReceiverLimits() {
        for(v in listOf(AfricanPercVoice.DJEMBE_OPEN,AfricanPercVoice.DJEMBE_SLAP,AfricanPercVoice.DJEMBE_MUTE,AfricanPercVoice.DJEMBE_BASS,AfricanPercVoice.DJEMBE_FLAM)) {
            val a=AfricanPercSynth.renderPad(patch.copy(voiceType=v,decayMs=1450f))
            val b=AfricanPercSynth.renderPad(patch.copy(voiceType=v,decayMs=1600f))
            assertFalse("Upper decay range ignored: $v",a.contentEquals(b))
        }
        val a=AfricanPercSynth.renderPad(patch.copy(voiceType=AfricanPercVoice.DJEMBE_MUTE,decayMs=200f))
        val b=AfricanPercSynth.renderPad(patch.copy(voiceType=AfricanPercVoice.DJEMBE_MUTE,decayMs=400f))
        assertTrue("Mute decay control stops at 180 ms",energy(b,70,140)>energy(a,70,140)*1.2)
    }
    @Test fun slapDensityDoesNotSwitchToASecondStroke() {
        val a=AfricanPercSynth.renderPad(patch.copy(voiceType=AfricanPercVoice.DJEMBE_SLAP,rattleDensity=.599f))
        val b=AfricanPercSynth.renderPad(patch.copy(voiceType=AfricanPercVoice.DJEMBE_SLAP,rattleDensity=.601f))
        var aa=0.0;var bb=0.0;var ab=0.0
        for(i in 0 until minOf(a.size,b.size)) {aa+=a[i].toDouble()*a[i];bb+=b[i].toDouble()*b[i];ab+=a[i].toDouble()*b[i]}
        assertTrue("Density changed articulation",ab/sqrt(aa*bb)>.999)
    }
}
