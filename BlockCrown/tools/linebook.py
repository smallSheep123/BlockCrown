"""Index every Chinese string actually compiled into the game.

This is an editorial tool. It does not contact any text service. A numbered
sheet is frozen before an author gets it. Edits are keyed to exact spans and
checked against the original source before the tool touches a file. Labels,
interpolations, dialogue tables and code that compares text are kept distinct.
"""
from __future__ import annotations

import argparse
import bisect
from collections import Counter, defaultdict
import dataclasses
import hashlib
import json
from pathlib import Path
import re

if __package__:
    from .side_words import SIDE_SOURCE, SLOT_SOURCE, check_side_words
else:
    from side_words import SIDE_SOURCE, SLOT_SOURCE, check_side_words

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "src/main"
SCRATCH = ROOT / ".localbuild/linebook"
CJK = re.compile(r"[\u3400-\u9fff]")
TOKEN = re.compile(
    r"(?P<skip>//[^\n]*|/\*[\s\S]*?\*/)|"
    r'(?P<block>"""[\s\S]*?""")|'
    r"""(?P<char>'(?:\\.|[^'\\])')|"""
    r'(?P<string>"(?:\\.|[^"\\\n])*")'
)
KNOWN_BLOCKS = {"FamilyWords", "NavalText", "ParleyText"}


def sha(text):
    return hashlib.sha256(text.encode("utf8")).hexdigest()


@dataclasses.dataclass(frozen=True)
class Passage:
    number: int
    path: str
    line: int
    tag: str
    start: int
    end: int
    raw: str
    context: str

    @property
    def name(self):
        return Path(self.path).stem

    @property
    def key(self):
        return self.name + "/" + self.tag


def sources(*, final=False):
    # Extra state-specific lines are keyed separately. Reject any divergence
    # or unbound key before traversing the original numbered volume.
    check_side_words(ROOT, final=final)
    for f in sorted(SOURCE.rglob("*")):
        if f in (ROOT / SIDE_SOURCE, ROOT / SLOT_SOURCE):
            continue
        if f.is_file() and not f.is_symlink() and f.suffix in {".java", ".toml", ".json", ".mcmeta", ".lang", ".txt"}:
            yield f


def spans(f, src):
    # Track comments and string delimiters so apostrophes in dialogue or a URL
    # do not cut off a subsequent utterance. Do not mistake a table key for a
    # sentence the writer is free to change.
    if f.suffix == ".toml":
        for m in re.finditer(r"""(?m)^[ \t]*([a-zA-Z]\w*)[ \t]*=[ \t]*['"]+([^"'\n]*)["']+""", src):
            if CJK.search(m[2]):
                yield m.start(2), m.end(2), m[1]
        return
    speaker = ""
    chapter = 0
    choice = 0
    at = -1
    position = 0
    for m in TOKEN.finditer(src):
        if m.lastgroup == "skip":
            if f.stem == "StoryText" and re.match(r"// [CKG]\d+ ", m[0]):
                speaker = m[0][3:].strip()
                chapter = 0
            continue
        # The smith can decline to speak. Preserve his silence in the
        # ledger, including the pause between two names at roll call.
        if f.suffix == ".java" and m[0] == '"……"':
            yield m.start() + 1, m.end() - 1, "silence"
            continue
        if not CJK.search(m[0]):
            continue
        if m.lastgroup == "block":
            if f.stem not in KNOWN_BLOCKS:
                raise ValueError(f"Register new text table in linebook: {f}")
            for row in re.finditer(r"[^\n]+", m[0][3:-3]):
                fields = list(re.finditer(r"[^|]+", row[0]))
                if not row[0].strip():
                    continue
                if len(fields) < 3 or row[0].count("|") != len(fields) - 1:
                    raise ValueError(f"Check the table delimiter in {f.name}: {row[0][:50]}")
                prefix = fields[0][0].strip() + "." + fields[1][0].strip()
                for col, val in enumerate(fields[2:]):
                    begin = m.start() + 3 + row.start() + val.start()
                    if CJK.search(val[0]):
                        yield begin, begin + len(val[0]), prefix + "." + str(col)
            continue
        begin = m.start() + 1
        stop = m.end() - 1
        bol = src.rfind("\n", 0, m.start()) + 1
        left = src[bol:m.start()]
        tag = m.lastgroup
        if at != bol:
            at, position = bol, 0
        if f.stem == "StoryText" and speaker:
            if "new Chapter(" in left:
                if position == 0:
                    chapter += 1
                    choice = 0
                tag = f"{speaker}/{chapter}/" + ("章名", "引语", "目标")[position]
            elif "new Answer(" in left:
                if position == 0:
                    choice += 1
                rest = src[m.end():].split("\n", 1)[0]
                role = "选择" if position == 0 else "应下" if '"' in rest else "结果"
                tag = f"{speaker}/{chapter}/{choice}/{role}"
            elif "new Line(" in left:
                tag = speaker + "/卷名"
        if tag == "string" and f.suffix == ".java":
            if re.search(r"(?:equals|indexOf|startsWith|endsWith|contains|matches|split|replace(?:All|First)?)\(\s*$", left):
                tag = "comparison"
        yield begin, stop, tag
        position += 1


