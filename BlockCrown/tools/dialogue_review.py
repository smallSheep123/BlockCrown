"""Prepare read-only context and verify individually reviewed lines.

Use linebook.py --freeze before editing. The real content of a packet, not
the order in which its files were opened, determines its reference. A packet
does not count as reviewed just because it exists. Approval requires the
author's acknowledgement of the final section, plus the original or revised
words actually present in the source. This is an offline tool.
"""
from __future__ import annotations
from collections import Counter, defaultdict
import argparse
from dataclasses import dataclass
import json
from pathlib import Path
import re

from linebook import (ROOT, SCRATCH, CJK, Passage, read_rows, scan, sha,
                      locate, check_text, stage, text_hazard, reviews, live_index, align)

# Each profile is an editorial reading order. Every source row is counted
# independently, even if different people happen to share the same utterance.
SECTIONS = {
    "M": ("军旅与名册", "MusterRoll RanksTalk Cohort ColoursText ServiceColours Career RoadDuty ServicePath"),
    "F": ("战友与身后事", "Aftermath Courtesy FieldDeeds FieldRecord FieldRecordBook RoadWords UnitNotes"),
    "R": ("征兵与军饷", "Barracks BarracksBook Company TrainingRoll ArmyBook ArmyIndex ArmyProvisions CareerBook Roster TroopKit Wardrobe Lineup LineupBook Payroll PayrollBook"),
    "D": ("交涉与领主", "ParleyText Negotiation Audience Relations ParleyBook PeopleBook"),
    "V": ("同车夜话", "WagonLines Wagon WagonBook WagonTeam"),
    "P": ("旅伴见闻", "Roadfolk CompanionLines RoadVoices CampVoices Tales RoadSkirmish BirchInn TrailTrain"),
    "S": ("人物故事分支", "StoryVariants ChapterCaption ChapterTasks ChapterDocket ChapterResults Stories StoryBook StoryWork ChapterController"),
    "W": ("军议与国战", "CampaignVoices CampaignCouncil WarVoices WarCouncil WarPlans Strategy FieldOrders BattleBrief"),
    "X": ("战线与议和", "FrontLines FrontTreaties FrontReport FrontCrossing FrontActions FrontEvents FrontReturn Frontier SecondCrises"),
    "C": ("国政与领地", "Decrees Congress Estates Statecraft Coalitions Governor GovernorBook TreatyBook Realm CourtActs Compact Assembly Dominion"),
    "Z": ("归途和结局", "Afterword Homecoming"),
    "Y": ("求婚家信与荣誉", "Courtship FamilyPast FamilyJob FamilyLife FamilyGrowth FamilyPages FamilyTable FamilyWishes Household Honour HomeStay KinBook"),
    "T": ("城内生活与买卖", "Civic LocalTrade StreetLife Smithy TownPassage Commons ForgeBook"),
    "E": ("工坊车队与行商", "CargoBook Enterprise EnterpriseBook FerryBooks TradeGuide TradeRoutes SecretCargo OverlandContract RoadBook"),
    "A": ("攻城与守城", "SiegeVoices DefenceParley SiegeTerms SiegeCalls Siege SiegeBook SiegeDetail SiegeArtillery SiegeTrain SiegeWinch SiegeColumn SiegeAxes SiegeFires SiegeGallery SiegeLadders SiegeOil SiegePostern SiegeProjectiles SiegeRedoubt SiegeStairs GatePressure FortSupply BatteryOrder BatterySignals GunWindlass KeepOperation WatchPost"),
    "B": ("野战与俘虏", "FieldParley FieldMission FieldNerve FieldPlan FieldOfficers FieldPennant FieldIntercept FieldHunt FieldLineup FieldHud FieldOperation Battle CampBattle MountedRanks ColumnLines Spoils Parole ParoleBook WardBook Raid TrainingBook FieldHunt Discipline"),
    "N": ("海上交涉与桨手", "OarReplies Oarsman NavalText NavalSpeech LandingWords NavalCalls"),
    "H": ("海港与航行", "HarbourBook Naval NavalOperation NavalTraffic NavalPrize NavalSalvage NavalVoyage NavalCrew NavalFleet NavalHud TideBeach TideHunt TideOperation"),
    "L": ("人物身世与技艺", "Talents TalentsBook Professions Visage VisageEditor Soldier EmoteSignal EmoteBridge Tourney TourneyBook TourneyArena Practice"),
    "J": ("舆图与政务界面", "CampaignScreen Campaign Council CouncilBook CourtBook CampaignType CrownAtlas Bulletins Chronicle PostTerms Gazetteer Journey WorldAI Dispatches"),
}

