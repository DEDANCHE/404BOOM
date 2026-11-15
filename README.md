# SP-404MKII ASCII Random Kit Generator (`SP404MK2-ASCII-RANDOM-GEN`)

A zero-dependency, 100% procedural DSP synthesis workstation and companion app for the **Roland SP-404MKII** on Android. Every sound is synthesized in real time from mathematical physical models, analog/FM/spectral algorithms, and vintage sampler emulations at **48 kHz / 16-bit PCM**, ready for instant USB-C Audio/MIDI live performance or direct SD/Bank `.WAV` kit export.

---

## 2-Row Categorized Engine Navigation (18 Engines + `[PADS]` + `[OPT]`)

The top navigation bar organizes **18 dedicated 16-pad synthesis engines** into three category switcher groups (**`[DRUMS]`**, **`[SYNTH]`**, **`[MELODIC]`**), a multi-bank custom **`[PADS]`** collector tab next to `[MELODIC]`, and **`[OPT]`** on Row 1, with active sub-engines (or `[PADS]` banks) displayed on Row 2:

```text
Row 1:  [*DRUMS*]  [SYNTH]  [MELODIC]  [PADS]  |  [OPT]
Row 2:  [VA] [BRK] [PRC] [LAT] [AFR] [ASI] [HYB]
```

### 1. `[DRUMS]` — Acoustic, World, Breakbeat & Hybrid Drum Kits (7 Engines)
* **`[VA]` Virtual Analog Drum Synth (`DrumSynth.kt` / `KitGenerator.kt`)**: 21 genres (`BOOM_BAP`, `TRAP_DRILL`, `LOFI_CHILL`, `HOUSE_909`, `TECHNO_CLUB`, `ACID_RAVE`, `UK_GARAGE`, `DNB_JUNGLE`, `DANCEHALL_90S`, `AMAPIANO_LOG`, `AFROBEATS`, `PHONK_DRIFT`, `BAILE_FUNK`, `REGGAETON`, `JERSEY_CLUB`, `FOOTWORK_JUKE`, `MIAMI_BASS`, `ELECTRO_808`, `SYNTHWAVE_80S`, `RAGE_HYPER`, `DUB_REGGAE`, `NEO_SOUL`, `WEST_COAST`, `BREAKCORE_IDM`).
* **`[BRK]` Acoustic Breakbeat & Live Drum Kit (`BreakbeatKitSynth.kt`)**: 7 genres (`AMEN_JUNGLE`, `FUNKY_DRUMMER`, `BOOM_BAP_DUSTY`, `SKULL_SNAP_BREAK`, `GARAGE_LIVE_KIT`, `YARD_LIVE_RIDDIM`, `INDIE_TAPE_ROOM`) with room mic modeling, vinyl dust, and tape compression.
* **`[PRC]` Physical-Modeling Circular Membrane Drum (`MembraneDrumSynth.kt`)**: 8 genres (`TAIKO_CINEMA`, `FRAME_BODHRAN`, `ORCHESTRAL_TOM`, `TABLA_DOHOL`, `INDUSTRIAL_MEM`, `MARCHING_CORPS`, `BRAZIL_BATUCADA`, `TRIBAL_RITUAL`) using 8-mode Bessel function ($J_{mn}$) circular membrane physics, Raman syahi harmonic loading, tension pitch bloom, and snare wire buzz.
* **`[LAT]` Latin American Percussion Ensemble (`HandPercSynth.kt`)**: 10 genres (`SALSA_CUBANA`, `SAMBA_BATUCADA`, `CUMBIA_COLOMBIA`, `BOSSA_NOVA`, `AFRO_PERUVIAN`, `MERENGUE_BACHATA`, `REGGAETON_PERREO`, `BAILE_FUNK_RIO`, `TIMBA_TIMBALES`, `MARACATU_NORDESTE`) combining circular membrane modal synthesis (Conga, Bongo, Timbale, Surdo, Tambora, Alfaia), nonlinear stick-friction formant Cuica, 2-Op FM inharmonic bells (Campana, Agogo, Gongue), high-Q rosewood bars (Clave, Jamblock, Cajita), Cajon cavity + snare wires, and stochastic comb/bead exciters (Guiro, Guira, Ganza, Maraca, Quijada).
* **`[AFR]` African Percussion Ensemble (`AfricanPercSynth.kt`)**: 10 genres (`WEST_AFRICAN_MANDE`, `AFROBEAT_LAGOS`, `AMAPIANO_LOG`, `ETHIO_GROOVE`, `CONGOLESE_SOUKOUS`, `NYABINGHI_ROOTS`, `GNAGA_MOROCCAN`, `AFRO_HOUSE_TRIBAL`, `SHONA_MBIRA_ZIM`, `SENEGAL_SABAR`). Synthesizes Dunun/Sangban/Kenkeni, Djembe Bass/Tone/Slap, Tama Talking Drum pitch-bend contours, Amapiano Log Drum, Balafon with spider-silk *mirliton* buzz, Kalimba/Mbira overtone tines, Gankogui double bell, Shekere bead matrix, Krin slit log, Caxixi, and Udu clay pot water-drop air cavity resonance.
* **`[ASI]` Asian Percussion & Gamelan Ensemble (`AsianPercSynth.kt`)**: 10 genres (`TAIKO_MATSURI`, `JAVANESE_GAMELAN`, `ZEN_TEMPLE`, `BEIJING_OPERA`, `BOLLYWOOD_DHOL`, `TIBETAN_SINGING`, `KOREAN_SAMULNORI`, `BALI_KECAK_GAMELAN`, `OKINAWA_EISA`, `VIETNAMESE_DAN_DA`). Synthesizes Odaiko/Nagado-Daiko/Shime-Daiko & Kakegoe ("Ha!"/"So-re!") formant vocal shouts, Bonang/Kenong &Gong Ageng with authentic paired *ombak* Hz beating, Bangu & Jing Bo upward/downward opera gong glides, Mokugyo temple woodblocks, Hyoshigi clappers, Chappa cymbals, Tsuzumi hour-glass squeeze drums, and Rin/Tibetan singing bowls.
* **`[HYB]` 18-Engine Cross-Synth Hybrid Kit (`HybridKitGenerator.kt`)**: 15 multi-engine fusion genres (`ACID_TECHNO_HYBRID`, `AFRO_WORLD_HYBRID`, `AMAPIANO_AFRO_HYBRID`, `BOOMBAP_90S_HYBRID`, `DANCEHALL_90S_HYBRID`, `DNB_JUNGLE_HYBRID`, `DUB_SOUNDSYSTEM_HYBRID`, `EAST_ASIAN_CINEMA`, `GLITCH_CIRCUIT_HYB`, `HYPER_GLITCH_HYBRID`, `INDUSTRIAL_HYBRID`, `PHONK_MEMPHIS_HYBRID`, `RAVE_CLUB_90S`, `TRAP_DRILL_HYBRID`, `UKG_2STEP_HYBRID`) combining 808 subs, VA/FM/Breakbeat drums, African/Asian/Modal world percussion, and melodic stabs/plucks/horns/sirens in a single 16-pad bank.