def table_keys(owner):
    """Mirror the two key columns consumed by line(), never the dialogue."""
    table = SOURCE / "java/cn/blockcrown/sim" / (owner + ".java")
    keys = set()
    for match in TOKEN.finditer(table.read_text(encoding="utf8")):
        if match.lastgroup != "block":
            continue
        for row in match[0][3:-3].splitlines():
            if row.strip():
                first, second, _ = row.split("|", 2)
                keys.update(k.strip() for k in (first, second) if CJK.search(k))
    if not keys:
        raise ValueError(f"No dialogue keys found in {table.name}")
    return keys


def parley_keys():
    return table_keys("ParleyText")


def naval_references(src, keys):
    """Return offsets of lookup literals, including the owner() forwarding calls."""
    if "NavalText" not in src and "calls" not in src:
        return set()
    # Keep offsets intact, but ignore references in comments or quoted text.
    code = TOKEN.sub(lambda m: " " * len(m[0]), src)
    direct = re.search(r"\bclass\s+NavalText\b|\bNavalText\s*\.\s*(?:line\b|onDeck\b|\*)", code)
    forwarded = list(re.finditer(r"\bcalls\s*\.\s*owner\s*\([^;]*?\)", code))
    if not direct and not forwarded:
        return set()
    literals = {m.start() + 1: m[0][1:-1] for m in TOKEN.finditer(src) if m.lastgroup == "string"}
    # openingKey() combines an occasion prefix with a hull class. Protect
    # only pieces that can reconstruct a table key from actual literals.
    opening = re.search(r"\bopeningKey\s*\([^)]*\)\s*\{[^{}]*\}", code)
    protected = set()
    if opening and direct:
        parts = {pos: s for pos, s in literals.items() if opening.start() < pos < opening.end() and CJK.search(s)}
        for i, a in parts.items():
            for j, b in parts.items():
                if a + b in keys:
                    protected.update((i, j))
    # The captive's provenance uses the same word as a speaker but never
    # looks it up. Likewise option(number) and VOUCHER in the UI use no keys.
    captures = list(re.finditer(r"\bcompany\s*\.\s*capture\s*\([^;]*;", code))
    for pos, s in literals.items():
        if s not in keys or any(m.start() < pos < m.end() for m in captures):
            continue
        if direct or any(m.start() < pos < m.end() for m in forwarded):
            protected.add(pos)
    return protected