# Gameplay variables, not historical author preferences. The personnel keys
# are from FamilyWords.variant(), FamilyPast and Household. UI always shows
# the actual action and consequences separately.
ROLES = "洛缇 汐铃 琳杉 葛瑞妲 维雪 安妮 莎琳 朵兰".split()
FAMILY = """索引中的数字为稿号，后面跟触发键和现有文字。同一组含不同人的话，签字选择和当面回应分列。
first 首次见面，street 路过，chat 交谈，write 来信。one 和 two 是两次委托。out 在外，end 办妥，fail 失约。fork 引出 askA/B/C 三种玩家选择和各自的 sayA/B/C 对方回应。不能同时发生。
mend 弥补，truth 坦白，clear 澄清，lie 隐瞒，confide 相告，yes no 结亲答复。approve doubt object 由长辈答复。远信、回家、外出、为领地做事可能发生在不同地方。家中有无子女、是否有封地由游戏决定。
flagA/B/C、kinA/B/C、crownA/B/C 为三次不同家庭分歧的各套答复。wish 是家中个人心愿，wait stop shut 的后果不同。counsel、elder、kid、siege 分别看家中商议、长辈在场、子女和围城。x 数字取决于已发生的其他人物剧情。具体触发和说话人以 sim/FamilyWords.java、Household.java、FamilyPages.java、FamilyTable.java、FamilyPast.java、FamilyLife.java、FamilyWishes.java 为准。"""
CONDITIONS = [
    "x1–3 已经办过芮娜第一件事。x4–12 与奥德里克第三次决定及保密承诺相关。x13–15 家属得知隐情。x16/17 王位变动。",
    "x1 灰帆·莫德第一件事，x2 老温在队。",
    "x1 伊蕾娜第一件事。x2 对应其第三次决定。x3–5 城镇不安全。x6–11 与赛尔和伊蕾娜第三次决定相关。x17/18 王位变动。x23/24 长辈被扣留，x25 主政者更替。",
    "x1 布岑随行。forkhouse 父亲被扣留，x7 已退职。",
    "x1 赫娅第一件事。x2 玩家曾隐瞒粮仓。x3–9 与 x10–16 是粮仓两种处置，顺序为 fork askABC sayABC。x21/22 王位变动。",
    "x1 已做老陶·安瑟第一件事。x2–8 对应家庭过去，与其第三次决定相关，顺序为 fork askABC sayABC。",
    "x1–7 战线第四场的裁定，顺序为 fork askABC sayABC。x8–11 泽娜第三章第3项选择。x12 看过用水簿。x20 泽娜在队并已到第二章。",
    "x1–7 阿莉芙主政，顺序为 fork askABC sayABC。x11/12 王位变动。x17 权力和封地已变。x18 乌岱在队。",
]
EXTRA = [18, 12, 19, 8, 22, 13, 16, 13]
NOTES = {
    "M": "按实际军职和在场的人读，参考 design/验证/军务对白触发.md 与 sim/MusterRoll.java。名单的事实、玩家的选项、战友亲口答复、历史记录各自独立。",
    "V": "同车夜话发生在两位特定旅伴同行时，各选项互斥。保留原段次序，写字和转述不由当事人开口。可在 sim/WagonLines.java 中逐场核对。",
    "N": "海上、回港、重返旧地和岸上再次见面时在场的人会变动。Oarsman 的当面判词与 14 日后的重逢分开。参考 sim/Oarsman.java 及 design/验证 下的海战和商人资料。",
    "T": "普通商人和城镇居民主要承担生活、交易和差事。角色身份、是否被围和商品库存等由程序决定。不要引入伙伴专属剧情。参考 design/验证/士兵与居民对白触发.md。",
    "D": "这是交涉中的提议、按性格、条件和交情决定的答复。需要明确说的是哪一件事。key 中的人名或立场、动作编号、答复列都不属于台词。",
    "A": "守城时既有当面喊话也有军报、征购、数字和按钮。敌我、内外与说话人以实际战况为准。参考 design/验证/军务对白触发.md。",
    "P": "来自 8 位有主线的旅伴与受托者。遇到物件、人物、先后关系，须核对 sim/StoryText.java 实际个人事件与 sim/StoryVariants.java 的变体。",
    "S": "对应 8 个旅伴、8 位将领和 8 位君主的 80 章触发变体。见 sim/StoryText.java、sim/StoryVariants.java 的分支和署名。",
    "Z": "结局只记下定局当时的世界、家人、旅伴和玩家的决定。各个结局可能互斥，需按 sim/Afterword.java 的实际触发来读。",
}

