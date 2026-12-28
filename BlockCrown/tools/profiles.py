"""Prepare *private imports* from mods already on this computer. No launcher account,
world, existing installation, network, Java library, or game client is modified.
The project release contains this recipe only. Do not redistribute local imports.
Python 3.9+, standard library only.
"""
from argparse import ArgumentParser
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED, ZIP_STORED
from io import BytesIO
import hashlib
import json
import shutil
import tempfile

ROOT = Path(__file__).resolve().parents[1]
GAME, FORGE = "1.20.1", "47.4.10"
VERSION = next(line.split("=", 1)[1] for line in (ROOT / "gradle.properties").read_text(
    encoding="utf-8").splitlines() if line.startswith("mod_version="))
BASE = f"blockcrown-{VERSION}.jar"

# Exact builds verified together. Ignore differently named, edited, or incompatible files.
FILES = {
    "emotes": ("emotecraft-for-MC1.20.1-2.2.7-b.build.50-forge.jar", "ffaac96e37e6fa950080e2eb4aa361aa8b7bd6c4370862f39893ac2d266d7c14"),
    "epic": ("epicfight-forge-20.9.7-1.20.1.jar", "e9ae9a84d5b7072fc3109073cfde0ed630e445f665de72953777fa62d3d875bc"),
    "better": ("bettercombat-forge-1.9.0+1.20.1.jar", "49c69dccf2c641246b4e3deca81ebac21f0ee119e81fc713b838b8e33569eea1"),
    "cloth": ("cloth-config-11.1.136-forge.jar", "1e895e85cf5b1e1905ef3178ec155c8badfe22a1577b92c09143a5aa1f4ce0f2"),
    "animator": ("player-animation-lib-forge-1.0.2-rc1+1.20.jar", "90d9965cb9efdbda29fdc5610be3914cf7008bf5c392ff34f7ab25f96a852691"),
    "oculus": ("oculus-mc1.20.1-1.8.0.jar", "0945df0cba0f62b3901dd80c3268e5311b770ece78c78037a45db12ac0425fef"),
    "embeddium": ("embeddium-0.3.31+mc1.20.1.jar", "eed3d1325f2acc2fd4e69bb495e5ccb91d962126ac5330f0582ebc2a3daf47fb"),
    "sun": ("ComplementaryUnbound_r5.6.1.zip", "1c25b2b917ff6d0a511cf2edd8992e0bc66c950c401020f1b0362646bb3e2952"),
    "mist": ("ComplementaryReimagined_r5.5.1.zip", "20897248a5fe91b33bf7fd4b75959c30aa2003df195297979a410ee37d3bb62f"),
}
COMBAT = {"epic": ("epic",), "better": ("better", "animator", "cloth"), "vanilla": ()}
LIGHT = {"sun": ("oculus", "embeddium", "sun"), "mist": ("oculus", "embeddium", "mist"),
         "fast": ("embeddium",), "none": ()}
PRESET = {"epic": "sun", "better": "mist", "vanilla": "fast"}


WHEEL = f"BlockCrown-Walnut-{VERSION}.zip"
CLIPS = ("salute", "rally", "waving", "clap", "point", "here", "palm", "crying")
EMOTE_ORDER = tuple(f"477fa301-869a-4c5f-9a70-a9d34133{i:04d}" for i in range(1, 9))
LEGACY_ORDER = (
    "477fa301-869a-4c5f-9a70-a9d341330001",  # 抚胸礼
    "477fa301-869a-4c5f-9a70-a9d341330002",  # 集结号令
    "33b912f8-0aa0-45e6-a2d4-9b5677e6f35c",  # wave
    "96506a5e-a69c-4a18-9add-d43dfd272fa6",  # clap
    "931b2bda-a25e-4e55-957a-88c46f5e9a7b",  # point
    "3045b335-12ca-4ddb-aca5-0aef450a5e4c",  # beckon
    "0de63fbe-2f20-44e0-8969-479b76ceeb6b",  # facepalm
    "a2969c42-520f-4c5c-a024-a7d0a2b7b4d1",  # cry
)


