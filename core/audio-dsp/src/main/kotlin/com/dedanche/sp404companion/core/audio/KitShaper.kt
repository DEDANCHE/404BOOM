package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.random.Random

enum class TailLimitMode(val label: String, val maxSeconds: Float?) {
    FULL("FULL", null),
    MED_08S("MED 0.8S", 0.80f),
    TIGHT_035S("TIGHT 0.35S", 0.35f)
}

enum class KitDynamicsMode(val label: String) {
    HARD_127("HARD 127"),
    DYNAMIC("DYNAMIC 85-127"),
    WARM("WARM 70-100")
}

fun KitFlavor.suggestedBpm(): Int = when (this) {
    KitFlavor.SHATTA -> 99
    KitFlavor.BELE -> 100
    KitFlavor.GWO_KA -> 110
    KitFlavor.TRAP_DRILL -> 142
    KitFlavor.BOOM_BAP -> 92
    KitFlavor.LOFI_CHILL -> 78
    KitFlavor.ELECTRO_808 -> 124
    KitFlavor.PHONK_DRIFT -> 130
    KitFlavor.HOUSE_909 -> 126
    KitFlavor.DETROIT_TECHNO -> 132
    KitFlavor.FRENCH_HOUSE -> 124
    KitFlavor.HARDCORE_909 -> 165
    KitFlavor.DNB_JUNGLE -> 174
    KitFlavor.UK_GARAGE -> 134
    KitFlavor.JERSEY_CLUB -> 140
    KitFlavor.TECHNO_CLUB -> 135
    KitFlavor.DUB_REGGAE -> 74
    KitFlavor.DANCEHALL_90S -> 96
    KitFlavor.BAILE_FUNK -> 130
    KitFlavor.NEO_SOUL -> 84
    KitFlavor.REGGAETON -> 94
    KitFlavor.ACID_RAVE -> 136
    KitFlavor.AFROBEATS -> 104
    KitFlavor.AMAPIANO_LOG -> 113
    KitFlavor.MIAMI_BASS -> 128
    KitFlavor.SYNTHWAVE_80S -> 108
    KitFlavor.WEST_COAST -> 95
    KitFlavor.ELECTRO_FUNK -> 114
    KitFlavor.MICRO_HOUSE -> 126
    KitFlavor.AFRO_TECH -> 124
    KitFlavor.DISCO_BOOGIE -> 118
    KitFlavor.DRILL_UK_SLIDE -> 142
    KitFlavor.INDUSTRIAL_EBM -> 132
    KitFlavor.TECH_HOUSE_GROOVE -> 126
    KitFlavor.HARDGROOVE -> 142
    KitFlavor.TRANCE -> 138
    KitFlavor.BREAKS -> 132
    KitFlavor.RANDOM -> 115
    KitFlavor.TR808_CLASSIC, KitFlavor.TR808_FACTORY, KitFlavor.TR808_SHORT -> 124
    KitFlavor.TR909_CLASSIC, KitFlavor.TR909_FACTORY -> 126
    KitFlavor.SDSV_CLASSIC -> 118
    KitFlavor.SDSV_ELECTRO -> 126
    KitFlavor.SDSV_SYNTHWAVE -> 108
    KitFlavor.SDSV_INDUSTRIAL -> 132
    KitFlavor.TR606_CLASSIC -> 126
    KitFlavor.TR606_ACID -> 136
    KitFlavor.TR606_ELECTRO -> 124
    KitFlavor.TR606_INDUSTRIAL -> 132
    else -> checkNotNull(baseStyle).suggestedBpm()
}

fun Sub808Genre.suggestedBpm(): Int = when (this) {
    Sub808Genre.ACID_303 -> 134
    Sub808Genre.AFROBEATS -> 104
    Sub808Genre.DONK_BOUNCE -> 148
    Sub808Genre.MIAMI_BASS -> 128
    Sub808Genre.TRAP_DRILL -> 142
    Sub808Genre.BOOM_BAP -> 92
    Sub808Genre.ELECTRO_808 -> 124
    Sub808Genre.DETROIT_REESE -> 128
    Sub808Genre.PHONK_DRIFT -> 130
    Sub808Genre.DNB_ROLLER -> 174
    Sub808Genre.WEST_COAST -> 95
    Sub808Genre.AMAPIANO_LOG -> 113
    Sub808Genre.UK_GARAGE -> 134
    Sub808Genre.JERSEY_CLUB -> 140
    Sub808Genre.TECHNO_RUMBLE -> 135
    Sub808Genre.DUB_REGGAE -> 74
    Sub808Genre.SHATTA -> 99
    Sub808Genre.BELE -> 100
    Sub808Genre.GWO_KA -> 110
    Sub808Genre.DANCEHALL_90S -> 96
    Sub808Genre.BAILE_FUNK -> 130
    Sub808Genre.NEO_SOUL -> 84
    Sub808Genre.DUB_TECHNO -> 122
    Sub808Genre.REGGATON_PERREO -> 96
    Sub808Genre.BALTIMORE_CLUB -> 132
    Sub808Genre.ANY -> 125
}


fun FmDrumGenre.suggestedBpm(): Int = when (this) {
    FmDrumGenre.DIGITONE_CLUB -> 128
    FmDrumGenre.EFM_MINIMAL -> 128
    FmDrumGenre.FS1R_FORMANT -> 118
    FmDrumGenre.VOLCA_METALLIC -> 132
    FmDrumGenre.WEST_COAST_FM -> 124
    FmDrumGenre.DX_80S_ELECTRO -> 122
    FmDrumGenre.INDUSTRIAL_CLANG -> 138
    FmDrumGenre.AMBIENT_BELL -> 90
    FmDrumGenre.LIQUID_DNB -> 174
    FmDrumGenre.DANCEHALL_90S -> 96
    FmDrumGenre.GABBER_DIST_FM -> 168
    FmDrumGenre.LOFI_TX81Z -> 86
    FmDrumGenre.NEW_JACK_SWING -> 106
    FmDrumGenre.UK_GARAGE -> 132
    FmDrumGenre.DUB_TECHNO -> 120
    FmDrumGenre.AMAPIANO_LOG -> 112
    FmDrumGenre.IDM_GLITCH -> 140
    FmDrumGenre.HYPERPOP -> 156
    FmDrumGenre.FOOTWORK_JUKE -> 160
    FmDrumGenre.ANY -> 126
}


fun ModalDrumGenre.suggestedBpm(): Int = when (this) {
    ModalDrumGenre.AMAPIANO_LOG -> 113
    ModalDrumGenre.TABLA_INDIAN -> 100
    ModalDrumGenre.DUB_ROOTS -> 76
    ModalDrumGenre.BAILE_ATABAQUE -> 130
    ModalDrumGenre.CARIBBEAN_STEEL -> 118
    ModalDrumGenre.DANCEHALL_90S -> 96
    ModalDrumGenre.NEO_SOUL_WOOD -> 85
    ModalDrumGenre.INDUSTRIAL_PIPE -> 136
    ModalDrumGenre.ACOUSTIC_JAZZ_KIT -> 112
    ModalDrumGenre.CELTIC_BODHRAN -> 106
    ModalDrumGenre.BOOM_BAP -> 90
    ModalDrumGenre.TRAP -> 140
    ModalDrumGenre.SHATTA -> 99
    ModalDrumGenre.BELE -> 100
    ModalDrumGenre.GWO_KA -> 110
    ModalDrumGenre.ANY -> 112
}


fun ChipDrumGenre.suggestedBpm(): Int = when (this) {
    ChipDrumGenre.GAMEBOY_DMG -> 125
    ChipDrumGenre.NES_NTSC -> 130
    ChipDrumGenre.NES_VRC6 -> 132
    ChipDrumGenre.NES_VRC7 -> 128
    ChipDrumGenre.NES_MMC5 -> 130
    ChipDrumGenre.NES_N163 -> 136
    ChipDrumGenre.NES_SUNSOFT_5B -> 126
    ChipDrumGenre.AY_3_8910 -> 128
    ChipDrumGenre.HUC6280 -> 134
    ChipDrumGenre.SID_6581_PAL -> 118
    ChipDrumGenre.SID_8580_PAL -> 122
    ChipDrumGenre.SAA1099 -> 128
    ChipDrumGenre.AMIGA_PAULA -> 132
    ChipDrumGenre.MEGA_DRIVE_PSG -> 128
    ChipDrumGenre.ATARI_POKEY_NTSC -> 124
    ChipDrumGenre.ANY -> 128
    else -> registerStyle?.bpm ?: 128
}

