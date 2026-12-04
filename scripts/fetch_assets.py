#!/usr/bin/env python3
"""
Downloads everything the APK needs that is too big to keep in git:

  * sherpa-onnx native libraries (arm64-v8a + armeabi-v7a only)
  * Kitten TTS Micro v0.8 (8 voices) -> bundled in the APK
  * Supertonic 3 (10 voices)         -> zipped into dist/voices/supertonic.zip for in-app download
  * an English-only espeak-ng data folder (pronunciation rules used by Kitten)
  * the Tesseract English OCR model

Usage:  pip install sherpa-onnx==1.13.8 numpy
        python scripts/fetch_assets.py [--verify]
"""
import argparse
import shutil
import sys
import tarfile
import tempfile
import urllib.request
import zipfile
from pathlib import Path

SHERPA_VERSION = "1.13.8"
BASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download"
ABIS = ["arm64-v8a", "armeabi-v7a"]
LIBS = ["libsherpa-onnx-jni.so", "libonnxruntime.so"]

KITTEN = "kitten-micro-en-v0_8"
SUPERTONIC = "sherpa-onnx-supertonic-3-tts-int8-2026-05-11"
SUPERTONIC_FILES = ["duration_predictor.int8.onnx", "text_encoder.int8.onnx", "vector_estimator.int8.onnx",
                    "vocoder.int8.onnx", "tts.json", "unicode_indexer.bin", "voice.bin", "LICENSE"]
ESPEAK_KEEP = ["intonations", "lang", "voices", "phondata", "phondata-manifest", "phonindex", "phontab", "en_dict"]

TESSDATA = "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main"
OCR_LANGS = ["eng"]

ROOT = Path(__file__).resolve().parent.parent
MAIN = ROOT / "app" / "src" / "main"
ASSETS = MAIN / "assets"
DIST = ROOT / "dist" / "voices"


def download(url: str, dest: Path):
    print(f"  downloading {url.split('/')[-1]} ...", flush=True)
    urllib.request.urlretrieve(url, dest)


def fetch_tar(name: str, tmp: Path, release: str = "tts-models") -> Path:
    arc = tmp / f"{name}.tar.bz2"
    download(f"{BASE}/{release}/{name}.tar.bz2", arc)
    with tarfile.open(arc, "r:bz2") as t:
        try:
            t.extractall(tmp, filter="data")
        except TypeError:  # older Python
            t.extractall(tmp)
    arc.unlink()
    return tmp / name


def fetch_libs(tmp: Path):
    print("== native libraries")
    arc = tmp / "android.tar.bz2"
    download(f"{BASE}/v{SHERPA_VERSION}/sherpa-onnx-v{SHERPA_VERSION}-android.tar.bz2", arc)
    out = tmp / "android"
    with tarfile.open(arc, "r:bz2") as t:
        t.extractall(out)
    for abi in ABIS:
        dest = MAIN / "jniLibs" / abi
        shutil.rmtree(dest, ignore_errors=True)
        dest.mkdir(parents=True)
        for lib in LIBS:
            src = next(out.rglob(f"{abi}/{lib}"))
            shutil.copy2(src, dest / lib)
            print(f"  {abi}/{lib}  {src.stat().st_size / 1e6:.1f} MB")


def fetch_espeak(tmp: Path):
    print("== pronunciation data (espeak-ng, English only)")
    src = fetch_tar("espeak-ng-data", tmp)
    dest = ASSETS / "espeak-ng-data"
    shutil.rmtree(dest, ignore_errors=True)
    dest.mkdir(parents=True)
    for name in ESPEAK_KEEP:
        s = src / name
        (shutil.copytree if s.is_dir() else shutil.copy2)(s, dest / name)
    print(f"  {sum(f.stat().st_size for f in dest.rglob('*') if f.is_file()) / 1e6:.1f} MB")