def emote_files():
    """Page one uses our own clips. Keep Emotecraft's standard choices on page two by ID."""
    out = {}
    for i, key in enumerate(CLIPS):
        data = (ROOT / "tools" / "emotes" / (key + ".json")).read_bytes()
        clip = json.loads(data)
        timeline = clip["emote"]
        ticks = [f["tick"] for f in timeline["moves"]]
        if (clip["uuid"] != EMOTE_ORDER[i] or sorted(set(ticks)) != ticks or
                ticks[0] != 0 or ticks[-1] != timeline["endTick"] or not timeline["degrees"] or
                not ticks[-1] < timeline["stopTick"] < 80):
            raise ValueError("Bad gesture file: " + key)
        icon = (ROOT / "tools" / "emotes" / (key + ".png")).read_bytes()
        if (not icon.startswith(b"\x89PNG\r\n\x1a\n") or len(icon) > 65536 or
                icon[16:24] != b"\x00\x00\x00\x40" * 2):
            raise ValueError("Bad gesture icon: " + key)
        out[f"emotes/blockcrown-{key}.json"] = data
        out[f"emotes/blockcrown-{key}.png"] = icon
    config = {
        "config_version": 4, "loadbuiltin": True, "dark": True, "oldChooseWheel": False,
        "perspective": True, "default3rdPersonFront": True, "showicon": True,
        "alwaysOpenScreen": False, "debug": False, "playersafety": True,
        "fastmenu": {"0": dict(enumerate(EMOTE_ORDER)), "1": dict(enumerate(LEGACY_ORDER))}, "keys": {},
    }
    out["config/emotecraft.json"] = (json.dumps(config, indent=2)+"\n").encode()
    return out


def wheel_pack():
    """Two palettes for the modern wheel. Do not replace Emotecraft's legacy layouts."""
    meta = {"pack": {"pack_format": 15, "description": "方块与王冠：胡桃木与黄铜（Emotecraft 明暗轮盘）"}}
    data = {
        "pack.mcmeta": (json.dumps(meta, ensure_ascii=False, indent=2) + "\n").encode("utf-8"),
        "pack.png": (ROOT / "tools/emotes/salute.png").read_bytes(),
    }
    for theme, source in (("dark", "radial.png"), ("light", "radial-light.png")):
        panel = (ROOT / "tools/emotes" / source).read_bytes()
        if (not panel.startswith(b"\x89PNG\r\n\x1a\n") or
                panel[16:24] != (512).to_bytes(4, "big") * 2):
            raise ValueError("Bad wheel atlas: " + source)
        data[f"assets/emotecraft/textures/gui/fastchoose_{theme}_new.png"] = panel
    memory = BytesIO()
    with ZipFile(memory, "w", ZIP_STORED) as pack:
        for key, value in sorted(data.items()):
            info = ZipInfo(key, (2026, 1, 1, 0, 0, 0))
            info.external_attr = 0o100644 << 16
            pack.writestr(info, value)
    return memory.getvalue()


def originals(out):
    """Standalone gestures, with no third-party files, no configuration and no control changes."""
    dest = out / f"BlockCrown-{VERSION}-gestures.zip"
    files = {k: v for k, v in emote_files().items() if k.startswith("emotes/")}
    files["resourcepacks/" + WHEEL] = wheel_pack()
    with ZipFile(dest, "w", ZIP_DEFLATED) as archive:
        for name, data in sorted(files.items()):
            info = ZipInfo(name, (2026, 1, 1, 0, 0, 0))
            info.external_attr = 0o100644 << 16
            archive.writestr(info, data, compress_type=ZIP_DEFLATED, compresslevel=9)
    with ZipFile(dest) as archive:
        if (archive.testzip() or len(archive.namelist()) != 2 * len(CLIPS) + 1 or
                any(archive.read(name) != data for name, data in files.items())):
            raise ValueError("Gesture archive mismatch")
    return dest


def digest(data):
    return hashlib.sha256(data).hexdigest()