def scan(*, final=False):
    result = []
    parley = parley_keys()
    naval = table_keys("NavalText")
    for f in (sources(final=True) if final else sources()):
        src = f.read_text(encoding="utf8")
        if not CJK.search(src):
            continue
        # Keys can reach player() via a label array or a ternary. Restrict
        # exact matches to the table and its callers, ignoring mentions in
        # comments and strings. The actual table cells keep their slot tags.
        uses_parley = (f.suffix == ".java" and "ParleyText" in src and
                       re.search(r"\bParleyText\b", TOKEN.sub(" ", src)) is not None)
        naval_refs = naval_references(src, naval) if f.suffix == ".java" else set()
        lines = src.splitlines()
        breaks = [m.start() for m in re.finditer("\n", src)]
        for start, end, tag in spans(f, src):
            line = bisect.bisect_left(breaks, start)
            raw = src[start:end]
            if "\n" in raw:
                raise ValueError((f, line, tag))
            context = lines[line].strip()
            # Stored identity, history and wire constants must not be
            # reclassified when an author improves the visible label.
            if context.endswith("// legacy-entry") or start in naval_refs or (
                    uses_parley and tag in ("string", "comparison") and raw in parley):
                tag = "archive"
            result.append(Passage(len(result) + 1, f.relative_to(ROOT).as_posix(), line + 1, tag, start, end, raw, context))
    return result


def dump(catalog, target):
    target.parent.mkdir(parents=True, exist_ok=True)
    data = "\n".join(json.dumps(dataclasses.asdict(row), ensure_ascii=False, separators=(",", ":")) for row in catalog)
    if target.exists() and target.read_text(encoding="utf8").rstrip("\n") != data:
        raise ValueError(f"{target.name} is already frozen. Use a new sheet name.")
    target.write_bytes((data + "\n").encode("utf8"))
    print(len(catalog), sha(data), target.name)


def read_rows(source):
    rows = [Passage(**json.loads(line)) for line in source.read_text(encoding="utf8").splitlines()]
    if any(p.number != i for i, p in enumerate(rows, 1)):
        raise ValueError("Unordered rows")
    return {row.number: row for row in rows}


def check_text(row, value, *, rule_change=False):
    if row.tag in ("char", "comparison", "archive", "silence"):
        raise ValueError(f"{row.number} requires a matching code review")
    if not CJK.search(value) or value.strip() == "" or text_hazard(value):
        raise ValueError(f"{row.number} invalid characters")
    if len(value) > max(512 if rule_change else 100, len(row.raw) * 4):
        raise ValueError(f"{row.number} unexpected size")
    if row.name in KNOWN_BLOCKS and "|" in value:
        raise ValueError(f"{row.number} extra table field")
    for mark in (r"\\.", r"\{[^{}]*\}", r"%[\w.$]+", r"§.", r"\d+(?:\.\d+)?"):
        if rule_change and mark == r"\d+(?:\.\d+)?":
            continue
        if Counter(re.findall(mark, row.raw)) != Counter(re.findall(mark, value)):
            raise ValueError(f"{row.number} check placeholder or quantity {mark}")
    for left, right in (("“", "”"), ("‘", "’"), ("《", "》"), ("「", "」"), ("（", "）")):
        if row.raw.count(left) - row.raw.count(right) != value.count(left) - value.count(right):
            raise ValueError(f"{row.number} unpaired {left}{right}")
    if " · " in value:
        raise ValueError(f"{row.number} unlabelled separator")


def text_hazard(value):
    return '"' in value or any(ord(ch) < 32 or ch in "\ufffd\u2028\u2029" for ch in value)


@dataclasses.dataclass(frozen=True)
class Review:
    path: str
    tag: str
    action: str
    old: str
    target: str

    @property
    def removed(self):
        return self.action in ("DROP", "REDIRECT")