fun AdditiveDrumGenre.suggestedBpm(): Int = when (this) {
    AdditiveDrumGenre.KAWAI_K5000 -> 124
    AdditiveDrumGenre.GAMELAN_BRONZE -> 108
    AdditiveDrumGenre.WOOD_MALLET_SPEC -> 114
    AdditiveDrumGenre.COMB_TECHNO -> 132
    AdditiveDrumGenre.CRYSTAL_GLASS -> 124
    AdditiveDrumGenre.SYNCLAVIER_RESYN -> 114
    AdditiveDrumGenre.HANDPAN_STEEL -> 104
    AdditiveDrumGenre.DUB_CHORD_PARTIAL -> 118
    AdditiveDrumGenre.VOCAL_FORMANT -> 108
    AdditiveDrumGenre.SYNTH_ORGAN_BASS -> 122
    AdditiveDrumGenre.KOTO_PLUCK_SPEC -> 108
    AdditiveDrumGenre.CHURCH_CARILLON -> 114
    AdditiveDrumGenre.KALIMBA_MBIRA -> 102
    AdditiveDrumGenre.ANGKLUNG_BAMBOO -> 116
    AdditiveDrumGenre.UDU_CLAY -> 96
    AdditiveDrumGenre.WATERPHONE -> 124
    AdditiveDrumGenre.ANY -> 128
}

fun HandPercGenre.suggestedBpm(): Int = when (this) {
    HandPercGenre.SALSA_CUBANA -> 118
    HandPercGenre.SAMBA_BATUCADA -> 132
    HandPercGenre.CUMBIA_COLOMBIA -> 98
    HandPercGenre.BOSSA_NOVA -> 124
    HandPercGenre.AFRO_PERUVIAN -> 108
    HandPercGenre.MERENGUE_BACHATA -> 136
    HandPercGenre.REGGAETON_PERREO -> 94
    HandPercGenre.BAILE_FUNK_RIO -> 130
    HandPercGenre.TIMBA_TIMBALES -> 116
    HandPercGenre.MARACATU_NORDESTE -> 104
    HandPercGenre.BOMBA_PLENA_PR -> 112
    HandPercGenre.FLAMENCO_CAJON -> 120
    HandPercGenre.LATIN_JAZZ_70S -> 114
    HandPercGenre.SON_JAROCHO_MEX -> 122
    HandPercGenre.SHATTA -> 99
    HandPercGenre.BELE -> 100
    HandPercGenre.GWO_KA -> 110
    HandPercGenre.ANY -> 116
}

fun MembraneDrumGenre.suggestedBpm(): Int = when (this) {
    MembraneDrumGenre.TAIKO_CINEMA -> 108
    MembraneDrumGenre.FRAME_BODHRAN -> 116
    MembraneDrumGenre.ORCHESTRAL_TOM -> 100
    MembraneDrumGenre.TABLA_DOHOL -> 104
    MembraneDrumGenre.INDUSTRIAL_MEM -> 136
    MembraneDrumGenre.MARCHING_CORPS -> 124
    MembraneDrumGenre.BRAZIL_BATUCADA -> 130
    MembraneDrumGenre.ROTO_OCTOBAN -> 122
    MembraneDrumGenre.AFRO_DJEMBE_MEM -> 118
    MembraneDrumGenre.DUB_NYABINGHI_MEM -> 84
    MembraneDrumGenre.JAZZ_BRUSH_MEM -> 108
    MembraneDrumGenre.MIDDLE_EAST_DARBUKA -> 116
    MembraneDrumGenre.ANY -> 112
    MembraneDrumGenre.BATA_CUBANO -> 108
    MembraneDrumGenre.FORRO_ZABUMBA -> 124
    MembraneDrumGenre.PERSIAN_TOMBAK -> 96
    MembraneDrumGenre.GHANA_DRUMS -> 116
}

fun AfricanPercGenre.suggestedBpm(): Int = when (this) {
    AfricanPercGenre.WEST_AFRICAN_MANDE -> 118
    AfricanPercGenre.AFROBEAT_LAGOS -> 114
    AfricanPercGenre.AMAPIANO_LOG -> 113
    AfricanPercGenre.ETHIO_GROOVE -> 108
    AfricanPercGenre.CONGOLESE_SOUKOUS -> 132
    AfricanPercGenre.NYABINGHI_ROOTS -> 86
    AfricanPercGenre.GNAGA_MOROCCAN -> 104
    AfricanPercGenre.AFRO_HOUSE_TRIBAL -> 123
    AfricanPercGenre.SHONA_MBIRA_ZIM -> 116
    AfricanPercGenre.SENEGAL_SABAR -> 134
    AfricanPercGenre.GHANA_KPATSA_EWE -> 120
    AfricanPercGenre.NIGERIA_FUJI_BATA -> 126
    AfricanPercGenre.SOUTH_AFRICA_GQOM -> 125
    AfricanPercGenre.DESERT_TUAREG_TINDE -> 102
    AfricanPercGenre.SHATTA -> 99
    AfricanPercGenre.BELE -> 100
    AfricanPercGenre.GWO_KA -> 110
    AfricanPercGenre.ANY -> 116
}

fun AsianPercGenre.suggestedBpm(): Int = when (this) {
    AsianPercGenre.TAIKO_MATSURI -> 126
    AsianPercGenre.JAVANESE_GAMELAN -> 88
    AsianPercGenre.BALINESE_KECAK -> 136
    AsianPercGenre.CHINESE_OPERA_PERC -> 122
    AsianPercGenre.KOREAN_SAMULNORI -> 132
    AsianPercGenre.ZEN_TEMPLE -> 74
    AsianPercGenre.OKINAWA_EISA -> 118
    AsianPercGenre.TIBETAN_SINGING -> 68
    AsianPercGenre.INDIAN_MRIDANGAM -> 106
    AsianPercGenre.VIETNAMESE_DAN_DA -> 94
    AsianPercGenre.KABUKI_HAYASHI -> 116
    AsianPercGenre.BHANGRA_DHOL_PUNJAB -> 134
    AsianPercGenre.THAI_PIPHAT -> 104
    AsianPercGenre.SHAKUHACHI_LOFI_ZEN -> 80
    AsianPercGenre.ANY -> 118
    AsianPercGenre.KERALA_CHENDA -> 128
    AsianPercGenre.BIANZHONG_COURT -> 80
}

data class KitShapingConfig(
    val dynamics: KitDynamicsMode = KitDynamicsMode.HARD_127,
    val tailLimit: TailLimitMode = TailLimitMode.FULL,
    val seed: Int = 404,
    val masterColor: MasterColorMode = MasterColorMode.CLEAN
)

data class PadRenderRecipe(
    val velocity: Int,
    val tailLimit: TailLimitMode,
    val masterColor: MasterColorMode,
    val profile: SynthesisRenderProfile = SynthesisRenderProfile.ORIGINAL,
    val referenceBalance: Boolean = false,
    val interactive: Boolean = false,
    val attackDb: Int = 0, val bodyDb: Int = 0, val tailDb: Int = 0,
    val ensembleBalance: Boolean = false
)

data class KitTuning(val rootNote: Int, val scale: MusicalScale)

object KitShaper {
    private val previewCache = KitPreviewCache()
    private val rawSynthCache = RawSynthCache()

    /** Release regenerable buffers only. No user pad or session data lives here. */
    fun releaseRenderCaches() {
        previewCache.clear()
        rawSynthCache.clear()
        Sub808Synth.clearPreviewCache()
        ReggaeSkankSynth.clearPreviewCache()
        WavFileDecoder.clearKernelCache()
    }

