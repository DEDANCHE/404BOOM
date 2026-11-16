# HYB engine review and source fixes — 2026-11-17

## Scope and limits

Reviewed all 15 concrete HybridKitGenre blueprints plus ANY, every destination in the 16-pad bank, source-pad roles, source generator contracts, partial/metadata-only generation, cancellation, mute groups, melodic root selection and the hand-off to KitShaper. HYB assembles existing voices; it has no independent oscillator or filter implementation. Its available source set contains 14 engines: 808, VA, FM, MDL, CHP, ADD, AFR, ASI, PRC, STB, BRS, PLK, SFX and BNT. Each kit uses a subset.

Changes are limited to HybridKitGenerator.kt. Individual source synthesis algorithms, native playback/Oboe, USB and export code are unchanged. The debug baseline remains untouched. No APK build, compilation, tests, audio rendering, benchmarks, device installation or listening checks were performed. Verification is manual source/diff inspection and git diff --check. Sound, runtime correctness and speed remain unverified. Work is local on synthesis/hyb-deep-review-fixes, based on main 7e682a2; it has not been committed, pushed or merged.

## Findings and applied changes

| Finding | Applied fix |
| --- | --- |
| Every STB, BRS and PLK accent selected source pad 0. In those generators the first four pads are bass voices, so advertised chord/horn/pluck slots duplicated bass. Their inherited BASS group also cut the 808. | Select STB chord rows 4/10, BRS upper horn chord 10 and PLK melodic single pluck 5. Assign HYB mute groups after source selection. |
| Rave Club's two STB destinations shared source pad 0, duplicating the same patch and audio. | Select distinct STB sources 4 and 10; use HOUSE_90S_M1 for the advertised piano/organ identity. |
| Industrial advertised membrane and bent voices but routed neither PRC nor BNT. A DRM alias existed in the enum but was never selected. | Route the two middle percussion slots to PRC sources 4/5, route an upper accent to BNT noise source 10, keep FM ghost/zap and ADD metal voice, and remove the unused DRM alias. The label now uses PRC. |
| Trap advertised a melodic pluck but never selected PLK. | Route its upper second accent to a MELODIC_TRAP single pluck, alongside its separate BRS horn and ADD spectral bell. |
| AFR source 6 is a djembe flam, not a talking drum; Amapiano's djembe slot selected an open hit despite advertising a slap. | Select AFR talking-drum source 8 and use source 5 for Amapiano slap. Afro World's upper drum accent now selects the complementary slap; its shaker uses source 12. Amapiano's upper drum accent uses muted source 7 so it does not duplicate the main slap. |
| Djembe source-bank HATS groups could choke HYB hats. East Cinema's Odaiko source carried BASS and could choke the 808. PRC rim-click groups could also collide with hats. | Assign BASS only to the two bass destinations, HATS only to the three hat destinations, CHORDS to STB and horn chords, and zero to other destinations. HYB world/percussion voices can overlap instead of inheriting unrelated source-bank choke relationships. |
| Source requests, source-index remaps and final selection were maintained separately, making mismatches easy to introduce. Selection used list offsets and null assertions. | Use one explicit 16-entry HybridRoute plan. Look up source pads by their padIndex, with clear missing-bank/pad failures. The same plan drives destination assembly and optional PCM rendering. |
| Full generation rendered banks in sequence, limiting mixed-bank parallelism; PCM work and patch preparation were interleaved. | Construct source banks with empty audio requests, prepare the final bank, then render requested destinations in one bounded AudioRenderWorkers pass. For fewer than four active destinations, use the caller. No source-kit generator runs from the final worker callback. |
| Active-pad sets affected source render requests and could be mutable during work. Cancellation had no local thread-interruption guard at entry or completion. | Snapshot valid destinations 0..15; check callback and thread interruption before construction, during assembly/rendering and before return. Empty requests still return complete patch metadata with empty PCM. |
| Source generator root clamps had different upper limits. Passing a high root independently could change melodic pitch class in some banks. | Fit one shared root into MIDI 24..52 by whole octaves, preserving pitch class; use it for all source banks. This deliberately changes register for inputs outside that common range, while ordinary roots in range keep their octave. |
| STB/BRS/PLK upper-note clamps could move selected melodic roots outside the requested scale. | Refit each selected root to the nearest scale note inside its source voice's register, update the displayed note name and validate the completed patch before either saving metadata or rendering. Chord qualities retain their genre voicings; this does not force every chord tone into the scale. |
| Some not-yet-reviewed melodic source recipes can automatically select reduced-bit processing. | Force fresh HYB-selected STB/BRS/PLK patches to CLEAN_16BIT. Existing stored patches and standalone generators are unchanged. The cinema harp recipe uses its harp timbre with clean resolution; no extra lo-fi/degradation stage was added. Intentional chip/circuit oscillator modes retain their identities. |
| Genre choices did not always match the named music: Dub world voices used Mande, Jungle used a roots siren, Acid selected UKG stabs, Cinema selected UKG plucks, and Phonk's cowbell was a generic FM bell. | Use Nyabinghi AFR for Dub, Jungle Rudeboy SFX for Jungle/Rave, Detroit Techno STB for Acid, clean harp-timbre PLK for Cinema, and the VA Phonk cowbell for Phonk. Acid also receives the actual VA Acid Clave. |
| Descriptions claimed all seven/all eighteen engines, 12-bit Boom-Bap and other source details that did not match the layout. | Describe the real cross-engine pool and selected voices; correct Boom-Bap's PRC label to MDL and Industrial's DRM label to PRC. Remove unsupported bit-depth promises. |

