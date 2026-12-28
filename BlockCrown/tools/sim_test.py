"""Run the Java 17 campaign tests and the 100-day reference simulation offline.

Usage: python tools/sim_test.py [--gson /path/to/gson.jar] [--quick | --portraits | --upgrade OLD_JAR NEW_JAR | --upgrade-military OLD_JAR NEW_JAR]
No third-party Python package, Minecraft installation or Forge runtime is needed.
"""
from argparse import ArgumentParser
import os
from pathlib import Path
import shutil
import subprocess
import tempfile


ROOT = Path(__file__).resolve().parents[1]
CLASS_DIR = ROOT / "build" / "sim-test"


def tool(name):
    java_home = os.getenv("JAVA_HOME")
    if java_home:
        file = Path(java_home) / "bin" / (name + (".exe" if os.name == "nt" else ""))
        if file.is_file():
            return str(file)
    file = shutil.which(name)
    if not file:
        raise SystemExit(f"Missing {name}. Install JDK 17 or set JAVA_HOME.")
    return file


def gson_jar():
    libraries = [ROOT.parent.parent / ".minecraft" / "libraries"]
    if os.getenv("APPDATA"):
        libraries.append(Path(os.environ["APPDATA"]) / ".minecraft" / "libraries")
    for root in libraries:
        for version in ("2.10", "2.10.1", "2.8.9"):
            file = root / "com/google/code/gson/gson" / version / f"gson-{version}.jar"
            if file.is_file():
                return file
    cache = Path(os.getenv("GRADLE_USER_HOME", Path.home() / ".gradle"))
    for file in sorted((cache / "caches/modules-2/files-2.1/com.google.code.gson/gson").glob("*/*/gson-*.jar")):
        if not file.name.endswith(("-sources.jar", "-javadoc.jar")):
            return file
    return None


