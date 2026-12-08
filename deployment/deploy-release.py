#!/usr/bin/env python3
"""Install a checked CodeItda artifact and restore the prior release on failure."""
import argparse
import fcntl
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import re
import shutil
import stat
import subprocess
import tempfile
import time
import urllib.request
import zipfile

ROOT = Path("/opt/codeitda")
PUBLIC_URL = "https://codeitda.duckdns.org"
MAX_ARCHIVE = 256 * 1024 * 1024
MAX_UNPACKED = 512 * 1024 * 1024
REQUIRED = {"REVISION", "backend.jar", "frontend/index.html", "frontend/sw.js", "database/mycode.sql"}


def sha256(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def verify_payload(directory, revision):
    manifest = {}
    for line in (directory / "SHA256SUMS.txt").read_text(encoding="utf-8-sig").splitlines():
        expected, separator, name = line.partition("  ")
        if not separator or not re.fullmatch(r"[0-9a-f]{64}", expected) or name in manifest:
            raise ValueError("Invalid SHA256SUMS entry")
        manifest[name] = expected
    actual = {
        path.relative_to(directory).as_posix(): sha256(path)
        for path in directory.rglob("*")
        if path.is_file() and path != directory / "SHA256SUMS.txt"
    }
    if actual != manifest or not REQUIRED <= actual.keys():
        raise ValueError("Artifact file manifest or checksum mismatch")
    if (directory / "REVISION").read_text(encoding="utf-8").strip() != revision:
        raise ValueError("Artifact revision mismatch")
    return manifest


def extract(archive, directory, digest):
    if archive.stat().st_size > MAX_ARCHIVE or sha256(archive) != digest:
        raise ValueError("Artifact size or checksum mismatch")
    with zipfile.ZipFile(archive) as package:
        members = package.infolist()
        if len(members) > 500 or sum(entry.file_size for entry in members) > MAX_UNPACKED:
            raise ValueError("Artifact exceeds extraction limits")
        seen = set()
        for entry in members:
            normalized = entry.filename.replace("\\", "/")
            relative = PurePosixPath(normalized)
            if (not relative.parts or relative.is_absolute() or ".." in relative.parts
                    or ":" in normalized or relative in seen or stat.S_ISLNK(entry.external_attr >> 16)):
                raise ValueError("Unsafe or duplicate artifact path")
            seen.add(relative)
            target = directory.joinpath(*relative.parts)
            if normalized.endswith("/"):
                target.mkdir(parents=True, exist_ok=True)
                continue
            target.parent.mkdir(parents=True, exist_ok=True)
            with package.open(entry) as source, target.open("xb") as destination:
                shutil.copyfileobj(source, destination)


def database_files(release):
    return {
        path.relative_to(release).as_posix(): path.read_bytes().replace(b"\r\n", b"\n")
        for path in (release / "database").rglob("*.sql")
    }


def atomic_link(root, target):
    with tempfile.TemporaryDirectory(prefix=".cutover-", dir=root) as directory:
        pending = Path(directory) / "current"
        pending.symlink_to(target, target_is_directory=True)
        os.replace(pending, root / "current")


def fetch(url):
    with urllib.request.urlopen(url, timeout=5) as response:
        return response.read()


def check_health(release):
    deadline = time.monotonic() + 75
    for attempt in range(18):
        try:
            for origin in ("http://127.0.0.1:8080", PUBLIC_URL):
                if json.loads(fetch(origin + "/api/v1/health")).get("status") != "UP":
                    raise ValueError("Health status is not UP")
            if fetch(PUBLIC_URL + "/") != (release / "frontend/index.html").read_bytes():
                raise ValueError("Public index does not match the expected release")
            return
        except (OSError, ValueError):
            if attempt == 17 or time.monotonic() >= deadline:
                break
            time.sleep(2)
    raise RuntimeError("Failed backend health or public HTTPS release check")


def restart():
    subprocess.run(["systemctl", "restart", "codeitda"], check=True, timeout=85)


def deploy(root, archive, revision, digest, *, restart_service=restart, health=check_health):
    release_dir = root / "releases"
    current = root / "current"
    previous = current.resolve(strict=True)
    if not current.is_symlink() or previous.parent != release_dir.resolve():
        raise ValueError("Unexpected current release link")

    with tempfile.TemporaryDirectory(prefix=".stage-", dir=release_dir) as staging:
        payload = Path(staging) / "payload"
        payload.mkdir()
        extract(archive, payload, digest)
        verified = verify_payload(payload, revision)
        old_sql = database_files(previous)
        if not old_sql or old_sql != database_files(payload):
            raise ValueError("Database SQL changed; use the approved backup and migration procedure")

        if (previous / "REVISION").read_text(encoding="utf-8").strip() == revision:
            health(previous)
            print(f"Already active and healthy: {revision}", flush=True)
            return

        target = release_dir / f"{revision}-{digest[:12]}"
        if target.exists():
            if target.is_symlink() or verify_payload(target, revision) != verified:
                raise ValueError("Existing release directory differs from artifact")
        else:
            for path in payload.rglob("*"):
                path.chmod(0o755 if path.is_dir() else 0o644)
            payload.chmod(0o755)
            payload.rename(target)

        print(f"Activating {revision}; previous release: {previous.name}", flush=True)
        atomic_link(root, target)
        try:
            restart_service()
            health(target)
        except (Exception, KeyboardInterrupt):
            atomic_link(root, previous)
            print("Candidate failed; restored previous link, restarting prior release", flush=True)
            restart_service()
            health(previous)
            print(f"Rollback healthy: {previous.name}", flush=True)
            raise
        print(f"Release healthy: {revision}", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("revision")
    parser.add_argument("sha256")
    args = parser.parse_args()
    if not re.fullmatch(r"[0-9a-f]{40}", args.revision) or not re.fullmatch(r"[0-9a-f]{64}", args.sha256):
        parser.error("Expected a 40-digit revision and a 64-digit SHA-256 digest")
    with Path("/run/lock/codeitda-deploy.lock").open("a") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        deploy(ROOT, args.archive, args.revision, args.sha256)


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, RuntimeError, subprocess.SubprocessError) as error:
        raise SystemExit(f"CodeItda deployment failed: {error}") from error