    // Start longer/heavier voices early so a late tail doesn't hold up the whole parallel batch.
    private fun estimatedRenderCost(pad: KitPad): Float {
        if (pad.modalPatch != null || pad.additivePatch != null) return pad.modalAdditiveCost()
        pad.hybridPatch?.let { return it.decayMs * (if (it.bodyMode == HybridBodyMode.MODAL_COMB) 1.3f else 1.0f) }
        pad.sub808Patch?.let { sub ->
            val heavy = sub.drive > 0.35f || sub.driveCharacter == DriveCharacter.WAVEFOLD
            return sub.decayMs * (if (heavy) 4f else 2f)
        }
        pad.malletPatch?.let { return it.decayMs * 2.2f }
        pad.skankPatch?.let { return it.decayMs * (if (it.articulation == ReggaeSkankArticulation.DOUBLE) 2.4f else 1.5f) }
        pad.sfxPatch?.let { return it.decayMs * 1.2f }
        pad.arcadePatch?.let { return it.decayMs * 1.2f }
        pad.glitchPatch?.let { return it.decayMs * 1.2f }
        pad.fmPatch?.let { return it.decayMs * 1.5f }
        pad.africanPercPatch?.let { return it.decayMs * 1.4f }
        pad.asianPercPatch?.let { return it.decayMs * 1.4f }
        pad.membranePatch?.let { return it.decayMs * 1.4f }
        pad.percPatch?.let { return it.decayMs * 1.4f }
        pad.drumPatch?.let { return it.decayMs * 1.2f }
        pad.chipPatch?.let { return it.decayMs * 0.8f }
        pad.vintageDrumPatch?.let { return 350f }
        return 0f
    }

    fun shapeKit(
        pads: List<KitPad>,
        dynamics: KitDynamicsMode,
        tailLimit: TailLimitMode,
        seed: Int,
        masterColor: MasterColorMode = MasterColorMode.CLEAN,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        maxParallelism: Int = Int.MAX_VALUE,
        profile: SynthesisRenderProfile = SynthesisRenderProfile.default,
        previewStandardRate: Boolean = false,
        onPadReady: ((KitPad) -> Unit)? = null,
        priorityPad: Int? = null,
        heldPads: List<KitPad> = emptyList(),
        previousPads: List<KitPad> = emptyList(),
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        checkCancelled()
        val rng = Random(seed xor 0x5A17)
        val order = pads.indices.filterTo(ArrayList<Int>(pads.size)) { pads[it].padIndex in activePadIndices }
        if (order.isEmpty()) return pads
        // Consume a velocity for every slot so partial rolls match full rolls.
        val velocities = IntArray(pads.size) { i ->
            pickVelocityForPad(pads[i], dynamics, rng, profile.expressive)
        }
        // Resolve held-pad collisions once in slot order, before cost sorting and parallel work.
        val prepared = if (!profile.expressive || heldPads.isEmpty()) pads else {
            val result = pads.toMutableList()
            val chosen = heldPads.filterTo(ArrayList<KitPad>()) { it.padIndex !in activePadIndices }
            for (i in order) {
                checkCancelled()
                val pad = pads[i]
                // Only partial rolls have external context. A full seed remains replayable.
                val previous = previousPads.getOrNull(pad.padIndex)?.takeIf { it.padIndex == pad.padIndex }
                if (!pad.preserveRenderedAudio && pad.pcm.isEmpty() &&
                    pad.vintageDrumPatch == null && pad.chipPatch == null) {
                    if (previous != null && pad.similarHit(previous)) {
                        chosen.add(previous)
                        result[i] = pad.separateStrike(chosen)
                        chosen.removeAt(chosen.lastIndex)
                    } else if (pad.hybridPatch == null && heldPads.any { pad.similarHit(it) }) {
                        result[i] = pad.separateStrike(chosen)
                    }
                }
                chosen.add(result[i])
            }
            result
        }
        // Preserve the seed stream. Borrow only a bounded dynamic offset from held strokes.
        if (profile.expressive && heldPads.isNotEmpty() && dynamics != KitDynamicsMode.HARD_127) {
            for (i in order) {
                val pad = pads[i]
                if (pad.vintageDrumPatch != null || pad.chipPatch != null) continue
                var weight = 0
                var sum = 0
                for (held in heldPads) {
                    val velocity = held.renderRecipe?.velocity ?: continue
                    val j = pads.indexOfFirst { it.padIndex == held.padIndex }
                    if (j < 0 || held.padIndex in activePadIndices || velocity !in 1..127) continue
                    val w = if (held.voice != null && held.voice == pad.voice) 3 else 1
                    sum += (velocity - velocities[j]).coerceIn(-18, 18) * w
                    weight += w
                }
                if (weight > 0) velocities[i] = (velocities[i] + sum / (3 * weight)).coerceIn(1, 127)
            }
        }
        if (order.size >= 4 && maxParallelism > 1) {
            order.sortByDescending { estimatedRenderCost(prepared[it]) }
        }
        if (priorityPad != null) {
            val at = order.indexOfFirst { pads[it].padIndex == priorityPad }
            if (at > 0) order.add(0, order.removeAt(at))
        }
        val shaped = AudioRenderWorkers.mapIndexed(order, maxParallelism) { _, index ->
            checkCancelled()
            shapePreviewPad(
                prepared[index],
                PadRenderRecipe(velocities[index], tailLimit, masterColor, profile,
                    referenceBalance = profile.expressive, interactive = previewStandardRate,
                    attackDb = pads[index].renderRecipe?.attackDb ?: 0,
                    bodyDb = pads[index].renderRecipe?.bodyDb ?: 0,
                    tailDb = pads[index].renderRecipe?.tailDb ?: 0,
                    ensembleBalance = pads[index].renderRecipe?.ensembleBalance ?: profile.expressive),
                checkCancelled,
                previewStandardRate = previewStandardRate
            ).also {
                checkCancelled()
                onPadReady?.invoke(it)
            }
        }
        return pads.toMutableList().apply { order.forEachIndexed { index, position -> this[position] = shaped[index] } }
    }

    fun recreatePad(pad: KitPad, checkCancelled: () -> Unit): KitPad {
        val recipe = checkNotNull(pad.renderRecipe)
        check(hasPatch(pad))
        checkCancelled()
        return shapePad(pad.copy(pcm = OfflineFloatAdmission.shorts(0), stereoPcm = null, preserveRenderedAudio = false), recipe, checkCancelled, previewStandardRate = recipe.interactive)
    }

    /** Isolated edits retain the original strike. Explicit rolls still use shapeKit. */
    fun shapeEditedPad(
        pad: KitPad, dynamics: KitDynamicsMode, tailLimit: TailLimitMode, seed: Int,
        masterColor: MasterColorMode, previewStandardRate: Boolean = false,
        checkCancelled: () -> Unit = {}
    ): KitPad {
        val recipe = pad.renderRecipe
        if (recipe != null && !usesStoredAudio(pad) && pad.vintageDrumPatch == null) {
            checkCancelled()
            val updatedRecipe = recipe.copy(
                tailLimit = tailLimit,
                masterColor = masterColor,
                interactive = previewStandardRate
            )
            return shapePreviewPad(pad, updatedRecipe, checkCancelled, previewStandardRate = previewStandardRate)
        }
        return shapeKit(listOf(pad), dynamics, tailLimit, seed, masterColor,
            previewStandardRate = previewStandardRate, checkCancelled = checkCancelled).first()
    }

    private fun shapePreviewPad(
        pad: KitPad,
        recipe: PadRenderRecipe,
        checkCancelled: () -> Unit,
        previewStandardRate: Boolean = false
    ): KitPad {
        if (previewStandardRate || usesStoredAudio(pad) || pad.vintageDrumPatch != null || !hasPatch(pad)) {
            return shapePad(pad, recipe, checkCancelled, previewStandardRate = previewStandardRate)
        }
        val key = pad.previewRenderKey(recipe)
        previewCache.get(key, false)?.let { cached ->
            return OfflineFloatAdmission.run {
                checkCancelled()
                pad.copy(
                    pcm = cached.mono.copyInto(OfflineFloatAdmission.shorts(cached.mono.size)),
                    stereoPcm = cached.stereo?.let { it.copyInto(OfflineFloatAdmission.shorts(it.size)) },
                    renderRecipe = recipe
                )
            }
        }
        val shaped = shapePad(pad, recipe, checkCancelled, false)
        checkCancelled()
        // Keep committed 96 kHz kit previews from being evicted by continuous knob-drag frames.
        previewCache.put(key, shaped, false)
        return shaped
    }

    private fun shapePad(
        pad: KitPad,
        recipe: PadRenderRecipe,
        checkCancelled: () -> Unit,
        previewStandardRate: Boolean = false
    ): KitPad = OfflineFloatAdmission.run {
        val effectiveProfile = if (previewStandardRate && !recipe.profile.dynamicExcitation)
            SynthesisRenderProfile.ORIGINAL else recipe.profile
        SynthesisRenderProfile.at(effectiveProfile) {
            OfflineRenderRate.withInteractivePreview(previewStandardRate) {
                shapePadAdmitted(pad, recipe, checkCancelled, previewStandardRate = previewStandardRate)
            }
        }
    }

