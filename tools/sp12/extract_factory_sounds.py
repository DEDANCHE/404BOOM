#!/usr/bin/env python3
import argparse
import base64
import binascii
import hashlib
import json
import struct
import subprocess
import sys
import urllib.request
import wave
from pathlib import Path

SOURCE_URL = (
    "https://raw.githubusercontent.com/SirKrisBo/"
    "SP12-MIDI-Disk/main/docs/factory_sounds.js"
)
RATE = 26_042
SILENCE = 0x800


def crc32(data: bytes) -> int:
    return binascii.crc32(data) & 0xFFFFFFFF


def u16_complement(word: int) -> int:
    return (~word) & 0xFFFF


def decode_javascript(js: str) -> dict:
    node = r"""
const fs=require('fs');
const source=fs.readFileSync(0,'utf8');
eval(source + '\n;globalThis.__SP12_FACTORY_SOUNDS=SP12_FACTORY_SOUNDS;');
process.stdout.write(JSON.stringify(globalThis.__SP12_FACTORY_SOUNDS));
"""
    proc = subprocess.run(
        ["node", "-e", node],
        input=js.encode("utf-8"),
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
    )
    if proc.returncode != 0:
        raise RuntimeError(proc.stderr.decode("utf-8", "replace"))
    return json.loads(proc.stdout.decode("utf-8"))


def decode_factory(js: str) -> dict:
    raw = decode_javascript(js)
    if raw.get("format") != 1 or len(raw.get("banks", [])) != 2:
        raise RuntimeError("not a format 1 SP-12 factory sounds file")

    memories = [None, None]
    positions = [0, 0]
    entries = {}

    for bank in raw["banks"]:
        bank_number = bank["bank"]
        if bank_number not in (0, 1) or memories[bank_number] is not None:
            raise RuntimeError(f"invalid factory bank: {bank_number}")

        packed = base64.b64decode(bank["data"], validate=True)
        expected_packed = bank["positions"] * 3 // 2
        if len(packed) != expected_packed:
            raise RuntimeError(
                f"bank {bank_number}: {len(packed)} bytes for "
                f"{bank['positions']} positions"
            )
        if bank["positions"] & 1:
            raise RuntimeError(f"bank {bank_number}: odd position count")
        if crc32(packed) != bank["crc32"]:
            raise RuntimeError(f"bank {bank_number}: CRC-32 mismatch")

        memory = [SILENCE] * 65536
        for position in range(0, bank["positions"], 2):
            offset = 3 * (position >> 1)
            even = (packed[offset] << 4) | (packed[offset + 2] & 15)
            odd = (packed[offset + 1] << 4) | (packed[offset + 2] >> 4)
            memory[position] = even
            memory[position + 1] = odd

        memories[bank_number] = memory
        positions[bank_number] = bank["positions"]

        for directory_entry in bank["dir"]:
            sound_number = directory_entry[0]
            name_hex = directory_entry[1]
            descriptor_hex = directory_entry[2]

            name = bytes.fromhex(name_hex).decode("ascii", "replace").strip()
            descriptor = bytes.fromhex(descriptor_hex)
            if len(descriptor) != 10:
                raise RuntimeError(
                    f"directory entry {sound_number}: invalid descriptor"
                )
            if sound_number > 23:
                raise RuntimeError(
                    f"directory entry {sound_number}: outside SP-12 sound range"
                )
            if sound_number in entries:
                raise RuntimeError(f"duplicate sound number: {sound_number}")

            bank_for_sound = descriptor[1] & 7
            if bank_for_sound != bank_number:
                raise RuntimeError(
                    f"sound {sound_number}: descriptor bank mismatch"
                )
            start = descriptor[2] | (descriptor[3] << 8)
            length = u16_complement(
                descriptor[4] | (descriptor[5] << 8)
            )
            loop_start = descriptor[6] | (descriptor[7] << 8)
            loop_length = u16_complement(
                descriptor[8] | (descriptor[9] << 8)
            )
            if start + length > bank["positions"]:
                raise RuntimeError(
                    f"sound {sound_number}: region outside bank"
                )

            entries[sound_number] = {
                "n": sound_number,
                "name": name,
                "bank": bank_for_sound,
                "start": start,
                "len": length,
                "loopStart": loop_start,
                "loopLen": loop_length,
                "desc": descriptor_hex,
            }

    if set(entries) != set(range(24)):
        missing = sorted(set(range(24)) - set(entries))
        raise RuntimeError(f"missing factory sound entries: {missing}")

    return {
        "memories": memories,
        "positions": positions,
        "entries": entries,
    }