### 2. `[SYNTH]` — FM, Physical Modal, Chiptune, Spectral Additive & Circuit-Bent (6 Engines)
* **`[FM]` 2-Operator & 4-Operator FM Percussion (`FmDrumSynth.kt`)**: 9 genres (`DIGITONE_CLUB`, `INDUSTRIAL_CLANG`, `LIQUID_DNB`, `GLITCH_IDM`, `AMBIENT_BELL`, `DUB_TECHNO_STAB`, `DANCEHALL_90S`, `DX_80S_ELECTRO`, `PC98_ARCADE_FM`) with carrier/modulator feedback, cross-modulation, and micro-delay metallic resonators.
* **`[MDL]` Modal Resonator Bank (`ModalDrumSynth.kt`)**: 10 genres (`AFRO_TALKING`, `JAPANESE_TAIKO`, `CARIBBEAN_STEEL`, `GAMELAN_BRONZE`, `INDUSTRIAL_PIPE`, `NEO_SOUL_WOOD`, `TABLA_INDIAN`, `AMAPIANO_LOG`, `DUB_ROOTS`, `DANCEHALL_90S`) driven by Tuned Exciter + 6-Mode Damped Sine Bank.
* **`[CHP]` 8-Bit Chiptune & PSG/SID Engine (`ChipDrumSynth.kt`)**: 8 genres (`GAMEBOY_DMG`, `NES_2A03`, `SID_C64`, `MEGA_DRIVE_PSG`, `ARCADE_ZAP`, `FOOTWORK_8BIT`, `CHIP_PHONK`, `HYPER_CHIP`, `DANCEHALL_90S`) featuring LFSR 15-bit/7-bit shift-register noise, arpeggiated pitch tables, and ring modulation.
* **`[ADD]` 24-Partial Spectral Additive Engine (`AdditiveDrumSynth.kt`)**: 11 genres (`CRYSTAL_GLASS`, `METALLIC_GONG`, `LASER_SPECTRAL`, `DRILL_BELL_DARK`, `DANCEHALL_90S`, `DUB_CHORD_PARTIAL`, `IDM_PARTIAL_GLITCH`, `HOLLOW_CHIME`, `WAREHOUSE_CLANK`, `AMBIENT_SHIMMER`, `SYNTH_ORGAN_BASS`) with 6 spectral partial distributions.
* **`[SFX]` Dub Siren, Risers & Space Echo FX (`DubSirenSynth.kt`)**: 7 genres (`KING_TUBBY_SIREN`, `RAVE_LASER_ZAP`, `DANCEHALL_LASER`, `SCI_FI_THEREMIN`, `TAPE_REWIND_FX`, `VINYL_NOISE_SWEEP`, `JUNGLE_AIRHORN`).
* **`[BNT]` Circuit-Bent & Toy Glitch Engine (`CircuitBentSynth.kt`)**: 7 genres (`SPEAK_GLITCH_LPC`, `ATARI_PUNK_ZAP`, `DATA_CORRUPTION`, `VOLTAGE_STARVED`, `GLITCH_TOY_PERC`, `RING_MOD_DROID`, `BIT_CRUSH_NOISE`) with bytebeat, CMOS XOR logic, and voltage-starved clock sag.

