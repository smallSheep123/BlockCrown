"""Index the signed Chinese lines against the Java actually being shipped.

This is a concordance, not a proof that a branch can be reached. Use the
Chapter/Service/War checks and Forge surveys for that part of the review.
Unmatched lines are never guessed from the closest-looking new sentence.
"""
import argparse
from collections import Counter, defaultdict
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
TEXT = ROOT / "design" / "claude"
REV = TEXT / "36"
SRC = ROOT / "src" / "main" / "java" / "cn" / "blockcrown"
EDITION = ROOT / "design" / "agy" / "36"
INDEX = EDITION / "人物对白_现行检索.tsv"
QUOTED = re.compile(r'"((?:[^"\\]|\\.)*)"')


def read(path, fields):
    rows = path.read_text(encoding="utf-8-sig").splitlines()
    seen = set()
    for number, row in enumerate(rows[1:], 2):
        cols = row.split("\t")
        if len(cols) != fields or cols[0] in seen:
            raise ValueError(f"{path.name}:{number} malformed or duplicate")
        seen.add(cols[0])
        yield cols


def normalized(s):
    return s.replace("「", "‘").replace("」", "’")


def locate():
    words = defaultdict(list)
    for path in sorted(SRC.rglob("*.java")):
        if path.is_symlink():
            raise ValueError(f"unexpected source link {path.name}")
        for n, line in enumerate(path.read_text("utf-8").splitlines(), 1):
            if line.lstrip().startswith(("//", "*", "/*")):
                continue
            for literal in QUOTED.findall(line):
                if not literal.strip():
                    continue
                words[normalized(literal)].append((path.stem, n))
    return words


def revisions():
    """Match the source class and literal. Do not match by similarity."""
    changes=defaultdict(list)
    f=EDITION/"改稿.tsv"
    if f.is_file():
        for line in f.read_text(encoding="utf8").splitlines()[1:]:
            packet,number,owner,tag,old,new=line.split("\t")
            changes[owner,normalized(old)].append((new,packet+"/"+number))
    return changes


def index():
    entries = list(read(TEXT / "人物对白_定稿.tsv", 7))
    changes = {c[0]: c[1:] for c in read(REV / "人物对白_时序校勘.tsv", 4)}
    extra = {c[0]: c[1:] for c in read(REV / "人物对白_情境校勘.tsv", 4)}
    if len(entries) != 2598 or changes.keys() & extra.keys():
        raise ValueError("source row count or duplicated correction")
    where = locate()
    issued = revisions()
    out = []
    for key, owner, _, _, _, _, signed in entries:
        phrase, tag, note = signed, "", ""
        if key in changes:
            old, _, phrase = changes.pop(key)
            if old != signed:
                raise ValueError(f"{key} timing base mismatch")
            tag = "时序校勘"
        if key in extra:
            old, phrase, note = extra.pop(key)
            if old != signed or not re.fullmatch(r"[\u3400-\u9fff0-9]+\.md", note):
                raise ValueError(f"{key} wrong contextual base or author")
            if phrase not in (REV / note).read_text("utf-8"):
                raise ValueError(f"{key} not in {note}")
            tag = "情境校勘"
        revised = issued.get((owner,normalized(phrase)), [])
        if revised:
            # Multiple uses may have deliberately diverged. Never collapse
            # those into one representative line.
            points = []
            for text,credit in revised:
                found = [p for p in where.get(normalized(text),[]) if p[0]==owner]
                if not found:
                    raise ValueError(f"{key} approved line {credit} missing in {owner}")
                points.extend(found)
            place="、".join(f"{name}:{n}" for name,n in sorted(set(points))[:4])
            out.append((key,owner,"agy 定稿",place," / ".join(x[0] for x in revised),
                        "、".join(x[1] for x in revised)))
            continue
        token = normalized(phrase)
        locations = where.get(token)
        if not locations:
            locations = [p for literal, places in where.items() if token in literal
                         for p in places if p[0] == owner]
            if locations:
                tag = tag or "同类片段"
        if not locations and tag:
            raise ValueError(f"{key} current line is missing from the program")
        same = [p for p in locations if p[0] == owner]
        points = sorted(set(same or locations))
        if points and not tag:
            tag = "同类整句" if same else "他处同文"
        if not points:
            tag = "旧稿未直引"
        place = "、".join(f"{name}:{n}" for name, n in points[:4])
        out.append((key, owner, tag, place, phrase, note))
    if changes or extra:
        raise ValueError(f"unresolved changes {changes.keys()} {extra.keys()}")
    return out


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write", action="store_true", help="refresh the generated concordance")
    args = parser.parse_args()
    rows = index()
    data = ["编号\t原类\t匹配情况\t源码行号（最多四处）\t检索句（未直引项为旧稿）\t情境来源"]
    data.extend("\t".join(row) for row in rows)
    contents = "\n".join(data) + "\n"
    if args.write:
        if INDEX.is_symlink():
            raise ValueError("refusing linked concordance")
        INDEX.parent.mkdir(parents=True,exist_ok=True)
        INDEX.write_text(contents, encoding="utf-8", newline="\n")
    elif not INDEX.exists() or INDEX.read_text("utf-8") != contents:
        raise SystemExit("Refresh the concordance with --write after reviewing changes")
    print("DIALOGUE", len(rows), dict(Counter(row[2] for row in rows)))


if __name__ == "__main__":
    main()