@dataclass
class Packet:
    code: str
    name: str
    intro: str
    rows: list[Passage]
    content: str

    def emit(self, directory):
        title = f"{self.code}　{self.name}"
        ref = sha(title + "\n" + self.content)[:10]
        count = len(self.rows)
        body = (title + "\n" + self.intro + "\n"
                "下列稿号以阿拉伯数字标出，@ 为项目文件，键与条件只供核对，◆为实跑后果。〖〗表示有技术依赖，"
                "修改这段须同步核验程序。\\n 为强制换行，前后空格用于相邻段拼接。\n"
                + self.content + "\n"
                + f"卷末　{self.code}　{count} 处　校验 {ref}\n")
        f = directory / (self.code + ".txt")
        if f.is_file() and f.read_text(encoding="utf8") != body:
            raise ValueError(f"frozen: {f}")
        f.write_bytes(body.encode("utf8"))
        return {"slug": self.code, "label": self.name, "stamp": ref,
                "hash": sha(body), "size": len(body), "chars": sum(len(CJK.findall(x.raw)) for x in self.rows),
                "ids": [x.number for x in self.rows]}


def family(rows, index):
    lead = EXTRA[index]
    groups = ("违背承诺", "错过婚期的信", "长辈未答复", "婚礼宾客")
    marks = "，".join("x"+str(lead+j)+" "+t for j,t in enumerate(groups))
    desc = FAMILY+"\n"+CONDITIONS[index]+"\n"+marks+"。"
    text = "\n".join(str(p.number)+"|"+p.tag.split(".")[1]+"|"+p.raw for p in rows)
    return Packet("H"+str(index), ROLES[index]+"与家人", desc, rows, text)


def report(path):
    if not path:
        return {}
    items = re.split(r"(?m)^(?=[CKG]\d+-\d+/\d+\t)", path.read_text(encoding="utf8"))[1:]
    effects = {}
    for record in items:
        parts = record.rstrip("\n").split("\t")
        if len(parts)!=13 or parts[0] in effects:
            raise ValueError(record[:80])
        # Include both the intended consequence and the server's confirmation.
        # Some mutually exclusive choices share the same diplomatic deed.
        effects[parts[0]] = parts[5]+"　"+parts[6].replace("\n"," / ")
        if parts[9]:
            effects[parts[0]]+="　实地 "+parts[9]
        if parts[8]!=parts[10]:
            when = "出发时先说结果栏，" if parts[0] in {
                "C1-2/3","C2-2/2","C4-2/3","C7-1/2","K4-3/3","G6-3/4"} else "因身份和局势分歧，"
            effects[parts[0]]+="　"+when+"本次结算实录 "+parts[10].replace("\n"," / ")
    if len(effects) != 230:
        raise ValueError("incomplete campaign trial")
    return effects


def plot(code, groups, effects):
    actors = "、".join(label for label in groups)
    desc = ("编号后是章节/选项/用途。C 是可招募的旅伴，K 是君主，G 是将领。引语在玩家选择之前。"
            "应下为等待办成的当下回复，结果为实际办妥或即时的答复。各个选项互斥。"
            "◆后为该选择的原设计注和实跑提示。文本以实际玩法为准，不能改动数值和事实。旧写法和缩写不要求沿用。"
            "需要查细节可见 sim/StoryText.java、sim/StoryVariants.java 和 sim/ChapterTasks.java。")
    entries = []
    content = []
    for actor, chunk in groups.items():
        content.append("@"+actor)
        for p in chunk:
            entries.append(p)
            slot, role = p.tag.split("/",1)
            content.append(str(p.number)+"|"+role+"|"+p.raw)
            if role.endswith("/选择"):
                key = slot.split()[0]+"-"+role.rsplit("/",1)[0]
                if effects:
                    content.append("◆"+effects[key])
    return Packet(code,actors,desc,entries,"\n".join(content))


