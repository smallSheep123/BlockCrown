"""Build MarchesSong from the unmodified OFL Noto Serif SC variable font, offline.

    python tools/subset_font.py .localbuild/fonts/NotoSerifSC.ttf --assets ../../.minecraft/assets
    python tools/subset_font.py --check --assets ../../.minecraft/assets

Without --assets only the packaged font is checked. The Minecraft archives are
read in place and no glyphs from them are included in the generated font.
"""
import argparse
import hashlib
import io
import json
import math
from pathlib import Path
import re
import unicodedata
import zipfile

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT/"src/main/resources/assets/blockcrown"
OUT = ASSETS/"font/marches.ttf"
DOCS = ROOT/"design/claude"
CLIENT = "1.20.1-20230612.114412"
EXTRA = Path("libraries/net/minecraft/client")/CLIENT/f"client-{CLIENT}-extra.jar"
WEIGHT = 760
# UI punctuation and characters retained for old journals.
RESERVE = "·、。，：！「」？／）〔〕×〈〉《》（—～“”‘’…□◇◆＋−→←↑↓仪千疗"


def required():
    keep = set(range(32, 127)) | set(map(ord, RESERVE))

    def add(text):
        keep.update(ord(c) for c in text if c.isprintable())

    java = sorted((ROOT/"src/main/java").rglob("*.java"))
    locales = sorted((ASSETS/"lang").glob("*.json"))
    emotes = sorted((ROOT/"tools/emotes").glob("*.json"))
    # Include the full public scripts, even passages not yet pasted into Java.
    # Other .txt files in the working directory are authoring prompts.
    scripts = sorted(DOCS.rglob("*.md")) + [DOCS/"八十章人物台词.txt", DOCS/"人物对白_定稿.tsv"]
    if not java or not locales or (DOCS/"实机战报与伙伴成长_复审定稿.md") not in scripts:
        raise ValueError("Missing source, translations or campaign manuscripts")
    for path in java:
        text = path.read_text(encoding="utf-8-sig")
        if "\\u" in text:
            text = re.sub(r"\\u+([0-9a-fA-F]{4})", lambda m: chr(int(m[1], 16)), text)
            # Combine Java surrogate pairs before checking supplementary code points.
            text = text.encode("utf-16-le", "surrogatepass").decode("utf-16-le")
        add(text)
    for path in locales:
        for text in json.loads(path.read_bytes()).values():
            add(text)
    for path in emotes:
        entry = json.loads(path.read_bytes())
        add(entry["name"])
        add(entry["description"])
    for path in scripts:
        add(path.read_text(encoding="utf-8-sig"))
    print(f"Inputs: {len(java)} Java files, {len(locales)} translations, "
          f"{len(emotes)} emotes, {len(scripts)} manuscripts")
    return keep


def complete(label, missing):
    if missing:
        names = " ".join(f"U+{cp:04X} {chr(cp)}" for cp in sorted(missing))
        raise ValueError(f"{label}: {len(missing)} missing or empty glyphs: {names}")


def book_provider():
    providers = json.loads(OUT.with_name("book.json").read_bytes())["providers"]
    order = [(p["type"], p.get("file", p.get("id"))) for p in providers]
    ttf = order.index(("ttf", "blockcrown:marches.ttf"))
    if ttf >= order.index(("reference", "minecraft:default")):
        raise ValueError("The campaign font must precede its Minecraft fallback")
    if not any(p.get("advances", {}).get(" ", 0) > 0 for p in providers):
        raise ValueError("The book needs a visible space advance")
    return providers[ttf]


def clearance(font, provider, advance, bearing, right):
    """Right margin in samples, after STB rounds the bitmap outwards."""
    oversample = provider["oversample"]
    scale = provider["size"] * oversample / (font["hhea"].ascent - font["hhea"].descent)
    shift = provider["shift"][0] * oversample
    edge = math.ceil(right * scale + shift) + bearing * scale + shift
    return advance * scale - edge


