import struct
import tempfile
import wave
from pathlib import Path

from eprom_to_wav import *


def read_wav(path: Path):
    with wave.open(str(path), "rb") as wav:
        return wav.getnframes(), wav.getframerate(), wav.readframes(wav.getnframes())


def test_mu_law_round_trip_shape():
    values = [mu_law_decode(0), mu_law_decode(255), mu_law_decode(128)]
    assert values[0] != values[1]
    assert abs(values[2]) > 30000


def test_packed12_little():
    data = bytes((0x34, 0xAC, 0x12))
    values = packed12_little(data)
    assert len(values) == 2
    assert all(-32768 <= value <= 32767 for value in values)


def test_write_wav():
    with tempfile.TemporaryDirectory() as directory:
        path = Path(directory) / "tone.wav"
        pcm = pcm16([0, 1000, -1000, 0])
        write_wav(path, pcm, rate=26040)
        frames, rate, payload = read_wav(path)
        assert frames == 4
        assert rate == 26040
        assert len(payload) == 8


def test_synthetic_dump_is_rejected():
    from pathlib import Path
    with tempfile.TemporaryDirectory() as directory:
        root = Path(directory)
        raw = root / "SP12MS1.bin"
        raw.write_bytes(bytes([128]) * 4096)
        manifest = process_source(raw, root / "out", 26040)
        assert manifest["files"][0]["status"] == "REJECTED_SYNTHETIC_OR_INCOMPLETE"
