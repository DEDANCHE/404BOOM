#!/usr/bin/env python3
import argparse
import json
import math
import shutil
import struct
import sys
import tempfile
import wave
import zipfile
from pathlib import Path

DEFAULT_RATE = 26040
DEFAULT_SP12_ROMS = (
    "SP12LS12.bin",
    "SP12LS34.bin",
    "SP12MS1.bin",
    "SP12MS2.bin",
    "SP12MS3.bin",
    "SP12MS4.bin",
)


def safe_extract_zip(source: Path, dest: Path) -> list[Path]:
    files = []
    with zipfile.ZipFile(source) as archive:
        for member in archive.infolist():
            if member.is_dir():
                continue
            relative = Path(member.filename)
            if relative.is_absolute() or ".." in relative.parts:
                continue
            target = dest.joinpath(*relative.parts)
            target.parent.mkdir(parents=True, exist_ok=True)
            with archive.open(member) as src, target.open("wb") as dst:
                shutil.copyfileobj(src, dst)
            files.append(target)
    return files


def intel_hex(data: bytes) -> bytes | None:
    if b":" not in data:
        return None
    output = bytearray()
    saw_record = False
    for raw in data.splitlines():
        line = raw.strip()
        if not line:
            continue
        if line.startswith(b"@"):
            continue
        if not line.startswith(b":"):
            return None
        try:
            record = bytes.fromhex(line[1:].decode("ascii"))
        except (UnicodeDecodeError, ValueError):
            return None
        if len(record) < 5:
            return None
        count = record[0]
        address = int.from_bytes(record[1:3], "big")
        record_type = record[3]
        if len(record) != count + 5:
            return None
        checksum = sum(record) & 0xff
        if checksum != 0:
            return None
        if record_type == 0:
            if address > 0 and len(output) < address:
                output.extend(b"\0" * (address - len(output)))
            saw_record = True
            payload = record[4:-1]
            end = address + len(payload)
            if end > len(output):
                output.extend(b"\0" * (end - len(output)))
            output[address:end] = payload
        elif record_type == 1:
            break
    return bytes(output) if saw_record else None


def srec(data: bytes) -> bytes | None:
    if b"S" not in data:
        return None
    output = bytearray()
    saw_record = False
    for raw in data.splitlines():
        line = raw.strip()
        if not line.startswith(b"S"):
            continue
        try:
            record_type = chr(line[1])
            record = bytes.fromhex(line[2:].decode("ascii"))
        except (UnicodeDecodeError, ValueError):
            return None
        if len(record) < 3:
            return None
        checksum = sum(record) & 0xff
        if checksum != 0xff:
            return None
        count = record[0]
        if len(record) != count + 1:
            return None
        address_bytes = 2 if record_type in ("1", "5") else 4 if record_type in ("2", "8") else 3 if record_type in ("3", "7") else 0
        if address_bytes == 0:
            continue
        address = int.from_bytes(record[1:1 + address_bytes], "big")
        payload = record[1 + address_bytes:-1]
        end = address + len(payload)
        if record_type in ("1", "2", "3"):
            if address > len(output):
                output.extend(b"\0" * (address - len(output)))
            saw_record = True
            if end > len(output):
                output.extend(b"\0" * (end - len(output)))
            output[address:end] = payload
    return bytes(output) if saw_record else None


def decode_mux(data: bytes) -> bytes:
    try_decoders = (
        ("intel_hex", intel_hex(data)),
        ("srec", srec(data)),
    )
    for name, decoded in try_decoders:
        if decoded:
            return decoded
    return data


def mu_law_decode(value: int) -> int:
    value = (~value) & 0xff
    sign = -1 if value & 0x80 else 1
    exponent = (value >> 4) & 0x07
    mantissa = value & 0x0f
    magnitude = ((mantissa << 3) + 132) << exponent
    magnitude -= 132
    return sign * magnitude


def a_law_decode(value: int) -> int:
    value ^= 0x55
    sign = -1 if value & 0x80 else 1
    value &= 0x7f
    exponent = (value >> 4) & 0x07
    mantissa = value & 0x0f
    if exponent:
        magnitude = ((mantissa << 4) + 8) << (exponent - 1)
    else:
        magnitude = (mantissa << 1) + 1
    return sign * magnitude


def pcm16(values: list[int]) -> bytes:
    output = bytearray()
    for value in values:
        value = max(-32768, min(32767, value))
        output.extend(struct.pack("<h", value))
    return bytes(output)


def write_wav(path: Path, pcm: bytes, channels: int = 1, rate: int = DEFAULT_RATE) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with wave.open(str(path), "wb") as wav:
        wav.setnchannels(channels)
        wav.setsampwidth(2)
        wav.setframerate(rate)
        wav.writeframes(pcm)