def reviews(folder=None):
    """Read a separate editorial decision. Never mutate the first edition or infer an omission."""
    if folder is None:
        folder = ROOT / "design/agy/36"
    path = folder / "复审.tsv"
    if not path.exists():
        return {}
    head, *body = path.read_text(encoding="utf-8-sig").splitlines()
    if head != "稿号\t处置\t原定稿\t现行" or not body or path.is_symlink():
        raise ValueError((path, "bad review table"))
    signed = {}
    for line in (folder / "中文定稿索引.tsv").read_text(encoding="utf-8-sig").splitlines()[1:]:
        slot, code, src, key, digest = line.split("\t")
        n = int(slot)
        if n <= 0 or n in signed:
            raise ValueError(("duplicate or invalid first edition id", slot))
        signed[n] = (src, key, digest)
    decisions = {}
    sides = {r.key: r.raw for r in check_side_words(ROOT)}
    for i, line in enumerate(body, 2):
        slot, action, old, target = line.split("\t")
        if not re.fullmatch("[1-9][0-9]*", slot) or int(slot) not in signed or int(slot) in decisions:
            raise ValueError((path, i, "unknown or repeated slot", slot))
        n = int(slot)
        src, key, digest = signed[n]
        if sha(old) != digest or action not in {"DROP", "HISTORY", "EDIT", "REDIRECT"}:
            raise ValueError((path, n, "original or action mismatch"))
        if action in ("HISTORY", "DROP"):
            if target != "-":
                raise ValueError((path, n, "unexpected target"))
        else:
            new = target if action == "EDIT" else sides.get(target)
            if new is None or action == "EDIT" and new == old:
                raise ValueError((path, n, "missing side reference or unchanged edit"))
            check_text(Passage(n, src, 0, key, 0, 0, old, ""), new, rule_change=True)
        if action in ("DROP", "REDIRECT"):
            # The actor/key pair has exactly one field. Never renumber columns
            # of a multi-answer table, comparison keys, or chapter arguments.
            cell = Path(src).stem == "FamilyWords" and key.endswith(".0")
            if not src.endswith(".java") or not (key == "string" or cell and action == "DROP"):
                raise ValueError((path, n, "cannot delete a structural field", key))
        decisions[n] = Review(src, key, action, old, target)
    return decisions


def _markers(decisions):
    """Markers are needed only for ambiguous repeated literals and in-place redirects."""
    found = {}
    for file in (SOURCE / "java").rglob("*.java"):
        data = file.read_bytes()
        if b"@retired" not in data:
            continue
        text = data.decode("utf8").replace("\r\n", "\n")
        rel = file.relative_to(ROOT).as_posix()
        for token in TOKEN.finditer(text):
            if token.lastgroup != "skip" or "@retired" not in token[0]:
                continue
            mark = re.fullmatch(r"/\*\s*@retired\s+([1-9][0-9]*)\s*\*/", token[0])
            n = int(mark[1]) if mark else 0
            entry = decisions.get(n)
            if n in found or not entry or not entry.removed or entry.path != rel:
                raise ValueError((rel, "invalid or duplicate retirement marker", n))
            if entry.action == "REDIRECT" and not re.match(
                    r"\s*SideWords\s*\.\s*" + re.escape(entry.target) + r"(?![\w$])", text[token.end():]):
                raise ValueError((n, "expected immediate reference to", entry.target))
            found[n] = token.start()
    return found