def ordinary(code, label, note, groups):
    lines = []
    all_rows = []
    for filename, rows in groups:
        lines.append("@"+filename)
        last = None
        for p in rows:
            # File + source line locate the original expression. Keys in
            # the dialogue tables are more informative than Java line numbers.
            tag = p.tag
            if tag=="archive":
                tag="〖旧档保留 "+str(p.line)+"〗"
            elif tag=="silence":
                tag=f"〖停顿或沉默，保持原样 {p.line}〗"
            elif tag in {"comparison","char"}:
                tag = f"〖{p.line}〗"
            elif tag == "string":
                tag = "" if last==p.line else str(p.line)
            elif tag.endswith(".0"):
                tag = tag[:-2]
            lines.append(str(p.number)+"|"+tag+"|"+p.raw)
            all_rows.append(p)
            last = p.line
    return Packet(code,label, note + "\n编号之后为源码行号或对白表键。省略行号表示仍在上一条所在行。"
                  "同一行可能有多条互斥选项、原料标签或连续的短片段。"
                  "窄窗口需要保留短按钮。遇到不清楚的片段可按文件名和行号核对实际代码。", all_rows,"\n".join(lines))


def packets(rows, effects, size=11000):
    families = defaultdict(list)
    chapters = defaultdict(list)
    sources = defaultdict(list)
    for p in rows:
        tag = p.tag.split(".")
        if p.name=="FamilyWords" and len(tag)==3 and tag[0] in "01234567":
            families[int(tag[0])].append(p)
        elif p.name=="StoryText" and "/" in p.tag:
            chapters[p.tag.split("/",1)[0]].append(p)
        else:
            sources[p.name].append(p)
    for i,items in sorted(families.items()):
        yield family(items,i)
    labels = list(chapters)
    # Keep a whole branch with its own audience. Never split a story or put
    # the third chapter from one character under the next character's name.
    for n in range(0,len(labels),4):
        block = {key:chapters[key] for key in labels[n:n+4]}
        yield plot(f"Q{n//4}",block,effects)
    configs = list(SECTIONS.items())+[("U", ("其他说明及本地化", " ".join(sorted(sources))))]
    for prefix,(name,names) in configs:
        # Family member packets use H0-H7. Harbour packets use H81+.
        index = 81 if prefix=="H" else 1
        pack = []
        def ship():
            return ordinary(f"{prefix}{index:02}",name,NOTES.get(prefix,""),pack)
        load = 0
        for filename in names.split():
            group=sources.pop(filename,[])
            if not group:
                continue
            weight=sum(len(x.raw)+11 for x in group)
            if pack and load+weight>size:
                yield ship()
                index+=1
                pack=[]
                load=0
            # Keep speech blocks intact when a single table is large.
            if weight > size*1.5 and filename not in {"ParleyText","MusterRoll","WagonLines"}:
                for key,part in lineslices(group,size):
                    if pack:
                        yield ship()
                        index+=1
                        pack=[]
                        load=0
                    pack.append((filename,part))
                    load=sum(len(x.raw)+11 for x in part)
            else:
                pack.append((filename,group))
                load+=weight
        if pack:
            yield ship()
    if sources:
        raise ValueError(str(list(sources)))


def lineslices(entries, size):
    chunk = []
    area = 0
    for entry in entries:
        if chunk and area>=size and entry.line!=chunk[-1].line:
            yield chunk[0].line,chunk
            chunk=[]
            area=0
        chunk.append(entry)
        area+=len(entry.raw)+11
    if chunk:
        yield chunk[0].line,chunk

def safe_id(k):
    if not re.fullmatch(r"[a-zA-Z][\w-]{0,30}", k):
        raise ValueError(k)
    return k


def cast_rows(rows, incoming):
    # The new scenes have their own per-key contracts. In particular, these
    # lines were written as a single family exchange, not eight solo scenes.
    expected = {}
    for f in sorted(incoming.glob("A[1-9]*.tsv")):
        entries = f.read_text(encoding="utf8").splitlines()
        if entries[0]!="来源键\t人物号\t台词键\t定稿":
            raise ValueError(f.name)
        for item in entries[1:]:
            key,owner,name,words = item.split("\t")
            tag = owner+"."+name+".0"
            if tag in expected or not words.strip() or text_hazard(words):
                raise ValueError((item, f))
            expected[tag]=(f.stem,key,words)
    approved = {}
    for k,p in rows.items():
        if p.name!="FamilyWords" or p.tag not in expected:
            continue
        src,key,words = expected[p.tag]
        if words!=p.raw:
            raise ValueError((src,key,p.key,"not the author's words"))
        approved[k]=[src,key,sha(words)]
    if len(approved)!=len(expected):
        raise ValueError("An independent scene has an unresolved key")
    return approved


