"""Fit pure-synthesis [OLD] voice models to recordings supplied outside the repository.

Usage:
  python tools/audio/calibrate_old_synth.py dmx [--report]
  python tools/audio/calibrate_old_synth.py sp12 [--report]
  python tools/audio/calibrate_old_synth.py drumtraks [--report]
  python tools/audio/calibrate_old_synth.py lm2 [--report]
  python tools/audio/calibrate_old_synth.py tr626 [--report]
  python tools/audio/calibrate_old_synth.py tr505 [--report]
  python tools/audio/calibrate_old_synth.py dmx --refine-model <dmx.osm> --report
  python tools/audio/calibrate_old_synth.py dmx --refine-model <dmx.osm> --out <new.osm>

Each reference voice is analysed at its hardware playback clock, after the same
leading-silence trim the app applies before playback, and reduced to a parametric
model: partials (tracked glides for membranes, fixed modes otherwise) with
per-frame complex amplitudes, a trigger pulse through the band filterbank for the
attack, and independent noise per band.  The filterbank has 32 ERB-spaced bands
built from power-complementary fourth-order Butterworth crossovers, so the bands
sum to a flat spectrum.  Noise gains are fitted in expectation (seed independent):
band energies of what the partials and pulse leave unexplained are matched by the
expected filterbank output, with non-negative least squares on the band
cross-leakage, then corrected for the per-sample gain interpolation and for the
noise added by the machine's 8-bit companding.

Set OLD_CALIBRATION_REFERENCES to the directory containing the reference recordings.
The output is a synthesis model containing no recorded audio.
The synthesis below must stay in lockstep with OldMachineSynth.kt.
Dependencies: numpy and scipy.
"""

import argparse
import os
import re
import wave
from pathlib import Path

import numpy as np
from scipy.optimize import nnls
from scipy.signal import lfilter, resample_poly
from scipy.sparse import block_diag, csr_matrix, diags, hstack, identity
from scipy.sparse.linalg import spsolve

ROOT = Path(__file__).resolve().parents[2]
RES = Path(os.environ.get("OLD_CALIBRATION_REFERENCES", ROOT / "tools/audio/references/old"))

BANDS = 32
BAND_LO_HZ = 30.0
TRANSIENT_MS = 6.0
SMOOTHNESS = 0.02  # frame-to-frame complex-amplitude penalty (per sample of spacing)
RIDGE = 1e-6
NOISE_BLENDS = (0.0, 0.5, 1.0)  # residual-power vs power-difference noise targets
SEED_SEARCH_COUNT = 256
SP12_SEED_SEARCH_COUNT = 64
DRUMTRAKS_SEED_SEARCH_COUNT = 64
TR626_SEED_SEARCH_COUNT = 64
TR505_SEED_SEARCH_COUNT = 64
SILENT_CODE = 255  # 0.5 dB steps: 0 = 0 dBFS, 254 = -127 dBFS, 255 = silence

# --- Oberheim DMX ---------------------------------------------------------------
# (preset id, EPROM file, label, family, playback clock or None for the file rate, max partials)
DMX_VOICES = (
    (91, "9263425491", "KICK", 0, 24000, 3),
    (92, "3323627492", "REGGAE SD", 1, None, 16),
    (93, "7339653599", "SNARE", 1, 32000, 6),
    (135, "7139595696", "CLAP", 4, None, 2),
    (95, "8201198831", "HI-HAT", 3, 24000, 16),
    (96, "8034713198", "CLICK", 7, None, 4),
    (97, "9717693158", "LONG HH", 3, None, 16),
    (98, "9677619239", "RIM", 7, None, 4),
    (99, "8410219252", "TOM 1", 2, 12000, 4),
    (100, "4886554214", "TOM 2", 2, 12000, 4),
    (101, "7745950760", "CLAVES", 7, None, 4),
    (102, "5972184783", "COWBELL", 5, None, 16),
    (103, "4791564966", "TAMB", 6, None, 16),
    (104, "3623425135", "SHAKER", 6, None, 16),
    (105, "5464695196", "RIDE", 3, 24000, 12),
    (106, "6909191790", "CRASH", 3, 24000, 12),
)

# --- E-mu SP-12 -------------------------------------------------------------------
# (source preset id, label, bank, slice start, slice length, base pitch, family, mute,
#  nominal decay ms, max partials)
SP12_VOICES = (
    (388, "BASS 1", 0, 0x8000, 3918, 0, 0, 2, 150, 3),
    (389, "BASS 2", 0, 0x8000, 3918, -2, 0, 2, 169, 3),
    (390, "SNARE 1", 1, 0x6106, 7004, 0, 1, 3, 269, 6),
    (391, "SNARE 2", 1, 0x6106, 7004, -1, 1, 3, 285, 6),
    (392, "ESNARE 1", 0, 0x0000, 10757, 7, 1, 3, 276, 6),
    (393, "ESNARE 2", 0, 0x0000, 10757, 0, 1, 3, 413, 6),
    (394, "RIM", 0, 0x2a05, 3333, 0, 7, 3, 128, 4),
    (395, "COWBELL", 0, 0x370a, 3333, 0, 5, 0, 128, 16),
    (396, "TOM 1", 0, 0x440f, 15343, 12, 2, 5, 295, 8),
    (397, "TOM 2", 0, 0x440f, 15343, 9, 2, 6, 350, 8),
    (398, "TOM 3", 0, 0x440f, 15343, 5, 2, 5, 441, 8),
    (399, "TOM 4", 0, 0x440f, 15343, 2, 2, 6, 525, 8),
    (400, "E TOM 1", 0, 0x8f4e, 10495, 7, 2, 5, 269, 4),
    (401, "E TOM 2", 0, 0x8f4e, 10495, 4, 2, 6, 320, 4),
    (402, "E TOM 3", 0, 0x8f4e, 10495, 1, 2, 5, 380, 4),
    (403, "E TOM 4", 0, 0x8f4e, 10495, -4, 2, 6, 508, 4),
    (404, "HIHAT 1", 0, 0xb854, 13736, 0, 3, 1, 75, 16),
    (405, "HIHAT 2", 0, 0xb854, 13736, 0, 3, 1, 190, 16),
    (406, "HIHAT 3", 0, 0xb854, 13736, 0, 3, 1, 527, 16),
    (407, "CLAPS 1", 0, 0xedfc, 4092, -2, 4, 4, 176, 4),
    (408, "CLAPS 2", 0, 0xedfc, 4092, -3, 4, 4, 187, 4),
    (409, "RIDE 1", 1, 0x0000, 24838, 0, 3, 7, 520, 16),
    (410, "RIDE 2", 1, 0x0000, 24838, 0, 3, 7, 954, 16),
    (411, "CRASH", 1, 0x8000, 32257, 0, 3, 7, 1239, 16),
)
SP12_PLAYBACK_HZ = 26_042
SP12_ROM_BYTES = 32_768
SP12_PRE_SKIP = 5

# --- SCI Drumtraks -------------------------------------------------------------
# (preset id, EPROM file, label, playback clock, family, max partials)
DRUMTRAKS_VOICES = (
    (375, "7830425311", "BASS", 24000, 0, 4),
    (376, "7694427897", "SNARE", 24000, 1, 8),
    (377, "3572013985", "CLAP", 24000, 4, 8),
    (378, "3075248330", "CLOSED HH", 24000, 3, 16),
    (379, "3075248330", "OPEN HH", 24000, 3, 16),
    (380, "7072032666", "RIM", 24000, 7, 6),
    (381, "2539138100", "TOM 1", 24000, 2, 8),
    (382, "2539138100", "TOM 2", 16000, 2, 8),
    (383, "6035878729", "COWBELL", 24000, 5, 12),
    (384, "4493181078", "CABASA", 24000, 6, 8),
    (385, "2644843749", "TAMB", 24000, 6, 12),
    (386, "8095280368", "RIDE", 24000, 3, 16),
    (387, "5830207396", "CRASH", 24000, 3, 16),
)

# --- LinnDrum LM-2 ------------------------------------------------------------
# (preset id, resource stem, label, playback clock, family, recorded PCM?, max partials)
LM2_VOICES = (
    (119, "4510782580", "KICK", 44100, 0, True, 6),
    (120, "3079923005", "CNGL", 34261, 2, False, 6),
    (121, "7694427897", "SNAR", 23286, 1, False, 8),
    (122, "5106172972", "CLAP", 44100, 4, True, 6),
    (123, "3075248330", "CHH", 24836, 3, False, 16),
    (124, "2732322103", "SIDE", 23286, 7, False, 6),
    (125, "3075248330", "OHH", 24836, 3, False, 16),
    (126, "5439191988", "SHAK", 24836, 6, False, 8),
    (127, "2539138100", "TOMH", 47392, 2, False, 8),
    (128, "2539138100", "TOMM", 40827, 2, False, 8),
    (129, "2539138100", "TOML", 34261, 2, False, 8),
    (130, "6035878729", "COWB", 24836, 5, False, 12),
    (131, "3079923005", "CNGH", 42140, 2, False, 8),
    (132, "6544340429", "TAMB", 24836, 6, False, 12),
    (133, "8095280368", "RIDE", 24836, 3, False, 16),
    (134, "5830207396", "CRSH", 24836, 3, False, 16),
)

# --- Roland TR-626 -------------------------------------------------------------
# (preset id, WAV file stem, label, family, max partials)
TR626_VOICES = (
    (412, "9795585728", "BASS 1", 0, 6),
    (413, "2594875041", "BASS 2", 0, 6),
    (414, "6846947956", "SNARE 1", 1, 8),
    (415, "5571264402", "SNARE 2", 1, 8),
    (416, "3315849626", "SNARE 3", 1, 8),
    (417, "2950609143", "CLAP", 4, 8),
    (418, "5177434252", "RIM", 7, 6),
    (419, "8537872055", "CHH", 3, 12),
    (420, "7024355751", "OHH", 3, 16),
    (421, "2143427863", "TOM HI 1", 2, 8),
    (422, "7222397259", "TOM MID 1", 2, 8),
    (423, "8137600958", "TOM LOW 1", 2, 8),
    (424, "7680701562", "TOM HI 2", 2, 8),
    (425, "3348993708", "TOM MID 2", 2, 8),
    (426, "3217077649", "TOM LOW 2", 2, 8),
    (427, "9654230560", "COWBELL", 5, 12),
    (428, "1090579645", "CLAVES", 7, 6),
    (429, "8502102066", "TAMB", 6, 12),
    (430, "6049732318", "SHAKER", 6, 12),
    (431, "9522707424", "RIDE", 3, 16),
    (432, "2326341704", "CRASH", 3, 16),
    (433, "8659062980", "CUP", 3, 12),
    (434, "4983538525", "CHINA", 3, 16),
    (435, "7837908065", "AGOGO HI", 5, 12),
    (436, "2678642266", "AGOGO LOW", 5, 12),
    (437, "3342289552", "CONGA MUTE", 2, 8),
    (438, "4991463073", "CONGA OPEN", 2, 8),
    (439, "2869392547", "CONGA LOW", 2, 8),
    (440, "5868472556", "TIMBALE HI", 2, 8),
    (441, "8461034281", "TIMBALE LOW", 2, 8),
)

# --- Roland TR-505 -------------------------------------------------------------
# (preset id, WAV file stem, label, family, max partials)
TR505_VOICES = (
    (316, "9260431556", "BASS DRUM", 0, 6),
    (317, "4942605961", "CONGA LOW", 2, 8),
    (318, "2130071045", "SNARE", 1, 8),
    (319, "5265905551", "HAND CLAP", 4, 8),
    (320, "3227370188", "CLOSED HH", 3, 12),
    (321, "8782538977", "TIMBALE", 2, 12),
    (322, "7365802322", "OPEN HH", 3, 18),
    (323, "2375283542", "RIM SHOT", 7, 6),
    (324, "3077090591", "TOM HIGH", 2, 8),
    (325, "7178479115", "TOM MID", 2, 8),
    (326, "3466169793", "TOM LOW", 2, 8),
    (327, "7464761649", "COWBELL HI", 5, 12),
    (328, "8881047705", "CONGA HIGH", 2, 8),
    (329, "9500457257", "COWBELL LO", 5, 12),
    (330, "1158580836", "RIDE", 3, 16),
    (331, "1413894291", "CRASH", 3, 16),
)