def fetch_kitten(tmp: Path):
    print("== Kitten voices (bundled)")
    src = fetch_tar(KITTEN, tmp)
    dest = ASSETS / "voices" / "kitten"
    shutil.rmtree(dest, ignore_errors=True)
    dest.mkdir(parents=True)
    onnx = next(p for p in src.glob("*.onnx"))
    shutil.copy2(onnx, dest / "model.onnx")
    for f in ["voices.bin", "tokens.txt", "LICENSE"]:
        if (src / f).exists():
            shutil.copy2(src / f, dest / f)
    print(f"  {sum(f.stat().st_size for f in dest.iterdir()) / 1e6:.1f} MB")


def fetch_supertonic(tmp: Path):
    print("== Supertonic voices (download pack)")
    src = fetch_tar(SUPERTONIC, tmp)
    DIST.mkdir(parents=True, exist_ok=True)
    out = DIST / "supertonic.zip"
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as z:
        for f in SUPERTONIC_FILES:
            if (src / f).exists():
                z.write(src / f, f)
            elif f != "LICENSE":
                sys.exit(f"Supertonic file missing: {f}")
    print(f"  dist/voices/supertonic.zip  {out.stat().st_size / 1e6:.1f} MB")
    return src


def fetch_tessdata():
    print("== OCR model")
    dest = ASSETS / "tessdata"
    dest.mkdir(parents=True, exist_ok=True)
    for lang in OCR_LANGS:
        out = dest / f"{lang}.traineddata"
        download(f"{TESSDATA}/{lang}.traineddata", out)
        if out.stat().st_size < 1_000_000:
            sys.exit(f"OCR model {lang} looks wrong ({out.stat().st_size} bytes)")
        print(f"  {lang}.traineddata  {out.stat().st_size / 1e6:.1f} MB")


def verify(supertonic_dir: Path):
    """Speaks a test sentence with both engines, exactly as the app configures them."""
    import sherpa_onnx as so
    kd = ASSETS / "voices" / "kitten"
    kitten = so.OfflineTts(so.OfflineTtsConfig(model=so.OfflineTtsModelConfig(
        kitten=so.OfflineTtsKittenModelConfig(model=str(kd / "model.onnx"), voices=str(kd / "voices.bin"),
                                              tokens=str(kd / "tokens.txt"), data_dir=str(ASSETS / "espeak-ng-data")),
        num_threads=2)))
    p = supertonic_dir
    supertonic = so.OfflineTts(so.OfflineTtsConfig(model=so.OfflineTtsModelConfig(
        supertonic=so.OfflineTtsSupertonicModelConfig(
            duration_predictor=str(p / "duration_predictor.int8.onnx"), text_encoder=str(p / "text_encoder.int8.onnx"),
            vector_estimator=str(p / "vector_estimator.int8.onnx"), vocoder=str(p / "vocoder.int8.onnx"),
            tts_json=str(p / "tts.json"), unicode_indexer=str(p / "unicode_indexer.bin"), voice_style=str(p / "voice.bin")),
        num_threads=2)))
    for name, tts, sid, extra in [("Kitten", kitten, 1, None), ("Supertonic", supertonic, 0, {"lang": "en"})]:
        g = so.GenerationConfig()
        g.sid = sid
        g.speed = 1.0
        if extra:
            g.extra = extra
        a = tts.generate("Hello there. This is a quick test of the reading voice.", g)
        secs = len(a.samples) / a.sample_rate
        if secs < 1.5:
            sys.exit(f"VERIFY FAILED: {name} produced only {secs:.2f}s of audio")
        print(f"  verified {name}: {secs:.1f}s of audio at {a.sample_rate} Hz, {tts.num_speakers} voices")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--verify", action="store_true", help="synthesise a test sentence with both voice engines")
    args = ap.parse_args()
    with tempfile.TemporaryDirectory() as t:
        tmp = Path(t)
        fetch_libs(tmp)
        fetch_espeak(tmp)
        fetch_kitten(tmp)
        sdir = fetch_supertonic(tmp)
        fetch_tessdata()
        if args.verify:
            print("== verify")
            verify(sdir)
    print("\nDone.")


if __name__ == "__main__":
    main()
