#!/usr/bin/env python3
"""Download, verify, and extract the CC0 archives in sub808-reference-map.json."""
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import re
import shutil
import sys
import tempfile
import urllib.request
import zipfile


ALLOWED_ROOTS = {"808s", "bass", "log drums"}
SAFE_KEY = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._-]*$")
GENERATION_MARKER = ".manifest.sha256"


def digest(path):
    checksum = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            checksum.update(chunk)
    return checksum.hexdigest()


def verify_member(name):
    path = PurePosixPath(name)
    if path.is_absolute() or ".." in path.parts or "\\" in name or any(":" in part for part in path.parts):
        raise ValueError(f"unsafe archive path: {name}")
    return path


def manifest_digest(path):
    checksum = hashlib.sha256()
    checksum.update(path.read_bytes())
    return checksum.hexdigest()


def private_directory(path):
    if path.is_symlink():
        raise ValueError(f"refusing symlinked directory: {path}")
    if path.exists():
        if not path.is_dir():
            raise ValueError(f"expected directory: {path}")
        if hasattr(os, "getuid") and path.stat().st_uid != os.getuid():
            raise PermissionError(f"directory is not owned by the current user: {path}")
    else:
        path.mkdir(parents=True, mode=0o700)
    if hasattr(os, "getuid"):
        os.chmod(path, 0o700)
    return path


def relevant(path):
    lower_name = path.name.lower()
    return (
        bool(path.parts)
        and path.parts[0].lower() in ALLOWED_ROOTS
        or lower_name.startswith("license")
    )


def fetch_archive(key, source, destination):
    if not SAFE_KEY.fullmatch(key) or key in {".", ".."}:
        raise ValueError(f"unsafe manifest archive key: {key!r}")
    archive = destination / "_archives" / f"{key}.zip"
    private_directory(archive.parent)
    if not archive.exists() or digest(archive) != source["sha256"]:
        url = source["url"]
        if not url.startswith("https://"):
            raise ValueError(f"refusing non-HTTPS URL for {key}: {url}")
        print(f"Downloading {key}...")
        descriptor, temporary_name = tempfile.mkstemp(prefix=f".{key}.", suffix=".part", dir=archive.parent)
        temporary = Path(temporary_name)
        max_download_bytes = 512 * 1024 * 1024
        downloaded = 0
        try:
            with os.fdopen(descriptor, "wb") as output, urllib.request.urlopen(url, timeout=60) as response:
                while True:
                    chunk = response.read(1024 * 1024)
                    if not chunk:
                        break
                    downloaded += len(chunk)
                    if downloaded > max_download_bytes:
                        raise ValueError(f"download exceeds {max_download_bytes} byte limit for {key}")
                    output.write(chunk)
            actual = digest(temporary)
            if actual != source["sha256"]:
                raise ValueError(f"SHA-256 mismatch for {key}: {actual}")
            os.replace(temporary, archive)
        finally:
            temporary.unlink(missing_ok=True)

    target = destination / key
    staging = destination / f".{key}.extracting"
    if staging.is_symlink():
        staging.unlink()
    elif staging.exists():
        shutil.rmtree(staging)
    staging.mkdir(parents=True)
    max_members = 20_000
    max_extracted_bytes = 2 * 1024 * 1024 * 1024
    extracted_bytes = 0
    with zipfile.ZipFile(archive) as bundle:
        members = bundle.infolist()
        if len(members) > max_members:
            raise ValueError(f"archive exceeds {max_members} member limit: {key}")
        for member in members:
            path = verify_member(member.filename)
            if member.is_dir() or not relevant(path):
                continue
            extracted_bytes += member.file_size
            if extracted_bytes > max_extracted_bytes:
                raise ValueError(f"extracted archive exceeds {max_extracted_bytes} byte limit: {key}")
            output = staging.joinpath(*path.parts)
            if not output.resolve().is_relative_to(staging.resolve()):
                raise ValueError(f"archive path escapes staging directory: {member.filename}")
            output.parent.mkdir(parents=True, exist_ok=True)
            with bundle.open(member) as source_stream, output.open("wb") as output_stream:
                shutil.copyfileobj(source_stream, output_stream)
    if target.is_symlink():
        target.unlink()
    elif target.exists():
        shutil.rmtree(target)
    staging.replace(target)
    print(f"{key}: verified {source['sha256']}")


def main(destination, manifest_path):
    private_directory(destination)
    marker = destination / GENERATION_MARKER
    if marker.is_symlink() or marker.exists():
        marker.unlink()
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    for key, source in manifest["archives"].items():
        fetch_archive(key, source, destination)
    descriptor, marker_name = tempfile.mkstemp(prefix=".manifest.", suffix=".tmp", dir=destination)
    temporary = Path(marker_name)
    try:
        with os.fdopen(descriptor, "w", encoding="ascii") as output:
            output.write(manifest_digest(manifest_path) + "\n")
        os.replace(temporary, marker)
    finally:
        temporary.unlink(missing_ok=True)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit(
            "Usage: fetch_sub808_references.py OUTPUT_DIR docs/sub808-reference-map.json"
        )
    main(Path(sys.argv[1]), Path(sys.argv[2]))