def live_index(expected, rows, decisions):
    """First-edition id -> (path, tag, current digest, diagnostic line). Preserve gaps."""
    if not decisions:
        return expected
    live = expected.copy()
    for n, d in decisions.items():
        if n not in live or live[n][:3] != (d.path, d.tag, sha(d.old)):
            raise ValueError((n, "review does not match the first edition"))
        if d.removed:
            del live[n]
        elif d.action == "EDIT":
            live[n] = (d.path, d.tag, sha(d.target), live[n][3])
    markers = _markers(decisions)
    files = {d.path for d in decisions.values() if d.removed}
    by_path, offsets = defaultdict(list), defaultdict(list)
    for n in sorted(expected):
        if expected[n][0] in files:
            by_path[expected[n][0]].append(n)
    for p in rows:
        if p.path in files:
            offsets[p.path].append(p.start)
    for path, ids in by_path.items():
        # If a removed literal can replace a neighbouring survivor without
        # changing the ordered text, the source needs an explicit anchor.
        after = None
        next_live = {}
        for n in reversed(ids):
            next_live[n] = after
            if n in live:
                after = n
        last_mark, used, before = -1, 0, None
        for n in ids:
            if n in live:
                before = n
                used += 1
                continue
            if n in markers:
                pos = markers[n]
                if pos <= last_mark or bisect.bisect_left(offsets[path], pos) != used:
                    raise ValueError((path, n, "retirement marker in wrong position"))
                last_mark = pos
            elif decisions[n].action == "REDIRECT" or any(
                    k is not None and expected[n][1:3] in (expected[k][1:3], live[k][1:3])
                    for k in (before, next_live[n])):
                raise ValueError((path, n, f"place /* @retired {n} */ at the removed occurrence"))
    return live


def align(live, current):
    """Bind by ordinal within each source, independent of platform and physical line breaks."""
    paths = defaultdict(list)
    for n in sorted(live):
        paths[live[n][0]].append(n)
    seen, bound = Counter(), {}
    for p in current:
        path, j = p.path, seen[p.path]
        if j >= len(paths[path]):
            raise ValueError((path, p.line, "added unnumbered slot"))
        n = paths[path][j]
        if p.tag != live[n][1]:
            raise ValueError((n, path, p.line, "different key", p.tag, live[n][1]))
        seen[path] += 1
        bound[n] = p
    if len(bound) != len(live):
        raise ValueError(("missing slots", sorted(live.keys() - bound.keys())[:12]))
    return bound


def decode_rows(patch, index):
    found = {}
    for i, line in enumerate(patch.read_text(encoding="utf-8-sig").splitlines(), 1):
        if line.startswith("#") or not line.strip():
            continue
        fields = line.split("\t")
        if len(fields) != 2 or not fields[0].isdigit():
            raise ValueError(f"{patch.name} line {i}: two tab-separated columns required")
        number = int(fields[0])
        if number in found or number not in index:
            raise ValueError(f"Repeated or unknown number {number}")
        value = fields[1]
        if value == index[number].raw:
            raise ValueError(f"{number} unchanged")
        check_text(index[number], value)
        found[number] = value
    return found


def locate(rows, changes, current):
    # Original paths and unambiguous context prevail over line numbers. In
    # particular, never apply the wrong branch when a character repeats a word.
    hits = defaultdict(list)
    for slot in current:
        # Keep newly protected keys in their former lookup pool. Filtering
        # them out first can redirect an old edit to an unrelated live label.
        tag = "string" if slot.tag == "archive" else slot.tag
        hits[slot.path, tag, slot.raw].append(slot)
    before = defaultdict(list)
    for slot in rows.values():
        before[slot.path, slot.line].append(slot)
    seen = set()
    out = defaultdict(list)
    for number, value in changes.items():
        original = rows[number]
        pool = hits[original.path, original.tag, original.raw]
        if len(pool) > 1:
            pool = [p for p in pool if p.context == original.context]
        if len(pool) > 1:
            pool = [p for p in pool if p.line == original.line]
        if len(pool) > 1:
            # Match the occurrence within the unchanged line. A change in
            # the preceding lines can shift a neighbour to the old offset.
            prior = sorted(p.start for p in before[original.path, original.line]
                           if p.context == original.context and p.raw == original.raw and
                           (p.tag == original.tag or p.tag == "archive" and original.tag == "string"))
            if len(prior) != len(pool):
                pool = []
            else:
                position = prior.index(original.start)
                pool = [sorted(pool, key=lambda p: p.start)[position]]
        if len(pool) != 1 or pool[0].tag != original.tag or pool[0].number in seen:
            raise ValueError(f"{number} unresolved {original.key} line {original.line}, {len(pool)} candidate(s)")
        seen.add(pool[0].number)
        out[original.path].append((pool[0], value))
    return out


