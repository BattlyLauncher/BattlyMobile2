"""Rebuild Battly's LWJGL 3.4.3 assets from pinned Mojo Android artifacts."""

import hashlib
import io
import struct
import zipfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from urllib.request import urlopen

VERSION = "3.4.3"
MOJO = ("https://raw.githubusercontent.com/MojoLauncher/MojoLauncher/"
        "a75d89545f2ef9e79f4e410734477ab21565c9fc/app_mojo/libs/")
RELEASE = "https://github.com/MojoLauncher/unilwjgl3-builder/releases/download/v3.4.3-r6/"
ABIS = {"arm64-v8a": ("-arm64", 183), "armeabi-v7a": ("-arm32", 40),
        "x86": ("-x86", 3), "x86_64": ("", 62)}
NATIVES = {"lwjgl": "liblwjgl.so", "lwjgl-opengl": "liblwjgl_opengl.so",
           "lwjgl-stb": "liblwjgl_stb.so", "lwjgl-vma": "liblwjgl_vma.so",
           "lwjgl-nanovg": "liblwjgl_nanovg.so", "lwjgl-tinyfd": "liblwjgl_tinyfd.so"}
MODULES = (*NATIVES, "lwjgl-freetype", "lwjgl-openal", "lwjgl-vulkan", "lwjgl-sdl",
           "lwjgl-shaderc", "lwjgl-spvc")
ASSETS = Path(__file__).resolve().parents[1] / "app_pojavlauncher/src/main/assets/components"


def fetch(url):
    with urlopen(url, timeout=60) as response:
        return response.read()


def verified(url, algorithm, expected, git_blob=False):
    data = fetch(url)
    hashed = (f"blob {len(data)}\0".encode() + data) if git_blob else data
    if hashlib.new(algorithm, hashed).hexdigest() != expected:
        raise ValueError(f"Checksum mismatch: {url}")
    return data


def native_payload(archive, lib):
    with zipfile.ZipFile(io.BytesIO(archive)) as source:
        matches = [name for name in source.namelist() if Path(name).name == lib]
        if len(matches) != 1:
            raise ValueError(f"Expected exactly one {lib}, found {matches}")
        return source.read(matches[0])


def main():
    manifest = verified(RELEASE + "hashes.sha1", "sha256",
                        "f06c80df9b538d3faf47ade2a5e324352c838b52480dd8666e567d5f279888fd")
    hashes = {name: digest for digest, name in (line.split() for line in manifest.decode().splitlines())}
    jars = {module: f"{module}-{VERSION}.jar" for module in MODULES}
    natives = {(abi, lib): f"{module}-natives-linux{suffix}-{VERSION}.jar"
               for abi, (suffix, _) in ABIS.items() for module, lib in NATIVES.items()}
    names = (*jars.values(), *natives.values())
    with ThreadPoolExecutor(max_workers=8) as pool:
        shaderc = pool.submit(verified, MOJO + "shaderc.aar", "sha1",
                              "31d8623c140c7bb7ec6ca0e77343c21f2de4c7f3", True)
        spvc = pool.submit(verified, MOJO + "spvc.aar", "sha1",
                           "b24d149dcf3759e48d5412aee8cea379661ed415", True)
        archives = dict(zip(names, pool.map(
            lambda name: verified(RELEASE + name, "sha1", hashes[name]), names)))
    output = {}
    java = ASSETS / "lwjgl3" / VERSION
    for (abi, lib), name in natives.items():
        output[ASSETS / f"lwjgl-{VERSION}-natives" / abi / lib] = native_payload(archives[name], lib)
    for future, lib in ((shaderc, "libshaderc.so"), (spvc, "libspirv-cross-c-shared.so")):
        with zipfile.ZipFile(io.BytesIO(future.result())) as aar:
            for abi in ABIS:
                output[ASSETS / f"lwjgl-{VERSION}-natives" / abi / lib] = aar.read(f"jni/{abi}/{lib}")
    for path, data in output.items():
        if not data.startswith(b"\x7fELF") or struct.unpack_from("<H", data, 18)[0] != ABIS[path.parent.name][1]:
            raise ValueError(f"Incorrect ELF architecture: {path}")
    for module, name in jars.items():
        if module not in ("lwjgl-opengl", "lwjgl-stb"):
            output[java / f"{module}.jar"] = archives[name]
    with io.BytesIO() as data:
        with zipfile.ZipFile(data, "w", zipfile.ZIP_DEFLATED) as merged:
            for module in ("lwjgl-opengl", "lwjgl-stb"):
                with zipfile.ZipFile(io.BytesIO(archives[jars[module]])) as source:
                    for entry in source.namelist():
                        if entry.startswith("org/") and not entry.endswith("/"):
                            merged.writestr(entry, source.read(entry))
        output[java / f"lwjgl-{VERSION}-merged-modules.jar"] = data.getvalue()
    for path, data in output.items():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
    print(f"Imported {len(output)} verified LWJGL {VERSION} assets")


if __name__ == "__main__":
    main()
