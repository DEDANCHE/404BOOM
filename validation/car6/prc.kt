package com.dedanche.sp404companion.core.audio
import kotlin.math.abs
fun main() {
 for(b in listOf(true,false)) for(rate in listOf(48000,96000)) OfflineRenderRate.at(rate) {
 CaribbeanVoicing.specs(b).forEachIndexed { idx,v ->
val role = if (v.kind != 0) MembranePadRole.RIM_CLICK else MembranePadRole.DEEP_TOM
                val patch = MembraneDrumPatch(role = role, fundamentalHz = v.hz,
                    strikeRadius = when (v.stroke) { 1 -> .85f; 2 -> .55f; else -> .15f },
                    tensionBloom = if (v.stroke == 3) .8f else .12f, decayMs = v.decay,
                    shellResonance = if (v.kind == 0) .55f else .15f,
                    wireBuzz = if (v.kind == 2) .65f else 0f,
                    malletHardness = if (v.stroke == 1) .95f else .45f,
                    drive = .08f, seed = 404 + idx,
                    bloomMs = if (v.stroke == 3) 85f else 0f,
                    caribbeanHeel = v.kind == 0 && v.stroke == 3,
                    caribbeanChacha = v.kind == 2, caribbeanCavity = v.kind == 0).validated()
                
 val a=FloatRenderCapture.capture { MembraneVoiceRenderer.render(patch,100){} }; check(a.isNotEmpty() && a.all{it.isFinite()} && a.maxOf{abs(it)}>0); println("$b,$rate,${v.name},${a.size},${a.maxOf{abs(it)}},${spectralMetrics(a,rate)}")
 } } }
