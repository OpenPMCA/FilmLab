#!/usr/bin/env python3
"""Builds build/filmlab-<version>.apk: javac, d8, aapt2, zipalign, apksigner (v1 only, as the camera needs).

Android tools come from ANDROID_BUILD_TOOLS and ANDROID_PLATFORM_JAR, or else from the toolchain the
Open-PMCA-Tweak-Framework checkout next to this one has bootstrapped. JAVA_HOME should be a JDK 17.
"""
import hashlib
import os
import re
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent
TOOLCHAIN = ROOT.parent / "Open-PMCA-Tweak-Framework" / ".local" / "android"
BUILD_TOOLS = Path(os.environ.get("ANDROID_BUILD_TOOLS", TOOLCHAIN / "build-tools-35.0.0" / "android-15"))
PLATFORM = Path(os.environ.get("ANDROID_PLATFORM_JAR", TOOLCHAIN / "platform" / "android-api10.jar"))


def jdk():
    home = os.environ.get("JAVA_HOME")
    if not home and Path("/usr/libexec/java_home").exists():
        home = subprocess.check_output(["/usr/libexec/java_home", "-v", "17"], text=True).strip()
    return Path(home) / "bin" if home else Path(shutil.which("javac")).parent


def run(*command):
    env = dict(os.environ, JAVA_HOME=str(jdk().parent), PATH=f"{jdk()}{os.pathsep}{os.environ['PATH']}")
    subprocess.run([str(part) for part in command], check=True, env=env, cwd=ROOT)


def main():
    for needed in (BUILD_TOOLS / "d8", BUILD_TOOLS / "aapt2", PLATFORM):
        if not needed.exists():
            sys.exit(f"missing {needed}")
    manifest = ROOT / "src/main/AndroidManifest.xml"
    version = re.search(r'versionName="([^"]+)"', manifest.read_text()).group(1)
    out = ROOT / "build/apk"
    shutil.rmtree(out, ignore_errors=True)
    (out / "classes").mkdir(parents=True)
    (out / "dex").mkdir()

    # the API 10 platform as bootclasspath, so a newer Android call fails here and not on the camera
    run(jdk() / "javac", "-source", "7", "-target", "7", "-Xlint:-options", "-proc:none",
        "-bootclasspath", PLATFORM, "-d", out / "classes", *sorted((ROOT / "src/main/java").rglob("*.java")))
    run(BUILD_TOOLS / "d8", "--release", "--min-api", "10", "--lib", PLATFORM, "--output", out / "dex",
        *sorted((out / "classes").rglob("*.class")))
    run(BUILD_TOOLS / "aapt2", "compile", "--dir", ROOT / "src/main/res", "-o", out / "res.zip")
    run(BUILD_TOOLS / "aapt2", "link", "-I", PLATFORM, "--manifest", manifest, "-o", out / "unaligned.apk",
        out / "res.zip")
    with zipfile.ZipFile(out / "unaligned.apk", "a", zipfile.ZIP_DEFLATED) as apk:
        apk.write(out / "dex/classes.dex", "classes.dex")
    run(BUILD_TOOLS / "zipalign", "-f", "4", out / "unaligned.apk", out / "aligned.apk")

    key = ROOT / ".local/filmlab-debug.jks"  # kept: an APK signed with another key cannot update an install
    if not key.exists():
        key.parent.mkdir(mode=0o700, exist_ok=True)
        run(jdk() / "keytool", "-genkeypair", "-storetype", "JKS", "-keyalg", "RSA", "-keysize", "2048",
            "-validity", "10000", "-alias", "filmlab", "-keystore", key, "-storepass", "android",
            "-keypass", "android", "-dname", "CN=FilmLab Development")
    apk = ROOT / "build" / f"filmlab-{version}.apk"
    run(BUILD_TOOLS / "apksigner", "sign", "--ks", key, "--ks-pass", "pass:android", "--min-sdk-version", "10",
        "--v1-signing-enabled", "true", "--v2-signing-enabled", "false", "--v3-signing-enabled", "false",
        "--v4-signing-enabled", "false", "--out", apk, out / "aligned.apk")
    run(BUILD_TOOLS / "apksigner", "verify", "--min-sdk-version", "10", apk)
    digest = hashlib.sha256(apk.read_bytes()).hexdigest()
    (ROOT / "build/SHA256SUMS").write_text(f"{digest}  {apk.name}\n")
    print(f"{apk}  {apk.stat().st_size} bytes")


if __name__ == "__main__":
    main()
