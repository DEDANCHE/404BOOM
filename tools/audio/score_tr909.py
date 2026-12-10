"""Score the fixed TR-909 kit using the same four criteria as score_tr808.py.

Generate the render directory with RenderVaAudit.java and TR909_FACTORY.
Usage: python tools/audio/score_tr909.py renders references --set baker
Use --set jones for the independent recordings. That set covers 15 pads,
including two rimshot levels compared with one recording. Its four bass drums
all ring for about 136 ms to 90% energy, so the short kick has no counterpart.
"""

from score_tr808 import main


VOICES = (
    "Long Bass Drum", "Short Bass Drum", "Bass Drum", "Snare Drum", "Closed Hat",
    "Tight Closed Hat", "Open Hat", "Rim Shot", "Hand Clap", "Low Tom", "High Tom",
    "Ride", "Soft Snare", "Mid Tom", "Soft Rim Shot", "Crash",
)
BAKER = (
    "BT3A0DA", "BT3AAD0", "BT3A0D7", "ST3T3S7", "HHCD4", "HHCD0", "HHOD4",
    "RIM127", "HANDCLP1", "LT3D7", "HT3D7", "RIDED4", "ST3T3S3", "MT3D7",
    "RIM63", "CSHD4",
)
JONES = tuple(
    None if name is None else "TR909 " + name for name in (
        "KICK 3", None, "KICK 1", "SNARE 2", "HAT 2", "HAT 1", "HAT O 2",
        "RIM", "CLAP", "TOM LO 2", "TOM HI 2", "RIDE", "SNARE 3", "TOM MID 2",
        "RIM", "CRASH 2",
    )
)
PITCH_BANDS = (
    (35, 85), (35, 85), (35, 85), (100, 275), None, None, None, (160, 300),
    None, (55, 116), (85, 220), None, (100, 275), (65, 165), (160, 300), None,
)


if __name__ == "__main__":
    main(VOICES, PITCH_BANDS, {"baker": BAKER, "jones": JONES}, __doc__)