# --- Roland TR-707 -------------------------------------------------------------
# (voice index, WAV filename, label, family, max partials)
TR707_VOICES = (
    (0, "00_bd1.wav", "BD 1", 0, 6),
    (1, "01_bd2.wav", "BD 2", 0, 6),
    (2, "02_sd1.wav", "SD 1", 1, 8),
    (3, "03_clap.wav", "CLAP", 4, 8),
    (4, "04_chh.wav", "CHH", 3, 12),
    (5, "05_sd2.wav", "SD 2", 1, 8),
    (6, "06_ohh.wav", "OHH", 3, 16),
    (7, "07_rim.wav", "RIM", 7, 6),
    (8, "08_tom_hi.wav", "TOM HI", 2, 8),
    (9, "09_tom_mid.wav", "TOM MID", 2, 8),
    (10, "10_tom_lo.wav", "TOM LO", 2, 8),
    (11, "11_cowbell.wav", "COWBELL", 5, 12),
    (12, "12_chh2.wav", "CHH 2", 3, 12),
    (13, "13_tamb.wav", "TAMB", 6, 12),
    (14, "14_ride.wav", "RIDE", 3, 16),
    (15, "15_crash.wav", "CRASH", 3, 16),
)

# --- Roland TR-727 -------------------------------------------------------------
# (voice index, WAV filename, label, family, max partials)
TR727_VOICES = (
    (0, "00_conga_lo.wav", "CONGA LO", 2, 8),
    (1, "01_bongo_lo.wav", "BONGO LO", 2, 8),
    (2, "02_timbale_hi.wav", "TIMBAL H", 2, 12),
    (3, "03_quijada.wav", "QUIJADA", 6, 12),
    (4, "04_cabasa.wav", "CABASA", 6, 12),
    (5, "05_maracas.wav", "MARACAS", 6, 12),
    (6, "06_conga_open.wav", "CONGA OP", 2, 8),
    (7, "07_conga_mute.wav", "CONGA MT", 2, 8),
    (8, "08_bongo_hi.wav", "BONGO HI", 2, 8),
    (9, "09_timbale_lo.wav", "TIMBAL L", 2, 12),
    (10, "10_whistle_short.wav", "WHISTL S", 5, 12),
    (11, "11_agogo_hi.wav", "AGOGO HI", 5, 12),
    (12, "12_agogo_lo.wav", "AGOGO LO", 5, 12),
    (13, "13_whistle_long.wav", "WHISTL L", 5, 12),
    (14, "14_star_chime.wav", "CHIME", 3, 16),
    (15, "15_conga_open2.wav", "CONGA OP2", 2, 8),
)

# --- Korg DDD-1 (1986) ---------------------------------------------------------
# (voice index, WAV filename, label, family, max partials)
DDD1_VOICES = (
    (0, "00_bd1.wav", "BD 1", 0, 6),
    (1, "01_bd2.wav", "BD 2", 0, 6),
    (2, "02_sd1.wav", "SD 1", 1, 8),
    (3, "03_clap.wav", "CLAP", 4, 8),
    (4, "04_chh.wav", "CHH", 3, 12),
    (5, "05_sd2.wav", "SD 2", 1, 8),
    (6, "06_ohh.wav", "OHH", 3, 16),
    (7, "07_rim.wav", "RIM", 7, 6),
    (8, "08_tom_hi.wav", "TOM HI", 2, 8),
    (9, "09_tom_mid.wav", "TOM MID", 2, 8),
    (10, "10_tom_lo.wav", "TOM LO", 2, 8),
    (11, "11_cowbell.wav", "COWBELL", 5, 12),
    (12, "12_cabasa.wav", "CABASA", 6, 12),
    (13, "13_tamb.wav", "TAMB", 6, 12),
    (14, "14_ride.wav", "RIDE", 3, 16),
    (15, "15_crash.wav", "CRASH", 3, 16),
)

# --- Alesis HR-16 (1987) -------------------------------------------------------
# (voice index, WAV filename, label, family, max partials)
HR16_VOICES = (
    (0, "00_bd1.wav", "BD 1", 0, 6),
    (1, "01_bd2.wav", "BD 2", 0, 6),
    (2, "02_sd1.wav", "SD 1", 1, 8),
    (3, "03_clap.wav", "CLAP", 4, 8),
    (4, "04_chh.wav", "CHH", 3, 12),
    (5, "05_sd2.wav", "SD 2", 1, 8),
    (6, "06_ohh.wav", "OHH", 3, 16),
    (7, "07_rim.wav", "RIM", 7, 6),
    (8, "08_tom_hi.wav", "TOM HI", 2, 8),
    (9, "09_tom_mid.wav", "TOM MID", 2, 8),
    (10, "10_tom_lo.wav", "TOM LO", 2, 8),
    (11, "11_cowbell.wav", "COWBELL", 5, 12),
    (12, "12_shaker.wav", "SHAKER", 6, 12),
    (13, "13_tamb.wav", "TAMB", 6, 12),
    (14, "14_ride.wav", "RIDE", 3, 16),
    (15, "15_crash.wav", "CRASH", 3, 16),
)

# --- Yamaha RX5 (1986) ---------------------------------------------------------
# (voice index, WAV filename, label, family, max partials)
RX5_VOICES = (
    (0, "00_bd1.wav", "BD 1", 0, 6),
    (1, "01_bd2.wav", "BD 2", 0, 6),
    (2, "02_sd1.wav", "SD 1", 1, 8),
    (3, "03_clap.wav", "CLAP", 4, 8),
    (4, "04_chh.wav", "CHH", 3, 12),
    (5, "05_sd2.wav", "SD 2", 1, 8),
    (6, "06_ohh.wav", "OHH", 3, 16),
    (7, "07_rim.wav", "RIM", 7, 6),
    (8, "08_tom_hi.wav", "TOM HI", 2, 8),
    (9, "09_tom_mid.wav", "TOM MID", 2, 8),
    (10, "10_tom_lo.wav", "TOM LO", 2, 8),
    (11, "11_cowbell.wav", "COWBELL", 5, 12),
    (12, "12_shaker.wav", "SHAKER", 6, 12),
    (13, "13_tamb.wav", "TAMB", 6, 12),
    (14, "14_ride.wav", "RIDE", 3, 16),
    (15, "15_crash.wav", "CRASH", 3, 16),
)

RX5B_VOICES = (
    (16, "16_heavy_k2.wav", "HVY BD 1", 0, 6),
    (17, "17_heavy_k3.wav", "HVY BD 2", 0, 6),
    (18, "18_heavy_s2.wav", "HVY SD 1", 1, 8),
    (19, "19_claps.wav", "CLAPS", 4, 8),
    (20, "20_hh_pedal.wav", "PHH", 3, 12),
    (21, "21_heavy_s3.wav", "HVY SD 2", 1, 8),
    (22, "22_china.wav", "CHINA", 3, 16),
    (23, "23_rim1.wav", "RIM 1", 7, 6),
    (24, "24_etom1.wav", "ETOM 1", 2, 8),
    (25, "25_etom2.wav", "ETOM 2", 2, 8),
    (26, "26_etom3.wav", "ETOM 3", 2, 8),
    (27, "27_etom4.wav", "ETOM 4", 2, 8),
    (28, "28_cowbell2.wav", "COWBELL 2", 5, 12),
    (29, "29_fmperc1.wav", "FM PERC", 5, 12),
    (30, "30_conga_lo.wav", "CONGA LO", 2, 8),
    (31, "31_ride_cup.wav", "RIDE CUP", 3, 16),
)

RX5C_VOICES = (
    (32, "32_timpani.wav", "TIMPANI", 2, 8),
    (33, "33_heavy_t1.wav", "HVY TOM 1", 2, 8),
    (34, "34_conga_h1.wav", "CONGA H1", 2, 8),
    (35, "35_conga_h2.wav", "CONGA H2", 2, 8),
    (36, "36_castanet.wav", "CASTANET", 7, 8),
    (37, "37_bongo_hi.wav", "BONGO HI", 2, 8),
    (38, "38_bongo_lo.wav", "BONGO LO", 2, 8),
    (39, "39_whistle.wav", "WHISTLE", 5, 12),
    (40, "40_timbale_hi.wav", "TIMBAL H", 2, 12),
    (41, "41_timbale_lo.wav", "TIMBAL L", 2, 12),
    (42, "42_cuica.wav", "CUICA", 2, 8),
    (43, "43_agogo_lo.wav", "AGOGO LO", 5, 12),
    (44, "44_agogo_hi.wav", "AGOGO HI", 5, 12),
    (45, "45_glass.wav", "GLASS FX", 5, 12),
    (46, "46_fwperc2.wav", "FM PERC 2", 5, 12),
    (47, "47_mallet_crash.wav", "MLT CRASH", 3, 16),
)

TR505_REFINE_PARTIALS = {
    322: 18,
    321: 12,
    330: 24,
    417: 8,
}

# AM6070 companding curve used by the DMX EPROM images (mirrors OberheimEprom.kt).
PIECEWISE = np.array([max(0, (((2 * (c & 15) + 33) << (c >> 4)) - 33) * 4 - 1) for c in range(128)])
LOGARITHMIC = np.array([int(32767.0 * np.exp(c / 23.08) / 255.0) for c in range(128)])


def load_drumtraks(stem):
    """Decode the bundled raw AM6070 EPROM bytes exactly as DrumtraksHardware does."""
    data = (RES / "drumtraks" / f"{stem}.dtc").read_bytes()
    out = np.empty(len(data), dtype=float)
    for i, code in enumerate(data):
        code = code & 0xFF
        magnitude = PIECEWISE[code & 0x7F]
        out[i] = (magnitude if code >= 0x80 else -magnitude) / 32768.0
    return out


def load_dmx(stem):
    with wave.open(str(RES / "oberheim/DMX" / f"{stem}.dtc")) as w:
        rate = w.getframerate()
        pcm = np.frombuffer(w.readframes(w.getnframes()), "<i2").astype(int)
    for curve in (PIECEWISE, LOGARITHMIC):
        if np.all(np.isin(np.abs(pcm), curve)):
            codes = np.searchsorted(curve, np.abs(pcm))
            return np.where(pcm >= 0, PIECEWISE[codes], -PIECEWISE[codes]) / 32768.0, rate
    raise ValueError(f"{stem}: not a DMX EPROM image")


def read_sp12_rom(name):
    data = (RES / "sp12" / name).read_bytes()
    if len(data) != SP12_ROM_BYTES:
        raise ValueError(f"{name}: unexpected SP-12 ROM size {len(data)}")
    return data


def load_sp12(bank, start, length):
    if bank == 0:
        ms_lo_name, ms_hi_name, ls_name = "1829805229.dtc", "5083924085.dtc", "2831304015.dtc"
    else:
        ms_lo_name, ms_hi_name, ls_name = "3529155157.dtc", "5923681525.dtc", "8309762283.dtc"
    ms_lo = read_sp12_rom(ms_lo_name)
    ms_hi = read_sp12_rom(ms_hi_name)
    ls = read_sp12_rom(ls_name)
    out = np.empty(65_536)
    for pos in range(65_536):
        ms = (ms_lo[pos] if pos < SP12_ROM_BYTES else ms_hi[pos - SP12_ROM_BYTES]) & 0xFF
        ls_byte = ls[pos >> 1] & 0xFF
        nibble = ls_byte & 0x0F if (pos & 1) == 0 else ls_byte >> 4
        out[pos] = ((ms << 4) | nibble) - 0x800
    count = max(0, length - SP12_PRE_SKIP)
    return (out[(start + SP12_PRE_SKIP + np.arange(count)) & 0xFFFF] / 2048.0).astype(float)


