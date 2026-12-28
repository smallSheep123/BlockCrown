"""Build the standalone Twilight Iron & Flax pack from original artwork. No downloads.
Python 3.9+, JDK 17. Run python tools/atelier.py [--out DIRECTORY].
"""
import argparse
import hashlib
import json
import re
import shutil
from pathlib import Path
import subprocess
import tempfile
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

TOOLS = Path(__file__).resolve().parent
ROOT = TOOLS.parent
NAME = "BlockCrown-TwilightFlax-1.1.zip"
STAMP = "assets/blockcrown/atelier/twilight.txt"
PAINTERS = ("MasonArt", "JoineryArt", "MeadowArt", "AtelierArt", "LineageArt", "CanopyArt", "InsigniaArt", "StandardArt")
FORMAT = 15
PNG = b"\x89PNG\r\n\x1a\n"
PATH = re.compile(r"assets/(?:blockcrown|minecraft)/(?:textures|blockstates|models)/[a-z0-9_/-]+\.(?:png|json|png\.mcmeta)\Z")


def encoded(obj):
    return (json.dumps(obj, ensure_ascii=False, separators=(",", ":"))+"\n").encode("utf-8")


def checked(condition, detail):
    if not condition:
        raise ValueError(detail)


def metadata():
    return {
        "pack.mcmeta": encoded({"pack": {"pack_format": FORMAT, "description": {
            "text": "方块与王冠：暮铁与亚麻\n", "color": "gold",
            "extra": [{"text": "石城、驿路与军装 32× 1.1", "color": "gray"}]}}}),
        "pack.png": (TOOLS / "atelier/mark.png").read_bytes(),
        STAMP: b"BlockCrown / Twilight Iron & Flax 1.1\n",
    }


def paint(directory):
    javac, java = shutil.which("javac"), shutil.which("java")
    checked(java and javac, "JDK 17 required (java and javac on PATH)")
    classes = directory / "classes"
    classes.mkdir()
    subprocess.run([javac, "-encoding", "UTF-8", "--release", "17", "-d", str(classes),
                    *(str(TOOLS / (p+".java")) for p in PAINTERS)], check=True)
    files = metadata()
    for painter in PAINTERS:
        out = directory / painter
        out.mkdir()
        subprocess.run([java, "-Djava.awt.headless=true", "-Dfile.encoding=UTF-8",
                        "-cp", str(classes), painter, str(out)], check=True)
        for path in sorted((out / "assets").rglob("*")):
            if path.is_file():
                key = path.relative_to(out).as_posix()
                checked(key not in files, "Overlapping painters: "+key)
                files[key] = path.read_bytes()
    # Single-frame lights and sea stone. Do not inherit the animation indices of
    # multi-frame strips from lower priority packs.
    for name in ("prismarine", "lantern", "sea_lantern"):
        key = f"assets/minecraft/textures/block/{name}.png"
        checked(key in files, key)
        files[key+".mcmeta"] = encoded({"animation": {"frames": [0]}})
    # Our own item model. Keep hand poses, physics and item IDs unchanged.
    model = "assets/blockcrown/models/item/lance.json"
    lance = json.loads((ROOT / "src/main/resources" / model).read_bytes())
    for hand in ("left", "right"):
        lance["display"]["thirdperson_"+hand+"hand"]["scale"] = [1.24]*3
    # Keep the original grip diameter and rear overhang when the larger
    # third-person transform is active. The item has no reach of its own.
    for shape in lance["elements"]:
        for vertex in ("from", "to"):
            point = shape[vertex]
            if point[1] < 3.5:
                point[1] = round(3.5 + (point[1]-3.5)*.79, 4)
            for axis in (0, 2):
                point[axis] = round(8+(point[axis]-8)*(1.07/1.24), 4)
    files[model] = encoded(lance)
    return files


def validate(files):
    for key, data in metadata().items():
        checked(files.get(key) == data, "Missing or incompatible "+key)
    for key, data in files.items():
        checked(key in ("pack.png", "pack.mcmeta", STAMP) or
                (PATH.fullmatch(key) and "//" not in key), key)
        if key.endswith(".png"):
            checked(data.startswith(PNG) and len(data) > 48, key)
            dims = tuple(int.from_bytes(data[i:i+4], "big") for i in (16, 20))
            if key != "pack.png":
                expected = {"drapery.png": (512, 1024), "shield_base_nopattern.png": (128, 128),
                            "steel.png": (512, 512)}.get(key.rsplit("/", 1)[-1], (32, 32))
                if re.fullmatch(r"assets/blockcrown/textures/entity/face_([0-9]|[12][0-9]|3[01])\.png", key):
                    expected = (128, 128)
                if re.fullmatch(r"assets/blockcrown/textures/block/gate_[0-9]\.png", key):
                    expected = (160, 384)
                checked(dims == expected, f"{key}: {dims} != {expected}")
        elif key.endswith((".json", ".mcmeta")):
            obj = json.loads(data)
            if "/blockstates/" in key:
                checked(list(obj.get("variants", {})) == [""], key)
                for sub in obj["variants"][""]:
                    loc = sub["model"]
                    checked(":" in loc, key+" "+loc)
                    ns, path = loc.split(":")
                    if "blockcrown" in path or ns == "blockcrown":
                        checked(f"assets/{ns}/models/{path}.json" in files, loc)
                    checked(sub.get("y", 0) in (0, 90, 180, 270), loc)
            if "/models/" in key:
                for ref in obj["textures"].values():
                    if not ref.startswith("#"):
                        ns, path = ref.split(":")
                        checked(f"assets/{ns}/textures/{path}.png" in files, ref)
    checked(len([n for n in files if "/textures/" in n and n.endswith(".png")]) == 347,
            "Missing a material set")


def inspect(file):
    with ZipFile(file) as archive:
        members = archive.infolist()
        checked(0 < len(members) <= 512 and sum(m.file_size for m in members) < 24_000_000,
                "Unexpected resource pack size")
        files = {m.filename: archive.read(m) for m in members}
        checked(len(files) == len(members), "Duplicate resource entries")
        validate(files)
        return files


def build(target):
    target = Path(target)
    target.mkdir(parents=True, exist_ok=True)
    final = target / NAME
    with tempfile.TemporaryDirectory(dir=target) as tmp:
        directory = Path(tmp)
        files = paint(directory)
        validate(files)
        file = directory / NAME
        with ZipFile(file, "w") as pack:
            for name, data in sorted(files.items()):
                entry = ZipInfo(name, (2026, 1, 1, 0, 0, 0))
                entry.create_system = 3
                entry.external_attr = 0o100644 << 16
                pack.writestr(entry, data, compress_type=ZIP_DEFLATED, compresslevel=9)
        checked(inspect(file) == files, "Failed to read back generated pack")
        file.replace(final)
    tex = sum("/textures/" in n and n.endswith(".png") for n in files)
    print(f"{tex} textures, {sum('/blockstates/' in n for n in files)} block states, "
          f"{sum('/models/' in n for n in files)} models, {len(files)} entries")
    print(hashlib.sha256(final.read_bytes()).hexdigest(), final)
    return final


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, default=ROOT / "release")
    build(parser.parse_args().out)