def check_upgrade(older, current, gson, driver):
    # Never combine versions in one class loader. Keep old campaign data on an
    # in-memory pipe rather than opening a save or using the shell's encoding.
    with tempfile.TemporaryDirectory(prefix="tales-", dir=CLASS_DIR) as out:
        cp = os.pathsep.join([str(current), str(gson)])
        subprocess.run([tool("javac"), "--release", "17", "-encoding", "UTF-8", "-proc:none",
                        "-cp", cp, "-d", out, str(ROOT / "tools" / (driver + ".java"))], check=True)

        def vm(jar, mode):
            path = os.pathsep.join((out, str(jar), str(gson)))
            main = "cn.blockcrown.sim.CheckTales" if driver == "CheckTales" else driver
            return [tool("java"), "-Xmx512m", "-Dfile.encoding=UTF-8", "-cp", path, main, mode]

        old = subprocess.run(vm(older, "write"), stdout=subprocess.PIPE, check=True)
        subprocess.run(vm(current, "read"), input=old.stdout, check=True)


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--gson", type=Path, help="Optional trusted local Gson jar for save tests")
    parser.add_argument("--quick", action="store_true", help="Skip 100-day simulations")
    parser.add_argument("--portraits", action="store_true", help="Only check appearance, greetings and portrait pixels")
    parser.add_argument("--upgrade", type=Path, nargs=2, metavar=("OLD_JAR", "NEW_JAR"),
                        help="Only test 0.3.3 companion upgrades, using two trusted local game JARs")
    parser.add_argument("--upgrade-military", type=Path, nargs=2, metavar=("OLD_JAR", "NEW_JAR"),
                        help="Test migration from the 0.3.4 military register with isolated game JARs")
    args = parser.parse_args()
    CLASS_DIR.mkdir(parents=True, exist_ok=True)
    upgrades = args.upgrade or args.upgrade_military
    if upgrades:
        if args.quick or args.portraits or (args.upgrade and args.upgrade_military):
            parser.error("Choose a single upgrade test, optionally with --gson")
        jar = args.gson or gson_jar()
        if not jar or not jar.is_file() or not all(p.is_file() for p in upgrades):
            parser.error("The upgrade test needs the old and new mod JARs and Gson")
        check_upgrade(upgrades[0].resolve(), upgrades[1].resolve(), jar.resolve(),
                      "CheckMilitaryUpgrade" if args.upgrade_military else "CheckTales")
        return
    suites = ("VisageChecks", "CourtesyChecks")
    if not args.portraits:
        suites = ("CampaignTest", "RuleChecks", "LifecycleChecks", "ServiceContinuityChecks",
                  "FrontierChecks", "StoryChecks", "BearingChecks", "CivicChecks", "HarbourChecks",
                  "CoastChecks", "SurveyChecks", "AftermathChecks", "BowShotChecks", "FencingChecks",
                  "PracticeGroundChecks", "MusterChecks", "WarCouncilChecks", "EstatesChecks",
                  "FrontChecks", "FrontReturnChecks", "StatecraftChecks", "PersonStoryChecks", "ChapterTaskChecks", "StoryContinuityChecks", "TradeRouteChecks", "CompanionDutyChecks", "CompanionGrowthChecks", "CrownMemoryChecks", "PostChecks", "FieldSuccessionChecks", "SuccessionChecks", "SecondCrisesChecks",
                  "TreatyBookChecks", "AssemblyChecks", "AfterwordChecks", "DecreesChecks", "ChartWireChecks",
                  "ReliefWatchChecks",
                  "ColumnContactChecks",
                  "CourtshipChecks",
                  "SiegeChecks", "RidingLineChecks", "NavalChecks", "EnterpriseChecks", "FamilyChecks", "RelationsChecks", "TalentChecks", "TourneyChecks", "ChildResidenceChecks", "SingleAdoptionChecks", "ChildCodaChecks", "TownHouseChecks", "FamilyPlanningChecks", "FamilyTalkChecks", "WeddingPlanChecks", "FamilyFreedomChecks", "FamilySceneChecks", "FamilyGrowthChecks", "HomeStayChecks", "MarketQuoteChecks", "ProfessionChecks", "RanksTalkChecks", "ReportLinesChecks", "NavalSpeechChecks", "SiegeVoiceChecks", "ServicePatrolChecks", "WarVoicesChecks", "NavalHookChecks", "ForestCanopyChecks", "CampVoicesChecks", "WindlassChecks", "FieldCommandChecks", "NavalFireChecks", "CommerceChecks", "LocalTradeChecks", "NavalDeckChecks", "GateLatchChecks", "NavalWreckChecks", "ExileMarchChecks", "MarketAccessChecks", "ServiceColoursChecks", "LongContactChecks", "FamilyTableChecks", "NavalBeaconChecks", "ReliefChecks", "CompanyLedgerChecks", "FieldCourageChecks", "RoadSkirmishChecks", "InterceptionChecks", "OutcomeChecks", "NavalCrewChecks", "NavalScreenChecks", "GangwayChecks", "NavalPermitChecks", "NavalInvoiceChecks", "WishChecks", "HoardingChecks", "ProvisionsChecks", "NavalGuardChecks", "ExchangeChecks", "DispatchesChecks", "OarsmanChecks", "FieldOrderChecks", "DefenceParleyChecks", "NavalCallChecks", "NavalWakeChecks", "CampaignCouncilChecks", "SiegeCallsChecks", "RampartChecks", "PrizeChecks", "QuayChecks", "ServiceCreditChecks", "LadderChecks", "TackChecks", "SiegeColumnChecks", "DeploymentChecks", "AttritionChecks", "PayrollChecks", "HelmChecks", "SkirmishLineChecks", "GateDrillChecks", "WagonChecks", "ParoleChecks", "SunCourtChecks", "CharterChecks", "DisciplineChecks", "FreightChecks", "SalvageChecks", "SpoilsChecks", "TrainingChecks", "FortSupplyChecks", "GovernorChecks", "RaidChecks", "SmithChecks", "NavalHandsChecks", "BarracksChecks", "NavalWorldChecks", "EntrenchmentChecks", "WardChecks", "FieldSignalChecks", "FieldRecordChecks", "LineupChecks", "ComradeChecks", "RosterChecks", "PersonalServiceChecks", "WarInfluenceChecks", "CrossingChecks", "FerryChecks", "SupplyChecks", *suites)
    main_src = ROOT / "src/main/java/cn/blockcrown"
    test_src = ROOT / "src/test/java/cn/blockcrown"
    sources = [str(f) for f in sorted((main_src / "sim").glob("*.java"))]
    sources.extend(str(f) for f in sorted((test_src / "sim").glob("*.java"))
                   if not args.portraits or f.stem in suites or f.stem in {"SignedEdition", "PersonStoryChecks", "CrownMemoryChecks"})
    # The portrait rasterizer is pure Java. Do not pull in the Minecraft renderer.
    sources.extend((str(main_src / "client/VisagePaint.java"), str(test_src / "client/VisagePaintChecks.java")))
    # This pure portrait test observes the same campaign states as the standalone
    # crown suite. The latter stays independent of all client classes.
    sources.extend((str(main_src / "client/CompanionDelivery.java"),
                    str(test_src / "client/CompanionDeliveryChecks.java")))
    sources.extend((str(main_src / "client/HousePattern.java"), str(main_src / "client/HouseMotion.java"),
                    str(test_src / "client/HousePatternChecks.java"), str(main_src / "client/CivicPattern.java"),
                        str(test_src / "client/CivicPatternChecks.java")))
    sources.extend((str(main_src / "client/EngineHands.java"), str(main_src / "client/BattlePose.java"), str(main_src / "client/FieldWorkPose.java"),
                    str(test_src / "client/ExchangePoseChecks.java"),
                    str(test_src / "client/FieldWorkPoseChecks.java"), str(test_src / "client/BatteryChecks.java")))
    if not args.portraits:
        sources.extend((str(ROOT / "tools/CheckManuscript.java"), str(main_src / "client/CameraClearance.java"),
                        str(test_src / "client/CameraClearanceChecks.java")))
    # Keep the Windows command line short even when the checkout path is long.
    # javac resolves source paths in an argument file relative to its own cwd.
    with tempfile.TemporaryDirectory(dir=CLASS_DIR) as temp:
        argfile = Path(temp) / "sources.txt"
        argfile.write_text("".join('"' + Path(f).relative_to(ROOT).as_posix() + '"\n'
                                   for f in sources), encoding="utf-8")
        subprocess.run([tool("javac"), "--release", "17", "-encoding", "UTF-8", "-Xlint:all",
                        "-d", str(CLASS_DIR), "@" + str(argfile)], cwd=ROOT, check=True)
    classpath = [str(CLASS_DIR)]
    jar = args.gson or gson_jar()
    if jar:
        if not jar.is_file():
            parser.error("The provided Gson jar does not exist")
        classpath.append(str(jar.resolve()))
    cmd = [tool("java"), "-Xmx512m", "-Dfile.encoding=UTF-8", "-cp", os.pathsep.join(classpath)]
    if jar and not args.portraits:
        # The JSON ledger boundary has no Forge dependency. Keep the rest
        # of the suite runnable without an installed Gson.
        subprocess.run([tool("javac"), "--release", "17", "-encoding", "UTF-8", "-Xlint:all", "-proc:none",
                        "-cp", os.pathsep.join(classpath), "-d", str(CLASS_DIR),
                        str(main_src / "LedgerFields.java"), str(test_src / "FamilyLedgerChecks.java")],
                       cwd=ROOT, check=True)
        subprocess.run([*cmd, "cn.blockcrown.FamilyLedgerChecks"], cwd=ROOT, check=True)
    for suite in suites:
        subprocess.run([*cmd, "cn.blockcrown.sim." + suite], check=True)
    subprocess.run([*cmd, "cn.blockcrown.client.VisagePaintChecks"], check=True)
    subprocess.run([*cmd, "cn.blockcrown.client.CompanionDeliveryChecks"], cwd=ROOT, check=True)
    subprocess.run([*cmd, "cn.blockcrown.client.HousePatternChecks"], check=True)
    subprocess.run([*cmd, "cn.blockcrown.client.CivicPatternChecks"], check=True)
    subprocess.run([*cmd, "cn.blockcrown.client.ExchangePoseChecks"], check=True)
    subprocess.run([*cmd, "cn.blockcrown.client.FieldWorkPoseChecks"], check=True)
    subprocess.run([*cmd, "cn.blockcrown.client.BatteryChecks"], check=True)
    if not args.portraits:
        subprocess.run([*cmd, "cn.blockcrown.sim.ColumnLineChecks",
                        str(ROOT / "design/claude/36/军旅成长与人生.md")], check=True)
        subprocess.run([*cmd, "cn.blockcrown.sim.RoadDutyChecks",
                        str(ROOT / "design/claude/36/军令前线与四门实务.md"),
                        str(ROOT / "design/claude/36/押粮补交与三门实务.md")], check=True)
        subprocess.run([*cmd, "cn.blockcrown.client.CameraClearanceChecks"], check=True)
        subprocess.run([*cmd, "cn.blockcrown.sim.CheckManuscript",
                        str(ROOT / "design/claude/八十章人物台词.txt")], check=True)
    if not args.quick and not args.portraits:
        subprocess.run([*cmd, "cn.blockcrown.sim.CampaignBenchmark"], check=True)


if __name__ == "__main__":
    main()