def quantize_sp12_12bit(x):
    """Nearest signed 12-bit SP-12 DAC level, matching the 12-bit bank's 1/2048 quantization."""
    return np.clip(np.rint(np.asarray(x) * 2048.0), -2048.0, 2047.0) / 2048.0


def load_lm2(stem, recorded):
    path = RES / "lm2" / f"{stem}.dtc"
    if recorded:
        with wave.open(str(path), "rb") as w:
            pcm = np.frombuffer(w.readframes(w.getnframes()), "<i2").astype(float)
            rate = w.getframerate()
        return pcm / 32768.0, rate
    data = path.read_bytes()
    out = np.empty(len(data), dtype=float)
    for i, code in enumerate(data):
        code = code & 0xFF
        magnitude = PIECEWISE[code & 0x7F]
        out[i] = (magnitude if code >= 0x80 else -magnitude) / 32768.0
    return out, None


def trim_leading_silence(x, clock, threshold=0.005, min_trim_ms=1.5):
    """Mirrors VintageDacDsp.trimLeadingSilence, applied by DmxHardware before playback."""
    loud = np.flatnonzero(np.abs(x) > threshold)
    if len(loud) == 0 or loud[0] <= int(clock * min_trim_ms / 1000):
        return x
    out = x[max(0, loud[0] - 2):].copy()
    fade = min(4, len(out))
    out[:fade] *= 0.5 * (1 - np.cos(np.pi * np.arange(1, fade + 1) / (fade + 1)))
    return out


def companded_8bit(x):
    """Nearest AM6070 code, then its DAC level (mirrors OberheimEprom.quantize)."""
    m = np.minimum(np.abs(x) * 32768.0, PIECEWISE[-1])
    hi = np.clip(np.searchsorted(PIECEWISE, m), 1, 127)
    lo = hi - 1
    code = np.where(m - PIECEWISE[lo] <= PIECEWISE[hi] - m, lo, hi)
    return np.where(x >= 0, PIECEWISE[code], -PIECEWISE[code]) / 32768.0


# --- Shared model geometry (mirrors OldMachineSynth.kt) -----------------------------

