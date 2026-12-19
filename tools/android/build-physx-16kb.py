"""Rebuild the two 4 KB PhysX bindings for Play with NDK r28c and check their JNI exports."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parents[2]
CACHE = ROOT / "build/physx-deps"
OUT = ROOT / "build/px16"
RELEASE = "v1.0.1"
SDKS = {
    "2.3.2": ("722479e9f2ac05e5f704f2ae32b61bfc0c8d7852", 24,
              "183046d5c2b131ca2a715cec3df189f98d90ce43678e37f712b4f585e85a61c9"),
    "2.5.1": ("43426eb0481b8ae27abda58b4c213da3f368395b", 29,
              "54de057df61c9b2e8c5d999f39db66632f6332adfb44f7bdab0f71133615631a"),
}


def fetch(path, digest, url=None):
    if not path.exists() and url and not args.offline:
        partial = path.with_suffix(".part")
        with urllib.request.urlopen(url, timeout=120) as source, partial.open("wb") as dest:
            shutil.copyfileobj(source, dest)
        if hashlib.sha256(partial.read_bytes()).hexdigest() != digest:
            raise ValueError(f"Checksum mismatch: {path}")
        partial.replace(path)
    if hashlib.sha256(path.read_bytes()).hexdigest() != digest:
        raise ValueError(f"Checksum mismatch: {path}")
    return path


def build(version, ndk, jobs):
    host = "windows" if os.name == "nt" else "linux"
    tools = ndk / f"toolchains/llvm/prebuilt/{host}-x86_64/bin"
    revision, api, digest = SDKS[version]
    archive = fetch(CACHE / f"PhysX-{revision}.zip", digest,
                    f"https://codeload.github.com/fabmax/PhysX/zip/{revision}")
    name = f"libbattly_physx_{version.replace('.', '_')}.so"
    output = OUT / "libs"
    output.mkdir(parents=True, exist_ok=True)
    work = OUT / ("p" + version[0] + version[2])
    work.mkdir(parents=True, exist_ok=True)
    sdk = CACHE / f"PhysX-{revision}/physx"
    glue = sdk / "source/webidlbindings/src/jni/PhysXJniGlue.h"
    with zipfile.ZipFile(archive) as source:
        for item in source.infolist():
            path = CACHE / item.filename
            if not path.is_file() or source.read(item) != path.read_bytes():
                source.extract(item, CACHE)
    lock = (ROOT / f"gradle/physx-{RELEASE}.sha256").read_text()
    sums = {filename: sha for sha, filename in (s.split() for s in lock.splitlines())}
    jar = f"physx-android-{version}.jar"
    ref = work / "reference.so"
    with zipfile.ZipFile(fetch(ROOT / "build/physx-releases" / RELEASE / jar, sums[jar])) as original:
        ref.write_bytes(original.read(f"jni/arm64-v8a/{name}"))

    def exports(path):
        names = subprocess.check_output([tools / "llvm-nm", "-D", "--defined-only", "-j", path], text=True)
        return {s for s in names.splitlines() if s.startswith("Java_")}

    # The checked-in WebIDL header also generates desktop-only GPU and PVD methods.
    expected = exports(ref)
    if not expected:
        raise ValueError("No reference JNI exports")
    functions = re.compile(r"^JNIEXPORT [^\n]*?JNICALL (Java_\w+)\([^\n]*?\{.*?^\}", re.M | re.S)
    header = functions.sub(lambda m: m[0] if m[1] in expected else "", glue.read_text(encoding="utf-8"))
    if not any("PxParticleSystemCallbackImpl" in method for method in expected):
        header = re.sub(r"^class PxParticleSystemCallbackImpl : .*?^};", "", header, flags=re.M | re.S)
    glue.write_text(header, encoding="utf-8")
    subprocess.run(["cmake", "-S", sdk / "compiler/public", "-B", work, "-G", "Ninja",
                    "-DCMAKE_POLICY_VERSION_MINIMUM=3.5",
                    f"-DCMAKE_TOOLCHAIN_FILE={ndk.as_posix()}/build/cmake/android.toolchain.cmake",
                    "-DANDROID_ABI=arm64-v8a", "-DANDROID_STL=c++_static", f"-DANDROID_PLATFORM=android-{api}",
                    "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON", "-DCMAKE_BUILD_TYPE=release",
                    "-DTARGET_BUILD_PLATFORM=jni-android", "-DPX_GENERATE_STATIC_LIBRARIES=ON",
                    f"-DPHYSX_ROOT_DIR={sdk.as_posix()}", f"-DPX_OUTPUT_LIB_DIR={sdk.as_posix()}",
                    f"-DPX_OUTPUT_BIN_DIR={sdk.as_posix()}", "-DCMAKE_CXX_FLAGS=-Wno-error=deprecated-declarations "
                    "-Wno-error=implicit-int-float-conversion -Wno-error=deprecated-literal-operator -Wno-error=invalid-utf8"],
                   check=True)
    subprocess.run(["cmake", "--build", work, "--target", "PhysXJniBindings", "--parallel", str(jobs)], check=True)
    library, = sdk.rglob("libPhysXJniBindings*.so")
    subprocess.run([tools / "llvm-strip", "--strip-unneeded", "-o", output / name, library], check=True)
    actual = exports(output / name)
    if expected != actual:
        raise ValueError(f"JNI mismatch: {expected ^ actual}")
    print(f"{version}: {len(actual)} JNI methods")
    if version == "2.5.1":
        scene = fetch(CACHE / "SceneDebug.cpp", "2fd841f94b5c2e4a8c7e3522cc7b0f1413064b00262ca6ad57bd72e13d3ee9e9",
                      f"https://raw.githubusercontent.com/BattlyLauncher/PhysX-Android/{RELEASE}/native/scene/SceneDebug.cpp")
        lib = "libbattly_physx_scene_2_5_1.so"
        subprocess.run([tools / "clang++", "--target=aarch64-linux-android21", "-std=c++17", "-shared",
                        "-fPIC", "-Os", "-DNDEBUG", "-fvisibility=hidden", "-fno-exceptions", "-fno-rtti",
                        "-nostdlib++", "-Wl,--no-undefined,-z,max-page-size=16384,-s", f"-Wl,-soname,{lib}",
                        "-isystem", sdk / "include", scene, "-o", output / lib], check=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ndk", required=True, type=Path)
    parser.add_argument("--jobs", type=int, default=12)
    parser.add_argument("--version", choices=SDKS)
    parser.add_argument("--offline", action="store_true")
    args = parser.parse_args()
    CACHE.mkdir(parents=True, exist_ok=True)
    for selected in ([args.version] if args.version else SDKS):
        build(selected, args.ndk.resolve(), args.jobs)
