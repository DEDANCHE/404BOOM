package com.dedanche.sp404companion.core.audio
import kotlin.math.abs
fun main() {
 for(b in listOf(true,false)) for(rate in listOf(48000,96000)) OfflineRenderRate.at(rate) {
 CaribbeanVoicing.specs(b).forEachIndexed { idx,v ->
val body = when (v.kind) {
                    1 -> HandPercBody.CLAVE_WOOD
                    2 -> HandPercBody.SHAKER_GUIRO
                    else -> HandPercBody.CONGA
                }
                val art = when (v.stroke) {
                    1 -> HandPercArticulation.SLAP
                    2 -> HandPercArticulation.MUFFLED
                    3 -> HandPercArticulation.SQUEEZE_BEND
                    else -> HandPercArticulation.OPEN
                }
                val patch = HandPercPatch(body = body, articulation = art, carrierHz = v.hz,
                    decayMs = v.decay, cavityHz = (v.hz * .65f).coerceIn(45f, 950f),
                    cavityMix = if (v.kind == 0) .55f else .15f, squeezeSemi = if (v.stroke == 3) 5f else 0f,
                    slapSnap = if (v.stroke == 1) .9f else .35f, beadDensity = .7f,
                    toneHz = if (v.kind == 0) 6500f else 10000f, drive = .08f,
                    seed = 404 + idx, caribbeanHeel = v.stroke == 3, caribbeanChacha = v.kind == 2).validated()
                
 val a=FloatRenderCapture.capture { LatVoiceRenderer.render(patch,100){} }; check(a.isNotEmpty() && a.all{it.isFinite()} && a.maxOf{abs(it)}>0); println("$b,$rate,${v.name},${a.size},${a.maxOf{abs(it)}},${spectralMetrics(a,rate)}")
 } } }
