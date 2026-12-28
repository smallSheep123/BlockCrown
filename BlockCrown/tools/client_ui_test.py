"""Run headless client checks with Python 3.10+ and JDK 17.

    python tools/client_ui_test.py
    python tools/client_ui_test.py --only tabs
    python tools/client_ui_test.py --only tooltip
    python tools/client_ui_test.py --only market
    python tools/client_ui_test.py --only replies --classpath FILE

Reads an existing ForgeGradle classpath or a prepared offline client. Each run
starts with empty classes. No Gradle task, game, network or save is needed.
"""

import argparse
import os
from pathlib import Path
import subprocess
import sys
import tempfile

sys.dont_write_bytecode = True
from local_build import ROOT
from reply_test import dependencies
from sim_test import tool


DEFAULT_CP = ROOT / "build/classpath/runClient_minecraftClasspath.txt"
TESTS = {
    "market": ("cn.blockcrown.client.MarketReadoutChecks",
               ["src/test/java/cn/blockcrown/client/MarketReadoutChecks.java"]),
    "tooltip": ("cn.blockcrown.client.TooltipPlacementChecks",
                ["src/test/java/cn/blockcrown/client/TooltipPlacementChecks.java"]),
    "tabs": ("cn.blockcrown.client.CouncilTabsChecks",
             ["src/test/java/cn/blockcrown/client/CouncilTabsChecks.java"]),
    # CheckReplies also invokes CheckCaptionPages with the actual packet limits.
    "replies": ("cn.blockcrown.CheckReplies", ["tools/CheckReplies.java", "tools/CheckCaptionPages.java"]),
}


def classpath(options):
    if not options.client and not options.libraries:
        options.classpath = options.classpath or DEFAULT_CP
    try:
        jars = dependencies(options)
    except SystemExit as error:
        raise SystemExit(
            f"{error}\nUse --classpath FILE with an existing ForgeGradle "
            "runClient_minecraftClasspath.txt (one local dependency per line).\n"
            "Alternatively, with the offline Forge libraries already installed, run:\n"
            "  python tools/local_build.py --prepare --libraries DIR\n"
            "  python tools/client_ui_test.py --libraries DIR"
        ) from None
    return os.pathsep.join(p.resolve().as_posix() for p in jars)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--only", choices=TESTS, help="run just one suite (default: all)")
    parser.add_argument("--classpath", type=Path, help=f"ForgeGradle classpath file (default: {DEFAULT_CP.relative_to(ROOT)})")
    parser.add_argument("--libraries", type=Path, help="offline Forge libraries directory")
    parser.add_argument("--client", type=Path, help="override .localbuild/client-dev.jar for offline use")
    options = parser.parse_args()
    if options.classpath and (options.client or options.libraries):
        parser.error("choose either --classpath or the offline client/libraries")
    javac, java = tool("javac"), tool("java")
    cp = classpath(options)
    suites = [TESTS[options.only]] if options.only else list(TESTS.values())
    sources = [ROOT / name for _, files in suites for name in files]
    for source in sources:
        if not source.is_file():
            raise SystemExit(f"Missing check: {source}. Use the complete source archive.")

    scratch = ROOT / ".localbuild/client-ui"
    scratch.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=scratch, prefix="check-") as tmp:
        work = Path(tmp)
        (work / "classes").mkdir()
        # Keep the long dependency list off the Windows command line. Only look
        # up the production sources referenced by these checks, never build/classes.
        (work / "compile.args").write_text(f'-classpath "{cp}"\n', encoding="utf-8")
        (work / "run.args").write_text(f'-classpath "classes{os.pathsep}{cp}"\n', encoding="utf-8")
        print("Compiling client checks with JDK 17...", flush=True)
        subprocess.run([javac, "-J-XX:ActiveProcessorCount=1", "-J-Xmx320m", "-J-Dfile.encoding=UTF-8",
                        "-J-Djava.io.tmpdir=" + tmp, "--release", "17", "-encoding", "UTF-8", "-proc:none",
                        "-sourcepath", ROOT / "src/main/java", "@compile.args", "-d", "classes", *sources],
                       cwd=work, check=True)
        for main_class, _ in suites:
            subprocess.run([java, "-XX:ActiveProcessorCount=1", "-Xmx160m", "-Dfile.encoding=UTF-8",
                            "-Djava.awt.headless=true", "-Djava.io.tmpdir=" + tmp, "-Duser.home=" + tmp,
                            "-ea", "@run.args", main_class], cwd=work, check=True)


if __name__ == "__main__":
    try:
        main()
    except subprocess.CalledProcessError as error:
        raise SystemExit(f"{Path(error.cmd[0]).name} failed (exit {error.returncode}). "
                         "Check the output above, JAVA_HOME (JDK 17) and the local Forge classpath.") from None
