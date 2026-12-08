#!/usr/bin/env python3
"""Extract the Roland TR-626 ROM samples as unaltered WAV files."""

import argparse
import csv
import hashlib
import re
import wave
import zipfile
from dataclasses import dataclass
from pathlib import Path

ROM_SIZE = 0x40000
SAMPLE_RATE = 25_000


@dataclass(frozen=True)
class Sample:
    name: str
    offset: int
    length: int


SAMPLES = (
    Sample("Open High Conga", 0x0000, 0x2000),
    Sample("Low Tom 1", 0x2000, 0x2000),
    Sample("High Tom 1", 0x4000, 0x2000),
    Sample("Mid Tom 1", 0x6000, 0x2000),
    Sample("Hand Claps", 0x8000, 0x1000),
    Sample("Cowbell", 0x9000, 0x1000),
    Sample("Claves", 0xA000, 0x1000),
    Sample("Tambourine", 0xB000, 0x1000),
    Sample("Rimshot", 0xC000, 0x1000),
    Sample("Bass Drum 1", 0xD000, 0x1000),
    Sample("Open Hi-Hat", 0xE000, 0x2000),
    Sample("Crash Cymbal", 0x10000, 0x8000),
    Sample("Ride Cymbal", 0x18000, 0x4000),
    Sample("Snare Drum 1", 0x1C000, 0x2000),
    Sample("Snare Drum 2", 0x1E000, 0x2000),
    Sample("Low Conga", 0x20000, 0x2000),
    Sample("Low Tom 2", 0x22000, 0x2000),
    Sample("High Tom 2", 0x24000, 0x2000),
    Sample("Mid Tom 2", 0x26000, 0x2000),
    Sample("Mute High Conga", 0x28000, 0x1000),
    Sample("Low Agogo", 0x29000, 0x1000),
    Sample("Shaker", 0x2A000, 0x1000),
    Sample("High Agogo", 0x2B000, 0x1000),
    Sample("Snare Drum 3", 0x2C000, 0x1000),
    Sample("Bass Drum 2", 0x2D000, 0x1000),
    Sample("Closed Hi-Hat", 0x2E000, 0x2000),
    Sample("China Cymbal", 0x30000, 0x8000),
    Sample("Ride Cup", 0x38000, 0x4000),
    Sample("Low Timbale", 0x3C000, 0x2000),
    Sample("High Timbale", 0x3E000, 0x2000),
)


def _validate_rom(data: bytes) -> None:
    if len(data) != ROM_SIZE:
        raise ValueError(f"expected a {ROM_SIZE}-byte ROM, got {len(data)} bytes")


def _swap_address_lines(address: int) -> int:
    return (
        (address & ~0x140)
        | (((address >> 6) & 1) << 8)
        | (((address >> 8) & 1) << 6)
    )


def transform_raw_rom(raw: bytes) -> bytes:
    """Undo the TR-626 ROM address swap and sample-byte interleaving."""
    _validate_rom(raw)

    addressed = bytearray(
        raw[_swap_address_lines(address)] for address in range(ROM_SIZE)
    )

    plain = bytearray(addressed)
    for start in (0x8000, 0xA000, 0xC000, 0x28000, 0x2A000, 0x2C000):
        end = start + 0x2000
        plain[start:end] = (
            addressed[start:end:2] + addressed[start + 1 : end : 2]
        )

    for start, bank_count in (
        (0x10000, 4),
        (0x18000, 2),
        (0x30000, 4),
        (0x38000, 2),
    ):
        bank_size = 0x2000
        banks = tuple(
            memoryview(addressed)[
                start + bank * bank_size : start + (bank + 1) * bank_size
            ]
            for bank in range(bank_count)
        )
        for offset in range(bank_size):
            output_offset = start + offset * bank_count
            for bank, value in enumerate(banks):
                plain[output_offset + bank] = value[offset]

    return bytes(plain)


def _layout_from_name(name: str) -> str | None:
    lowered = name.casefold()
    if "unscrambled" in lowered or "plain" in lowered:
        return "plain"
    if "sound_rom.bin" in lowered or "raw" in lowered:
        return "raw"
    return None


def _zip_rom_members(path: Path) -> tuple[bytes | None, bytes | None]:
    with zipfile.ZipFile(path) as archive:
        members = {
            Path(member).name.casefold(): member
            for member in archive.namelist()
            if not member.endswith("/")
        }
        raw_name = members.get("tr-626_sound_rom.bin")
        plain_name = members.get("tr-626_sound_rom_unscrambled.bin")
        if raw_name is None and plain_name is None:
            raise ValueError("ZIP must contain a named TR-626 raw or unscrambled ROM")
        raw = archive.read(raw_name) if raw_name else None
        plain = archive.read(plain_name) if plain_name else None
    if raw is not None:
        _validate_rom(raw)
    if plain is not None:
        _validate_rom(plain)
    return raw, plain


