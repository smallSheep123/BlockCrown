"""Check the production jar and assemble the public release. Run after gradlew build."""
import argparse
import atelier
import profiles
import hashlib
import json
import os
import sys
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import zipfile
from local_build import PROP, ROOT, active_resource

VERSION=PROP["mod_version"]
MOD=PROP["mod_id"]
JAR=f"{MOD}-{VERSION}.jar"
SOURCE=f"BlockCrown-{VERSION}-project.zip"
BASE=ROOT/"src/main/resources"
TOP={"README.md","DESIGN.md","ART.md","ARTWORK.md","API.md","TESTING.md","gradle.properties",
     "gradlew","gradlew.bat","build.gradle","settings.gradle",".gitignore"}
TOOLS={"ArmsArt.java","HarvestArt.java","DistanceArt.java","Engraver.java",
       "forge_models.py","atelier.py","atelier/mark.png",*(p+".java" for p in atelier.PAINTERS),
       "local_build.py","MakeMappings.java","sim_test.py","subset_font.py","ReliefPreview.java","FaceStudies.java",
       "FaceBook.java","atelier/faces.html","atelier/gestures.html","atelier/gestures.json","atelier/field.json",
       "EmoteWheel.java","emotes/radial.png","emotes/radial-light.png","EmoteArt.java",*(f"emotes/{clip}.{ext}" for clip in profiles.CLIPS for ext in ("json","png")),
       "CheckRuntime.java","CheckTales.java","CheckMilitaryUpgrade.java","CheckHouseUpgrade.java","upgrade_house.py","CheckManuscript.java","runtime_test.py","package_release.py","gallery.py","profiles.py","field_reel.py",
       "reply_test.py","client_ui_test.py","CheckReplies.java","CheckCaptionPages.java","trace_dialogue.py","linebook.py","dialogue_review.py","ordered_check.py","side_words.py","CompanyArt.java","CommissionStudy.java","OrderStudy.java","WorldSeasons.java"}

# Public scripts only. Never collect CLI transcripts, prompts or local test worlds.
MANUSCRIPT="八十章人物台词.txt"
STORY=(MANUSCRIPT,"人物对白_定稿.tsv","人物对白_主编说明.md","人物剧情总案.md","国家战争与世界局势.md","剧情统稿.md","四条战线细则.md",
       "主角成长线.md","跨国会盟与结局.md","战争策略与战局评估参考.md","政权更替与地方事务参考.md",
       "九场剧情战斗设计.md","十五个选项玩法与后续.md","毁约与归途补充对白.md","驿站与和议补充对白.md",
       "军旅与同袍_对照项目复审.md","八位伙伴_对照项目复审.md","八国战线_对照项目复审.md","跨线裁定_对照项目复审.md","五个实景_对照项目定稿.md","驿信联动_对照项目定稿.md","军伍与点名_实机复审定稿.md","实机战报与伙伴成长_复审定稿.md")

# Keep original sources for regression tests. Later decisions overlay these pages.
STORY+=tuple("36/"+file for file in (
    "人物对白_时序校勘.tsv","人物对白_情境校勘.tsv","同行与营中.md","军旅成长与人生.md",
    "军令前线与四门实务.md","押粮补交与三门实务.md","家事心愿裁定与补稿.md",
    "全书一审与触发定稿.md","全书二审战线国事.md","全书三审旅途实景.md",
    "实机美术复核.md","实机美术复验.md",*("美术与对白演出"+n+"审.md" for n in "三四五六七八九")))
EDITION=ROOT/"design/agy/36"
# Keep reproducible probes and their inputs alongside the corresponding reports.
EVIDENCE=(
    "448天世界与军令.md", "448天世界样本.tsv", "三种手领军令.md", "三种手领军令样本.tsv",
    "军令与晋升对照.md", "军令与晋升样本.tsv", "军务对白触发.md", "商旅与航海对白触发.md",
    "商路与海寇八种子.md", "围城与出海手册.md", "士兵与居民对白触发.md", "家族对白触发.md",
    "攻守与援军.md", "模型与帧时间.md", "航海与港口.md",
    *("海战弹道/"+n for n in ("README.md","replay.py","RunFleets.java","SightStats.java")),
    *("航路试验/"+n for n in ("README.md","平衡复核.md","BalanceProbe.java","BargainBench.java",
        "MerchantCareers.java","PassageBench.java","RigBench.java","VerifyHails.py",
        "careers.tsv","daunts-ab.tsv","daunts-probe.tsv","daunts.tsv","hail-careers.tsv",
        "hail-encounters.tsv","hail-probe.tsv","hall.tsv","passages.tsv","probe.tsv","rig.tsv","sea-after.tsv")),
)