def locate(root, key):
    filename, expected = FILES[key]
    directory = "mods" if filename.endswith(".jar") else "shaderpacks"
    # Never crawl saves, logs, account files, or the rest of the drive.
    candidates = [root / filename, root / directory / filename]
    for instances in (root / "versions", root):
        if instances.is_dir():
            candidates.extend(d / directory / filename for d in sorted(instances.iterdir()) if d.is_dir())
    for p in candidates:
        if p.is_file() and p.stat().st_size < 100_000_000:
            data = p.read_bytes()
            if digest(data) == expected:
                return data
    raise FileNotFoundError(f"缺少经实测的原版文件，或其 SHA-256 不匹配 • {filename} / {expected}")


def resources(source, root, combat, light, art=None, emotes=False):
    with ZipFile(source) as jar:
        if (b"m_" not in jar.read("cn/blockcrown/Battle.class") or
                f'version="{VERSION}"'.encode() not in jar.read("META-INF/mods.toml") or
                any(n.startswith(("cn/blockcrown/Survey","cn/blockcrown/Smoke")) for n in jar.namelist()) or
                not {"cn/blockcrown/Harbour.class","cn/blockcrown/StreetLife.class",
                     "cn/blockcrown/client/HarbourSounds.class","cn/blockcrown/client/EpicArmour.class",
                     "cn/blockcrown/sim/Visage.class","cn/blockcrown/client/VisageEditor.class",
                     "cn/blockcrown/client/VisageLook.class","cn/blockcrown/client/EmoteBridge.class",
                     "cn/blockcrown/client/EmoteSignal.class","cn/blockcrown/client/CampaignType.class"}.issubset(jar.namelist())):
            raise ValueError("请选择正式构建的 " + BASE)
    items = {"mods/" + BASE: source.read_bytes()}
    additions = ("animator", "emotes") if emotes else ()
    for key in dict.fromkeys(COMBAT[combat] + LIGHT[light] + additions):
        name = FILES[key][0]
        dest = "mods/" if name.endswith(".jar") else "shaderpacks/"
        items[dest + name] = locate(root, key)
    options = [
        "version:3465", "lang:zh_cn", "enableVsync:false", "maxFps:90", "guiScale:2",
        "renderDistance:9", "simulationDistance:5", "onboardAccessibility:false",
        "showAutosaveIndicator:true", "key_key.blockcrown.map:key.keyboard.m",
        "key_key.blockcrown.order:key.keyboard.g", "key_key.blockcrown.group:key.keyboard.h",
        "key_key.blockcrown.charge:key.keyboard.x", "key_key.blockcrown.wall:key.keyboard.z",
        "key_key.blockcrown.bash:key.keyboard.r", "key_key.blockcrown.signal:key.keyboard.j",
    ]
    order = ["vanilla", "mod_resources"]
    if art is not None:
        import atelier
        art = Path(art)
        if art.name != atelier.NAME:
            raise ValueError("请选择 " + atelier.NAME)
        atelier.inspect(art)
        items["resourcepacks/" + atelier.NAME] = art.read_bytes()
        order.append("file/" + atelier.NAME)
    if emotes:
        items["resourcepacks/" + WHEEL] = wheel_pack()
        order.append("file/" + WHEEL)
    if art is not None or emotes:
        options.extend(["resourcePacks:" + json.dumps(order, separators=(",", ":")),
                        "incompatibleResourcePacks:[]"])
    if emotes:
        items.update(emote_files())
        options.extend(["key_key.emotecraft.fastchoose:key.keyboard.y",
                        "key_key.emotecraft.stop:key.keyboard.right.bracket", "key_key.emotecraft.debug:key.keyboard.unknown"])
    if combat == "epic":
        options.extend(["key_key.epicfight.switch_mode:key.keyboard.v",
                        "key_key.epicfight.dodge:key.keyboard.b",
                        "key_key.epicfight.lock_on:key.keyboard.left.alt"])
        items["config/epicfight-client.toml"] = (
            "[ingame]\n\tfilter_animation = false\n\tuse_animation_shader = false\n"
            "\tfirst_person_model = false\n\tcamera_auto_switch = true\n"
            "\tenable_laser_pointer = false\n\tshow_target_indicator = false\n"
            '\thealth_bar_show_option = "NONE"\n').encode()
    if light in ("sun", "mist"):
        options.extend(["key_iris.keybind.reload:key.keyboard.unknown",
                        "key_iris.keybind.shaderPackSelection:key.keyboard.o",
                        "key_iris.keybind.toggleShaders:key.keyboard.f8"])
        items["config/oculus.properties"] = (
            "colorSpace=SRGB\ndisableUpdateMessage=true\nenableDebugOptions=false\n"
            "maxShadowRenderDistance=8\nshaderPack=" + FILES[light][0] + "\nenableShaders=true\n").encode()
    assigned = [line.rsplit(":",1)[-1] for line in options
                if line.startswith("key_") and not line.endswith(".unknown")]
    if len(set(assigned)) != len(assigned):
        raise ValueError("Two profile actions share a key")
    items["options.txt"] = ("\n".join(options) + "\n").encode()
    return items


