"""Offline fallback for one installed Forge client. Run with Python 3.10+ and JDK 17.

    python tools/local_build.py --prepare
    python tools/local_build.py

Only the mod in .localbuild/dist is distributable. All other files are private
development inputs/cache. Does not run ForgeGradle, download or install anything.
"""

import argparse
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile


ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / ".localbuild"
PROP = dict(line.strip().split("=", 1)
            for line in (ROOT / "gradle.properties").read_text("utf-8").splitlines()
            if "=" in line and not line.startswith("#"))
MC = "1.20.1-20230612.114412"
FORGE = "1.20.1-47.4.10"
MAPPING = OUT / "named-srg.tsrg"
DEV = OUT / "client-dev.jar"
FML = ["net.minecraftforge:" + module + ":" + FORGE
       for module in ("fmlcore", "fmlloader", "javafmllanguage", "fmlearlydisplay")]
ASM = [f"org.ow2.asm:{m}:9.8" for m in ("asm", "asm-tree", "asm-commons", "asm-util", "asm-analysis")]
TOOLS = ["net.minecraftforge:ForgeAutoRenamingTool:1.0.6", "net.minecraftforge:srgutils:0.5.10",
         "net.sf.jopt-simple:jopt-simple:5.0.4", *ASM]
# Compile against known runtime dependencies only, never the player's mods directory.
LIBS = [*FML, *ASM, *"""
net.minecraftforge:eventbus:6.0.5 net.minecraftforge:forgespi:7.0.1
cpw.mods:modlauncher:10.0.9 cpw.mods:securejarhandler:2.1.10
com.google.code.gson:gson:2.10 com.google.guava:guava:31.1-jre
com.google.code.findbugs:jsr305:3.0.2 com.mojang:authlib:4.0.43
com.mojang:brigadier:1.1.8 com.mojang:datafixerupper:6.0.8 com.mojang:logging:1.1.1
com.ibm.icu:icu4j:71.1 it.unimi.dsi:fastutil:8.5.9 org.joml:joml:1.10.5
org.lwjgl:lwjgl:3.3.1 org.lwjgl:lwjgl-glfw:3.3.1 org.lwjgl:lwjgl-opengl:3.3.1
org.slf4j:slf4j-api:2.0.1 org.apache.logging.log4j:log4j-api:2.19.0
org.apache.commons:commons-lang3:3.12.0 org.apache.maven:maven-artifact:3.8.5
io.netty:netty-buffer:4.1.82.Final io.netty:netty-common:4.1.82.Final
io.netty:netty-transport:4.1.82.Final io.netty:netty-codec:4.1.82.Final
com.electronwill.night-config:core:3.6.4 com.electronwill.night-config:toml:3.6.4
""".split()]


EXTRAS = """
com.github.oshi:oshi-core:6.2.2 com.mojang:blocklist:1.0.10 com.mojang:text2speech:1.17.9
commons-io:commons-io:2.11.0 commons-codec:commons-codec:1.15 org.apache.commons:commons-compress:1.21
org.apache.httpcomponents:httpclient:4.5.13 org.apache.httpcomponents:httpcore:4.4.15
net.java.dev.jna:jna-platform:5.12.1 net.java.dev.jna:jna:5.12.1 org.apache.logging.log4j:log4j-core:2.19.0
io.netty:netty-handler:4.1.82.Final io.netty:netty-transport-classes-epoll:4.1.82.Final
org.lwjgl:lwjgl-stb:3.3.1 org.lwjgl:lwjgl-openal:3.3.1 org.lwjgl:lwjgl-tinyfd:3.3.1
org.jline:jline-reader:3.12.1 org.jline:jline-terminal:3.12.1 org.spongepowered:mixin:0.8.5
net.minecrell:terminalconsoleappender:1.2.0 ca.weblite:java-objc-bridge:1.1
""".split()


def artifact(coord, suffix=".jar", required=True):
    group, name, version = coord.split(":")
    path = libraries / group.replace(".", "/") / name / version / (name + "-" + version + suffix)
    if required and not path.is_file():
        raise SystemExit(f"Missing local dependency: {path}")
    return path


def remap(src, dst, development):
    log = OUT / ("prepare.log" if development else "reobf.log")
    args = ["java", "-Xmx1500m", "-cp", os.pathsep.join(map(str, tools)),
            "net.minecraftforge.fart.Main", "--threads", "4", "--map", MAPPING,
            "--input", src, "--output", dst]
    if development:
        args += ["--reverse", "--ann-fix", "--record-fix"]
    else:
        # FernFlower's optional notes are for decompilers, not runtime assets.
        args += ["--disable-abstract-param"]
    for path in dependencies if development else [DEV, *dependencies]:
        args += ["--lib", path]
    with log.open("wb") as out:
        result = subprocess.run(args, stdout=out, stderr=subprocess.STDOUT)
    if result.returncode:
        raise SystemExit(f"Remapping failed, see {log}\n" + log.read_text(errors="replace")[-1500:])


