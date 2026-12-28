"""Exercise actual 0.3.5 / 0.3.6 release ledgers in separate offline JVMs.

Needs Java 17, Gson 2.10 and local Forge 47.4.10 / MC 1.20.1 SRG libraries.
Does not launch Minecraft, run Gradle, or open an existing save.
Usage: python -B tools/upgrade_house.py OLD.jar NEW.jar --gson PATH_TO_GSON
The release CampaignData and Minecraft NBT implementation run unchanged.
Only Net.JSON is exposed by the harness instead of starting Forge networking.
"""
from argparse import ArgumentParser
from hashlib import sha256
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]


def tool(name):
    if os.environ.get("JAVA_HOME"):
        exe = Path(os.environ["JAVA_HOME"], "bin", name + (".exe" if os.name == "nt" else ""))
        if exe.is_file():
            return str(exe)
    return shutil.which(name) or name


def release(jar, expected, directory):
    with ZipFile(jar) as bundle:
        meta = bundle.read("META-INF/mods.toml").decode("utf-8")
    if not re.search(r'(?m)^version\s*=\s*"' + re.escape(expected) + r'"\s*$', meta):
        raise SystemExit(f"{jar} is not BlockCrown {expected}")
    # Fail closed on a changed initializer instead of assuming a stock Gson
    # instance would still exercise the release serializer.
    listing = subprocess.check_output(
        [tool("javap"), "-J-Duser.language=en", "-classpath", str(jar), "-p", "-c", "cn.blockcrown.Net"],
        cwd=directory).decode("ascii", errors="replace")
    start = listing.partition("static {};")[2]
    insns = re.findall(r"(?m)^\s*\d+: (.+)$", start)[:6]
    order = ("new", "dup", "invokespecial", "invokevirtual", "invokevirtual", "putstatic")
    targets = ("class com/google/gson/GsonBuilder", "", 'com/google/gson/GsonBuilder."<init>":()V',
               "com/google/gson/GsonBuilder.disableHtmlEscaping:()Lcom/google/gson/GsonBuilder;",
               "com/google/gson/GsonBuilder.create:()Lcom/google/gson/Gson;", "Field JSON:Lcom/google/gson/Gson;")
    if len(insns) != len(order) or not all(
        line.split()[0] == op and line.rstrip().endswith(target)
        for line, op, target in zip(insns, order, targets)
    ):
        raise SystemExit(f"Review the persistence codec before testing {jar}")
    print(f"Verified {expected} release Net.JSON, SHA256 {sha256(jar.read_bytes()).hexdigest()}", flush=True)


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("old", type=Path)
    parser.add_argument("new", type=Path)
    parser.add_argument("--gson", required=True, type=Path)
    parser.add_argument("--libraries", type=Path, help="Minecraft libraries root, inferred from Gson by default")
    parser.add_argument("--classpath", type=Path, help="Existing runClient_minecraftClasspath.txt")
    opt = parser.parse_args()
    old, new, gson = (p.resolve(strict=True) for p in (opt.old, opt.new, opt.gson))
    libraries = opt.libraries or next((p for p in gson.parents if p.name == "libraries"), None)
    if not libraries:
        parser.error("Use --libraries when Gson is outside the Minecraft libraries tree")
    runtime = opt.classpath or new.parents[1] / "classpath" / "runClient_minecraftClasspath.txt"
    mc = "1.20.1-20230612.114412"
    forge = "1.20.1-47.4.10"
    cp = [gson, libraries / "net/minecraftforge/forge" / forge / ("forge-" + forge + "-client.jar"),
          libraries / "net/minecraft/client" / mc / ("client-" + mc + "-srg.jar"),
          libraries / "net/minecraftforge/forge" / forge / ("forge-" + forge + "-universal.jar")]
    for entry in runtime.read_text(encoding="utf-8-sig").splitlines():
        lib = Path(entry.strip())
        if entry.strip() and not lib.name.startswith(("blockcrown-", "forge-", "gson-")):
            cp.append(lib)
    deps = [str(p.resolve(strict=True)) for p in cp]
    base = ROOT / ".localbuild" / "seaport36"
    base.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="house-upgrade-", dir=base) as directory:
        work = Path(directory)
        release(old, "0.3.5", work)
        release(new, "0.3.6", work)
        classes = work / "classes"
        classes.mkdir()

        def run(args):
            result = subprocess.run(args, cwd=work)
            if result.returncode:
                raise SystemExit(result.returncode)

        def classpath(mod):
            return os.pathsep.join((str(classes), str(mod), *deps))

        run([tool("javac"), "-J-XX:ActiveProcessorCount=2", "--release", "17", "-encoding", "UTF-8", "-proc:none",
             "-d", str(classes), "-cp", classpath(new), str(ROOT / "tools" / "CheckHouseUpgrade.java")])
        for mode, mod in (("write", old), ("read", new)):
            run([tool("java"), "-XX:ActiveProcessorCount=2", "-XX:TieredStopAtLevel=1",
                 "-Xmx512m", "-Dfile.encoding=UTF-8", "-cp", classpath(mod),
                 "cn.blockcrown.CheckHouseUpgrade", mode, str(mod)])


if __name__ == "__main__":
    main()