def center_12_to_pcm16(value: int) -> int:
    value &= 0x0fff
    signed = value if value < 0x800 else value - 0x1000
    return signed * 32


def packed12_little(data: bytes) -> list[int]:
    values = []
    for index in range(0, len(data) - 2, 3):
        b0, b1, b2 = data[index:index + 3]
        values.append(center_12_to_pcm16(b0 | ((b1 & 0x0f) << 8)))
        values.append(center_12_to_pcm16((b1 >> 4) | (b2 << 4)))
    return values


def packed12_big(data: bytes) -> list[int]:
    values = []
    for index in range(0, len(data) - 2, 3):
        b0, b1, b2 = data[index:index + 3]
        values.append(center_12_to_pcm16((b0 << 4) | (b1 >> 4)))
        values.append(center_12_to_pcm16(((b1 & 0x0f) << 8) | b2))
    return values


def candidate_8_linear(data: bytes) -> list[int]:
    return [((value - 128) * 256) for value in data]


def candidate_8_ulaw(data: bytes) -> list[int]:
    return [mu_law_decode(value) for value in data]


def candidate_8_alaw(data: bytes) -> list[int]:
    return [a_law_decode(value) for value in data]


def candidate_16_right(data: bytes, byteorder: str) -> list[int]:
    if len(data) % 2:
        data = data[:-1]
    return [center_12_to_pcm16(int.from_bytes(data[index:index + 2], byteorder)) for index in range(0, len(data), 2)]


def candidate_16_left(data: bytes, byteorder: str) -> list[int]:
    if len(data) % 2:
        data = data[:-1]
    values = []
    for index in range(0, len(data), 2):
        word = int.from_bytes(data[index:index + 2], byteorder)
        values.append(center_12_to_pcm16(word >> 4))
    return values