def staged_targets(rows, changes, current):
    """For a complete frozen sheet, never match the next equal phrase by accident."""
    decisions = reviews()
    frozen = {n: (p.path, p.tag, sha(p.raw), p.line) for n, p in rows.items()}
    if decisions:
        # Earlier packets can already be published; only their confirmed
        # hashes (never their new offsets) belong to the first-edition view.
        index = ROOT / "design/agy/36/中文定稿索引.tsv"
        for record in index.read_text(encoding="utf-8-sig").splitlines()[1:]:
            slot, code, path, tag, digest = record.split("\t")
            n = int(slot)
            if n not in frozen or frozen[n][:2] != (path, tag):
                raise ValueError(("different frozen sheet", n))
            frozen[n] = (path, tag, digest, rows[n].line)
    live = live_index(frozen, current, decisions)
    # Editing one packet need not wait for another file being worked on.
    # A target file itself must still have the exact set of surviving slots.
    targets = {rows[n].path for n in changes}
    bound = align({n: r for n, r in live.items() if r[0] in targets},
                  [p for p in current if p.path in targets])
    out = defaultdict(list)
    for n, value in changes.items():
        if n in decisions or n not in bound or rows[n].raw != bound[n].raw:
            raise ValueError((n, "already revised, retired or wrong predecessor"))
        out[bound[n].path].append((dataclasses.replace(bound[n], number=n), value))
    return out


def stage(rows, changes, commit):
    resolved = staged_targets(rows, changes, scan())
    writes = []
    for rel, items in resolved.items():
        target = (ROOT / rel).resolve()
        if not target.is_relative_to(SOURCE) or not target.is_file():
            raise ValueError(rel)
        before = target.read_bytes()
        src = before.decode("utf8").replace("\r\n", "\n")
        for row, new in sorted(items, key=lambda item: item[0].start, reverse=True):
            if src[row.start:row.end] != row.raw:
                raise ValueError(f"{rel} changed")
            src = src[:row.start] + new + src[row.end:]
        if target.suffix in (".json", ".mcmeta"):
            json.loads(src)
        if b"\r\n" in before:
            src = src.replace("\n", "\r\n")
        writes.append((target, before, src.encode("utf8")))
    if commit:
        if any(path.read_bytes() != original for path, original, _ in writes):
            raise ValueError("An editor changed a target during review")
        for path, _, revised in writes:
            path.write_bytes(revised)
    print("applied" if commit else "checked", len(changes), "passages in", len(writes), "files")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--freeze", metavar="NAME")
    parser.add_argument("--sheet", metavar="NAME")
    parser.add_argument("--patch", type=Path)
    parser.add_argument("--write", action="store_true")
    args = parser.parse_args()
    for name in (args.sheet, args.freeze):
        if name and not re.fullmatch(r"[a-zA-Z0-9_-]+", name):
            parser.error("Expected a sheet name")
    if args.patch:
        if not args.sheet or args.freeze:
            parser.error("Use --sheet with --patch")
        rows = read_rows(SCRATCH / (args.sheet + ".jsonl"))
        stage(rows, decode_rows(args.patch, rows), args.write)
        return
    if args.write or args.sheet:
        parser.error("--patch is missing")
    catalog = scan()
    if args.freeze:
        dump(catalog, SCRATCH / (args.freeze + ".jsonl"))
    print("sources", len({r.path for r in catalog}), "passages", len(catalog),
          "distinct", len({r.raw for r in catalog}), "CJK", sum(len(CJK.findall(r.raw)) for r in catalog))
    print("tables", Counter(r.name for r in catalog if r.name in KNOWN_BLOCKS))
    print("story", Counter(r.tag.rsplit("/", 1)[-1] for r in catalog if r.name == "StoryText"))


if __name__ == "__main__":
    main()