def author_files():
    for name in ("改稿.tsv","逐卷核对.tsv","中文定稿索引.tsv","备注.tsv","人物对白_现行检索.tsv","复审.tsv",
                 "A1交印与收印.tsv","A2家中问话.tsv","A3取名与学艺.tsv","A4远行与立业.tsv","附卷-动作与本地化.tsv","补遗.tsv","图册题签.tsv"):
        if (EDITION/name).is_file():
            yield EDITION/name
    for f in sorted((EDITION/"逐卷").glob("*.txt")):
        if re.fullmatch("[A-Z][0-9]+",f.stem):
            yield f


def check(condition, detail):
    if not condition:
        raise ValueError(detail)


def inspect_gestures(jar):
    """Check the same wheel, optional bridge and contact sheet without loading the game."""
    assets=profiles.emote_files()
    profiles.wheel_pack()
    bridge=jar.read("cn/blockcrown/client/EmoteBridge.class")
    pages=json.loads(assets["config/emotecraft.json"])["fastmenu"]
    clips=profiles.CLIPS
    cues=json.loads((ROOT/"tools/atelier/gestures.json").read_text(encoding="utf-8"))
    check(len(clips)==len(set(clips))==8 and len(cues)>=8,"Incomplete first wheel")
    for page,order in enumerate((profiles.EMOTE_ORDER,profiles.LEGACY_ORDER)):
        check(len(set(order))==len(order)==8 and pages[str(page)]==dict(zip("01234567",order)),
              f"Invalid wheel page {page+1}")
        for uid in order:
            check(uid.encode("ascii") in bridge,"Missing facial expression binding for "+uid)
    seen=set()
    keys=angles=0
    for index,name in enumerate(clips):
        path="emotes/blockcrown-"+name
        icon=assets[path+".png"]
        check(icon not in seen,"Repeated gesture icon "+name)
        seen.add(icon)
        cue=cues[index]
        data=json.loads(assets[path+".json"])
        animation=data["emote"]
        frames=animation["moves"]
        check(name==cue["icon"] and data["name"]==cue["name"],"Mismatch with preview "+name)
        check(animation["beginTick"]==0 and animation["stopTick"]-animation["endTick"]==6
              and animation["endTick"]/20 <= cue["stop"]-cue["start"],"Bad timing "+name)
        keys+=len(frames)
        for part in ("head","torso","leftArm","rightArm"):
            axes=set().union(*(f[part] for f in frames))
            check(axes and axes<={"pitch","roll","yaw"},"Unexpected rotation "+name+"."+part)
            for axis in axes:
                check(frames[0][part].get(axis)==0 and abs(frames[-1][part][axis])<=4,
                      "Unfinished motion "+name+"."+part+"."+axis)
            for frame in frames:
                for value in frame[part].values():
                    check(type(value) in (int,float) and -180<=value<=180,
                          f"Bad angle {name}.{part} at tick {frame['tick']}")
                    angles+=1
    print(f"{len(seen)} gestures, {keys} keyframes, {angles} rotations, two wheel pages")