def pack(source, root, out, combat, light, art=None, emotes=False):
    title = f"BlockCrown-{VERSION}-{combat}-{light}" + ("-atelier" if art else "") + ("-emotes" if emotes else "")
    manifest = {"name": title, "version": VERSION, "author": "BlockCrown",
                "manifestType": "minecraftModpack", "manifestVersion": 1, "files": [],
                "minecraft": {"version": GAME, "modLoaders": [{"id": "forge-" + FORGE, "primary": True}]},
                "overrides": "overrides"}
    files = resources(source, root, combat, light, art, emotes)
    entries = {"manifest.json": json.dumps(manifest, indent=2).encode()}
    entries.update({"overrides/" + n: data for n, data in files.items()})
    out.mkdir(parents=True, exist_ok=True)
    dest = out / (title + ".zip")
    if dest.exists():
        with ZipFile(dest) as old:
            if sorted(old.namelist()) == sorted(entries) and all(old.read(n) == data for n, data in entries.items()):
                print(f"已核验 {dest}")
                return dest
        raise FileExistsError(f"保留已有文件，请指定另一个 --out 目录 • {dest}")
    with tempfile.TemporaryDirectory(dir=out) as folder:
        tmp = Path(folder) / "import.zip"
        with ZipFile(tmp, "w", ZIP_STORED) as target:
            for name, data in entries.items():
                target.writestr(name, data)
        with ZipFile(tmp) as check:
            if check.testzip() or sorted(check.namelist()) != sorted(entries) or any(
                    check.read(n) != data for n, data in entries.items()):
                raise RuntimeError("本机包校验失败")
        with tmp.open('rb') as verified, dest.open('xb') as output:
            shutil.copyfileobj(verified, output)
    print(dest, digest(dest.read_bytes()))
    return dest


if __name__ == "__main__":
    ap = ArgumentParser(description=__doc__)
    ap.add_argument("--root", type=Path, default=ROOT.parents[1] / ".minecraft",
                    help="本机 .minecraft、实例根目录或已备齐所有文件的目录")
    ap.add_argument("--jar", type=Path, help="指定本次要打包的正式模组 JAR")
    ap.add_argument("--out", type=Path, default=ROOT / ".localbuild" / "private")
    ap.add_argument("--combat", choices=(*COMBAT, "all"), default="all")
    ap.add_argument("--light", choices=(*LIGHT, "auto"), default="auto")
    ap.add_argument("--art", type=Path, help="预载《暮铁与亚麻》的资源包 ZIP")
    ap.add_argument("--emotes", action="store_true", help="加入本机 Emotecraft、Player Animator 与八项战役手势")
    args = ap.parse_args()
    if args.jar is None:
        published, built = ROOT/"release"/BASE, ROOT/"build"/"libs"/BASE
        if published.is_file() and built.is_file() and digest(published.read_bytes()) != digest(built.read_bytes()):
            ap.error("发行版与本地构建同名但内容不同，请使用 --jar 指定要导入的文件")
        args.jar = published if published.is_file() else built
    for k in (COMBAT if args.combat == "all" else (args.combat,)):
        pack(args.jar, args.root, args.out, k, PRESET[k] if args.light == "auto" else args.light, args.art, args.emotes)
    print("仅供本机导入新实例。请勿公开分发含其他作者文件的本机包。")