def independent(directory, rows, folder, freeze=False):
    cast=cast_rows(rows,folder)
    receipt=directory/"family.json"
    facts=json.dumps(cast,ensure_ascii=False,sort_keys=True,indent=1)+"\n"
    if receipt.exists():
        if facts!=receipt.read_text(encoding="utf8"):
            raise ValueError("The independent family scenes changed after commissioning")
    elif freeze:
        receipt.write_bytes(facts.encode("utf8"))
    elif cast:
        raise ValueError("Rebuild the packet manifest with the independent scenes first")
    return cast


def pack(sheet, report_path, size=11000):
    directory = SCRATCH / safe_id(sheet)
    directory.mkdir(parents=True,exist_ok=True)
    rows = read_rows(SCRATCH / (sheet+".jsonl"))
    index = {}
    cast=independent(directory,rows,ROOT/"design/agy/36",True)
    for bundle in packets([p for n,p in rows.items() if n not in cast], report(report_path), size):
        key=safe_id(bundle.code)
        if key in index or not bundle.rows:
            raise ValueError(key)
        index[key]=bundle.emit(directory)
    ids=[row for p in index.values() for row in p["ids"]]
    if sorted(ids+list(cast))!=sorted(rows):
        raise ValueError("missing or repeated passage")
    document=json.dumps(index,ensure_ascii=False,indent=1,sort_keys=True)+"\n"
    manifest=directory/"index.json"
    if manifest.is_file() and manifest.read_text(encoding="utf8")!=document:
        raise ValueError(f"sheet already used {sheet}")
    manifest.write_bytes(document.encode("utf8"))
    print(f"Pack {sheet}: {len(index)} packets, {len(ids)} slots plus {len(cast)} commissioned entries, {sum(p['chars'] for p in index.values())} CJK characters")
    print(" ".join(k+"="+str(len(v["ids"])) for k,v in index.items()))


def index_of(sheet):
    directory = SCRATCH / safe_id(sheet)
    manifest = json.loads((directory/"index.json").read_text(encoding="utf8"))
    for k,area in manifest.items():
        if k!=area["slug"] or sha((directory/(safe_id(k)+".txt")).read_text(encoding="utf8"))!=area["hash"]:
            raise ValueError(f"modified packet {k}")
    return manifest


def parse_verdict(area, text, source):
    # Approval is per packet and explicitly includes retained text. The
    # author's response must name the packet and its end reference.
    changes={}
    reasons={}
    mark=False
    for t in text.splitlines():
        if not t.strip() or t.strip().startswith(("~~~","```")):
            continue
        left,sep,right=t.partition("|")
        if not sep:
            raise ValueError("unrecognised line "+t[:80])
        if left=="审定":
            if mark or right!=f"{area['slug']}|{len(area['ids'])}|{area['stamp']}":
                raise ValueError("wrong end reference "+right)
            mark=True
        elif left=="注":
            k,sep,r=right.partition("|")
            if not sep or not k.isdigit() or int(k) not in area["ids"] or not r.strip():
                raise ValueError(t[:110])
            reasons[int(k)]=r.strip()
        else:
            if not left.isdigit() or int(left) not in area["ids"] or int(left) in changes:
                raise ValueError("unexpected or repeated location "+left)
            n=int(left)
            prior=source[n].raw
            # A joined phrase inherits the precise boundary whitespace of its source.
            front=prior[:len(prior)-len(prior.lstrip())]
            back=prior[len(prior.rstrip()):]
            after=front + right.strip() + back
            if text_hazard(after) or not after.strip():
                raise ValueError(str(n)+" control characters or blank")
            changes[n]=after
    if not mark:
        raise ValueError("no explicit decision at the end")
    return {k:v for k,v in changes.items() if source[k].raw!=v}, reasons


def receipt(sheet, packet, verdict, commit=False):
    manifest=index_of(sheet)
    rows=read_rows(SCRATCH/(sheet+".jsonl"))
    original=verdict.read_text(encoding="utf-8-sig")
    area=manifest[packet]
    edits,notes=parse_verdict(area,original,rows)
    held={}
    for n,after in edits.items():
        try:
            check_text(rows[n],after)
        except ValueError as why:
            held[n]=str(why)
    if held:
        for n in held:
            print(f"REVIEW {n} [{rows[n].key}] {held[n]}")
    active={n:t for n,t in edits.items() if n not in held}
    print(packet,"retained",len(area["ids"])-len(edits),"revised",len(edits),"notes",len(notes),"requires matching code",len(held))
    if notes:
        print("Check notes",sorted(notes))
    if active:
        stage(rows,active,commit)
    return edits,notes,held