def load_rom(path: Path, layout: str | None) -> tuple[bytes, str]:
    if zipfile.is_zipfile(path):
        raw, plain = _zip_rom_members(path)
        if raw is not None and plain is not None:
            transformed = transform_raw_rom(raw)
            if transformed != plain:
                raise ValueError("raw ROM transform does not match the ZIP's unscrambled ROM")
            if layout == "raw":
                return transformed, "verified raw"
            return plain, "verified plain"
        if raw is not None:
            if layout == "plain":
                raise ValueError("ZIP contains only a raw ROM, not a plain ROM")
            return transform_raw_rom(raw), "raw"
        if layout == "raw":
            raise ValueError("ZIP contains only a plain ROM, not a raw ROM")
        if plain is not None:
            return plain, "plain"
        raise ValueError("ZIP contains no supported TR-626 ROM")

    data = path.read_bytes()
    _validate_rom(data)
    detected_layout = layout or _layout_from_name(path.name)
    if detected_layout == "raw":
        return transform_raw_rom(data), "raw"
    if detected_layout == "plain":
        return data, "plain"
    raise ValueError("could not identify ROM layout; specify --layout raw or --layout plain")


def _slug(name: str) -> str:
    return re.sub(r"[^A-Za-z0-9]+", "_", name).strip("_")


def _write_wave(path: Path, pcm: bytes) -> None:
    with wave.open(str(path), "wb") as output:
        output.setnchannels(1)
        output.setsampwidth(1)
        output.setframerate(SAMPLE_RATE)
        output.writeframes(pcm)


def _validate_sample_map() -> None:
    expected_offset = 0
    for sample in SAMPLES:
        if sample.length <= 0 or sample.offset != expected_offset:
            raise ValueError(f"invalid or incomplete sample map at {sample.name}")
        expected_offset += sample.length
    if expected_offset != ROM_SIZE:
        raise ValueError("sample map does not cover the complete ROM")


def extract(rom: bytes, output_dir: Path, source_layout: str) -> None:
    _validate_rom(rom)
    _validate_sample_map()
    if output_dir.exists():
        raise ValueError(f"output directory already exists: {output_dir}")
    output_dir.mkdir(parents=True)

    manifest_path = output_dir / "manifest.csv"
    with manifest_path.open("w", newline="", encoding="utf-8") as manifest_file:
        fields = (
            "index",
            "name",
            "file",
            "rom_offset",
            "frames",
            "sample_rate_hz",
            "channels",
            "bits_per_sample",
            "source_layout",
            "rom_sha256",
            "sample_sha256",
        )
        writer = csv.DictWriter(manifest_file, fieldnames=fields)
        writer.writeheader()
        rom_hash = hashlib.sha256(rom).hexdigest()

        for index, sample in enumerate(SAMPLES, start=1):
            end = sample.offset + sample.length
            if end > ROM_SIZE:
                raise ValueError(f"sample exceeds ROM: {sample.name}")
            pcm = rom[sample.offset:end]
            filename = f"{index:02d}_{_slug(sample.name)}.wav"
            _write_wave(output_dir / filename, pcm)
            writer.writerow(
                {
                    "index": index,
                    "name": sample.name,
                    "file": filename,
                    "rom_offset": f"0x{sample.offset:05X}",
                    "frames": len(pcm),
                    "sample_rate_hz": SAMPLE_RATE,
                    "channels": 1,
                    "bits_per_sample": 8,
                    "source_layout": source_layout,
                    "rom_sha256": rom_hash,
                    "sample_sha256": hashlib.sha256(pcm).hexdigest(),
                }
            )


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Extract the 30 original TR-626 samples as mono 8-bit PCM WAVs."
    )
    parser.add_argument("input", type=Path, help="TR-626 .bin ROM or the supplied ZIP")
    parser.add_argument("output_dir", type=Path, help="new directory for WAVs and manifest")
    parser.add_argument(
        "--layout",
        choices=("raw", "plain"),
        help="layout of a single .bin input; ZIPs containing both ROMs are verified automatically",
    )
    args = parser.parse_args()

    try:
        rom, source_layout = load_rom(args.input, args.layout)
        extract(rom, args.output_dir, source_layout)
    except ValueError as error:
        parser.error(str(error))

    print(f"Extracted {len(SAMPLES)} samples to {args.output_dir}")


if __name__ == "__main__":
    main()