def frame_positions(length, clock):
    """1 ms hops for 50 ms, 2.5 ms to 120 ms, 5 ms to 300 ms, then 10 ms."""
    pos, t = [], 0
    while t < length:
        pos.append(t)
        ms = t * 1000 // clock
        hop_ms10 = 10 if ms < 50 else 25 if ms < 120 else 50 if ms < 300 else 100
        t += max(1, clock * hop_ms10 // 10000)
    if pos[-1] != length - 1:
        pos.append(length - 1)
    return np.array(pos)


def band_edges(clock):
    """ERB-rate spaced band edges from 30 Hz to 0.49 clock."""
    hi = clock * 0.49
    lo_erb, hi_erb = (21.4 * np.log10(1 + 0.00437 * f) for f in (BAND_LO_HZ, hi))
    return (10 ** ((lo_erb + (hi_erb - lo_erb) * np.arange(BANDS + 1) / BANDS) / 21.4) - 1) / 0.00437


def band_centres(clock):
    edges = band_edges(clock)
    return np.sqrt(edges[:-1] * edges[1:]), edges[1:] - edges[:-1]


# Fourth-order Butterworth crossovers as two biquads.  LP and HP at the same edge are
# power complementary, so the bank (each band = HP chain of its last CHAIN lower edges,
# then LP at its upper edge) sums to a flat power response within 0.15 dB.
BUTTER_Q = (0.5411961001461970, 1.3065629648763766)
CHAIN = 3


def crossover_biquad(fc, q, clock, high):
    w0 = 2 * np.pi * fc / clock
    cw, alpha = np.cos(w0), np.sin(w0) / (2 * q)
    a0 = 1 + alpha
    if high:
        bb = np.array([(1 + cw) / 2, -(1 + cw), (1 + cw) / 2])
    else:
        bb = np.array([(1 - cw) / 2, 1 - cw, (1 - cw) / 2])
    return bb / a0, np.array([1.0, -2 * cw / a0, (1 - alpha) / a0])


def band_sections(band, clock):
    """Biquads of one band, in processing order: high-pass chain, then low-pass."""
    edges = band_edges(clock)
    sections = []
    for e in range(max(1, band - CHAIN + 1), band + 1):
        sections += [crossover_biquad(edges[e], q, clock, True) for q in BUTTER_Q]
    if band < BANDS - 1:
        sections += [crossover_biquad(edges[band + 1], q, clock, False) for q in BUTTER_Q]
    return sections


def band_filter(x, band, clock):
    for bb, aa in band_sections(band, clock):
        x = lfilter(bb, aa, x)
    return x


_NORM = {}


def band_norm(band, clock):
    if (band, clock) not in _NORM:
        imp = np.zeros(1 << 15)
        imp[0] = 1.0
        _NORM[(band, clock)] = np.sqrt(np.sum(band_filter(imp, band, clock) ** 2))
    return _NORM[(band, clock)]


class XorShift32:
    def __init__(self, seed):
        self.s = (seed & 0xFFFFFFFF) or 0x9E3779B9

    def block(self, n):
        out = np.empty(n)
        s = self.s
        for i in range(n):
            s ^= (s << 13) & 0xFFFFFFFF
            s ^= s >> 17
            s ^= (s << 5) & 0xFFFFFFFF
            out[i] = s
        self.s = s
        # Uniform in [-1, 1) scaled to unit variance.
        return (out / 2147483648.0 - 1.0) * np.sqrt(3.0)


def code_to_amp(code):
    code = np.asarray(code)
    return np.where(code >= SILENT_CODE, 0.0, 10 ** (-code / 40.0))


def amp_to_code(amp):
    db = 20 * np.log10(np.maximum(amp, 1e-12))
    return np.where(amp <= 10 ** (-127.25 / 20), SILENT_CODE, np.clip(np.round(-db * 2), 0, 254)).astype(int)


def interp_frames(values, pos, length):
    return np.interp(np.arange(length), pos, values)


def synth(model, noise=True):
    length, clock = model["length"], model["clock"]
    pos = frame_positions(length, clock)
    out = np.zeros(length)
    for p in model["partials"]:
        phi = partial_phase(p["freq"], pos, length, clock)
        amp = code_to_amp(p["amp"])
        theta = np.asarray(p["phase"]) * (2 * np.pi / 256)
        re = interp_frames(amp * np.cos(theta), pos, length)
        im = interp_frames(amp * np.sin(theta), pos, length)
        out += re * np.cos(phi) - im * np.sin(phi)
    if model.get("transient") is not None:
        out += transient_signal(model["transient"], length, clock)
    if noise:
        for b, n in enumerate(band_noise(model["seed"], length, clock)):
            out += n * interp_frames(code_to_amp(model["noise"][b]), pos, length)
    return out


_NOISE = {}
_IMPULSE = {}


def band_impulses(length, clock):
    """Impulse response of every band (normalised like the noise bands)."""
    key = (length, clock)
    if key not in _IMPULSE:
        imp = np.zeros(length)
        imp[0] = 1.0
        _IMPULSE[key] = np.array([band_filter(imp, b, clock) / band_norm(b, clock)
                                  for b in range(BANDS)])
    return _IMPULSE[key]


def transient_signal(transient, length, clock):
    """Trigger pulse through the band filterbank: onset sample and one signed gain per band."""
    onset, gains = transient
    out = np.zeros(length)
    out[onset:] = np.asarray(gains) @ band_impulses(length - onset, clock)
    return out


def band_noise(seed, length, clock):
    """Unit-RMS band-limited noise, one independent generator per band."""
    key = (seed, length, clock)
    if key not in _NOISE:
        bands = []
        for b in range(BANDS):
            rng = XorShift32(noise_seed(seed, b))
            raw = rng.block(length)
            bands.append(band_filter(raw, b, clock) / band_norm(b, clock))
        _NOISE[key] = bands
    return _NOISE[key]


def noise_seed(seed, band):
    return (seed * 0x9E3779B1 + band * 0x85EBCA6B) & 0xFFFFFFFF


# --- Analysis -------------------------------------------------------------------------

def band_envelopes(x, clock):
    """Band RMS at frame positions, linear."""
    centres, widths = band_centres(clock)
    pos = frame_positions(len(x), clock)
    env = np.empty((BANDS, len(pos)))
    for b in range(BANDS):
        y = band_filter(x, b, clock)
        win = int(np.clip(1.0 * clock / widths[b], clock * 0.001, clock * 0.012)) | 1
        k = np.hanning(win + 2)[1:-1]
        p = np.convolve(y * y, k / k.sum(), "same")
        env[b] = np.sqrt(np.maximum(p[pos], 0.0))
    return env


def smooth(x, win):
    win = max(3, int(win) | 1)
    k = np.hanning(win + 2)[1:-1]
    k /= k.sum()
    pad = win // 2
    return np.convolve(np.pad(x, pad, mode="edge"), k, "valid")


def track_partial(x, f0, clock, periods=1.5, iterations=6):
    """Phase-locked heterodyne tracking: returns frequency (Hz), amplitude and phase per sample."""
    n = len(x)
    f = np.full(n, f0)
    for _ in range(iterations):
        phi = np.concatenate(([0.0], np.cumsum(2 * np.pi * f[:-1] / clock)))
        z = x * np.exp(-1j * phi)
        win = int(np.clip(periods * clock / max(np.median(f), 20.0), 8, n // 2))
        c = smooth(z.real, win) + 1j * smooth(z.imag, win)
        theta = np.unwrap(np.angle(c))
        df = np.gradient(theta) * clock / (2 * np.pi)
        f = np.clip(f + smooth(df, win), 15.0, clock * 0.48)
    phi = np.concatenate(([0.0], np.cumsum(2 * np.pi * f[:-1] / clock)))
    z = x * np.exp(-1j * phi)
    win = int(np.clip(periods * clock / max(np.median(f), 20.0), 8, n // 2))
    c = smooth(z.real, win) + 1j * smooth(z.imag, win)
    amp = 2 * np.abs(c)
    full_phase = phi + np.unwrap(np.angle(c))
    inst_f = np.gradient(full_phase) * clock / (2 * np.pi)
    return np.clip(smooth(inst_f, win), 15.0, clock * 0.48), amp, full_phase


def partial_candidates(x, clock, limit):
    seg = x[: min(len(x), int(clock * 0.25))]
    nfft = 1 << 16
    spec = 20 * np.log10(np.abs(np.fft.rfft(seg * np.hanning(len(seg)), nfft)) + 1e-9)
    freqs = np.fft.rfftfreq(nfft, 1 / clock)
    bin_hz = freqs[1]
    found = []
    order = np.argsort(spec)[::-1]
    top = spec.max()
    for i in order:
        if spec[i] < top - 40 or len(found) >= limit:
            break
        f = freqs[i]
        if f < 20 or f > clock * 0.45 or not (spec[i] >= spec[i - 1] and spec[i] >= spec[i + 1]):
            continue
        if any(abs(f - g) < max(25.0, 0.06 * g) for g in found):
            continue
        span = int(max(150.0, f * 0.25) / bin_hz)
        lo, hi = max(1, i - span), min(len(spec) - 1, i + span)
        if spec[i] - np.median(spec[lo:hi]) < 12.0:
            continue
        found.append(f)
    return found


def partial_phase(freq_codes, pos, length, clock):
    f = interp_frames(np.asarray(freq_codes) / 10.0, pos, length)
    return np.concatenate(([0.0], np.cumsum(2 * np.pi * f[:-1] / clock)))


def hat_basis(pos, length):
    """Sparse linear-interpolation basis: column k is the hat function of frame k."""
    rows, cols, vals = [], [], []
    for k in range(len(pos)):
        lo = pos[k - 1] if k > 0 else pos[k]
        hi = pos[k + 1] if k + 1 < len(pos) else pos[k]
        n = np.arange(lo, hi + 1)
        w = np.ones(len(n))
        if hi > pos[k]:
            w[n > pos[k]] = (hi - n[n > pos[k]]) / (hi - pos[k])
        if pos[k] > lo:
            w[n < pos[k]] = (n[n < pos[k]] - lo) / (pos[k] - lo)
        rows += list(n)
        cols += [k] * len(n)
        vals += list(w)
    return csr_matrix((vals, (rows, cols)), shape=(length, len(pos)))


def solve_complex_amplitudes(x, tracks, pos, clock):
    """Joint linear least squares for every partial's per-frame complex amplitude.

    With the phase trajectory fixed, the waveform is linear in the frame amplitudes,
    so overlapping partials share energy correctly and noise is not double-counted.
    """
    length, frames = len(x), len(pos)
    hats = hat_basis(pos, length)
    blocks = []
    for freq in tracks:
        phi = partial_phase(freq, pos, length, clock)
        blocks.append(diags(np.cos(phi)) @ hats)
        blocks.append(diags(-np.sin(phi)) @ hats)
    design = hstack(blocks).tocsr()
    # Penalise frame-to-frame changes (scaled to the frame spacing) and add a tiny ridge.
    diff = diags([np.ones(frames - 1) * -1, np.ones(frames - 1)], [0, 1], shape=(frames - 1, frames))
    hop = np.maximum(np.diff(pos), 1)
    smooth_w = diags(np.sqrt(SMOOTHNESS * hop)) @ diff
    reg = block_diag([smooth_w] * len(blocks))
    normal = (design.T @ design + reg.T @ reg + RIDGE * identity(design.shape[1])).tocsc()
    v = spsolve(normal, design.T @ x)
    out = []
    for i, freq in enumerate(tracks):
        re = v[(2 * i) * frames:(2 * i + 1) * frames]
        im = v[(2 * i + 1) * frames:(2 * i + 2) * frames]
        out.append({
            "freq": np.asarray(freq),
            "amp": amp_to_code(np.abs(re + 1j * im)),
            "phase": np.round(np.angle(re + 1j * im) / (2 * np.pi) * 256).astype(int) & 255,
        })
    return out


def fixed_partial(x, f0, clock):
    """Constant-frequency mode: refine the peak, then demodulate its envelope."""
    seg = x[: min(len(x), int(clock * 0.25))]
    nfft = 1 << 18
    spec = np.abs(np.fft.rfft(seg * np.hanning(len(seg)), nfft))
    i = int(round(f0 * nfft / clock))
    lo, hi = max(1, i - 8), min(len(spec) - 2, i + 8)
    i = lo + int(np.argmax(spec[lo:hi]))
    a, b, c = np.log(spec[i - 1:i + 2] + 1e-12)
    f = (i + 0.5 * (a - c) / (a - 2 * b + c)) * clock / nfft
    n = len(x)
    phi = 2 * np.pi * f * np.arange(n) / clock
    win = int(np.clip(4.0 * clock / f, 16, n // 2))
    z = x * np.exp(-1j * phi)
    cplx = smooth(z.real, win) + 1j * smooth(z.imag, win)
    return np.full(n, f), 2 * np.abs(cplx), phi + np.angle(cplx)


def fit_transient(residual, clock):
    """Trigger pulse: onset and least-squares band gains, emphasising the first TRANSIENT_MS.

    Later samples keep a smaller weight so slowly ringing low bands cannot add
    energy the bank does not contain.
    """
    best = None
    for onset in range(0, int(clock * 0.004) + 1, max(1, clock // 4000)):
        basis = np.zeros((BANDS, len(residual)))
        basis[:, onset:] = band_impulses(len(residual) - onset, clock)
        n = np.arange(len(residual))
        weight = np.where(n < onset + clock * TRANSIENT_MS / 1000, 1.0, 0.3)
        wb = basis * weight
        gains = np.linalg.solve(wb @ wb.T + 1e-6 * np.eye(BANDS), wb @ (residual * weight))
        err = np.sum(((residual - gains @ basis) * weight) ** 2)
        if best is None or err < best[0]:
            best = (err, onset, np.round(gains, 5))
    return best[1], best[2]


def analyse(x, clock, max_partials, seed, family):
    length = len(x)
    pos = frame_positions(length, clock)
    residual = x.copy()
    tracks = []
    membrane = family in (0, 1, 2)
    for f0 in partial_candidates(x, clock, max_partials):
        before = np.sum(residual ** 2)
        f, amp, phase = track_partial(residual, f0, clock) if membrane else fixed_partial(residual, f0, clock)
        recon = amp * np.cos(phase)
        after = np.sum((residual - recon) ** 2)
        # Keep only components that genuinely explain energy (tonal, not noise).
        if before - after < 0.02 * before:
            continue
        track = np.round(f[pos] * 10).astype(int)
        if any(np.mean(np.abs(track - t) < 0.06 * t) > 0.5 for t in tracks):
            continue
        residual -= recon
        tracks.append(track)
    partials = solve_complex_amplitudes(x, tracks, pos, clock) if tracks else []
    probe = {"clock": clock, "length": length, "seed": seed, "partials": partials, "noise": []}
    residual = x - synth(probe, noise=False)
    transient = fit_transient(residual, clock)
    probe["transient"] = transient
    residual = x - synth(probe, noise=False)
    noise = np.array([amp_to_code(e) for e in band_envelopes(residual, clock)])
    return {"clock": clock, "length": length, "seed": seed, "partials": partials, "transient": transient, "noise": noise}


_LEAK = {}


def band_leakage(clock):
    """leak[j, b]: power that unit-RMS synthesis band b contributes to analysis band j."""
    if clock not in _LEAK:
        imp = np.zeros(1 << 15)
        imp[0] = 1.0
        resp = [band_filter(imp, b, clock) / band_norm(b, clock) for b in range(BANDS)]
        _LEAK[clock] = np.array([[np.sum(band_filter(resp[b], j, clock) ** 2)
                                  for b in range(BANDS)] for j in range(BANDS)])
    return _LEAK[clock]


def hat_band_power(x, clock, hat, weight):
    """Band power integrated under every frame's interpolation hat: [band, frame]."""
    sq = np.array([band_filter(x, b, clock) ** 2 for b in range(BANDS)])
    return np.asarray(hat.T @ sq.T).T / weight


def fit_noise(model, target, quantize, refine=24, blend=0.0):
    """Fit the noise gains to the bank's residual band energies in expectation (seed independent).

    Band power is measured under each frame's linear-interpolation hat, so every sample
    of the bank counts exactly once.  Expected band power is linear in the squared band
    gains, giving a per-frame non-negative least-squares start; multiplicative updates
    then correct for the per-sample linear interpolation of the gain amplitudes, which
    loses power between frames whose gains differ.  A second pass removes the companding
    noise the 8-bit encoder adds to the synthesised signal, which the bank already holds.
    """
    clock, length = model["clock"], model["length"]
    pos = frame_positions(length, clock)
    hat = hat_basis(pos, length)
    weight = np.asarray(hat.sum(axis=0)).ravel()
    leak = band_leakage(clock)
    # The partials and trigger pulse are least-squares fits of the waveform, so the noise
    # models what they leave behind; a power difference would also add noise wherever a
    # partial is a little too quiet, and low ERB bands are narrow enough to cancel it.
    # The power difference suits noisy voices whose trigger pulse absorbed part of the
    # noise; [blend] mixes the two targets and the caller keeps the best-scoring mix.
    tonal_sig = synth(model, noise=False)
    residual = hat_band_power(target - tonal_sig, clock, hat, weight)
    if blend > 0.0:
        difference = np.maximum(hat_band_power(target, clock, hat, weight)
                                - hat_band_power(tonal_sig, clock, hat, weight), 0.0)
        residual = (1.0 - blend) * residual + blend * difference
    qnoise = np.zeros_like(residual)
    for _ in range(2):
        need = np.maximum(residual - qnoise, 0.0)
        gains = np.empty_like(need)
        for k in range(need.shape[1]):
            gains[:, k] = nnls(leak, need[:, k])[0]
        num = leak.T @ need
        for _ in range(refine):
            amps = np.sqrt(gains)
            realised = np.asarray(hat.T @ (np.asarray(hat @ amps.T) ** 2)).T / weight
            ratio = num / np.maximum(leak.T @ (leak @ realised), 1e-30)
            gains *= np.clip(ratio, 0.25, 4.0)
        model["noise"] = np.array([amp_to_code(np.sqrt(g)) for g in gains])
        out = synth(model)
        qnoise = hat_band_power(quantize(out) - out, clock, hat, weight)
    return model


# --- Scoring --------------------------------------------------------------------------

def scores(ref, out, clock):
    """Energy-weighted errors in dB: 5 ms broadband envelope, and 1/6-octave spectra of three segments."""
    win = max(1, int(clock * 0.005))
    ea = np.convolve(ref * ref, np.ones(win) / win, "same")
    eb = np.convolve(out * out, np.ones(win) / win, "same")
    live = ea > ea.max() * 1e-5
    env_err = float(np.sum(np.abs(10 * np.log10((ea[live] + 1e-12) / (eb[live] + 1e-12))) * ea[live]) / np.sum(ea[live]))
    errs, weights = [], []
    bounds = [0, int(clock * 0.03), int(clock * 0.12), len(ref)]
    for lo, hi in zip(bounds[:-1], bounds[1:]):
        if hi - lo < 64:
            continue
        nfft = 1 << 15
        sa = np.abs(np.fft.rfft(ref[lo:hi], nfft)) ** 2
        sb = np.abs(np.fft.rfft(out[lo:hi], nfft)) ** 2
        f = np.fft.rfftfreq(nfft, 1 / clock)
        edges = 25.0 * 2 ** (np.arange(0, 80) / 6)
        edges = edges[edges < clock * 0.47]
        pa, pb = [], []
        for e0, e1 in zip(edges[:-1], edges[1:]):
            m = (f >= e0) & (f < e1)
            pa.append(sa[m].mean())
            pb.append(sb[m].mean())
        pa, pb = np.array(pa), np.array(pb)
        keep = pa > pa.max() * 1e-4
        weight = np.sum(ref[lo:hi] ** 2)
        if keep.any() and np.sum(pa[keep]) > 0 and weight > 0:
            errs.append(np.sum(np.abs(10 * np.log10((pa[keep] + 1e-12) / (pb[keep] + 1e-12))) * pa[keep]) / np.sum(pa[keep]))
        else:
            errs.append(0.0)
        weights.append(weight)
    spec_err = float(np.dot(errs, weights) / np.sum(weights)) if np.sum(weights) > 0 else 0.0
    return env_err, spec_err


# --- Model file -----------------------------------------------------------------------

def refine_noise_seed(model, ref, quantize, seed_count=SEED_SEARCH_COUNT):
    """Fit the deterministic band-noise phase without touching the sampled DMX bank."""
    base_seed = model["seed"]
    best_seed = base_seed
    best_out = quantize(synth(model))
    best_env, best_spec = scores(ref, best_out, model["clock"])
    best_key = best_env + best_spec
    for i in range(1, seed_count + 1):
        seed = (base_seed + i * 0x9E3779B1) & 0xFFFFFFFF
        candidate = dict(model)
        candidate["seed"] = seed
        out = quantize(synth(candidate))
        env_err, spec_err = scores(ref, out, model["clock"])
        key = env_err + spec_err
        if key < best_key:
            best_key = key
            best_seed = seed
            best_out = out
            best_env = env_err
            best_spec = spec_err
    model["seed"] = best_seed
    return model, best_out, best_env, best_spec


def write_models(path, machine, models):
    lines = [
        f"OSM1 {machine}",
        "# Generated by tools/audio/calibrate_old_synth.py from the bundled bank; do not edit.",
        "# voice <id> <clock> <length> <seed> <partials>; f <frame freq, 0.1 Hz>; a/n <hex 0.5 dB attenuation>;"
        " q <hex phase, 1/256 turn>; t <onset> <trigger-pulse band gains>",
    ]
    for vid, model in models:
        lines.append(f"voice {vid} {model['clock']} {model['length']} {model['seed']} {len(model['partials'])}")
        for p in model["partials"]:
            lines.append("f " + " ".join(str(int(v)) for v in p["freq"]))
            lines.append("a " + bytes(int(c) for c in p["amp"]).hex())
            lines.append("q " + bytes(int(c) for c in p["phase"]).hex())
        onset, gains = model["transient"]
        lines.append(f"t {onset} " + " ".join(f"{g:.5f}" for g in gains))
        for band in model["noise"]:
            lines.append("n " + bytes(int(c) for c in band).hex())
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("\n".join(lines) + "\n")


def read_models(source, machine):
    """Read serialized model parameters for measurement and refinement."""
    lines = iter(line for line in source.read_text().splitlines() if line and not line.startswith("#"))
    if next(lines) != f"OSM1 {machine}":
        raise ValueError(f"Expected an OSM1 {machine} model")
    for header in lines:
        tag, *fields = header.split()
        if tag != "voice":
            raise ValueError(f"Expected voice header: {header}")
        vid, clock, length, seed, count = map(int, fields)

        def read(tag):
            actual, *values = next(lines).split()
            if actual != tag:
                raise ValueError(f"Voice {vid}: expected {tag}, got {actual}")
            return values

        def codes(tag):
            return np.frombuffer(bytes.fromhex(read(tag)[0]), dtype=np.uint8).astype(int)

        partials = [dict(freq=list(map(int, read("f"))), amp=codes("a"), phase=codes("q"))
                    for _ in range(count)]
        onset, *gains = read("t")
        model = dict(clock=clock, length=length, seed=seed, partials=partials,
                     transient=(int(onset), np.array(gains, dtype=float)),
                     noise=np.array([codes("n") for _ in range(BANDS)]))
        yield vid, model


def recalibrate_drumulator(source, output, report_only, excluded, refine_noise):
    """Refine the shipped synthesis gain and noise balance after mu-law quantization."""
    references = {vid: (folder, stem) for vid, folder, stem, _ in drumulator_voices()}
    shipped = list(read_models(source, "DRUMULATOR"))
    if len(shipped) != len(references) or {vid for vid, _ in shipped} != references.keys():
        raise ValueError("Drumulator model must contain all 96 voices exactly once")

    def shift(codes, steps):
        return np.where(codes == SILENT_CODE, SILENT_CODE, np.clip(codes + steps, 0, 254))

    models = []
    before_all, after_all = [], []
    print("  id reference                    env dB before/after   spec dB before/after")
    for vid, model in shipped:
        folder, stem = references[vid]
        ref = load_drumulator(folder, stem)
        clock = model["clock"]
        if clock != 26_042 or model["length"] != len(ref):
            raise ValueError(f"Voice {vid}: Drumulator clock or length mismatch")
        ref_energy = np.dot(ref, ref)
        original = quantize_drumulator_mulaw(synth(model))
        original_energy_error = abs(10 * np.log10(np.dot(original, original) / ref_energy))
        before = scores(ref, original, clock)
        best, best_scores = model, before
        if not report_only and vid not in excluded:
            if refine_noise and sum(before) >= 1.0:
                candidate, signal, env, spec = refine_noise_seed(
                    dict(model), ref, quantize_drumulator_mulaw, 16
                )
                energy_error = abs(10 * np.log10(np.dot(signal, signal) / ref_energy))
                if (energy_error <= max(1.0, original_energy_error) and env <= before[0]
                        and spec <= before[1] and env + spec < sum(before) - 0.001):
                    best, best_scores = candidate, (env, spec)
            components = (slice(0, 10), slice(10, 21), slice(21, BANDS)) if refine_noise else ("all", "noise", "partials")
            for component in components:
                base = best
                for steps in (-4, -2, -1, 1, 2, 4):
                    candidate = dict(base)
                    if isinstance(component, slice):
                        candidate["noise"] = base["noise"].copy()
                        candidate["noise"][component] = shift(base["noise"][component], steps)
                    if component in ("all", "noise"):
                        candidate["noise"] = shift(base["noise"], steps)
                    if component in ("all", "partials"):
                        candidate["partials"] = [dict(p, amp=shift(p["amp"], steps)) for p in base["partials"]]
                    if component == "all":
                        onset, gains = base["transient"]
                        candidate["transient"] = onset, np.round(gains * 10 ** (-steps / 40), 5)
                    signal = quantize_drumulator_mulaw(synth(candidate))
                    energy_error = abs(10 * np.log10(np.dot(signal, signal) / ref_energy))
                    if energy_error > max(1.0, original_energy_error):
                        continue
                    result = scores(ref, signal, clock)
                    if (result[0] <= before[0] and result[1] <= before[1]
                            and sum(result) < sum(best_scores) - 0.001):
                        best, best_scores = candidate, result
        print(f"{vid:>4} {folder+'/'+stem:<28} {before[0]:.4f} / {best_scores[0]:.4f}"
              f"        {before[1]:.4f} / {best_scores[1]:.4f}")
        models.append((vid, best))
        before_all.append(before)
        after_all.append(best_scores)
        _NOISE.clear()
    before_all, after_all = np.array(before_all), np.array(after_all)
    print(f"Improved voices: {np.count_nonzero(np.any(after_all < before_all, axis=1))}/{len(models)}")
    print(f"Mean envelope/spectrum error (dB): {before_all.mean(axis=0)} -> {after_all.mean(axis=0)}")
    if not report_only:
        write_models(output, "DRUMULATOR", models)


def recalibrate_dmx(source, output, report_only, excluded):
    """Audit the shipped model and refine component levels against its EPROM."""
    references = {vid: (stem, label, clock) for vid, stem, label, _, clock, _ in DMX_VOICES}
    models = []
    print("  id voice       clock   env dB before/after   spec dB before/after")
    for vid, model in read_models(source, "DMX"):
        clock, length = model["clock"], model["length"]
        stem, label, fixed_clock = references[vid]
        ref, rate = load_dmx(stem)
        ref = trim_leading_silence(ref, clock)
        if clock != (fixed_clock or rate) or length != len(ref):
            raise ValueError(f"Voice {vid}: EPROM clock or length mismatch")
        before = scores(ref, companded_8bit(synth(model)), clock)
        best, best_scores = model, before
        if not report_only and vid not in excluded:
            def shift(codes, steps):
                return np.where(codes == SILENT_CODE, SILENT_CODE, np.clip(codes + steps, 0, 254))

            ref_energy = np.dot(ref, ref)
            noise_regions = (slice(0, 10), slice(10, 21), slice(21, BANDS))
            for component in ("noise", "partials", "transient", *noise_regions):
                base = best
                for steps in (-4, -2, -1, 1, 2, 4):
                    candidate = dict(base)
                    if component == "noise":
                        candidate["noise"] = shift(base["noise"], steps)
                    elif component == "partials":
                        candidate["partials"] = [dict(p, amp=shift(p["amp"], steps)) for p in base["partials"]]
                    elif component == "transient":
                        onset, gains = base["transient"]
                        candidate["transient"] = onset, np.round(gains * 10 ** (-steps / 40), 5)
                    else:
                        candidate["noise"] = base["noise"].copy()
                        candidate["noise"][component] = shift(base["noise"][component], steps)
                    signal = companded_8bit(synth(candidate))
                    energy_db = 10 * np.log10(np.dot(signal, signal) / ref_energy)
                    if abs(energy_db) >= 1.45:
                        continue
                    result = scores(ref, signal, clock)
                    if (result[0] <= min(before[0], 1.45) and result[1] <= before[1]
                            and sum(result) < sum(best_scores) - 0.001):
                        best, best_scores = candidate, result
        print(f"{vid:>4} {label:<10} {clock:>6}     {before[0]:.3f} / {best_scores[0]:.3f}"
              f"         {before[1]:.3f} / {best_scores[1]:.3f}")
        models.append((vid, best))
    if set(vid for vid, _ in models) != references.keys() or len(models) != len(references):
        raise ValueError("DMX model must contain all 16 voices exactly once")
    if not report_only:
        write_models(output, "DMX", models)


def read_tr626_models(source):
    """Read serialized TR-626 parameters for audit and refinement."""
    lines = iter(line for line in source.read_text().splitlines() if line and not line.startswith("#"))
    if next(lines) != "OSM1 TR626":
        raise ValueError("Expected an OSM1 TR626 model")
    for header in lines:
        tag, *fields = header.split()
        if tag != "voice":
            raise ValueError(f"Expected voice header: {header}")
        vid, clock, length, seed, count = map(int, fields)

        def read(tag):
            actual, *values = next(lines).split()
            if actual != tag:
                raise ValueError(f"Voice {vid}: expected {tag}, got {actual}")
            return values

        def codes(tag):
            return np.frombuffer(bytes.fromhex(read(tag)[0]), dtype=np.uint8).astype(int)

        partials = [dict(freq=list(map(int, read("f"))), amp=codes("a"), phase=codes("q"))
                    for _ in range(count)]
        onset, *gains = read("t")
        model = dict(clock=clock, length=length, seed=seed, partials=partials,
                     transient=(int(onset), np.array(gains, dtype=float)),
                     noise=np.array([codes("n") for _ in range(BANDS)]))
        yield vid, model


def recalibrate_tr626(source, output, report_only, excluded):
    """Audit and refine the shipped TR-626 model against bundled 25 kHz voices."""
    references = {vid: (stem, label, family, max_partials)
                  for vid, stem, label, family, max_partials in TR626_VOICES}
    models = []
    print("  id voice       clock   env dB before/after   spec dB before/after")
    for vid, model in read_tr626_models(source):
        clock, length = model["clock"], model["length"]
        stem, label, family, max_partials = references[vid]
        ref = load_tr626(stem)
        if clock != 25000 or length != len(ref):
            raise ValueError(f"Voice {vid}: TR-626 clock or length mismatch")

        before = scores(ref, quantize_tr626(synth(model)), clock)
        best, best_scores = model, before

        if not report_only and vid not in excluded:
            ref_energy = np.dot(ref, ref)

            # Reanalyse selected voices with more useful partial resolution.
            increased = {420: 24, 433: 20, 440: 16}
            if vid in increased:
                base = analyse(ref, clock, increased[vid], vid * 7919 + 1981, family)
                for blend in NOISE_BLENDS:
                    candidate = fit_noise(dict(base), ref, quantize_tr626, blend=blend)
                    candidate, candidate_out, candidate_env, candidate_spec = refine_noise_seed(
                        candidate, ref, quantize_tr626, TR626_SEED_SEARCH_COUNT
                    )
                    candidate_scores = (candidate_env, candidate_spec)
                    if (candidate_env <= before[0] + 0.001
                            and candidate_spec <= before[1] + 0.001
                            and sum(candidate_scores) < sum(best_scores) - 0.001):
                        signal = quantize_tr626(synth(candidate))
                        energy_db = 10 * np.log10(np.dot(signal, signal) / ref_energy)
                        if abs(energy_db) < 1.45:
                            best, best_scores = candidate, candidate_scores

            # Deterministic seed refinement is useful for all voices.
            candidate, candidate_out, candidate_env, candidate_spec = refine_noise_seed(
                dict(best), ref, quantize_tr626, TR626_SEED_SEARCH_COUNT
            )
            candidate_scores = (candidate_env, candidate_spec)
            if (candidate_env <= before[0] + 0.001
                    and candidate_spec <= before[1] + 0.001
                    and sum(candidate_scores) < sum(best_scores) - 0.001):
                best, best_scores = candidate, candidate_scores

            def shift(codes, steps):
                return np.where(codes == SILENT_CODE, SILENT_CODE,
                                np.clip(codes + steps, 0, 254))

            noise_regions = (slice(0, 10), slice(10, 21), slice(21, BANDS))
            for component in ("noise", "partials", "transient", *noise_regions):
                base = best
                for steps in (-4, -2, -1, 1, 2, 4):
                    candidate = dict(base)
                    if component == "noise":
                        candidate["noise"] = shift(base["noise"], steps)
                    elif component == "partials":
                        candidate["partials"] = [
                            dict(p, amp=shift(p["amp"], steps)) for p in base["partials"]
                        ]
                    elif component == "transient":
                        onset, gains = base["transient"]
                        candidate["transient"] = onset, np.round(
                            gains * 10 ** (-steps / 40), 5
                        )
                    else:
                        candidate["noise"] = base["noise"].copy()
                        candidate["noise"][component] = shift(
                            base["noise"][component], steps
                        )
                    signal = quantize_tr626(synth(candidate))
                    energy_db = 10 * np.log10(np.dot(signal, signal) / ref_energy)
                    if abs(energy_db) >= 1.45:
                        continue
                    result = scores(ref, signal, clock)
                    if (result[0] <= min(before[0], 1.45)
                            and result[1] <= before[1]
                            and sum(result) < sum(best_scores) - 0.001):
                        best, best_scores = candidate, result

        print(f"{vid:>4} {label:<10} {clock:>6}     {before[0]:.3f} / {best_scores[0]:.3f}"
              f"         {before[1]:.3f} / {best_scores[1]:.3f}")
        models.append((vid, best))
    if set(vid for vid, _ in models) != references.keys() or len(models) != len(references):
        raise ValueError("TR-626 model must contain all 30 voices exactly once")
    if not report_only:
        write_models(output, "TR626", models)


def quantize_lm2_recorded(x):
    return np.clip(np.rint(np.asarray(x) * 32768.0), -32768.0, 32767.0) / 32768.0


def read_osm_models(source, expected_tag):
    """Read serialized OSM1 parameters for audit and refinement."""
    lines = iter(line for line in source.read_text().splitlines() if line and not line.startswith("#"))
    expected_header = f"OSM1 {expected_tag}"
    if next(lines) != expected_header:
        raise ValueError(f"Expected an {expected_header} model")
    for header in lines:
        tag, *fields = header.split()
        if tag != "voice":
            raise ValueError(f"Expected voice header: {header}")
        vid, clock, length, seed, count = map(int, fields)

        def read(tag):
            actual, *values = next(lines).split()
            if actual != tag:
                raise ValueError(f"Voice {vid}: expected {tag}, got {actual}")
            return values

        def codes(tag):
            return np.frombuffer(bytes.fromhex(read(tag)[0]), dtype=np.uint8).astype(int)

        partials = [dict(freq=list(map(int, read("f"))), amp=codes("a"), phase=codes("q"))
                    for _ in range(count)]
        onset, *gains = read("t")
        model = dict(clock=clock, length=length, seed=seed, partials=partials,
                     transient=(int(onset), np.array(gains, dtype=float)),
                     noise=np.array([codes("n") for _ in range(BANDS)]))
        yield vid, model


def recalibrate_tr707_727(machine, source, output, report_only, excluded, deep_refine=False):
    """Pass-2 audit and refinement for TR-707 / TR-727 pure-synthesis models."""
    is_707 = machine == "tr707"
    tag = "TR707" if is_707 else "TR727"
    subdir = "tr707" if is_707 else "tr727"
    voices = TR707_VOICES if is_707 else TR727_VOICES
    seed_base = 1985 if is_707 else 1986
    increased = (
        {3: 10, 4: 20, 6: 24, 7: 10, 12: 20, 13: 18, 14: 24, 15: 24}
        if is_707
        else {2: 16, 3: 18, 4: 16, 5: 16, 13: 12, 14: 24}
    )
    references = {vid: (fn, label, family, max_partials)
                  for vid, fn, label, family, max_partials in voices}
    models = []
    print("  id voice       clock   env dB before/after   spec dB before/after   part")
    for vid, model in read_osm_models(source, tag):
        clock, length = model["clock"], model["length"]
        fn, label, family, _max_partials = references[vid]
        ref = load_wav_at_rate(RES / subdir / fn, 25000)
        if clock != 25000 or length != len(ref):
            raise ValueError(f"Voice {vid}: {tag} clock or length mismatch ({clock}/{length} vs 25000/{len(ref)})")

        before = scores(ref, quantize_tr505(synth(model)), clock)
        best, best_scores = model, before

        if not report_only and vid not in excluded:
            ref_energy = np.dot(ref, ref)

            def shift(codes, steps):
                return np.where(codes == SILENT_CODE, SILENT_CODE,
                                np.clip(codes + steps, 0, 254))

            def try_candidate(candidate, base_scores, base_model, tol=0.005, min_gain=0.0005):
                signal = quantize_tr505(synth(candidate))
                energy_db = 10 * np.log10(np.dot(signal, signal) / ref_energy)
                if abs(energy_db) >= 1.45:
                    return base_model, base_scores
                result = scores(ref, signal, clock)
                if (result[0] <= before[0] + tol
                        and result[1] <= before[1] + tol
                        and sum(result) < sum(base_scores) - min_gain):
                    return candidate, result
                return base_model, base_scores

            if deep_refine:
                if sum(best_scores) > 0.20:
                    # 1) Single-band spectral descent across all 32 ERB bands.
                    for band in range(BANDS):
                        if np.all(best["noise"][band] == SILENT_CODE):
                            continue
                        base = best
                        for steps in (-6, -4, -2, -1, 1, 2, 4, 6):
                            candidate = dict(base)
                            candidate["noise"] = base["noise"].copy()
                            candidate["noise"][band] = shift(base["noise"][band], steps)
                            best, best_scores = try_candidate(candidate, best_scores, best)

                    # 2) Temporal-window envelope descent (8 time slices across frames).
                    n_frames = best["noise"].shape[1]
                    if n_frames >= 8:
                        edges = np.linspace(0, n_frames, 9, dtype=int)
                        for w in range(8):
                            s0, s1 = int(edges[w]), int(edges[w + 1])
                            if s1 <= s0 or np.all(best["noise"][:, s0:s1] == SILENT_CODE):
                                continue
                            base = best
                            for steps in (-4, -2, -1, 1, 2, 4):
                                candidate = dict(base)
                                candidate["noise"] = base["noise"].copy()
                                candidate["noise"][:, s0:s1] = shift(base["noise"][:, s0:s1], steps)
                                best, best_scores = try_candidate(candidate, best_scores, best)

                    # 3) Per-partial amplitude descent.
                    for idx in range(len(best["partials"])):
                        base = best
                        for steps in (-2, -1, 1, 2):
                            candidate = dict(base)
                            parts = list(base["partials"])
                            parts[idx] = dict(parts[idx], amp=shift(parts[idx]["amp"], steps))
                            candidate["partials"] = parts
                            best, best_scores = try_candidate(candidate, best_scores, best)

                    # 4) Deeper deterministic seed search + final polish on higher-error voices.
                    if sum(best_scores) > 0.50:
                        candidate, _out, c_env, c_spec = refine_noise_seed(
                            dict(best), ref, quantize_tr505, 256
                        )
                        c_scores = (c_env, c_spec)
                        if (c_env <= before[0] + 0.005
                                and c_spec <= before[1] + 0.005
                                and sum(c_scores) < sum(best_scores) - 0.0005):
                            best, best_scores = candidate, c_scores

                        # Final polish pass: single-band + 8-window temporal descent.
                        for band in range(BANDS):
                            if np.all(best["noise"][band] == SILENT_CODE):
                                continue
                            base = best
                            for steps in (-2, -1, 1, 2):
                                candidate = dict(base)
                                candidate["noise"] = base["noise"].copy()
                                candidate["noise"][band] = shift(base["noise"][band], steps)
                                best, best_scores = try_candidate(candidate, best_scores, best)
                        n_frames = best["noise"].shape[1]
                        if n_frames >= 8:
                            edges = np.linspace(0, n_frames, 9, dtype=int)
                            for w in range(8):
                                s0, s1 = int(edges[w]), int(edges[w + 1])
                                if s1 <= s0 or np.all(best["noise"][:, s0:s1] == SILENT_CODE):
                                    continue
                                base = best
                                for steps in (-2, -1, 1, 2):
                                    candidate = dict(base)
                                    candidate["noise"] = base["noise"].copy()
                                    candidate["noise"][:, s0:s1] = shift(base["noise"][:, s0:s1], steps)
                                    best, best_scores = try_candidate(candidate, best_scores, best)
            else:
                # 1) Richer partial budget for high-error / metallic / percussion voices.
                if vid in increased:
                    base = analyse(ref, clock, increased[vid], (vid + 1) * 7919 + seed_base, family)
                    for blend in NOISE_BLENDS:
                        candidate = fit_noise(dict(base), ref, quantize_tr505, blend=blend)
                        candidate, _out, c_env, c_spec = refine_noise_seed(
                            candidate, ref, quantize_tr505, 96
                        )
                        c_scores = (c_env, c_spec)
                        if (c_env <= before[0] + 0.005
                                and c_spec <= before[1] + 0.005
                                and sum(c_scores) < sum(best_scores) - 0.001):
                            signal = quantize_tr505(synth(candidate))
                            energy_db = 10 * np.log10(np.dot(signal, signal) / ref_energy)
                            if abs(energy_db) < 1.45:
                                best, best_scores = candidate, c_scores

                # 2) Deterministic noise-seed refinement (deeper search on noisier voices).
                seed_budget = 128 if sum(best_scores) > 0.35 else 64
                candidate, _out, c_env, c_spec = refine_noise_seed(
                    dict(best), ref, quantize_tr505, seed_budget
                )
                c_scores = (c_env, c_spec)
                if (c_env <= before[0] + 0.001
                        and c_spec <= before[1] + 0.001
                        and sum(c_scores) < sum(best_scores) - 0.001):
                    best, best_scores = candidate, c_scores

                # 3) Coordinate-descent gain refinement (global, 3 broad bands, then 4-band fine).
                noise_regions = [slice(0, 10), slice(10, 21), slice(21, BANDS)]
                components = ["noise", "partials", "transient", *noise_regions]
                if best_scores[1] > 0.35:
                    components.extend(slice(b, min(b + 4, BANDS)) for b in range(0, BANDS, 4))

                for component in components:
                    base = best
                    for steps in (-4, -2, -1, 1, 2, 4):
                        candidate = dict(base)
                        if component == "noise":
                            candidate["noise"] = shift(base["noise"], steps)
                        elif component == "partials":
                            candidate["partials"] = [
                                dict(p, amp=shift(p["amp"], steps)) for p in base["partials"]
                            ]
                        elif component == "transient":
                            onset, gains = base["transient"]
                            candidate["transient"] = onset, np.round(
                                gains * 10 ** (-steps / 40), 5
                            )
                        else:
                            candidate["noise"] = base["noise"].copy()
                            candidate["noise"][component] = shift(
                                base["noise"][component], steps
                            )
                        best, best_scores = try_candidate(candidate, best_scores, best, tol=0.001, min_gain=0.001)

        print(f"{vid:>4} {label:<10} {clock:>6}     {before[0]:.3f} / {best_scores[0]:.3f}"
              f"         {before[1]:.3f} / {best_scores[1]:.3f}   {len(model['partials']):>2}->{len(best['partials']):>2}",
              flush=True)
        models.append((vid, best))

    if set(vid for vid, _ in models) != references.keys() or len(models) != len(references):
        raise ValueError(f"{tag} model must contain all 16 voices exactly once")
    if not report_only:
        write_models(output, tag, models)


def load_tr626(stem):
    path = RES / "tr626" / f"{stem}.dtc"
    with wave.open(str(path), "rb") as w:
        if w.getnchannels() != 1 or w.getframerate() != 25000 or w.getsampwidth() != 1:
            raise ValueError(f"{stem}: unexpected TR-626 WAV format")
        code = np.frombuffer(w.readframes(w.getnframes()), dtype=np.uint8).astype(float)
    pcm = (code - 128.0) / 128.0
    if len(pcm) >= 8 and abs(pcm[0]) > 0.04:
        atk_len = min(max(4, int(25000 * 0.0005)), len(pcm) // 8)
        for i in range(atk_len):
            pcm[i] *= 0.5 * (1 - np.cos(np.pi * i / atk_len))
    return pcm


def quantize_tr626(x):
    code = np.clip(np.rint(np.asarray(x) * 128.0) + 128.0, 0.0, 255.0)
    return (code - 128.0) / 128.0


def load_tr505(stem):
    path = RES / "tr505" / f"{stem}.dtc"
    with wave.open(str(path), "rb") as w:
        if w.getnchannels() != 1 or w.getframerate() != 25000 or w.getsampwidth() != 1:
            raise ValueError(f"{stem}: unexpected TR-505 WAV format")
        code = np.frombuffer(w.readframes(w.getnframes()), dtype=np.uint8).astype(float)
    return (code - 128.0) / 128.0


def quantize_tr505(x):
    code = np.clip(np.rint(np.asarray(x) * 128.0) + 128.0, 0.0, 255.0)
    return (code - 128.0) / 128.0


def load_wav_at_rate(path, target_hz=25000):
    """Load an 8/16/24/32-bit mono/stereo WAV, remove DC, trim silence, resample to target_hz."""
    from math import gcd
    with wave.open(str(path), "rb") as w:
        ch = w.getnchannels()
        sw = w.getsampwidth()
        sr = w.getframerate()
        nf = w.getnframes()
        raw = w.readframes(nf)
    if sw == 1:
        x = (np.frombuffer(raw, dtype=np.uint8).astype(np.float64) - 128.0) / 128.0
    elif sw == 2:
        x = np.frombuffer(raw, dtype="<i2").astype(np.float64) / 32768.0
    elif sw == 3:
        b = np.frombuffer(raw, dtype=np.uint8).reshape(-1, 3)
        vals = (
            b[:, 0].astype(np.int32)
            | (b[:, 1].astype(np.int32) << 8)
            | (b[:, 2].astype(np.int32) << 16)
        )
        vals = np.where(vals >= 0x800000, vals - 0x1000000, vals)
        x = vals.astype(np.float64) / 8388608.0
    elif sw == 4:
        x = np.frombuffer(raw, dtype="<i4").astype(np.float64) / 2147483648.0
    else:
        raise ValueError(f"{path}: unsupported WAV sample width {sw}")
    if ch > 1:
        x = x.reshape(-1, ch).mean(axis=1)
    # Remove small DC offset recorded by some audio interfaces
    x = x - np.mean(x)
    # Trim leading near-silence while keeping attack transient intact
    loud = np.flatnonzero(np.abs(x) > 1e-3)
    if len(loud) > 0 and loud[0] > 2:
        x = x[max(0, loud[0] - 2):]
    # Trim trailing dead silence (< -66 dB) after the sound ends
    loud_end = np.flatnonzero(np.abs(x) > 5e-4)
    if len(loud_end) > 0:
        x = x[:min(len(x), loud_end[-1] + int(sr * 0.005))]
    if sr != target_hz:
        g = gcd(target_hz, sr)
        x = resample_poly(x, target_hz // g, sr // g)
    peak = float(np.max(np.abs(x))) if len(x) else 0.0
    if peak > 0.99:
        x = x * (0.98 / peak)
    return x


def decode_drumulator_mulaw(code):
    code = int(code) & 0xFF
    negative = code & 0x80 != 0
    chord = (code >> 4) & 7
    step = code & 15
    units = (((2 * step + 33) << chord) - 33)
    units = max(0, units)
    magnitude = units / 8031.0
    return -magnitude if negative else magnitude


_MULAW_CURVE = np.array([decode_drumulator_mulaw(code) for code in range(256)])
_MULAW_POSITIVE = _MULAW_CURVE[_MULAW_CURVE >= 0]
_MULAW_NEGATIVE = _MULAW_CURVE[_MULAW_CURVE < 0]


def quantize_drumulator_mulaw(x):
    x = np.asarray(x)
    out = np.empty_like(x)
    positive = x >= 0
    out[positive] = _MULAW_POSITIVE[np.abs(
        _MULAW_POSITIVE[:, None] - x[positive][None, :]
    ).argmin(axis=0)]
    out[~positive] = _MULAW_NEGATIVE[np.abs(
        _MULAW_NEGATIVE[:, None] - x[~positive][None, :]
    ).argmin(axis=0)]
    return out


def load_drumulator(folder, stem):
    data = (RES / "drumulator" / folder / f"{stem}.dtc").read_bytes()
    return np.array([decode_drumulator_mulaw(code) for code in data], dtype=float)


def drumulator_voices():
    """Read the six exact preset tables directly from DrumulatorHardware.kt."""
    source = (ROOT / "core/audio-dsp/src/main/kotlin/com/dedanche/sp404companion/core/audio/DrumulatorHardware.kt").read_text()
    preset_pattern = re.compile(
        r'Preset\(\s*VintageDrumGenre\.[A-Z0-9_]+,\s*"([^"]+)",\s*listOf\((.*?)\)\s*\)',
        re.S
    )
    voice_pattern = re.compile(
        r'Voice\(\s*(\d+),\s*"[^"]+",\s*"([^"]+\.dtc)",\s*(\d+),'
    )
    voices = []
    for folder, body in preset_pattern.findall(source):
        for vid, resource, family in voice_pattern.findall(body):
            voices.append((int(vid), folder, resource[:-4], int(family)))
    if len(voices) != 96:
        raise ValueError(f"Expected 96 Drumulator voices, found {len(voices)}")
    return voices


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("machine", choices=["dmx", "sp12", "drumtraks", "lm2", "drumulator", "tr626", "tr505", "tr707", "tr727", "ddd1", "hr16", "rx5", "rx5b", "rx5c"])
    parser.add_argument("--report", action="store_true", help="print fit scores only; do not write the model")
    parser.add_argument("--wav", type=Path, help="write reference/synth WAV pairs to this folder")
    parser.add_argument("--voice", type=int, help="fit only this preset id")
    parser.add_argument("--out", type=Path, help="write only the selected model to this path")
    parser.add_argument("--refine-model", type=Path, help="audit and refine an existing complete DMX, TR-626 or Drumulator model")
    parser.add_argument("--keep-voice", type=int, action="append", default=[],
                        help="leave a preset unchanged during --refine-model")
    parser.add_argument("--refine-noise", action="store_true", help="refine Drumulator noise bands and seeds")
    parser.add_argument("--deep-refine", action="store_true", help="deep per-band and temporal-window refinement for TR-707/TR-727")
    args = parser.parse_args()
    if args.refine_noise and (args.machine != "drumulator" or not args.refine_model):
        parser.error("--refine-noise requires --refine-model for Drumulator")
    if args.deep_refine and (args.machine not in ("tr707", "tr727") or not args.refine_model):
        parser.error("--deep-refine requires --refine-model for TR-707 or TR-727")

    if args.refine_model:
        if args.machine not in ("dmx", "tr626", "drumulator", "tr707", "tr727") or args.voice is not None or args.wav is not None:
            parser.error("--refine-model requires the complete DMX, TR-626, Drumulator, TR-707 or TR-727 model")
        if not args.report and args.out is None:
            parser.error("--refine-model requires --out or --report")
        if args.machine == "dmx":
            recalibrate_dmx(args.refine_model, args.out, args.report, args.keep_voice)
        elif args.machine == "drumulator":
            recalibrate_drumulator(args.refine_model, args.out, args.report, args.keep_voice, args.refine_noise)
        elif args.machine in ("tr707", "tr727"):
            recalibrate_tr707_727(args.machine, args.refine_model, args.out, args.report, args.keep_voice, deep_refine=args.deep_refine)
        else:
            recalibrate_tr626(args.refine_model, args.out, args.report, args.keep_voice)
        return

    models = []
    print(f"{'id':>4} {'voice':<10} {'clock':>6} {'part':>4} {'env dB':>7} {'spec dB':>7}")
    if args.machine == "dmx":
        for vid, stem, label, family, fixed_clock, max_partials in DMX_VOICES:
            if args.voice is not None and vid != args.voice:
                continue
            ref, rate = load_dmx(stem)
            clock = fixed_clock or rate
            quantize = companded_8bit
            ref = trim_leading_silence(ref, clock)
            base = analyse(ref, clock, max_partials, vid * 7919 + 1981, family)
            best = None
            for blend in NOISE_BLENDS:
                model = fit_noise(dict(base), ref, quantize, blend=blend)
                out = quantize(synth(model))
                env_err, lsd = scores(ref, out, clock)
                if best is None or env_err + lsd < best[0]:
                    best = (env_err + lsd, model, out, env_err, lsd)
            _, model, out, env_err, lsd = best
            model, out, env_err, lsd = refine_noise_seed(model, ref, quantize)
            print(f"{vid:>4} {label:<10} {clock:>6} {len(model['partials']):>4} {env_err:>7.2f} {lsd:>7.2f}")
            if args.wav:
                args.wav.mkdir(parents=True, exist_ok=True)
                with wave.open(str(args.wav / f"{vid}_{label.replace(' ', '_')}_ref.wav"), "wb") as w:
                    w.setnchannels(1); w.setsampwidth(2); w.setframerate(clock)
                    w.writeframes((np.clip(ref, -1, 1) * 32767).astype("<i2").tobytes())
                with wave.open(str(args.wav / f"{vid}_{label.replace(' ', '_')}_syn.wav"), "wb") as w:
                    w.setnchannels(1); w.setsampwidth(2); w.setframerate(clock)
                    w.writeframes((np.clip(out, -1, 1) * 32767).astype("<i2").tobytes())
            models.append((vid, model))
    elif args.machine == "lm2":
        for vid, stem, label, clock, family, recorded, max_partials in LM2_VOICES:
            if args.voice is not None and vid != args.voice:
                continue
            ref, rate = load_lm2(stem, recorded)
            if recorded:
                clock = rate or clock
            quantize = quantize_lm2_recorded if recorded else companded_8bit
            base = analyse(ref, clock, max_partials, vid * 7919 + 1981, family)
            best = None
            for blend in NOISE_BLENDS:
                model = fit_noise(dict(base), ref, quantize, blend=blend)
                out = quantize(synth(model))
                env_err, lsd = scores(ref, out, clock)
                if best is None or env_err + lsd < best[0]:
                    best = (env_err + lsd, model, out, env_err, lsd)
            _, model, out, env_err, lsd = best
            model, out, env_err, lsd = refine_noise_seed(
                model, ref, quantize, DRUMTRAKS_SEED_SEARCH_COUNT
            )
            print(f"{vid:>4} {label:<10} {clock:>6} {len(model['partials']):>4} {env_err:>7.2f} {lsd:>7.2f}")
            if args.wav:
                args.wav.mkdir(parents=True, exist_ok=True)
                with wave.open(str(args.wav / f"{vid}_{label.replace(' ', '_')}_ref.wav"), "wb") as w:
                    w.setnchannels(1); w.setsampwidth(2); w.setframerate(clock)
                    w.writeframes((np.clip(ref, -1, 1) * 32767).astype("<i2").tobytes())
                with wave.open(str(args.wav / f"{vid}_{label.replace(' ', '_')}_syn.wav"), "wb") as w:
                    w.setnchannels(1); w.setsampwidth(2); w.setframerate(clock)
                    w.writeframes((np.clip(out, -1, 1) * 32767).astype("<i2").tobytes())
            models.append((vid, model))
    elif args.machine == "drumulator":
        for vid, folder, stem, family in drumulator_voices():
            if args.voice is not None and vid != args.voice:
                continue
            ref = load_drumulator(folder, stem)
            clock = 26_042
            max_partials = {0: 12, 1: 16, 2: 12, 3: 16, 4: 12, 5: 16, 6: 12, 7: 12}[family]
            base = analyse(ref, clock, max_partials, vid * 7919 + 1981, family)
            best = None
            for blend in NOISE_BLENDS:
                model = fit_noise(dict(base), ref, quantize_drumulator_mulaw, blend=blend)
                out = quantize_drumulator_mulaw(synth(model))
                env_err, lsd = scores(ref, out, clock)
                if best is None or env_err + lsd < best[0]:
                    best = (env_err + lsd, model, out, env_err, lsd)
            _, model, out, env_err, lsd = best
            model, out, env_err, lsd = refine_noise_seed(
                model, ref, quantize_drumulator_mulaw, DRUMTRAKS_SEED_SEARCH_COUNT
            )
            print(f"{vid:>4} {folder+'/'+stem:<28} {clock:>6} {len(model['partials']):>4} {env_err:>7.2f} {lsd:>7.2f}")
            if args.wav:
                args.wav.mkdir(parents=True, exist_ok=True)
                with wave.open(str(args.wav / f"{vid}_{stem}_ref.wav"), "wb") as w:
                    w.setnchannels(1); w.setsampwidth(2); w.setframerate(clock)
                    w.writeframes((np.clip(ref, -1, 1) * 32767).astype("<i2").tobytes())
                with wave.open(str(args.wav / f"{vid}_{stem}_syn.wav"), "wb") as w:
                    w.setnchannels(1); w.setsampwidth(2); w.setframerate(clock)
                    w.writeframes((np.clip(out, -1, 1) * 32767).astype("<i2").tobytes())
            models.append((vid, model))
    elif args.machine == "sp12":
        for vid, label, bank, start, length, base_pitch, family, _mute, _decay, max_partials in SP12_VOICES:
            if args.voice is not None and vid != args.voice:
                continue
            ref = load_sp12(bank, start, length)
            clock = SP12_PLAYBACK_HZ
            base = analyse(ref, clock, max_partials, vid * 7919 + 1981, family)
            best = None
            for blend in NOISE_BLENDS:
                model = fit_noise(dict(base), ref, quantize_sp12_12bit, blend=blend)
                out = quantize_sp12_12bit(synth(model))
                env_err, lsd = scores(ref, out, clock)
                if best is None or env_err + lsd < best[0]:
                    best = (env_err + lsd, model, out, env_err, lsd)
            _, model, out, env_err, lsd = best
            model, out, env_err, lsd = refine_noise_seed(
                model, ref, quantize_sp12_12bit, SP12_SEED_SEARCH_COUNT
            )
            print(f"{vid:>4} {label:<10} {clock:>6} {len(model['partials']):>4} {env_err:>7.2f} {lsd:>7.2f}")
            if args.wav:
                args.wav.mkdir(parents=True, exist_ok=True)
                with wave.open(str(args.wav / f"{vid}_{label.replace(' ', '_')}_ref.wav"), "wb") as w:
                    w.setnchannels(1); w.setsampwidth(2); w.setframerate(clock)
                    w.writeframes((np.clip(ref, -1, 1) * 32767).astype("<i2").tobytes())
                with wave.open(str(args.wav / f"{vid}_{label.replace(' ', '_')}_syn.wav"), "wb") as w:
                    w.setnchannels(1); w.setsampwidth(2); w.setframerate(clock)
                    w.writeframes((np.clip(out, -1, 1) * 32767).astype("<i2").tobytes())
            models.append((vid, model))
    elif args.machine == "drumtraks":
        for vid, stem, label, clock, family, max_partials in DRUMTRAKS_VOICES:
            if args.voice is not None and vid != args.voice:
                continue
            ref = load_drumtraks(stem)
            base = analyse(ref, clock, max_partials, vid * 7919 + 1981, family)
            best = None
            for blend in NOISE_BLENDS:
                model = fit_noise(dict(base), ref, companded_8bit, blend=blend)
                out = companded_8bit(synth(model))
                env_err, lsd = scores(ref, out, clock)
                if best is None or env_err + lsd < best[0]:
                    best = (env_err + lsd, model, out, env_err, lsd)
            _, model, out, env_err, lsd = best
            model, out, env_err, lsd = refine_noise_seed(
                model, ref, companded_8bit, DRUMTRAKS_SEED_SEARCH_COUNT
            )
            print(f"{vid:>4} {label:<10} {clock:>6} {len(model['partials']):>4} {env_err:>7.2f} {lsd:>7.2f}")
            if args.wav:
                args.wav.mkdir(parents=True, exist_ok=True)
                with wave.open(str(args.wav / f"{vid}_{label.replace(' ', '_')}_ref.wav"), "wb") as w:
                    w.setnchannels(1); w.setsampwidth(2); w.setframerate(clock)
                    w.writeframes((np.clip(ref, -1, 1) * 32767).astype("<i2").tobytes())
                with wave.open(str(args.wav / f"{vid}_{label.replace(' ', '_')}_syn.wav"), "wb") as w:
                    w.setnchannels(1); w.setsampwidth(2); w.setframerate(clock)
                    w.writeframes((np.clip(out, -1, 1) * 32767).astype("<i2").tobytes())
            models.append((vid, model))
    elif args.machine == "tr505":
        for vid, stem, label, family, max_partials in TR505_VOICES:
            if args.voice is not None and vid != args.voice:
                continue
            ref = load_tr505(stem)
            clock = 25000
            base = analyse(ref, clock, max_partials, vid * 7919 + 1981, family)
            best = None
            for blend in NOISE_BLENDS:
                model = fit_noise(dict(base), ref, quantize_tr505, blend=blend)
                out = quantize_tr505(synth(model))
                env_err, lsd = scores(ref, out, clock)
                if best is None or env_err + lsd < best[0]:
                    best = (env_err + lsd, model, out, env_err, lsd)
            _, model, out, env_err, lsd = best
            model, out, env_err, lsd = refine_noise_seed(
                model, ref, quantize_tr505, DRUMTRAKS_SEED_SEARCH_COUNT
            )
            print(f"{vid:>4} {label:<10} {clock:>6} {len(model['partials']):>4} {env_err:>7.2f} {lsd:>7.2f}")
            if args.wav:
                args.wav.mkdir(parents=True, exist_ok=True)
                with wave.open(str(args.wav / f"{vid}_{label.replace(' ', '_')}_ref.wav"), "wb") as w:
                    w.setnchannels(1); w.setsampwidth(2); w.setframerate(clock)
                    w.writeframes((np.clip(ref, -1, 1) * 32767).astype("<i2").tobytes())
                with wave.open(str(args.wav / f"{vid}_{label.replace(' ', '_')}_syn.wav"), "wb") as w:
                    w.setnchannels(1); w.setsampwidth(2); w.setframerate(clock)
                    w.writeframes((np.clip(out, -1, 1) * 32767).astype("<i2").tobytes())
            models.append((vid, model))
    elif args.machine in ("tr707", "tr727", "ddd1", "hr16", "rx5", "rx5b", "rx5c"):
        voices = {"tr707": TR707_VOICES, "tr727": TR727_VOICES, "ddd1": DDD1_VOICES, "hr16": HR16_VOICES, "rx5": RX5_VOICES, "rx5b": RX5B_VOICES, "rx5c": RX5C_VOICES}[args.machine]
        subdir = "rx5" if args.machine in ("rx5b", "rx5c") else args.machine
        seed_base = {"tr707": 1985, "tr727": 1986, "ddd1": 1987, "hr16": 1988, "rx5": 1989, "rx5b": 1989, "rx5c": 1989}[args.machine]
        clock = 32000 if args.machine in ("ddd1", "hr16", "rx5", "rx5b", "rx5c") else 25000
        clean_dac = lambda x: x
        for vid, filename, label, family, max_partials in voices:
            if args.voice is not None and vid != args.voice:
                continue
            ref = load_wav_at_rate(RES / subdir / filename, clock)
            base = analyse(ref, clock, max_partials, (vid + 1) * 7919 + seed_base, family)
            best = None
            for blend in NOISE_BLENDS:
                model = fit_noise(dict(base), ref, clean_dac, blend=blend)
                out = clean_dac(synth(model))
                env_err, lsd = scores(ref, out, clock)
                if best is None or env_err + lsd < best[0]:
                    best = (env_err + lsd, model, out, env_err, lsd)
            _, model, out, env_err, lsd = best
            model, out, env_err, lsd = refine_noise_seed(
                model, ref, clean_dac, DRUMTRAKS_SEED_SEARCH_COUNT
            )
            dur_ms = len(ref) * 1000.0 / clock
            print(f"{vid:>4} {label:<10} {clock:>6} {len(model['partials']):>4} {env_err:>7.2f} {lsd:>7.2f} ({dur_ms:6.1f}ms)")
            models.append((vid, model))
    elif args.machine == "tr626":
        for vid, stem, label, family, max_partials in TR626_VOICES:
            if args.voice is not None and vid != args.voice:
                continue
            ref = load_tr626(stem)
            clock = 25000
            base = analyse(ref, clock, max_partials, vid * 7919 + 1981, family)
            best = None
            for blend in NOISE_BLENDS:
                model = fit_noise(dict(base), ref, quantize_tr626, blend=blend)
                out = quantize_tr626(synth(model))
                env_err, lsd = scores(ref, out, clock)
                if best is None or env_err + lsd < best[0]:
                    best = (env_err + lsd, model, out, env_err, lsd)
            _, model, out, env_err, lsd = best
            model, out, env_err, lsd = refine_noise_seed(
                model, ref, quantize_tr626, DRUMTRAKS_SEED_SEARCH_COUNT
            )
            print(f"{vid:>4} {label:<10} {clock:>6} {len(model['partials']):>4} {env_err:>7.2f} {lsd:>7.2f}")
            if args.wav:
                args.wav.mkdir(parents=True, exist_ok=True)
                with wave.open(str(args.wav / f"{vid}_{label.replace(' ', '_')}_ref.wav"), "wb") as w:
                    w.setnchannels(1); w.setsampwidth(2); w.setframerate(clock)
                    w.writeframes((np.clip(ref, -1, 1) * 32767).astype("<i2").tobytes())
                with wave.open(str(args.wav / f"{vid}_{label.replace(' ', '_')}_syn.wav"), "wb") as w:
                    w.setnchannels(1); w.setsampwidth(2); w.setframerate(clock)
                    w.writeframes((np.clip(out, -1, 1) * 32767).astype("<i2").tobytes())
            models.append((vid, model))
    if not args.report:
        name = {"dmx": "DMX", "sp12": "SP12", "drumtraks": "DRUMTRAKS", "lm2": "LM2", "drumulator": "DRUMULATOR", "tr626": "TR626", "tr505": "TR505", "tr707": "TR707", "tr727": "TR727", "ddd1": "DDD1", "hr16": "HR16", "rx5": "RX5", "rx5b": "RX5", "rx5c": "RX5"}[args.machine]
        filename = {"dmx": "dmx.osm", "sp12": "sp12.osm", "drumtraks": "drumtraks.osm", "lm2": "lm2.osm", "drumulator": "drumulator.osm", "tr626": "tr626.osm", "tr505": "tr505.osm", "tr707": "tr707.osm", "tr727": "tr727.osm", "ddd1": "ddd1.osm", "hr16": "hr16.osm", "rx5": "rx5.osm", "rx5b": "rx5b.osm", "rx5c": "rx5c.osm"}[args.machine]
        path = args.out or (RES / "synth" / filename)
        write_models(path, name, models)


if __name__ == "__main__":
    main()