def concordance(sheet, folder, full=False):
    manifest=index_of(sheet)
    rows=read_rows(SCRATCH/(sheet+".jsonl"))
    current=scan(final=full)
    cast=independent(SCRATCH/sheet,rows,folder.parent)
    decisions=reviews(folder.parent)
    expected={n:(r.path,r.tag,sha(r.raw),r.line) for n,r in rows.items()}
    owners={n:v[0] for n,v in cast.items()}
    filed=retained=changed=0
    skipped=[]
    for code,bundle in manifest.items():
        f=folder/(code+".txt")
        if not f.is_file():
            skipped.append(code)
            continue
        edits,notes=parse_verdict(bundle,f.read_text(encoding="utf-8-sig"),rows)
        filed+=len(bundle["ids"])
        retained+=len(bundle["ids"])-len(edits)
        changed+=len(edits)
        for n in bundle["ids"]:
            if n in owners:
                raise ValueError((code,n,"repeated credit"))
            owners[n]=code
            if n in edits:
                r=rows[n]
                expected[n]=(r.path,r.tag,sha(edits[n]),r.line)
    if decisions.keys()-owners.keys():
        raise ValueError(("review without first receipt",sorted(decisions.keys()-owners.keys())))
    live=live_index(expected,current,decisions)
    if full:
        bound=align(live,current)
    else:
        # Ignore only unfinished files in a progress check. Already signed
        # files keep their exact per-file slot alignment.
        paths={expected[n][0] for n in owners}
        bound=align({n:r for n,r in live.items() if r[0] in paths},
                    [p for p in current if p.path in paths])
    mismatch=[n for n in live if n in owners and sha(bound[n].raw)!=live[n][2]]
    for n in mismatch[:12]:
        print("unmatched",owners[n],n,rows[n].key)
    removed=len(rows)-len(live)
    ready=len(owners)-removed-len(mismatch)
    print("frozen",len(rows),"independent",len(cast),"read",filed,"retained",retained,"changed",changed,
          "present in source",ready,"reviews",dict(Counter(d.action for d in decisions.values())))
    print("not signed",skipped)
    print("Current spans outside these packets",len(current)-ready)
    if any(n in cast or n in decisions for n in mismatch) or full and (skipped or ready!=len(live)):
        raise ValueError(("unmatched or unapproved slots",len(live)-ready))
    return ready


def export(sheet,folder,outdir):
    manifest=index_of(sheet)
    source=read_rows(SCRATCH/(sheet+".jsonl"))
    confirmed=set()
    reviewed=[]
    changes=[]
    notes=[]
    headers="卷\t稿号\t文件\t位置\t原句\t定稿"
    for code,area in manifest.items():
        path=folder/(code+".txt")
        if not path.exists():
            continue
        raw=path.read_text(encoding="utf8")
        edits,review=parse_verdict(area,raw,source)
        if any(n in confirmed for n in area["ids"]):
            raise ValueError("A row belongs to two packets")
        confirmed.update(area["ids"])
        reviewed.append("\t".join([code,area["label"],str(len(area["ids"])),str(len(edits)),area["hash"],sha(raw)]))
        for n,v in sorted(edits.items()):
            row=source[n]
            fields=[code,str(n),row.name,row.tag,row.raw,v]
            if any("\n" in t or "\t" in t for t in fields):
                raise ValueError((n,fields))
            changes.append("\t".join(fields))
        for n,hint in sorted(review.items()):
            notes.append("\t".join([code,str(n),source[n].key,hint]))
    if not reviewed:
        raise ValueError("Nothing has been submitted")
    outdir.mkdir(exist_ok=True,parents=True)
    for name,entries in [
        ("改稿", [headers,*changes]),
        ("逐卷核对",["卷\t范围\t读过\t改写\t原卷 SHA-256\t答卷 SHA-256",*reviewed]),
        ("备注",["卷\t稿号\t出处\t复核理由",*notes])]:
        target=outdir/(name+".tsv")
        target.write_bytes(("\n".join(entries)+"\n").encode("utf8"))
    write_coverage(sheet,manifest,source,folder,outdir)
    print(len(reviewed),"packets",len(confirmed),"reviewed",len(changes),"changes",len(notes),"notes")