def inspect_jar(file):
    with zipfile.ZipFile(file) as jar:
        files=[name for name in jar.namelist() if not name.endswith("/")]
        names=set(files)
        check(len(files)==len(names) and jar.testzip() is None, "Bad or duplicate JAR entries")
        resources={path.relative_to(BASE).as_posix():path for path in BASE.rglob("*")
                   if path.is_file() and active_resource(path.relative_to(BASE).as_posix())}
        actual={s for s in names if not s.endswith(".class") and s!="META-INF/MANIFEST.MF"}
        check(actual==set(resources),f"Unexpected / missing resources {actual.symmetric_difference(resources)}")
        for name,path in resources.items():
            data=jar.read(name)
            check(data==path.read_bytes(),"Outdated "+name)
            if name.endswith((".json",".mcmeta")):
                obj=json.loads(data)
                if "/models/" in name or "/blockstates/" in name:
                    for key,value in obj.get("textures",{}).items():
                        if value.startswith(MOD+":"):
                            expected=f"assets/{MOD}/textures/{value.split(':')[1]}.png"
                            check(expected in names,expected)
                    for value in re.findall(r'"(?:model|parent)"\s*:\s*"blockcrown:([^"]+)"',data.decode()):
                        check(f"assets/{MOD}/models/{value}.json" in names,name+" "+value)
            if name.endswith(".png"):
                check(data.startswith(bytes.fromhex("89504e470d0a1a0a")),name)
        classes=names-actual-{"META-INF/MANIFEST.MF"}
        for name in classes:
            check(name.startswith("cn/blockcrown/") and name.endswith(".class"),name)
            check(not Path(name).name.startswith(("Smoke","Survey","Hinterland","FieldScenery","CheckManuscript")),name)
            check(int.from_bytes(jar.read(name)[6:8],"big")==61,"Not compiled for Java 17: "+name)
        for path in (ROOT/"src/main/java").rglob("*.java"):
            if path.name not in ("Hinterland.java","FieldScenery.java"):
                name=path.relative_to(ROOT/"src/main/java").with_suffix(".class").as_posix()
                check(name in names,name)
        check(f'version="{VERSION}"' in jar.read("META-INF/mods.toml").decode(),"Version mismatch")
        check("META-INF/licenses/NotoSerifSC-OFL.txt" in names, "Missing font license")
        check(all(f"assets/blockcrown/textures/entity/face_{i}.png" in names for i in range(32)),"Missing faces")
        for name in ("peers", "roadfolk", "crests"):
            atlas=f"assets/blockcrown/textures/gui/{name}.png"
            check({atlas,atlas+".mcmeta"} <= names, "Missing portrait or heraldry "+atlas)
            buf=jar.read(atlas)
            cols,rows={"peers":(4,4),"roadfolk":(4,2),"crests":(5,4)}[name]
            width,height=int.from_bytes(buf[16:20],"big"),int.from_bytes(buf[20:24],"big")
            check(width>=128*cols and height>=128*rows and abs(width*rows-height*cols)<=cols+rows,
                  f"Bad layout {atlas} {width}x{height}")
        epic=json.loads(jar.read("data/blockcrown/capabilities/weapons/lance.json"))
        better=json.loads(jar.read("data/blockcrown/weapon_attributes/lance.json"))
        check(epic["type"]=="epicfight:spear" and better["parent"]=="bettercombat:lance"
              and better["attributes"]["attack_range"]==4.25, "Missing combat profiles")
        inspect_gestures(jar)
        for opt in ("yesman/", "net/bettercombat/", "net/irisshaders/", "shaderpacks/",
                    "io/github/kosmx/", "dev/kosmx/", "emotes/"):
            check(not any(s.startswith(opt) for s in names),"External dependency inside mod")
        check(all(f"data/blockcrown/{s}/marches.json" in names for s in ("dimension","dimension_type")),"Missing dimension")
        check(re.search(rb"m_[0-9]+_",jar.read("cn/blockcrown/Battle.class")), "Expected production mappings")
        print(f"{len(classes)} classes, {len(actual)} resources, {file.stat().st_size:,} bytes")


def preview_test(file):
    # The production jar must expose exactly the same Java-only projection to the test.
    with tempfile.TemporaryDirectory(dir=ROOT/"build") as scratch:
        subprocess.run(["javac","--release","17","-encoding","UTF-8","-cp",file,
                        "-d",scratch,ROOT/"tools/ReliefPreview.java"],check=True)
        cp=os.pathsep.join((str(file),scratch))
        subprocess.run(["java","-Djava.awt.headless=true","-Xmx512m","-cp",cp,
                        "cn.blockcrown.client.ReliefPreview","143748"],cwd=scratch,check=True)


def face_book(file,folder):
    """Rebuild the offline portrait atlas from the exact published classes."""
    output=folder/f"人物志-{VERSION}.html"
    with tempfile.TemporaryDirectory(dir=ROOT/"build") as scratch:
        subprocess.run(["javac","--release","17","-encoding","UTF-8","-cp",file,
                        "-d",scratch,ROOT/"tools/FaceBook.java"],check=True)
        cp=os.pathsep.join((str(file),scratch))
        subprocess.run(["java","-Dfile.encoding=UTF-8","-Djava.awt.headless=true","-cp",cp,
                        "FaceBook",output],cwd=ROOT,check=True)
    page=output.read_text(encoding="utf-8")
    check(f"方块与王冠 {VERSION}" in page and page.count("data:image/png;base64,")==2
          and not re.search(r"\{\{(ATLAS|EYES|VERSION|FOLIO)\}\}",page),"Unfinished face book")
    return output