## Destination voice coverage

The following numbers are displayed pad numbers (1..16). Source indices in parentheses elsewhere in this report are zero-based.

| HYB pad | Voice role after refinement |
| --- | --- |
| 1 | 808 genre root, BASS group |
| 2 | 808 fifth-to-root slide from source 12, BASS group |
| 3 | VA kick; FM kick for Industrial, Hyper and Circuit |
| 4 | VA snare/clap; FM snare for Industrial, Acid and Circuit |
| 5 | Closed hat: CHP for Hyper, Circuit, Trap, Acid and Industrial; VA otherwise |
| 6 | VA pedal hat |
| 7 | VA open hat; pads 5..7 share HATS |
| 8 | CHP rim for Hyper, Circuit and Phonk; MDL rim otherwise |
| 9 | AFR open hit for Afro/Dub, AFR slap for Amapiano, ASI Odaiko for Cinema, PRC membrane for Industrial; MDL percussion otherwise |
| 10 | AFR talking drum for Afro/Amapiano/Dub, PRC membrane for Cinema/Industrial; MDL percussion otherwise |
| 11 | VA Phonk cowbell for Phonk; genre-specific FM cowbell/clang otherwise |
| 12 | VA Acid Clave for Acid; CHP percussion for Trap/Hyper/Circuit/Phonk/Industrial/Dancehall; MDL percussion otherwise |
| 13..16 | The four genre accents in the matrix below |

## All genre accent routes

| Genre | Pad 13 | Pad 14 | Pad 15 | Pad 16 |
| --- | --- | --- | --- | --- |
| Acid Techno | FM ghost snare | Detroit chord stab | FM pipe/zap percussion | FM cymbal |
| Afro World | AFR djembe slap | AFR shekere | Afro melodic pluck | AFR mbira |
| Amapiano Afro | AFR muted djembe | Amapiano jazz chord | MDL talking/log-family tom | ADD hollow bell |
| Boom-Bap 90s | VA ghost snare | FM shaker | Funk horn chord | VA cowbell |
| Dancehall 90s | VA ghost snare | MDL maraca | Steppers horn chord | Dancehall laser |
| DnB Jungle | VA break ghost | FM shaker | Jungle rave chord | Jungle Rudeboy siren |
| Dub Soundsystem | Nyabinghi shekere or MDL ghost snare | MDL caxixi | Steppers horn chord | Roots dub siren |
| East Asian Cinema | ASI low gamelan bronze | PRC top-row membrane accent | Clean harp-timbre pluck | ASI low gamelan gong |
| Glitch Circuit | BNT XOR snare | BNT parity/noise burst | CHP ring/block percussion | BNT bit crash |
| Hyper Glitch | BNT XOR snare | CHP shaker | Hyperpop melodic pluck | CHP crash |
| Industrial | FM ghost snare | BNT parity/noise burst | FM pipe/zap percussion | ADD warehouse metal voice |
| Phonk Memphis | VA roll snare | MDL soft shaker | Trap horn chord | VA crash |
| Rave Club 90s | VA ghost snare | M1 chord source 4 | M1 chord source 10 | Jungle Rudeboy siren |
| Trap Drill | VA roll snare | Melodic Trap pluck | Trap horn chord | ADD dark spectral bell |
| UKG 2-Step | VA ghost snare | UKG chord | UKG melodic pluck | FM ride/cymbal |

The source generators intentionally vary patch parameters and some articulations/roles. The PRC middle row is shuffled deep-tom/frame percussion; its upper row also shuffles membrane roles. Dub's first accent intentionally remains an AFR/MDL seeded choice. This matrix describes synthesis families and musical roles, not a promise of one fixed preset per roll.

## Integration and reproducibility

- Normal app HYB rolls already request metadata only and let KitShaper render unlocked pads. That path is preserved: corrected metadata, tuning and mute groups reach KitShaper without a preliminary audio render.
- Direct full/partial calls render only requested final destinations. All patch creation occurs before that rendering, so changing the active set does not change random patch construction within this implementation.
- The six established core source banks retain their construction order. Optional banks are still constructed from the selected route set regardless of active pads. Intentional profile/source changes can alter historical seed output; old seeds are not claimed to recreate the old HYB bank.
- Existing serialized KitPad patches remain self-contained and can still be rendered by the app. No stored patch migration is introduced.
- These changes may increase useful work for a kit that previously duplicated one bass sample into two destinations: Rave now has two separate chord voices. No speedup percentage or audio-quality result is claimed.

## Validation still required when authorized

Compile, compare metadata-only/full/partial generation for the same seed, audition every genre, check locked-pad merging, audition low/high roots and pentatonic/chromatic scales, interrupt an active render and confirm that only hats choke hats and only the two bass pads choke the bass. In particular, listen to new chord/horn/pluck balance, PRC Industrial/Cinema accents and the Amapiano slap/talking-drum pair. None of these runtime checks was run in this pass.