def minimum_clearance(font, kind, advance):
    # Allow the ordinary fractional overhang of e.g. a dash. Opening
    # punctuation must fit, with a full sample spare for the CJK marks.
    if kind in ("Ps", "Pi"):
        return 1.0 if advance >= font["head"].unitsPerEm else 0.0
    return -1.5


def position_openers(font, provider):
    """Keep the advance and stroke shapes, adjust the left margin for MC 1.20.1.

    TrueTypeGlyphProvider.Glyph adds hmtx's left side bearing to the bitmap
    origin from STB. For instance 《 normally begins 527 units into its 1000
    unit cell. Adding that twice would draw the entire mark over the next Hanzi.
    Translate the outline and bearing together to keep the TrueType origin valid.
    """
    outlines, metrics = font["glyf"], font["hmtx"]
    for cp, name in font.getBestCmap().items():
        kind = unicodedata.category(chr(cp))
        if kind not in ("Ps", "Pi"):
            continue
        glyph = outlines[name]
        advance, bearing = metrics[name]
        minimum = minimum_clearance(font, kind, advance)
        # Even a positive design-space gap (22 units for U+00AB) can
        # disappear when the bitmap is rounded to the next sample.
        if clearance(font, provider, advance, bearing, glyph.xMax) >= minimum:
            continue
        if glyph.isComposite() or glyph.xMin != bearing:
            raise ValueError(f"Check opening mark metrics for {chr(cp)}")
        width = glyph.xMax - glyph.xMin
        room = advance - width
        # Reserve a tenth of an em on the right for full-width marks. Keep
        # padding on both sides of the narrower Latin brackets.
        gap = min(font["head"].unitsPerEm // 10, room * 2 // 3)
        left = max(0, (room - gap) // 2)
        while left > 0 and clearance(font, provider, advance, left, left + width) < minimum:
            left -= 1
        glyph.coordinates.translate((left - bearing, 0))
        glyph.recalcBounds(outlines)
        metrics[name] = advance, left


def verify_spacing(font, provider):
    """Check the rendered bitmap bounds, including STB's outward rounding."""
    count = 0
    for cp, name in sorted(font.getBestCmap().items()):
        kind = unicodedata.category(chr(cp))
        if not kind.startswith("P"):
            continue
        glyph = font["glyf"][name]
        advance, bearing = font["hmtx"][name]
        clear = clearance(font, provider, advance, bearing, glyph.xMax)
        minimum = minimum_clearance(font, kind, advance)
        if clear < minimum:
            raise ValueError(f"MC 1.20.1 punctuation U+{cp:04X} {chr(cp)}: "
                             f"{clear:.2f} samples left before next glyph (need {minimum})")
        count += 1
    print(f"MarchesSong: {count} punctuation marks checked at {provider['oversample']:g}x")


def verify_book(data, keep):
    provider = book_provider()
    with TTFont(io.BytesIO(data)) as font:
        if (font["name"].getDebugName(1) != "MarchesSong" or font["name"].getDebugName(6) != "MarchesSong"
                or "fvar" in font or font["OS/2"].usWeightClass != WEIGHT):
            raise ValueError(f"Expected the static MarchesSong font at weight {WEIGHT}")
        cmap, outlines, metrics = font.getBestCmap(), font["glyf"], font["hmtx"]
        missing = keep - cmap.keys()
        for cp in keep - missing:
            name = cmap[cp]
            glyph = outlines[name]
            if (name == ".notdef" or metrics[name][0] <= 0 or
                    cp != 32 and (not glyph.numberOfContours or glyph.xMax <= glyph.xMin or glyph.yMax <= glyph.yMin)):
                missing.add(cp)
        complete("MarchesSong", missing)
        verify_spacing(font, provider)
        print(f"MarchesSong: {len(keep)}/{len(keep)} required, {len(cmap)} mapped, {len(data)} bytes")


def verify_pixels(assets, client, keep):
    """Check both built-in typefaces, including Force Unicode Font."""
    index = json.loads((assets/"indexes/5.json").read_bytes())["objects"]

    def read_asset(name):
        item = index[name]
        key = item["hash"]
        data = (assets/"objects"/key[:2]/key).read_bytes()
        if len(data) != item["size"] or hashlib.sha1(data).hexdigest() != key:
            raise ValueError(f"Damaged Minecraft asset: {name}")
        return data

    with zipfile.ZipFile(client or assets.parent/EXTRA) as jar:
        def providers(name):
            return json.loads(jar.read(f"assets/minecraft/font/{name}.json"))["providers"]

        for face in ("default", "uniform"):
            refs = {p["id"] for p in providers(face) if p["type"] == "reference"}
            if not {"minecraft:include/space", "minecraft:include/unifont"} <= refs:
                raise ValueError(f"Unexpected Minecraft 1.20.1 provider chain: {face}")
        if not any(p.get("advances", {}).get(" ", 0) > 0 for p in providers("include/space")):
            raise ValueError("Missing space provider")
    config = json.loads(read_asset("minecraft/font/include/unifont.json"))
    missing = keep - {32}  # Space has an advance, not an ink bitmap.
    for p in config["providers"]:
        if p["type"] != "unihex":
            continue
        with zipfile.ZipFile(io.BytesIO(read_asset(p["hex_file"].replace(":", "/", 1)))) as archive:
            for name in archive.namelist():
                if not name.endswith(".hex"):
                    continue
                for line in archive.read(name).splitlines():
                    key, _, rows = line.partition(b":")
                    cp = int(key, 16)
                    if cp in missing and len(rows) in (32, 64, 96, 128) and int(rows, 16):
                        missing.remove(cp)
    complete("Minecraft Unifont", missing)
    print(f"Minecraft 1.20.1 default + uniform: {len(keep)}/{len(keep)} required")


def build(source, keep):
    # Keep the original timestamp so repeated builds from identical inputs agree.
    with TTFont(source, recalcTimestamp=False) as font:
        if not font["name"].getDebugName(1).startswith("Noto Serif SC") or "fvar" not in font:
            raise ValueError("Use the original variable Noto Serif SC font")
        complete("Noto Serif SC", keep - font.getBestCmap().keys())
        options = subset.Options()
        options.name_IDs = ["*"]
        options.name_languages = ["*"]
        options.layout_features = []
        cutter = subset.Subsetter(options)
        cutter.populate(unicodes=sorted(keep))
        cutter.subset(font)
        instantiateVariableFont(font, {"wght": WEIGHT}, inplace=True, overlap=False)
        position_openers(font, book_provider())
        for rec in font["name"].names:
            if rec.nameID in (1, 2, 3, 4, 6, 16, 17, 25):
                value = "Regular" if rec.nameID in (2, 17) else "MarchesSong"
                rec.string = value.encode(rec.getEncoding())
        output = io.BytesIO()
        font.save(output)
        return output.getvalue()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, nargs="?", help="Noto Serif SC variable TTF")
    parser.add_argument("--check", action="store_true", help="Verify the packaged TTF without writing")
    parser.add_argument("--assets", type=Path, help="Minecraft assets directory with indexes/5.json")
    parser.add_argument("--client", type=Path, help="Optional path to the 1.20.1 client or extra JAR")
    args = parser.parse_args()
    if not args.check and not args.source:
        parser.error("Specify the original variable font or --check")
    if args.client and not args.assets:
        parser.error("--client requires --assets")
    keep = required()
    if args.assets:
        verify_pixels(args.assets, args.client, keep)
    else:
        print("Minecraft check skipped (pass --assets to verify the local pixel font)")
    data = OUT.read_bytes() if args.check else build(args.source, keep)
    verify_book(data, keep)
    if not args.check and (not OUT.is_file() or OUT.read_bytes() != data):
        OUT.write_bytes(data)
        print(f"Updated {OUT.name}")


if __name__ == "__main__":
    main()