    private fun shapePadAdmitted(
        pad: KitPad,
        recipe: PadRenderRecipe,
        checkCancelled: () -> Unit,
        previewStandardRate: Boolean = false
    ): KitPad {
        pad.vintageDrumPatch?.takeIf { it.isMachineVoice && (!pad.preserveRenderedAudio || pad.renderRecipe != null) }?.let {
            val pcm = OfflineRenderRate.at(OfflineRenderRate.STANDARD) {
                VintageDrumSynth.render(it, checkCancelled = checkCancelled)
            }
            return pad.copy(
                pcm = pcm,
                stereoPcm = null,
                renderRecipe = PadRenderRecipe(127, TailLimitMode.FULL, MasterColorMode.CLEAN)
            )
        }
        val (vel, tailLimit, masterColor) = recipe
        val procedural = hasPatch(pad)
        // Procedural kits use the same native float shaping chain as HD export.
        // Stored/imported audio keeps the historical PCM path.
        if (procedural && !usesStoredAudio(pad)) {
            val source = pad.copy(renderRecipe = recipe)
            val malletDirect = pad.malletPatch != null && recipe.profile == SynthesisRenderProfile.ORIGINAL
            val directRate = previewStandardRate || malletDirect
            val (raw, channels) = if (directRate) {
                val render: () -> Pair<FloatArray, Int> = {
                    resolvePadFloatForExport(source, listOf(source), null,
                        pad.stereoPcm != null, checkCancelled, OfflineRenderRate.STANDARD)
                }
                if (malletDirect) MalletBarSynth.withDirectRate(render) else render()
            } else {
                resolvePadFloatForExport(source, listOf(source), null,
                    pad.stereoPcm != null, checkCancelled, OfflineRenderRate.HIGH)
            }
            checkCancelled()
            val worldPercussion = pad.isWorldPercussion()
            val refinedFm = pad.fmPatch?.takeIf { it.refined }
            val pcm = if (!directRate && !worldPercussion && refinedFm == null) {
                ExportRateConverter.halfRatePreview(raw, channels, checkCancelled)
            } else {
                // Percussion and refined FM need their peak measured after decimation, before quantization.
                val samples = if (directRate) raw else ExportRateConverter.halfRate(raw, channels, checkCancelled)
                val preview = if (worldPercussion) reservePercussionHeadroomFloat(samples) else samples
                val fmScale = if (!directRate && refinedFm != null) {
                    val ceiling = refinedFm.previewHeadroom.peak * fmCeilingScale(refinedFm, vel)
                    if (ceiling <= 0f) 0f else {
                        var peak = ceiling
                        for (i in preview.indices) {
                            RenderCancellation.checkpoint(i)
                            val a = kotlin.math.abs(preview[i])
                            if (a.isFinite() && a > peak) peak = a
                        }
                        if (peak > ceiling) ceiling / peak else 1f
                    }
                } else 1f
                val output = OfflineFloatAdmission.shorts(preview.size)
                for (i in preview.indices) {
                    RenderCancellation.checkpoint(i)
                    output[i] = ((preview[i] * fmScale).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                }
                output
            }
            checkCancelled()
            PreviewEdgeFade.apply(pcm, channels, OfflineRenderRate.STANDARD)
            val mono = if (channels == 2) {
                val output = OfflineFloatAdmission.shorts(pcm.size / 2)
                for (i in output.indices) {
                    RenderCancellation.checkpoint(i)
                    output[i] = ((pcm[i * 2].toInt() + pcm[i * 2 + 1].toInt()) / 2).toShort()
                }
                output
            } else pcm
            return pad.copy(pcm = mono, stereoPcm = pcm.takeIf { channels == 2 }, renderRecipe = recipe)
        }
        val stereo = pad.stereoPcm
        val padGain = patchLevel(pad)
        if (stereo != null && stereo.isNotEmpty() && (!hasPatch(pad) || vel == 127)) {
            val rate = DrumSynth.SAMPLE_RATE
            require(stereo.size % 2 == 0) { "Incomplete stereo frame" }
            val frames = stereo.size / 2
            val kept = tailFrames(frames, tailLimit.maxSeconds, rate)
            val l = OfflineFloatAdmission.shorts(kept)
            val r = OfflineFloatAdmission.shorts(kept)
            for (i in 0 until kept) {
                if ((i and 4095) == 0) checkCancelled()
                l[i] = stereo[i * 2]
                r[i] = stereo[i * 2 + 1]
            }
            if (kept < frames) fadeEnd(kept, rate) { i, gain ->
                l[i] = (l[i] * gain).toInt().toShort()
                r[i] = (r[i] * gain).toInt().toShort()
            }
            val left = applyVoiceSpectralPolish(l, pad, rate, checkCancelled)
            val right = applyVoiceSpectralPolish(r, pad, rate, checkCancelled)
            val interleaved = OfflineFloatAdmission.shorts(left.size * 2) { if (it % 2 == 0) left[it / 2] else right[it / 2] }
            val colored = MasterColorProcessor.processInterleaved(interleaved, 2, masterColor, rate, checkCancelled)
            val velocity = vel.coerceIn(1, 127) / 127.0
            val offset = (20 * kotlin.math.log10(0.28 + 0.72 * Math.pow(velocity, 1.3))).toFloat()
            val rawShaped = KitHeadroom.matchHeadroom(colored, voiceHeadroomDbfs(pad) + offset, postGain = padGain.toDouble().coerceIn(0.0, 1.0), checkCancelled = checkCancelled)
            val shaped = when {
                pad.isWorldPercussion() -> reservePercussionHeadroom(rawShaped)
                pad.fmPatch?.refined == true -> clampFmCeilingShort(rawShaped, pad.fmPatch, vel, checkCancelled)
                else -> rawShaped
            }
            val mono = OfflineFloatAdmission.shorts(shaped.size / 2) { ((shaped[it * 2].toInt() + shaped[it * 2 + 1]) / 2).toShort() }
            return pad.copy(pcm = mono, stereoPcm = shaped, renderRecipe = null)
        }
        val useCachedPcm = vel == 127 && pad.pcm.isNotEmpty() &&
            (masterColor == MasterColorMode.CLEAN || padGain >= 0.999f || !procedural)
        val basePcm = if (useCachedPcm) {
            pad.pcm
        } else {
            when {
                pad.drumPatch != null -> DrumSynth.render(pad.drumPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                pad.fmPatch != null -> FmDrumSynth.render(pad.fmPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                pad.modalPatch != null -> ModalDrumSynth.render(pad.modalPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                pad.hybridPatch != null -> HybridDrumSynth.render(pad.hybridPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                pad.chipPatch != null -> ChipDrumSynth.render(pad.chipPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                pad.additivePatch != null -> AdditiveDrumSynth.render(pad.additivePatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                pad.percPatch != null -> HandPercSynth.render(pad.percPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                pad.membranePatch != null -> MembraneDrumSynth.renderPad(pad.membranePatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                pad.africanPercPatch != null -> AfricanPercSynth.renderPad(pad.africanPercPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                pad.asianPercPatch != null -> AsianPercSynth.renderPad(pad.asianPercPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                pad.malletPatch != null -> MalletBarSynth.render(pad.malletPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                pad.skankPatch != null -> ReggaeSkankSynth.render(pad.skankPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                pad.sfxPatch != null -> SfxSynth.render(pad.sfxPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                pad.arcadePatch != null -> ArcadeSynth.render(pad.arcadePatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                pad.glitchPatch != null -> GlitchSynth.render(pad.glitchPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                pad.vintageDrumPatch != null -> VintageDrumSynth.render(pad.vintageDrumPatch.copy(level = 1f), velocity = vel, checkCancelled = checkCancelled)
                pad.sub808Patch != null -> Sub808Synth.render(
                    patch = pad.sub808Patch.copy(level = 1f),
                    overrideNote = pad.sub808Patch.rootNote,
                    velocity = vel,
                    fromNote = pad.sub808Patch.glideFromNote,
                    checkCancelled = checkCancelled
                )
                else -> scalePcmLinear(pad.pcm, vel / 127.0)
            }
        }
        val trimmed = applyTailLimit(basePcm, tailLimit.maxSeconds, DrumSynth.SAMPLE_RATE)
        val polished = applyVoiceSpectralPolish(trimmed, pad, DrumSynth.SAMPLE_RATE)
        val voiceBaseDbfs = voiceHeadroomDbfs(pad)
        val dynamic = vel.coerceIn(1, 127) / 127.0
        val velOffsetDb = (20.0 * kotlin.math.log10(0.28 + 0.72 * Math.pow(dynamic, 1.3))).toFloat()
        val targetDbfs = voiceBaseDbfs + velOffsetDb
        val colored = MasterColorProcessor.process(polished, masterColor, DrumSynth.SAMPLE_RATE, checkCancelled)
        val scaled = KitHeadroom.matchHeadroom(colored, targetRmsDbfs = targetDbfs, postGain = padGain.toDouble().coerceIn(0.0, 1.0), checkCancelled = checkCancelled)
        return pad.copy(
            pcm = when {
                pad.isWorldPercussion() -> reservePercussionHeadroom(scaled)
                pad.fmPatch?.refined == true -> clampFmCeilingShort(scaled, pad.fmPatch, vel, checkCancelled)
                else -> scaled
            },
            stereoPcm = null,
            renderRecipe = null
        )
    }

    private fun voicePolishSettings(pad: KitPad, size: Int): Pair<Double, Double>? {
        if (size < 64 || pad.sub808Patch != null || pad.vintageDrumPatch != null || pad.drumPatch?.rhythmModel != null ||
            pad.chipPatch?.let {
                it.dmgApu || it.megaDrivePsg || it.sid6581 || it.sid8580 || it.saa1099 || it.amigaPaula ||
                    it.pokeyProgramVersion != 0 || it.ay38910 || it.huc6280 ||
                    it.nesProgramVersion >= NesChipKit.CURRENT_VERSION
            } == true
        ) return null
        val voice = pad.drumPatch?.voice
            ?: pad.fmPatch?.voice
            ?: pad.modalPatch?.voice
            ?: pad.hybridPatch?.voice
            ?: pad.chipPatch?.voice
            ?: pad.additivePatch?.voice
            ?: return null
        return when (voice) {
            DrumVoice.SNARE, DrumVoice.CLAP, DrumVoice.RIMSHOT -> 95.0 to 0.09
            DrumVoice.CLOSED_HAT, DrumVoice.OPEN_HAT, DrumVoice.SHAKER, DrumVoice.CYMBAL -> 260.0 to 0.14
            else -> null
        }
    }

    private inline fun polishSamples(
        size: Int,
        sampleRate: Int,
        hpHz: Double,
        airGain: Double,
        checkCancelled: () -> Unit,
        sampleAt: (Int) -> Double,
        writeSample: (Int, Double) -> Unit
    ) {
        val hpAlpha = 1.0 - kotlin.math.exp(-2.0 * kotlin.math.PI * hpHz / sampleRate)
        val airAlpha = 1.0 - kotlin.math.exp(-2.0 * kotlin.math.PI * 10000.0 / sampleRate)
        var hpLp = 0.0
        var airLp = 0.0
        for (i in 0 until size) {
            RenderCancellation.checkpoint(i)
            if ((i and 1023) == 0) checkCancelled()
            val x = sampleAt(i)
            hpLp += hpAlpha * (x - hpLp)
            val cleaned = x - hpLp
            airLp += airAlpha * (cleaned - airLp)
            writeSample(i, cleaned + (cleaned - airLp) * airGain)
        }
        writeSample(0, 0.0)
        writeSample(size - 1, 0.0)
    }

    private fun applyVoiceSpectralPolish(
        pcm: ShortArray,
        pad: KitPad,
        sampleRate: Int,
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        val (hpHz, airGain) = voicePolishSettings(pad, pcm.size) ?: return pcm
        val out = OfflineFloatAdmission.shorts(pcm.size)
        polishSamples(pcm.size, sampleRate, hpHz, airGain, checkCancelled, { pcm[it].toDouble() / 32767.0 }) { index, value ->
            out[index] = (value * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    fun applyVoiceSpectralPolishFloat(
        pcm: FloatArray,
        pad: KitPad,
        sampleRate: Int,
        checkCancelled: () -> Unit = {},
        inPlace: Boolean = false
    ): FloatArray {
        val (hpHz, airGain) = voicePolishSettings(pad, pcm.size) ?: return pcm
        val out = if (inPlace) pcm else OfflineFloatAdmission.floats(pcm.size)
        polishSamples(pcm.size, sampleRate, hpHz, airGain, checkCancelled, { pcm[it].toDouble() }) { index, value ->
            out[index] = value.coerceIn(-1.0, 1.0).toFloat()
        }
        return out
    }

    // Conservative trims from 200 ms weighted archive medians (docs/fm-old-calibration.md).
    // Apply after the soft limiter so velocity, drive and bright/dark contrasts stay intact.
    // FM has its own voice ceilings. OLD and stored audio bypass this chain.
    private fun patchLevel(pad: KitPad): Float =
        pad.drumPatch?.level ?: pad.fmPatch?.level ?: pad.modalPatch?.level ?: pad.hybridPatch?.level ?:
        pad.chipPatch?.level ?: pad.additivePatch?.level ?: pad.percPatch?.level ?: pad.membranePatch?.level ?:
        pad.africanPercPatch?.level ?: pad.asianPercPatch?.level ?: pad.malletPatch?.level ?:
        pad.sfxPatch?.level ?: pad.arcadePatch?.level ?: pad.glitchPatch?.level ?: pad.skankPatch?.level ?: pad.vintageDrumPatch?.level ?: pad.sub808Patch?.level ?: 1f

    // Peak relative to the first 120 ms including silence. See docs/strike-dynamics.csv.
    private fun crestReference(pad: KitPad): Double {
        if (pad.vintageDrumPatch != null || pad.chipPatch != null || pad.sub808Patch != null ||
            pad.drumPatch?.rhythmModel != null || pad.articulation == VoiceArticulation.MUTED) return 0.0
        pad.percPatch?.let {
            if (it.articulation != HandPercArticulation.OPEN) return 0.0
            return when (it.body) {
                HandPercBody.CONGA -> 12.8
                HandPercBody.BONGO -> 16.5
                else -> 0.0
            }
        }
        if (pad.africanPercPatch?.voiceType == AfricanPercVoice.SHEKERE_RATTLE) return 17.8
        val id = pad.hybridPatch?.voicingId
        val boom = id == HybridVoicing.BOOM.id
        val trap = id == HybridVoicing.HOODTRAP.id || id == HybridVoicing.DRILL.id
        return when (pad.voice) {
            DrumVoice.KICK -> if (boom) 6.6 else if (trap) 6.4 else 7.2
            DrumVoice.SNARE -> when {
                pad.fmPatch?.ghost == true || pad.hybridPatch?.stroke == 2 || pad.additivePatch != null && pad.padIndex == 12 -> 0.0
                boom -> 11.4
                trap -> 13.7
                else -> 12.5
            }
            DrumVoice.TOM -> if (trap) 9.9 else 10.5
            DrumVoice.CLAP -> if (boom) 13.5 else 12.9
            DrumVoice.CLOSED_HAT -> if (boom) 16.1 else 16.5
            DrumVoice.SHAKER -> 14.7
            DrumVoice.CYMBAL -> if (pad.articulation == VoiceArticulation.RIDE || pad.hybridPatch?.stroke == 1)
                (if (trap) 11.6 else 15.1) else 0.0
            else -> 0.0
        }
    }

    private fun referenceGain(pad: KitPad): Double = when {
        pad.asianPercPatch != null -> .750  // -2.5 dB
        pad.africanPercPatch != null -> .794 // -2 dB
        pad.drumPatch != null || pad.sub808Patch != null -> .841 // -1.5 dB
        pad.additivePatch != null -> .891 // -1 dB
        pad.percPatch != null || pad.membranePatch != null || pad.malletPatch != null -> .944 // -0.5 dB
        else -> 1.0
    }

    private fun voiceHeadroomDbfs(pad: KitPad): Float {
        if (pad.sub808Patch != null) return -13.5f
        if (pad.africanPercPatch != null) {
            return if (pad.africanPercPatch.voiceType == AfricanPercVoice.SHEKERE_RATTLE) -18.0f else -14.5f
        }
        if (pad.asianPercPatch != null) {
            return when (pad.asianPercPatch.voiceType) {
                AsianPercVoice.CHAPPA_CYMBAL, AsianPercVoice.TAIKO_RIM, AsianPercVoice.HYOSHIGI_CLACK -> -17.5f
                else -> -14.5f
            }
        }
        if (pad.membranePatch != null) {
            return if (pad.membranePatch.role == MembranePadRole.RIM_CLICK) -17.5f else -14.0f
        }
        pad.vintageDrumPatch?.let { vp ->
            if (!VintageDrumSynth.hasActivePreset(vp.presetId)) return -15.5f
            val fam = VintageDrumSynth.presetInfo(vp.presetId).familyId
            return when (fam) {
                0 -> -13.5f // Kick
                1, 4 -> -14.5f // Snare / Clap
                3, 6 -> -18.0f // Hi-Hat / Cymbal / Shaker
                else -> -15.5f
            }
        }
        pad.malletPatch?.let {
            val base = if (!it.refined) -15.0f else if (it.instrument == MalletInstrument.VIBRAPHONE) -20.0f else -18.0f
            return base + it.articulation.headroomOffsetDb
        }
        pad.skankPatch?.let { return -16.5f }
        pad.sfxPatch?.let { return -15.5f }
        pad.arcadePatch?.let { return -15.5f }
        pad.glitchPatch?.let { return -15.5f }
        if (pad.percPatch != null) {
            return if (pad.percPatch.body == HandPercBody.SHAKER_GUIRO) -18.5f else -14.5f
        }
        pad.fmPatch?.takeIf { it.refined }?.let { return it.previewHeadroom.targetDbfs }
        val voice = pad.drumPatch?.voice
            ?: pad.fmPatch?.voice
            ?: pad.modalPatch?.voice
            ?: pad.hybridPatch?.voice
            ?: pad.chipPatch?.voice
            ?: pad.additivePatch?.voice
        return when (voice) {
            // Raise the RMS target here because the main HYB kick already approaches unity gain.
            DrumVoice.KICK -> -13.5f + when (pad.hybridPatch?.voicingId) {
                HybridVoicing.JUNGLE.id -> .7f
                HybridVoicing.PHONK.id -> .8f
                HybridVoicing.HOODTRAP.id -> .8f
                HybridVoicing.DRILL.id -> .75f
                else -> 0f
            }
            DrumVoice.SNARE, DrumVoice.CLAP ->
                if (pad.hybridPatch?.voicingId == HybridVoicing.BOOM.id && pad.padIndex == 10) -15.5f else -14.5f
            DrumVoice.OPEN_HAT -> if (pad.hybridPatch?.voicingId == HybridVoicing.BOOM.id) -19f else -18.5f
            DrumVoice.CLOSED_HAT, DrumVoice.SHAKER, DrumVoice.CYMBAL -> -18.5f
            else -> -15.5f
        }
    }

    private fun pickVelocityForPad(pad: KitPad, mode: KitDynamicsMode, rng: Random, expressive: Boolean): Int {
        val melodic = pad.malletPatch != null
        val index = pad.padIndex
        val base = when (mode) {
            KitDynamicsMode.HARD_127 -> return 127
            KitDynamicsMode.DYNAMIC -> when {
                melodic -> rng.nextInt(96, 125)
                index == 0 || index == 2 || index == 3 -> rng.nextInt(118, 128)
                else -> rng.nextInt(85, 115)
            }
            KitDynamicsMode.WARM -> if (melodic) rng.nextInt(76, 105) else rng.nextInt(70, 101)
        }
        // Keep the original draw sequence for partial rolls and stored recipes.
        if (!expressive || melodic || pad.chipPatch != null || pad.vintageDrumPatch != null ||
            pad.drumPatch != null || mode != KitDynamicsMode.DYNAMIC) return base
        return when (pad.articulation) {
            VoiceArticulation.PEDAL, VoiceArticulation.MUTED -> base - 14
            VoiceArticulation.SIDESTICK, VoiceArticulation.BACKWARD -> base - 8
            VoiceArticulation.SLAP -> minOf(127, base + 6)
            else -> when (pad.voice) {
                DrumVoice.SHAKER, DrumVoice.CLOSED_HAT -> minOf(110, base - 4)
                DrumVoice.CYMBAL, DrumVoice.OPEN_HAT -> minOf(114, base)
                else -> base
            }
        }
    }

    private fun scalePcmLinear(pcm: ShortArray, gain: Double): ShortArray {
        if (kotlin.math.abs(gain - 1.0) < 1e-5) return pcm
        val out = OfflineFloatAdmission.shorts(pcm.size)
        for (i in pcm.indices) {
            out[i] = (pcm[i] * gain).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // A single raised-cosine curve for PCM, Float32 and both stereo channels.
    private val fadeCurve by lazy { DoubleArray(4097) { .5 * (1.0 + cos(PI * it / 4096.0)) } }

    private fun tailFrames(size: Int, limit: Float?, rate: Int): Int =
        if (limit == null || !limit.isFinite()) size
        else minOf(size, (limit * rate).toInt().coerceAtLeast(rate / 20))

    private inline fun fadeEnd(size: Int, rate: Int, write: (Int, Double) -> Unit) {
        val n = maxOf(size / 4, (rate * .015).toInt()).coerceAtMost(size)
        val curve = fadeCurve
        val scale = curve.lastIndex.toDouble() / (n - 1).coerceAtLeast(1)
        for (i in 0 until n) {
            RenderCancellation.checkpoint(i)
            val pos = i * scale
            val j = pos.toInt().coerceAtMost(curve.lastIndex - 1)
            val gain = if (i == n - 1) 0.0 else curve[j] + (pos - j) * (curve[j + 1] - curve[j])
            write(size - n + i, gain)
        }
    }

    private fun applyTailLimit(pcm: ShortArray, maxSeconds: Float?, sampleRate: Int): ShortArray {
        val size = tailFrames(pcm.size, maxSeconds, sampleRate)
        if (size == pcm.size) return pcm
        val out = pcm.copyOf(size)
        fadeEnd(size, sampleRate) { i, gain -> out[i] = (out[i] * gain).toInt().toShort() }
        return out
    }

    private fun applyTailLimitFloat(pcm: FloatArray, maxSeconds: Float?, sampleRate: Int): FloatArray {
        val size = tailFrames(pcm.size, maxSeconds, sampleRate)
        if (size == pcm.size) return pcm
        val out = OfflineFloatAdmission.copy(pcm, size)
        fadeEnd(size, sampleRate) { i, gain -> out[i] = (out[i] * gain).toFloat() }
        return out
    }

    fun hasPatch(pad: KitPad): Boolean =
        pad.drumPatch != null || pad.fmPatch != null || pad.modalPatch != null || pad.hybridPatch != null ||
            pad.chipPatch != null || pad.additivePatch != null ||
            pad.percPatch != null ||
            pad.membranePatch != null ||
            pad.africanPercPatch != null || pad.asianPercPatch != null ||
            pad.malletPatch != null ||
            pad.skankPatch != null ||
            pad.sfxPatch != null ||
            pad.arcadePatch != null ||
            pad.glitchPatch != null ||
            pad.vintageDrumPatch != null ||
            pad.sub808Patch != null

    fun usesStoredAudio(pad: KitPad): Boolean =
        !hasPatch(pad) || (pad.preserveRenderedAudio && pad.renderRecipe == null)

    private fun renderPatchFloat(pad: KitPad, velocity: Int, checkCancelled: () -> Unit): FloatArray {
        // Native float paths bypass the legacy PCM16 shadow buffers.
        pad.drumPatch?.let { return VaVoiceRenderer.renderFloat(it.copy(level = 1f), velocity, checkCancelled) }
        pad.fmPatch?.let { return FmVoiceRenderer.renderFloat(it.copy(level = 1f), velocity, checkCancelled) }
        pad.modalPatch?.let { return ModalVoiceRenderer.renderFloat(it.copy(level = 1f), velocity, checkCancelled) }
        pad.hybridPatch?.let { return HybridDrumSynth.renderFloat(it.copy(level = 1f), velocity, checkCancelled) }
        pad.additivePatch?.let { return AdditiveVoiceRenderer.renderFloat(it.copy(level = 1f), velocity, checkCancelled) }
        pad.skankPatch?.let { return ReggaeSkankSynth.renderFloat(it.copy(level = 1f), sampleRate = OfflineRenderRate.current, velocity = velocity, checkCancelled = checkCancelled) }
        pad.sfxPatch?.let { return SfxSynth.renderFloat(it.copy(level = 1f), sampleRate = OfflineRenderRate.current, velocity = velocity, checkCancelled = checkCancelled) }
        pad.arcadePatch?.let { return ArcadeSynth.renderFloat(it.copy(level = 1f), sampleRate = OfflineRenderRate.current, velocity = velocity, checkCancelled = checkCancelled) }
        pad.glitchPatch?.let { return GlitchSynth.renderFloat(it.copy(level = 1f), sampleRate = OfflineRenderRate.current, velocity = velocity, checkCancelled = checkCancelled) }
        pad.vintageDrumPatch?.let { return VintageDrumSynth.renderFloat(it.copy(level = 1f), velocity, checkCancelled) }
        val render: () -> ShortArray = {
            when {
                pad.chipPatch != null -> ChipDrumSynth.render(pad.chipPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.percPatch != null -> HandPercSynth.render(pad.percPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.membranePatch != null -> MembraneDrumSynth.renderPad(pad.membranePatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.africanPercPatch != null -> AfricanPercSynth.renderPad(pad.africanPercPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.asianPercPatch != null -> AsianPercSynth.renderPad(pad.asianPercPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.malletPatch != null -> MalletBarSynth.render(pad.malletPatch.copy(level = 1f), velocity = velocity, checkCancelled = checkCancelled)
                pad.sub808Patch != null -> Sub808Synth.render(
                    patch = pad.sub808Patch.copy(level = 1f),
                    overrideNote = pad.sub808Patch.rootNote,
                    velocity = velocity,
                    fromNote = pad.sub808Patch.glideFromNote,
                    checkCancelled = checkCancelled
                )
                else -> error("No procedural patch for pad ${pad.padIndex}")
            }
        }
        return FloatRenderCapture.direct(render)
    }

    /**
     * Convenience single-pad overload returning the mono/interleaved Float32 export array directly.
     */
    fun resolvePadFloatForExport(
        pad: KitPad,
        dynamics: KitDynamicsMode = KitDynamicsMode.HARD_127,
        tailLimit: TailLimitMode = TailLimitMode.FULL,
        seed: Int = 404,
        masterColor: MasterColorMode = MasterColorMode.CLEAN,
        exportStereo: Boolean = false,
        checkCancelled: () -> Unit = {}
    ): FloatArray = resolvePadFloatForExport(
        pad = pad,
        padsInKit = listOf(pad),
        config = KitShapingConfig(dynamics = dynamics, tailLimit = tailLimit, seed = seed, masterColor = masterColor),
        exportStereo = exportStereo,
        checkCancelled = checkCancelled
    ).first

    /** Select the real stored channel layout before making any sample-rate conversion. */
    fun resolveStoredPadFloat(
        pad: KitPad,
        exportStereo: Boolean,
        allowPcmFallback: Boolean,
        checkCancelled: () -> Unit = {}
    ): Pair<FloatArray, Int>? {
        checkCancelled()
        val stereo = pad.stereoPcm?.takeIf { exportStereo && pad.pcm.isNotEmpty() && it.isNotEmpty() }
        if (stereo != null) {
            require(stereo.size % 2 == 0) { "Invalid stored stereo PCM layout" }
            val samples = pad.storedStereoFloat() ?: if (allowPcmFallback) {
                OfflineFloatAdmission.floats(stereo.size) { stereo[it] / 32768f }
            } else return null
            return samples to 2
        }
        val mono = pad.storedMonoFloat() ?: if (allowPcmFallback) {
            OfflineFloatAdmission.floats(pad.pcm.size) { pad.pcm[it] / 32768f }
        } else return null
        return if (exportStereo && mono.isNotEmpty()) {
            SynthAudioCommon.renderStereoFromMonoFloat(pad, mono, OfflineRenderRate.STANDARD, checkCancelled) to 2
        } else mono to 1
    }

    /** Render the patch directly in Float32, or convert the authoritative stored audio. */
    fun resolvePadFloatForExport(
        pad: KitPad,
        padsInKit: List<KitPad>,
        config: KitShapingConfig?,
        exportStereo: Boolean,
        checkCancelled: () -> Unit = {},
        sampleRate: Int = OfflineRenderRate.HIGH
    ): Pair<FloatArray, Int> = OfflineFloatAdmission.run {
        val stored = pad.renderRecipe?.profile
            ?: if (pad.pcm.isEmpty()) SynthesisRenderProfile.default else SynthesisRenderProfile.ORIGINAL
        val profile = if (OfflineRenderRate.isInteractivePreview && !stored.dynamicExcitation)
            SynthesisRenderProfile.ORIGINAL else stored
        SynthesisRenderProfile.at(profile) {
            // A single peak measurement for VA plates avoids rate-dependent limiting on short spikes.
            val va = pad.drumPatch
            val plate = va != null && (va.voice == DrumVoice.CYMBAL || va.voice == DrumVoice.OPEN_HAT ||
                va.voice == DrumVoice.CLOSED_HAT ||
                (va.rhythmModel == VaRhythmModel.TR606 && va.voice == DrumVoice.COWBELL))
            if (profile.expressive && sampleRate == OfflineRenderRate.STANDARD && plate && !usesStoredAudio(pad)) {
                val (source, channels) = renderPadFloat(pad, padsInKit, config, exportStereo, checkCancelled, OfflineRenderRate.HIGH)
                ExportRateConverter.halfRate(source, channels, checkCancelled) to channels
            } else renderPadFloat(pad, padsInKit, config, exportStereo, checkCancelled, sampleRate)
        }
    }

    // Blend in linear gain to avoid discontinuities at the three envelope boundaries.
    internal fun contour(pcm: FloatArray, pad: KitPad, r: PadRenderRecipe, rate: Int, check: () -> Unit) {
        if (pad.vintageDrumPatch != null || pad.chipPatch != null || pad.sub808Patch != null ||
            pad.drumPatch?.rhythmModel != null) return
        val voice = pad.voice
        val drum = r.ensembleBalance && (voice == DrumVoice.KICK || voice == DrumVoice.TOM || voice == DrumVoice.SNARE)
        val highDamping = if (!r.ensembleBalance) 0f else when (voice) {
            // Early versus late spectral centroids in docs/strike-evolution.csv.
            DrumVoice.CLOSED_HAT -> .16f
            DrumVoice.OPEN_HAT -> .065f
            DrumVoice.CYMBAL -> if (pad.articulation == VoiceArticulation.RIDE) .08f else .14f
            DrumVoice.TOM -> .095f
            DrumVoice.KICK -> .055f
            DrumVoice.SHAKER -> .045f
            else -> 0f
        }
        if (!drum && highDamping == 0f && r.attackDb == 0 && r.bodyDb == 0 && r.tailDb == 0) return
        fun gain(db: Int) = Math.pow(10.0, db.coerceIn(-12, 6) / 20.0).toFloat()
        val attack = gain(r.attackDb) * if (!drum) 1f else when (voice) {
            DrumVoice.SNARE -> 1.055f
            DrumVoice.TOM -> 1.025f
            else -> 1.035f
        }
        val body = gain(r.bodyDb)
        val tail = gain(r.tailDb) * if (!drum) 1f else when (voice) {
            DrumVoice.SNARE -> .85f
            DrumVoice.TOM -> .94f
            else -> .89f
        }
        val contact = if (!r.ensembleBalance) .014f else when (voice) {
            DrumVoice.CLOSED_HAT -> .008f
            DrumVoice.SNARE -> .010f
            DrumVoice.TOM -> .018f
            else -> .014f
        }
        val toBody = 1f / (rate * contact)
        val toTail = 1f / (rate * .085f)
        val start = rate * .045f
        val cutoff = if (drum) 3200 else 8500
        val pole = if (highDamping == 0f) 0f else (1.0 - Math.exp(-2.0 * Math.PI * cutoff / rate)).toFloat()
        var low = 0f
        val steady = (rate * .130f).toInt() + 1
        val end = if (highDamping == 0f && tail == 1f) minOf(steady, pcm.size) else pcm.size
        for (i in 0 until end) {
            if (i % 1024 == 0) check()
            if (i >= steady) {
                val sample = pcm[i]
                if (highDamping == 0f) pcm[i] = sample * tail
                else {
                    low += pole * (sample - low)
                    pcm[i] = (sample + (low - sample) * highDamping) * tail
                }
                continue
            }
            val a = (1f - i * toBody).coerceAtLeast(0f)
            val phase = ((i - start) * toTail).coerceIn(0f, 1f)
            val t = phase * phase * (3f - 2f * phase)
            val x = pcm[i]
            val gain = body + a * (attack - body) + t * (tail - body)
            if (highDamping == 0f) pcm[i] = x * gain
            else {
                low += pole * (x - low)
                pcm[i] = (x + (low - x) * highDamping * (1f - a)) * gain
            }
        }
    }

    private fun renderPadFloat(
        pad: KitPad,
        padsInKit: List<KitPad>,
        config: KitShapingConfig?,
        exportStereo: Boolean,
        checkCancelled: () -> Unit,
        sampleRate: Int
    ): Pair<FloatArray, Int> = OfflineRenderRate.at(sampleRate) {
        if (usesStoredAudio(pad)) {
            val (pcm, channels) = checkNotNull(resolveStoredPadFloat(pad, exportStereo, true, checkCancelled))
            return@at if (sampleRate == OfflineRenderRate.HIGH) {
                ExportRateConverter.doubleRate(pcm, channels, checkCancelled) to channels
            } else pcm to channels
        }
        pad.vintageDrumPatch?.takeIf { it.isMachineVoice }?.let {
            val mono = VintageDrumSynth.renderFloat(it, checkCancelled = checkCancelled)
            return@at if (exportStereo) OfflineFloatAdmission.floats(mono.size * 2) { i -> mono[i / 2] } to 2 else mono to 1
        }
        val recipe = pad.renderRecipe
        val cfg = config ?: KitShapingConfig()
        var vel = recipe?.velocity ?: 127
        if (recipe == null) {
            val rng = Random(cfg.seed xor 0x5A17)
            for (p in padsInKit) {
                val drawn = pickVelocityForPad(p, cfg.dynamics, rng, SynthesisRenderProfile.current.expressive)
                if (p.padIndex == pad.padIndex) {
                    vel = drawn
                    break
                }
            }
        }

        checkCancelled()
        val maxTailSeconds = (recipe?.tailLimit ?: cfg.tailLimit).maxSeconds
        val rawFloat = if (OfflineRenderRate.isInteractivePreview) {
            renderPatchFloat(pad, vel, checkCancelled)
        } else {
            val rawKey = RawSynthKey(
                pad = pad.rawSynthCacheKey(),
                velocity = vel,
                sampleRate = sampleRate,
                profile = SynthesisRenderProfile.current
            )
            val directHit = rawSynthCache.get(rawKey)
            if (directHit != null) {
                val keep = tailFrames(directHit.size, maxTailSeconds, sampleRate)
                OfflineFloatAdmission.copy(directHit, keep).also { copy ->
                    if (keep < directHit.size) fadeEnd(keep, sampleRate) { i, gain -> copy[i] = (copy[i] * gain).toFloat() }
                }
            } else {
                val hdHit = if (pad.fmPatch?.refined == true && sampleRate == OfflineRenderRate.STANDARD) {
                    rawSynthCache.get(rawKey.copy(sampleRate = OfflineRenderRate.HIGH))
                } else null
                if (hdHit != null) {
                    applyTailLimitFloat(ExportRateConverter.halfRate(hdHit, 1, checkCancelled), maxTailSeconds, sampleRate)
                } else {
                    renderPatchFloat(pad, vel, checkCancelled).also { rendered ->
                        if (rendered.isNotEmpty()) rawSynthCache.put(rawKey, rendered)
                    }
                }
            }
        }
        check(rawFloat.isNotEmpty()) { "Procedural render produced no samples" }

        val trimmed = if (OfflineRenderRate.isInteractivePreview) {
            applyTailLimitFloat(rawFloat, maxTailSeconds, sampleRate)
        } else rawFloat.let {
            val keep = tailFrames(it.size, maxTailSeconds, sampleRate)
            if (keep == it.size) it else {
                OfflineFloatAdmission.copy(it, keep).also { copy ->
                    fadeEnd(keep, sampleRate) { i, gain -> copy[i] = (copy[i] * gain).toFloat() }
                }
            }
        }
        val polished = applyVoiceSpectralPolishFloat(trimmed, pad, sampleRate, checkCancelled, inPlace = true)
        val ensemble = recipe?.ensembleBalance ?: (pad.pcm.isEmpty() && SynthesisRenderProfile.current.expressive)
        val effectiveRecipe = recipe ?: if (ensemble) PadRenderRecipe(
            tailLimit = cfg.tailLimit,
            masterColor = cfg.masterColor,
            velocity = vel,
            profile = SynthesisRenderProfile.current,
            ensembleBalance = true
        ) else null
        if (effectiveRecipe != null) contour(polished, pad, effectiveRecipe, sampleRate, checkCancelled)
        val voiceBaseDbfs = voiceHeadroomDbfs(pad)
        val dynamic = vel.coerceIn(1, 127) / 127.0
        val velScale = 0.28 + 0.72 * Math.pow(dynamic, 1.3)
        val velOffsetDb = (20.0 * kotlin.math.log10(velScale)).toFloat()
        val targetDbfs = voiceBaseDbfs + velOffsetDb
        val colored = MasterColorProcessor.processFloat(
            polished, recipe?.masterColor ?: cfg.masterColor, sampleRate, checkCancelled, inPlace = true
        )
        val padGain = patchLevel(pad)
        val balanced = recipe?.referenceBalance ?: (pad.pcm.isEmpty() && SynthesisRenderProfile.current.expressive)
        val trim = if (balanced) referenceGain(pad) else 1.0
        val scaled = KitHeadroom.matchHeadroomFloat(colored, targetRmsDbfs = targetDbfs,
            postGain = padGain.toDouble().coerceIn(0.0, 1.0) * trim, checkCancelled = checkCancelled, inPlace = true,
            crestDb = if (ensemble) crestReference(pad) else 0.0, sampleRate = sampleRate)
        val refinedFm = pad.fmPatch?.takeIf { it.refined }
        val fmScale = refinedFm?.let { fmCeilingScale(it, vel) } ?: 1f
        if (refinedFm != null) {
            clampFmCeilingFloat(scaled, refinedFm, checkCancelled, fmScale)
        }
        val monoFloat = if (pad.isWorldPercussion()) reservePercussionHeadroomFloat(scaled, inPlace = true) else scaled
        val result = if (!exportStereo || monoFloat.isEmpty()) monoFloat to 1 else {
            val stereoFloat = SynthAudioCommon.renderStereoFromMonoFloat(pad, monoFloat, sampleRate, checkCancelled)
            if (stereoFloat.size >= 2) {
                if (refinedFm != null) clampFmCeilingFloat(stereoFloat, refinedFm, checkCancelled, fmScale)
                stereoFloat to 2
            } else monoFloat to 1
        }
        checkCancelled()
        return@at result
    }

    private fun fmCeilingScale(fm: FmDrumPatch, velocity: Int): Float {
        val dynamic = velocity.coerceIn(1, 127) / 127.0
        val velScale = 0.28 + 0.72 * Math.pow(dynamic, 1.3)
        return (fm.level.coerceIn(0f, 1f) * velScale).toFloat().coerceIn(0f, 1f)
    }

    private fun clampFmCeilingFloat(
        samples: FloatArray,
        fm: FmDrumPatch,
        checkCancelled: () -> Unit,
        scale: Float = 1f
    ): FloatArray {
        val ceiling = fm.previewHeadroom.peak * scale.coerceIn(0f, 1f)
        if (ceiling <= 0f) {
            samples.fill(0f)
            return samples
        }
        var peak = ceiling
        for (i in samples.indices) {
            if ((i and 1023) == 0) checkCancelled()
            val a = kotlin.math.abs(samples[i])
            if (a.isFinite() && a > peak) peak = a
        }
        if (peak > ceiling) {
            val gain = ceiling / peak
            for (i in samples.indices) {
                if ((i and 1023) == 0) checkCancelled()
                samples[i] *= gain
            }
        }
        return samples
    }

    private fun clampFmCeilingShort(
        samples: ShortArray,
        fm: FmDrumPatch,
        velocity: Int,
        checkCancelled: () -> Unit
    ): ShortArray {
        val ceiling = (fm.previewHeadroom.peak * fmCeilingScale(fm, velocity) * 32767f).toInt().coerceIn(0, 32767)
        if (ceiling <= 0) {
            samples.fill(0)
            return samples
        }
        var peak = ceiling
        for (i in samples.indices) {
            if ((i and 1023) == 0) checkCancelled()
            val a = kotlin.math.abs(samples[i].toInt())
            if (a > peak) peak = a
        }
        if (peak > ceiling) {
            val gain = ceiling.toDouble() / peak.toDouble()
            for (i in samples.indices) {
                if ((i and 1023) == 0) checkCancelled()
                samples[i] = (samples[i] * gain).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
        return samples
    }

}
