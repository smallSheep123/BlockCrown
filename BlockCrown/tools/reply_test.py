"""Exercise the actual Forge Reply codec and caption layouts without launching Minecraft.

Use JDK 17. Reads the generated Gradle classpath when present. For an offline
build, run tools/local_build.py --prepare separately and supply --libraries.
No build task, install, download, profile or saved world is used by this test.
"""

import argparse
import os
from pathlib import Path
import subprocess
import tempfile

import local_build as local


def dependencies(options):
    path = options.classpath or local.ROOT / "build/classpath/runClient_minecraftClasspath.txt"
    if not options.libraries and not options.client and path.is_file():
        jars = [Path(line.strip()) for line in path.read_text("utf-8-sig").splitlines() if line.strip()]
        if jars and all(jar.is_file() for jar in jars):
            return jars
        if options.classpath:
            raise SystemExit(f"Missing dependencies in {path}")
    if options.classpath:
        raise SystemExit(f"Missing classpath file: {path}")
    dev = options.client or local.DEV
    if not dev.is_file():
        raise SystemExit("Supply --classpath with a generated Forge classpath (one path per line), "
                         "or prepare local_build.py --prepare and supply --libraries.")
    local.libraries = (options.libraries or local.ROOT.parents[1] / ".minecraft/libraries").resolve()
    jars = [dev, *map(local.artifact, local.LIBS), local.artifact("net.minecraftforge:mergetool:1.1.5", "-api.jar")]
    jars.extend(p for dep in local.EXTRAS if (p := local.artifact(dep, required=False)).is_file())
    return jars


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--classpath", type=Path, help="Forge userdev classpath file, one jar per line")
    parser.add_argument("--client", type=Path, help="Offline client-dev.jar")
    parser.add_argument("--libraries", type=Path, help="Offline Forge libraries directory")
    options = parser.parse_args()
    if options.classpath and (options.client or options.libraries):
        parser.error("choose either --classpath or the offline client/libraries")
    cp = os.pathsep.join(p.resolve().as_posix() for p in dependencies(options))
    src = local.ROOT / "src/main/java"
    tools = local.ROOT / "tools"
    local.OUT.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="reply-", dir=local.OUT) as tmp:
        # JDK argfiles avoid Windows command-line limits and preserve paths with spaces.
        out = Path(tmp)
        (out / "compile.args").write_text(f'-classpath "{cp}"\n', encoding="utf-8")
        (out / "check.args").write_text(f'-classpath "{out.as_posix()}{os.pathsep}{cp}"\n', encoding="utf-8")
        subprocess.run(["javac", "-J-XX:ActiveProcessorCount=1", "-J-Xmx320m", "--release", "17",
                        "-encoding", "UTF-8", "-proc:none", "-sourcepath", src, "@compile.args", "-d", out,
                        src / "cn/blockcrown/client/ChapterCaption.java", src / "cn/blockcrown/client/RelayCaption.java",
                        src / "cn/blockcrown/client/FieldReply.java", src / "cn/blockcrown/Net.java",
                        tools / "CheckReplies.java", tools / "CheckCaptionPages.java"], cwd=tmp, check=True)
        subprocess.run(["java", "-XX:ActiveProcessorCount=1", "-Xmx128m", "-Dfile.encoding=UTF-8",
                        "@check.args", "cn.blockcrown.CheckReplies"], cwd=tmp, check=True)


if __name__ == "__main__":
    main()