### 3. `[MELODIC]` — Scale-Locked 808s, Chords, Stabs, Horns & Plucks (5 Engines)
* **`[808]` Tuned 808 Sub-Bass Workstation (`Sub808Synth.kt` / `Sub808KitGenerator.kt`)**: 17 genres with scale-locked sustained subs, expressive pitch-glide slides, wavefolding, and harmonic saturation.
* **`[CRD]` Polyphonic Chord Stab Engine (`ChordStabSynth.kt`)**: 11 genres (`DUB_TECHNO`, `LOFI_RHODES`, `HOUSE_90S_M1`, `DETROIT_RAVE`, `UK_GARAGE_ORGAN`, `JAZZ_NEO_SOUL`, `DARK_DRILL_PAD`, `SYNTHWAVE_BRASS`, `DANCEHALL_90S`, `TRANCE_EUPHORIA`, `AMAPIANO_ELECTRIC`) with 7th/9th/min11/sus4 voicings and tape dub delay.
* **`[STB]` 90s Club & Rave Chord Stab (`ClubStabSynth.kt`)**: 8 genres (`HOUSE_90S_M1`, `UKG_2STEP`, `JUNGLE_RAVE`, `DEEP_HOUSE`, `FRENCH_TOUCH`, `DETROIT_TECHNO_CHORD`, `HARDCORE_BREAKBEAT_92`, `AMAPIANO_JAZZ_CHORD`) featuring Korg M1 drawbar organ + hammer transient, 4-stage French Touch phaser, and slapback echo.
* **`[BRS]` Brass & Horn Section (`BrassHornSynth.kt`)**: 8 genres (`TRAP_TUBA`, `FUNK_SECTION`, `JAZZ_NOIR_MUTE`, `MARIACHI_TRUMPET`, `CINEMATIC_BRAAM`, `AFROBEAT_HORNS`, `REGGAE_STEPPERS_HORN`, `DRILL_DARK_BRASS`) with PolyBLEP lip-reed nonlinear waveshaping, pitch scoop, bell flare filter, and Harmon mute formant.
* **`[PLK]` Super-Pluck & Unison Arp (`SuperPluckSynth.kt`)**: 8 genres (`PROG_HOUSE_PLK`, `MELODIC_TRAP`, `SYNTHWAVE_80S`, `UKG_PLUCK`, `TRANCE_ARP`, `AFRO_DANCEHALL_PLK`, `HYPERPOP_GLITCH_PLK`, `LOFI_TAPE_HARP`) with 7-oscillator stereo unison JP-8000 detune, 24 dB/oct dual SVF pluck envelope, Juno BBD chorus, and tempo-synced echo.

---

## Key Features

* **`[PADS]` Multi-Bank Collector & Drop Zone**: Every synthesis engine page includes an ASCII Drop Zone directly beneath the 16 pads. Dragging any pad onto the Drop Zone copies its synthesized sample into the first empty slot in `[PADS]`, unlocks the source pad automatically, creates a new 16-pad bank as soon as a bank reaches `16/16`, and cleans exported `[PADS]` banks once exported.
* **Per-Roll Humanized Variation & 24-Degree Scale Pools**: Every roll randomizes harmonic voicings, pad roles, filter cutoffs, decay envelopes, drive saturation, and vintage sampler quantization (`CLEAN_16BIT`, `VINTAGE_12BIT` SP-1200, `CRUNCH_8BIT`, `LOFI_TAPE`) while keeping melodic pads locked to your chosen Root Note and Musical Scale.
* **Interactive Pad Tweaker & Mutator**: Tweak Pitch, Decay, Cutoff, Resonance, Drive, and Punch per pad, toggle Choke/Mute Groups (`MG1 HATS` / `MG2 BASS`), reroll individual pads, or morph Lows + Tops across Vault kits and roll history.
* **Built-In 16-Step ASCII Groove Sequencer**: Audition kits immediately with genre-matched 16-step patterns, adjustable swing, BPM override, and standard `.MID` file export.
* **Preset Vault & `SP404K1` ASCII Share Codes**: Save unlimited kits to the on-device Vault, export/import full `.ZIP` Vault backups, or share any 16-pad kit via a compact `SP404K1:...` text string.
* **SP-404MKII USB-C Export & Live MIDI**: Export 48 kHz / 16-bit `.WAV` kits directly to SP-404MKII SD/Bank folders (`IMPORT` or `PROJECT 01..16`) and trigger pads over USB-C MIDI + Audio.