def check_manuscript(candidate):
    """Exercise every reply against the production classes in an isolated process."""
    with tempfile.TemporaryDirectory(dir=ROOT/"build") as work:
        subprocess.run(["javac","--release","17","-encoding","UTF-8","-proc:none","-cp",str(candidate),
                        "-d",work,str(ROOT/"tools"/"CheckManuscript.java")],check=True)
        subprocess.run(["java","-Xmx512m","-Dfile.encoding=UTF-8","-cp",os.pathsep.join((work,str(candidate))),
                        "cn.blockcrown.sim.CheckManuscript",str(ROOT/"design"/"claude"/MANUSCRIPT)],check=True)


def source_files():
    yield from author_files()
    for name in EVIDENCE:
        yield ROOT/"design"/"验证"/name
    for name in STORY:
        yield ROOT/"design"/"claude"/name
    for name in sorted(TOP):
        yield ROOT/name
    for name in ("gradle/wrapper/gradle-wrapper.jar","gradle/wrapper/gradle-wrapper.properties"):
        yield ROOT/name
    for name in sorted(TOOLS):
        yield ROOT/"tools"/name
    for folder in ("src/main/java","src/test/java","tools/smoke"):
        for file in sorted((ROOT/folder).rglob("*.java")):
            if file.name not in ("FieldScenery.java","Hinterland.java"):
                yield file
    for file in sorted(BASE.rglob("*")):
        if file.is_file() and active_resource(file.relative_to(BASE).as_posix()):
            yield file


def check_edition(home):
    # A progress check may leave volumes open. An installable release may not.
    subprocess.run([sys.executable,"-B","-X","utf8","tools/dialogue_review.py",
                    "--verify","design/agy/36","--full"],cwd=home,check=True)
    subprocess.run([sys.executable,"-B","-X","utf8","tools/ordered_check.py",
                    "--full","--supplement"],cwd=home,check=True)


def check_archive(package):
    names=package.namelist()
    expected={"BlockCrown/"+p.relative_to(ROOT).as_posix() for p in source_files()}
    check(len(set(names))==len(names) and set(names)==expected,"Duplicate or missing source path")
    check(package.testzip() is None,"Bad source zip")
    # Exercise the public files from a clean working directory.
    with tempfile.TemporaryDirectory(dir=ROOT/"build") as folder:
        root=Path(folder).resolve()
        for name in names:
            dest=(root/name).resolve()
            check(dest.is_relative_to(root/"BlockCrown"),"Unsafe archive path "+name)
            dest.parent.mkdir(parents=True,exist_ok=True)
            dest.write_bytes(package.read(name))
        home=root/"BlockCrown"
        for name in STORY:
            check((home/"design"/"claude"/name).is_file(),"Missing scenario "+name)
        check_edition(home)
        if (home/"design/agy/36/人物对白_现行检索.tsv").is_file():
            subprocess.run([sys.executable,"-B","-X","utf8","tools/trace_dialogue.py"],cwd=home,check=True)


def digest(file):
    return hashlib.sha256(file.read_bytes()).hexdigest()


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--verify-only",action="store_true")
    args=parser.parse_args()
    candidate=ROOT/"build/libs"/JAR
    inspect_jar(candidate)
    check_manuscript(candidate)
    check_edition(ROOT)
    preview_test(candidate)
    if args.verify_only:
        return
    target=ROOT/"release"
    target.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=ROOT/"build") as tmp:
        folder=Path(tmp)
        shutil.copyfile(candidate,folder/JAR)
        archive=folder/SOURCE
        with zipfile.ZipFile(archive,"w",zipfile.ZIP_DEFLATED,compresslevel=9) as output:
            for file in source_files():
                check(file.resolve().is_relative_to(ROOT) and file.is_file(),str(file))
                name="BlockCrown/"+file.relative_to(ROOT).as_posix()
                entry=zipfile.ZipInfo(name,(2026,1,1,0,0,0))
                entry.external_attr=(0o100755 if file.name=="gradlew" else 0o100644)<<16
                output.writestr(entry,file.read_bytes(),compress_type=zipfile.ZIP_DEFLATED,compresslevel=9)
        with zipfile.ZipFile(archive) as package:
            check_archive(package)
            print(f"{len(package.namelist())} source files, {archive.stat().st_size:,} bytes")
        art=atelier.build(folder)
        clips=profiles.originals(folder)
        book=face_book(candidate,folder)
        products=(JAR,SOURCE,art.name,clips.name,book.name)
        sums=f"SHA256SUMS-{VERSION}.txt"
        lines=[f"{digest(folder/name)}  {name}" for name in products]
        (folder/sums).write_text("\n".join(lines)+"\n",encoding="utf-8")
        for name in (*products,sums):
            (folder/name).replace(target/name)
        print("\n".join(lines))

if __name__=="__main__":
    main()