def check_cast(folder,source):
    """Read the four independent actor tables by key, even if an old line is retired."""
    found=checked=0
    lines=source.read_text(encoding="utf8").splitlines()
    keys=set()
    changes={d.tag:d for d in reviews(folder).values() if Path(d.path).stem=="FamilyWords"}
    for f in sorted(folder.glob("A[1-9]*.tsv")):
        entries=f.read_text(encoding="utf8").splitlines()
        if entries[0]!="来源键\t人物号\t台词键\t定稿":
            raise ValueError(f.name)
        for item in entries[1:]:
            key,owner,name,words=item.split("\t")
            if (owner,name) in keys or not words.strip() or text_hazard(words):
                raise ValueError(item)
            keys.add((owner,name))
            d=changes.get(owner+"."+name+".0")
            if d and d.old!=words:
                raise ValueError((owner,name,"different original family line"))
            prefix=owner+"|"+name+"|"
            matches=[s[len(prefix):] for s in lines if s.startswith(prefix)]
            expected=[] if d and d.removed else [d.target if d and d.action=="EDIT" else words]
            if matches!=expected:
                raise ValueError("Cast mismatch: "+f.name+" "+owner+" "+name)
            checked+=1
        found+=1
    print("cast packets",found,"checked against agreement",checked)
    return checked


def write_coverage(sheet,manifest,rows,folder,outdir):
    # Keep enough information to audit a source zip offline, without needing
    # the working copy of the linebook with every surrounding line of Java.
    lines=["稿号\t卷\t文件\t条目\t定稿 SHA-256"]
    home=SCRATCH/sheet
    cast=independent(home,rows,outdir)
    issued=set()
    for k,(src,key,digest) in cast.items():
        p=rows[k]
        lines.append(f"{k}\t{src}\t{p.path}\t{p.tag}\t{digest}")
        issued.add(k)
    for code,area in manifest.items():
        path=folder/(code+".txt")
        if not path.is_file():
            continue
        edits,_=parse_verdict(area,path.read_text(encoding="utf8"),rows)
        for n in area["ids"]:
            if n in issued:
                raise ValueError((code,n,"duplicate credit"))
            p=rows[n]
            lines.append(f"{n}\t{code}\t{p.path}\t{p.tag}\t{sha(edits.get(n,p.raw))}")
            issued.add(n)
    (outdir/"中文定稿索引.tsv").write_bytes(("\n".join(lines)+"\n").encode("utf8"))
    print("indexed",len(issued),"of",len(rows),"including",len(cast),"independent")


