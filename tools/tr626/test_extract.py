import tempfile
import unittest
import wave
import zipfile
from pathlib import Path

from extract import (
    ROM_SIZE,
    SAMPLES,
    _validate_sample_map,
    _write_wave,
    load_rom,
    transform_raw_rom,
)


class Tr626ExtractTests(unittest.TestCase):
    def test_raw_transform_swaps_address_lines_and_deinterleaves_samples(self):
        raw = bytes(
            ((address & 0xFF) ^ (address >> 8)) & 0xFF
            for address in range(ROM_SIZE)
        )
        plain = transform_raw_rom(raw)

        self.assertEqual(plain[0x0040], raw[0x0100])
        self.assertEqual(plain[0x0100], raw[0x0040])
        self.assertEqual(plain[0x8001], raw[0x8002])
        self.assertEqual(plain[0x9000], raw[0x8001])
        self.assertEqual(plain[0x10001], raw[0x12000])
        self.assertEqual(plain[0x10004], raw[0x10001])

    def test_zip_roms_are_checked_against_each_other(self):
        raw = bytes(
            ((address & 0xFF) ^ (address >> 8)) & 0xFF
            for address in range(ROM_SIZE)
        )
        plain = transform_raw_rom(raw)

        with tempfile.TemporaryDirectory() as temp_dir:
            path = Path(temp_dir) / "roms.zip"
            with zipfile.ZipFile(path, "w") as archive:
                archive.writestr("TR-626_Sound_Rom.bin", raw)
                archive.writestr("TR-626_Sound_Rom_UnScrambled.bin", plain)

            loaded, layout = load_rom(path, None)

        self.assertEqual(loaded, plain)
        self.assertEqual(layout, "verified plain")

    def test_wave_preserves_unsigned_pcm_bytes_and_format(self):
        pcm = bytes((0x00, 0x80, 0xFF))
        with tempfile.TemporaryDirectory() as temp_dir:
            path = Path(temp_dir) / "sample.wav"
            _write_wave(path, pcm)

            with wave.open(str(path), "rb") as source:
                self.assertEqual(source.getparams().nchannels, 1)
                self.assertEqual(source.getparams().sampwidth, 1)
                self.assertEqual(source.getparams().framerate, 25_000)
                self.assertEqual(source.getnframes(), len(pcm))
                self.assertEqual(source.readframes(len(pcm)), pcm)

    def test_map_contains_30_samples_within_rom_bounds(self):
        self.assertEqual(len(SAMPLES), 30)
        _validate_sample_map()


if __name__ == "__main__":
    unittest.main()
