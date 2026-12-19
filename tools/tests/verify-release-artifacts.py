"""Check the delivered APK/AAB actually contain the current localized feeds."""
import argparse
import json
import zipfile
from pathlib import Path

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("release", type=Path)
parser.add_argument("artifacts", nargs="+", type=Path)
parser.add_argument("--chromebook", action="store_true", help="Require native Intel alongside both ARM ABIs.")
args = parser.parse_args()

root = Path(__file__).resolve().parents[2]
release = json.loads((root / args.release).read_text(encoding="utf-8"))
news = root / "app_pojavlauncher/src/main/assets/news"
expected_abis = {"arm64-v8a", "armeabi-v7a"}
if args.chromebook:
    expected_abis.add("x86_64")
for path in args.artifacts:
    prefix = "base/" if path.suffix == ".aab" else ""
    with zipfile.ZipFile(path) as archive:
        names = archive.namelist()
        assert not any(".codex" in name or "release-secrets/" in name for name in names)
        for source in news.glob("mobile*.json"):
            packed = archive.read(prefix + "assets/news/" + source.name)
            assert packed == source.read_bytes(), (path, source.name)
            assert json.loads(packed)[0]["id"] == release["id"]
        abis = {name[len(prefix + "lib/"):].split("/")[0] for name in names
                if name.startswith(prefix + "lib/") and name.endswith(".so")}
        assert abis == expected_abis, (path, abis, expected_abis)
        for abi in abis:
            for library in ("libng_gl4es.so", "libmobileglues.so"):
                assert prefix + f"lib/{abi}/{library}" in names, (path, abi, library)
    print(f"PASS: {path.name}: current {release['version']} feeds, native ABIs {', '.join(sorted(abis))}, no local attachments")
