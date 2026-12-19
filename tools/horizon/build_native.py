"""Build Battly's pinned Rust engine adapter; never package the upstream launcher binary."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess

ROOT = Path(__file__).resolve().parents[2]
TARGETS = {"arm64-v8a": "aarch64-linux-android", "armeabi-v7a": "armv7-linux-androideabi",
           "x86": "i686-linux-android", "x86_64": "x86_64-linux-android"}


def run(args, **kwargs):
    subprocess.run([str(arg) for arg in args], check=True, **kwargs)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--abi", action="append", choices=TARGETS, required=True)
    parser.add_argument("--ndk", type=Path, required=True)
    parser.add_argument("--source", type=Path)
    args = parser.parse_args()
    lock = json.loads((ROOT / "gradle/horizon-engine.json").read_text(encoding="utf-8"))
    bridge = ROOT / "native/horizon"
    fingerprint = hashlib.sha256(lock["source_revision"].encode())
    for name in ("battly-host.patch", "battly_host.rs", "battly_input.rs"):
        fingerprint.update((bridge / name).read_bytes())
    fingerprint = fingerprint.hexdigest()
    source = args.source.resolve() if args.source else ROOT / "build/horizon-source" / fingerprint[:16]
    if not source.exists():
        source.mkdir(parents=True)
        run(["git", "init", source])
        run(["git", "-C", source, "remote", "add", "origin", lock["source_git"]])
        run(["git", "-C", source, "fetch", "--depth=1", "origin", lock["source_revision"]])
        run(["git", "-C", source, "checkout", "--detach", "FETCH_HEAD"])
    revision = subprocess.check_output(["git", "-C", str(source), "rev-parse", "HEAD"], text=True).strip()
    if revision != lock["source_revision"]:
        raise RuntimeError("Horizon source revision does not match the lock; refusing to reset an existing checkout")
    patch = bridge / "battly-host.patch"
    applied = subprocess.run(["git", "-C", str(source), "apply", "--reverse", "--check", str(patch)],
                             stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode == 0
    if not applied:
        run(["git", "-C", source, "apply", "--check", patch])
        run(["git", "-C", source, "apply", patch])
    changes = subprocess.check_output(["git", "-C", str(source), "diff", "--binary", "HEAD"], text=True)
    if changes.strip() != patch.read_text(encoding="utf-8").strip():
        raise RuntimeError("Horizon checkout has changes outside the pinned Battly patch")
    for name in ("battly_host.rs", "battly_input.rs"):
        destination = source / "crates/horizon-client/src/android" / name
        if not destination.exists() or destination.read_bytes() != (bridge / name).read_bytes():
            shutil.copyfile(bridge / name, destination)
    environment = dict(os.environ, ANDROID_NDK_HOME=str(args.ndk.resolve()))
    tool = args.ndk / "toolchains/llvm/prebuilt" / ("windows-x86_64" if os.name == "nt" else "linux-x86_64") / "bin"
    suffix = ".exe" if os.name == "nt" else ""
    for abi in args.abi:
        run(["cargo", "+1.95", "ndk", "--target", abi, "--platform", "27" if abi in ("x86", "armeabi-v7a") else "28",
             "build", "-p", "horizon-android", "--no-default-features", "--features", "audio",
             "--profile", "fast", "--locked"], cwd=source, env=environment)
        library = source / "target" / TARGETS[abi] / "fast/libhorizon_android.so"
        symbols = subprocess.check_output([str(tool / ("llvm-readelf" + suffix)), "--dyn-syms", "--wide", str(library)], text=True)
        if "Java_net_kdt_pojavlaunch_horizon_HorizonNative_apiVersion" not in symbols:
            raise RuntimeError("The library is not Battly's native host")
        output = ROOT / "build/horizon-native/jniLibs" / abi
        output.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(library, output / library.name)
        run([tool / ("llvm-strip" + suffix), "--strip-unneeded", output / library.name])
        (output / "build.json").write_text(json.dumps({"source": revision, "bridge": fingerprint,
            "sha256": hashlib.sha256((output / library.name).read_bytes()).hexdigest(), "host_api": 1}, indent=2), encoding="utf-8")


if __name__ == "__main__":
    main()