def signal_quality(values: list[int]) -> float:
    if not values:
        return -1.0
    peak = max(abs(value) for value in values)
    if peak == 0:
        return -1.0
    rms = math.sqrt(sum((value / 32768.0) ** 2 for value in values) / len(values))
    nonzero = sum(1 for value in values if abs(value) > 32) / len(values)
    unique = len(set(values[::max(1, len(values) // 4096)]))
    return rms * 0.7 + nonzero * 0.2 + min(unique / 256.0, 1.0) * 0.1


def split_on_silence(pcm: bytes, rate: int, threshold: int = 96, silence_ms: int = 180) -> list[tuple[int, int]]:
    frame_count = len(pcm) // 2
    if frame_count == 0:
        return []
    silence_frames = max(1, rate * silence_ms // 1000)
    runs = []
    start = None
    for index in range(frame_count):
        value = struct.unpack_from("<h", pcm, index * 2)[0]
        silent = abs(value) <= threshold
        if silent:
            if start is None:
                start = index
        elif start is not None:
            if index - start >= silence_frames:
                runs.append((start, index))
            start = None
    segments = []
    cursor = 0
    for silence_start, silence_end in runs:
        if silence_start - cursor >= rate // 8:
            segments.append((cursor, silence_start))
        cursor = silence_end
    if frame_count - cursor >= rate // 8:
        segments.append((cursor, frame_count))
    if len(segments) <= 1:
        return [(0, frame_count)]
    return segments


def safe_name(path: Path) -> str:
    return "".join("_" if not (char.isalnum() or char in "._-") else char for char in path.name)


def scan_source(source: Path) -> list[Path]:
    if source.is_dir():
        return [path for path in source.rglob("*") if path.is_file()]
    if zipfile.is_zipfile(source):
        temporary = tempfile.TemporaryDirectory(prefix="sp12-rom-")
        root = Path(temporary.name)
        files = safe_extract_zip(source, root)
        temporary.cleanup()
        return []
    if source.is_file():
        return [source]
    return []


def process_source(source: Path, output: Path, rate: int) -> dict:
    if not source.exists():
        raise FileNotFoundError(source)
    if source.is_dir():
        source_files = [path for path in source.rglob("*") if path.is_file()]
    elif zipfile.is_zipfile(source):
        temporary = tempfile.TemporaryDirectory(prefix="sp12-rom-")
        root = Path(temporary.name)
        source_files = safe_extract_zip(source, root)
    elif source.is_file():
        source_files = [source]
    else:
        source_files = []

    output.mkdir(parents=True, exist_ok=True)
    manifest = {
        "source": str(source),
        "rate": rate,
        "files": [],
    }
    for source_file in source_files:
        suffix = source_file.suffix.lower()
        if suffix in (".wav", ".wave"):
            target = output / safe_name(source_file)
            shutil.copy2(source_file, target)
            manifest["files"].append({"input": str(source_file), "already_wav": str(target)})
            continue
        if suffix not in ("", ".bin", ".rom", ".raw", ".dat", ".hex", ".h86", ".s19", ".srec", ".s1", ".s2", ".s3"):
            continue
        raw = source_file.read_bytes()
        if len(raw) < 64:
            continue
        unique_bytes = len(set(raw))
        if len(raw) < 16 * 1024 or unique_bytes < 16:
            manifest["files"].append({
                "input": str(source_file),
                "bytes": len(raw),
                "unique_bytes": unique_bytes,
                "status": "REJECTED_SYNTHETIC_OR_INCOMPLETE",
            })
            continue
        data = decode_mux(raw)
        candidates = {
            "8bit_linear": candidate_8_linear(data),
            "8bit_mulaw": candidate_8_ulaw(data),
            "8bit_alaw": candidate_8_alaw(data),
            "16bit_12right_le": candidate_16_right(data, "little"),
            "16bit_12right_be": candidate_16_right(data, "big"),
            "16bit_12left_le": candidate_16_left(data, "little"),
            "16bit_12left_be": candidate_16_left(data, "big"),
        }
        if len(data) >= 3:
            candidates["12bit_packed_le"] = packed12_little(data)
            candidates["12bit_packed_be"] = packed12_big(data)

        ranked = sorted(
            ((signal_quality(values), name, values) for name, values in candidates.items()),
            key=lambda item: item[0],
            reverse=True,
        )
        file_record = {
            "input": str(source_file),
            "bytes": len(raw),
            "decoded_bytes": len(data),
            "decoding": "hex/srec" if len(data) != len(raw) else "raw",
            "candidates": [],
        }
        stem = safe_name(Path(source_file.stem))
        candidate_dir = output / stem
        for quality, name, values in ranked:
            if len(values) < 32:
                continue
            pcm = pcm16(values)
            wav_name = candidate_dir / f"{stem}_{name}.wav"
            write_wav(wav_name, pcm, rate=rate)
            file_record["candidates"].append({
                "name": name,
                "quality": round(quality, 6),
                "wav": str(wav_name),
            })
            segments = split_on_silence(pcm, rate)
            if len(segments) > 1:
                split_dir = candidate_dir / "segments"
                for segment_index, (start, end) in enumerate(segments, 1):
                    segment_pcm = pcm[start * 2:end * 2]
                    write_wav(split_dir / f"{stem}_{name}_seg_{segment_index:02d}.wav", segment_pcm, rate=rate)
        manifest["files"].append(file_record)
    if source.is_file() and zipfile.is_zipfile(source):
        temporary.cleanup()
    manifest_path = output / "manifest.json"
    manifest_path.write_text(json.dumps(manifest, indent=2, ensure_ascii=False), encoding="utf-8")
    return manifest


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Extract or decode E-mu SP-12 EPROM/ROM dumps into candidate WAV files."
    )
    parser.add_argument(
        "sources",
        nargs="*",
        type=Path,
        help="ROM files, ZIP, or directories (defaults to the six named SP12LS/MS files)",
    )
    parser.add_argument("-d", "--directory", type=Path, default=Path.cwd())
    parser.add_argument("-o", "--output", type=Path, default=Path("sp12_wavs"))
    parser.add_argument("-r", "--rate", type=int, default=DEFAULT_RATE)
    args = parser.parse_args()
    if args.rate not in range(8000, 100000):
        parser.error("Sample rate must be between 8000 and 99999 Hz")
    sources = list(args.sources)
    if not sources:
        sources = [args.directory / name for name in DEFAULT_SP12_ROMS]
        sources = [source for source in sources if source.exists()]
    if not sources:
        parser.error(
            "No SP-12 ROM files found. Provide them as arguments or copy "
            "SP12LS12.bin, SP12LS34.bin, SP12MS1.bin, SP12MS2.bin, "
            "SP12MS3.bin and SP12MS4.bin into " + str(args.directory)
        )
    combined = {
        "rate": args.rate,
        "sources": [str(source) for source in sources],
        "files": [],
    }
    try:
        for source in sources:
            manifest = process_source(source, args.output, args.rate)
            combined["files"].extend(manifest["files"])
    except Exception as error:
        print(f"ERROR: {error}", file=sys.stderr)
        return 1
    manifest_path = args.output / "manifest.json"
    args.output.mkdir(parents=True, exist_ok=True)
    manifest_path.write_text(json.dumps(combined, indent=2, ensure_ascii=False), encoding="utf-8")
    print(json.dumps(combined, indent=2, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