def played_samples(factory: dict, sound_number: int) -> list[int]:
    entry = factory["entries"][sound_number]
    memory = factory["memories"][entry["bank"]]
    start = entry["start"]
    length = entry["len"]
    output_length = max(0, length - 5)
    return [
        memory[((start + 5 + index) & 0xFFFF)]
        for index in range(output_length)
    ]


def write_wav(path: Path, values: list[int]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    pcm = bytearray()
    for value in values:
        sample = max(-32768, min(32767, (value - SILENCE) * 16))
        pcm.extend(struct.pack("<h", sample))
    with wave.open(str(path), "wb") as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(RATE)
        wav.writeframes(pcm)


PAD_NAMES = (
    "A1", "A2", "A3", "A4", "A5", "A6", "A7", "A8",
    "B1", "B2", "B3", "B4", "B5", "B6", "B7", "B8",
    "C1", "C2", "C3", "C4", "C5", "C6", "C7", "C8",
)

DRUM_VOICE = {
    0: "KICK",
    1: "KICK",
    2: "SNARE",
    3: "SNARE",
    4: "SNARE",
    5: "SNARE",
    6: "RIMSHOT",
    7: "COWBELL",
    8: "TOM",
    9: "TOM",
    10: "TOM",
    11: "TOM",
    12: "TOM",
    13: "TOM",
    14: "TOM",
    15: "TOM",
    16: "CLOSED_HAT",
    17: "CLOSED_HAT",
    18: "CLOSED_HAT",
    19: "CLAP",
    20: "CLAP",
    21: "CYMBAL",
    22: "CYMBAL",
    23: "CYMBAL",
}

FAMILY = {
    0: 0,
    1: 0,
    2: 1,
    3: 1,
    4: 1,
    5: 1,
    6: 7,
    7: 5,
    8: 2,
    9: 2,
    10: 2,
    11: 2,
    12: 2,
    13: 2,
    14: 2,
    15: 2,
    16: 3,
    17: 3,
    18: 3,
    19: 4,
    20: 4,
    21: 3,
    22: 3,
    23: 3,
}


def sha256(file: Path) -> str:
    return hashlib.sha256(file.read_bytes()).hexdigest()


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Extract the SP-12 factory WAVs into the app-private storage format."
    )
    parser.add_argument(
        "source",
        nargs="?",
        type=Path,
        help="Path to factory_sounds.js",
    )
    parser.add_argument(
        "--source",
        dest="source_option",
        type=Path,
        help="Path to factory_sounds.js",
    )
    parser.add_argument(
        "--download",
        action="store_true",
        help="Download factory_sounds.js before extracting",
    )
    parser.add_argument(
        "--output",
        type=Path,
        default=Path("sp12_private"),
    )
    args = parser.parse_args()

    source = args.source_option or args.source
    if args.download or source is None:
        print(f"Downloading {SOURCE_URL}", file=sys.stderr)
        with urllib.request.urlopen(SOURCE_URL) as response:
            js = response.read().decode("utf-8")
    else:
        js = source.read_text(encoding="utf-8")

    factory = decode_factory(js)
    args.output.mkdir(parents=True, exist_ok=True)

    voices = []
    for sound_number in range(24):
        entry = factory["entries"][sound_number]
        pad_name = PAD_NAMES[sound_number]
        file_name = f"{sound_number:02d}_{entry['name'].replace(' ', '_')}.wav"
        values = played_samples(factory, sound_number)
        write_wav(args.output / file_name, values)
        voices.append({
            "resource": file_name,
            "name": entry["name"],
            "padLabel": f"SP12 {pad_name}",
            "family": FAMILY[sound_number],
            "muteGroup": 0,
            "drumVoice": DRUM_VOICE[sound_number],
            "decayMs": 171.0,
            "sha256": sha256(args.output / file_name),
        })

    manifest = {
        "bank": "E-mu SP-12 Factory",
        "rate": RATE,
        "voices": voices,
    }
    (args.output / "manifest.json").write_text(
        json.dumps(manifest, indent=2, ensure_ascii=False),
        encoding="utf-8",
    )
    print(
        json.dumps(
            {
                "output": str(args.output),
                "sounds": len(voices),
                "manifest": str(args.output / "manifest.json"),
            },
            indent=2,
        )
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