def prepare(temp):
    official = artifact("net.minecraft:client:" + MC, "-mappings.txt")
    merged = artifact("de.oceanlabs.mcp:mcp_config:" + MC, "-mappings-merged.txt")
    helper = ROOT / "tools/MakeMappings.java"
    client = [artifact("net.minecraftforge:forge:" + FORGE, "-client.jar"),
              artifact("net.minecraft:client:" + MC, "-srg.jar"),
              artifact("net.minecraftforge:forge:" + FORGE, "-universal.jar")]
    inputs = [official, merged, helper, Path(__file__), *client, *tools]
    if DEV.exists() and MAPPING.exists() and DEV.stat().st_mtime_ns >= max(p.stat().st_mtime_ns for p in inputs):
        return
    print("Preparing private Forge development classpath...", flush=True)
    subprocess.run(["java", "-Xmx1g", "-cp", tools[1], helper, official, merged, MAPPING], check=True)
    # The patched client shadows vanilla. This jar is only a local compile classpath.
    runtime = temp / "local-runtime.jar"
    with zipfile.ZipFile(runtime, "w") as dest:
        for jar in client:
            with zipfile.ZipFile(jar) as src:
                for name in src.namelist():
                    if name.endswith(".class") and name not in dest.NameToInfo:
                        dest.writestr(name, src.read(name))
    remap(runtime, temp / DEV.name, True)
    (temp / DEV.name).replace(DEV)


def active_resource(name):
    if name in {"data/blockcrown/dimension/field.json", "data/blockcrown/dimension_type/field.json"}:
        return False
    if name.startswith("assets/blockcrown/textures/gui/"):
        return Path(name).name.split(".")[0] not in {"desk", "chronicle", "ledger"}
    if name.startswith("assets/blockcrown/textures/entity/"):
        return Path(name).stem not in {"company", "courier", "merchant", "raider", "steel"}
    return True


def build(temp, java_dir, resources, destination):
    classes = temp / "classes"
    classes.mkdir()
    sources = sorted(f for f in java_dir.rglob("*.java") if f.name not in {"FieldScenery.java", "Hinterland.java"})
    if not sources:
        raise SystemExit(f"No Java sources in {java_dir}")
    cp = os.pathsep.join(map(str, [DEV, *dependencies]))
    # Avoid CreateProcess' length limit with the full set of campaign classes.
    paths = temp / "sources.args"
    paths.write_text("".join('"' + p.relative_to(java_dir).as_posix() + '"\n' for p in sources),
                     encoding="utf-8")
    subprocess.run(["javac", "--release", "17", "-encoding", "UTF-8", "-proc:none",
                    "-cp", cp, "-d", classes, "@" + str(paths)], cwd=java_dir, check=True)
    draft = temp / "named.jar"
    with zipfile.ZipFile(draft, "w", zipfile.ZIP_DEFLATED) as jar:
        for path in sorted(classes.rglob("*.class")):
            jar.write(path, path.relative_to(classes).as_posix())
        if resources:
            for path in sorted(resources.rglob("*")):
                if path.is_file() and active_resource(path.relative_to(resources).as_posix()):
                    if path.suffix in (".class", ".jar"):
                        raise SystemExit(f"Unexpected compiled resource: {path}")
                    jar.write(path, path.relative_to(resources).as_posix())
            if "META-INF/mods.toml" not in jar.namelist():
                raise SystemExit("Missing src/main/resources/META-INF/mods.toml")
    result = temp / "mod.jar"
    remap(draft, result, False)
    with zipfile.ZipFile(result) as mod, zipfile.ZipFile(draft) as original:
        if mod.testzip() or set(original.namelist()) != set(n for n in mod.namelist() if not n.endswith("/")):
            raise SystemExit("Unexpected reobfuscated jar contents")
    destination.parent.mkdir(parents=True, exist_ok=True)
    result.replace(destination)
    print(destination)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--libraries", type=Path, default=ROOT.parents[1] / ".minecraft/libraries")
    parser.add_argument("--prepare", action="store_true", help="Only create local compile classpath")
    options = parser.parse_args()
    if PROP["minecraft_version"] + "-" + PROP["forge_version"] != FORGE:
        raise SystemExit("This fallback only supports Forge " + FORGE)
    libraries = options.libraries.resolve()
    tools = list(map(artifact, TOOLS))
    dependencies = [*map(artifact, LIBS), artifact("net.minecraftforge:mergetool:1.1.5", "-api.jar")]
    dependencies.extend(p for coord in EXTRAS if (p := artifact(coord, required=False)).is_file())
    OUT.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=OUT) as working:
        temp = Path(working)
        prepare(temp)
        if options.prepare:
            print(DEV)
        else:
            filename = PROP["mod_id"] + "-" + PROP["mod_version"] + ".jar"
            build(temp, ROOT / "src/main/java", ROOT / "src/main/resources", OUT / "dist" / filename)