def verify_published(folder, full=False):
    """Cross-check the export against current source and original receipts."""
    current=scan(final=full)
    pending=Counter((p.path,p.tag,sha(p.raw)) for p in current)
    decisions=reviews(folder)
    first_edition={}
    records=(folder/"中文定稿索引.tsv").read_text(encoding="utf8").splitlines()
    tally=Counter()
    sheets={}
    absent=[]
    grouped=defaultdict(dict)
    for s in records[1:]:
        n,code,path,tag,digest=s.split("\t")
        if not re.fullmatch("[1-9][0-9]*",n) or n in sheets or not re.fullmatch("[0-9a-f]{64}",digest):
            raise ValueError(("invalid receipt",n))
        sheets[n]=(code,path,tag,digest)
        grouped[code][n]=digest
        first_edition[int(n)]=(path,tag,digest,None)
        d=decisions.get(int(n))
        tally[code]+=1
        if d and d.removed:
            continue
        key=path,tag,sha(d.target) if d and d.action=="EDIT" else digest
        if pending[key]==0:
            absent.append((code,n,path,tag))
        else:
            pending[key]-=1
    if absent:
        raise ValueError(f"{len(absent)} approved lines missing in source: {absent[:8]}")
    local=check_cast(folder,ROOT/"src/main/java/cn/blockcrown/sim/FamilyWords.java")
    for f in sorted(folder.glob("A[1-9]*.tsv")):
        actual={}
        for line in f.read_text(encoding="utf8").splitlines()[1:]:
            _,actor,key,words=line.split("\t")
            actual[actor+"."+key+".0"]=sha(words)
        identified={sheets[n][2]:digest for n,digest in grouped[f.stem].items()
                    if Path(sheets[n][1]).stem=="FamilyWords"}
        if actual!=identified or len(actual)!=len(grouped[f.stem]):
            raise ValueError(f"missing independent agreement {f.name}")
        tally[f.stem]-=len(actual)
    inventory=folder/"逐卷核对.tsv"
    delta=folder/"改稿.tsv"
    changed=defaultdict(dict)
    if delta.exists():
        for line in delta.read_text(encoding="utf8").splitlines()[1:]:
            code,n,file,tag,first,last=line.split("\t")
            if (n not in sheets or sheets[n][0]!=code or Path(sheets[n][1]).stem!=file
                    or tag!=sheets[n][2] or n in changed[code] or first==last or sha(last)!=sheets[n][3]):
                raise ValueError(("unmatched correction",code,n))
            changed[code][n]=(first,last)
    referenced=set()
    if inventory.exists():
        for line in inventory.read_text(encoding="utf8").splitlines()[1:]:
            code,label,count,edits,original,answer=line.split("\t")
            safe_id(code)
            payload=(folder/"逐卷"/(code+".txt")).read_text(encoding="utf8")
            if (code in referenced or sha(payload)!=answer or len(changed[code])!=int(edits)
                    or not re.fullmatch("[0-9a-f]{64}",original)):
                raise ValueError(("receipt mismatch",code))
            referenced.add(code)
            tally[code]-=int(count)
            stamps=[]
            submitted=set()
            for row in payload.splitlines():
                if row.startswith("审定|"):
                    stamps.append(row)
                    continue
                if not row.strip() or row.startswith("注|"):
                    continue
                n,sep,words=row.partition("|")
                if not sep or n not in grouped[code] or n in submitted:
                    raise ValueError((code,n,"invalid source number"))
                submitted.add(n)
                if n in changed[code] and words.strip()!=changed[code][n][1].strip():
                    raise ValueError((code,n,"unapproved words"))
            if len(stamps)!=1 or not re.fullmatch("审定[|]"+code+"[|]"+count+"[|][a-f0-9]{10}",stamps[0]) or set(changed[code])-submitted:
                raise ValueError((code,"incorrect signature or incomplete changes"))
    actual={p.stem for p in (folder/"逐卷").glob("*.txt")}
    if referenced!=actual or any(tally.values()):
        raise ValueError(("receipt count",sorted(actual^referenced),{k:v for k,v in tally.items() if v}))
    leftover=sum(pending.values())
    if not leftover:
        if set(first_edition)!=set(range(1,len(first_edition)+1)):
            raise ValueError("Incomplete first edition index")
        live=live_index(first_edition,current,decisions)
        bound=align(live,current)
        wrong=[n for n,row in bound.items() if sha(row.raw)!=live[n][2]]
        if wrong:
            raise ValueError(("different source positions",wrong[:12]))
    print("approved",len(records)-1,"packets",len(referenced),"independent",local,"unreviewed",leftover,
          "reviews",dict(Counter(d.action for d in decisions.values())))
    if full and leftover:
        raise ValueError("Incomplete project")
    return leftover


def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("--sheet")
    ap.add_argument("--full",action="store_true")
    group=ap.add_mutually_exclusive_group(required=True)
    group.add_argument("--verify",type=Path,metavar="ARCHIVE")
    group.add_argument("--pack",action="store_true")
    group.add_argument("--packet")
    group.add_argument("--check",type=Path,metavar="RECEIPTS")
    group.add_argument("--export",type=Path,metavar="RECEIPTS")
    ap.add_argument("--out",type=Path)
    ap.add_argument("--report",type=Path)
    ap.add_argument("--verdict",type=Path)
    ap.add_argument("--size",type=int,default=11000)
    ap.add_argument("--write",action="store_true",help="Apply verified entries from one packet")
    args=ap.parse_args()
    if args.verify:
        verify_published(args.verify,args.full)
        return
    if not args.sheet:
        ap.error("Choose a frozen manuscript with --sheet")
    if args.pack:
        pack(args.sheet,args.report,args.size)
    elif args.packet and args.verdict:
        receipt(args.sheet,args.packet,args.verdict,args.write)
    elif args.export and args.out:
        check_cast(args.out, ROOT / "src/main/java/cn/blockcrown/sim/FamilyWords.java")
        export(args.sheet, args.export, args.out)
    elif args.check:
        concordance(args.sheet,args.check,args.full)
    else:
        ap.error("--packet needs --verdict")


if __name__=="__main__":
    main()
