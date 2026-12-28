"""Read-only check of each reviewed phrase at its actual slot, after dialogue_review --verify.

    python -B -X utf8 tools/ordered_check.py --sheet final1 --supplement --self-test
    python -B -X utf8 tools/ordered_check.py --full --supplement

The first form also checks the original phrases and any unreviewed slots against
a local frozen sheet. The second form works on an exported source tree. Neither
command writes to the tree or authenticates receipts in place of dialogue_review.
"""
from __future__ import annotations
import argparse
import ast
from collections import Counter, defaultdict
from dataclasses import replace
import json
from pathlib import Path
import re
import sys

sys.dont_write_bytecode = True
# Permit a temporary independent audit directory before copying this file to tools/.
BASE = next(p for p in Path(__file__).resolve().parents if (p / "tools/linebook.py").is_file())
sys.path.insert(0, str(BASE / "tools"))
from linebook import read_rows, scan, sha, reviews, live_index, align


def tab(path, fields):
    head, *body = path.read_text(encoding="utf-8-sig").splitlines()
    if len(head.split("\t")) != fields:
        raise ValueError((path, "column count"))
    for line, s in enumerate(body, 2):
        cells = s.split("\t")
        if len(cells) != fields:
            raise ValueError((path, line, "column count"))
        yield cells


def diff(expected, current):
    """Compare file-local slot ordinals: Windows and POSIX may order files differently."""
    by_path = defaultdict(list)
    for n, (path, tag, digest, line) in sorted(expected.items()):
        by_path[path].append((n, tag, digest, line))
    seen = Counter()
    # A line number is only a diagnostic. Pure Java edits may shift a whole method.
    differences = []
    for row in current:
        path = row.path
        j = seen[path]
        seen[path] += 1
        if j >= len(by_path[path]):
            differences.append((path, row.line, "added slot", j + 1))
            continue
        n, tag, digest, line = by_path[path][j]
        if (row.tag, sha(row.raw)) != (tag, digest):
            differences.append((n, path, "line", line, row.line, "tag", tag, row.tag))
    for path, slots in by_path.items():
        if len(slots) > seen[path]:
            differences.append((path, "missing slots", len(slots) - seen[path]))
    return differences


def baseline(rows):
    return {r.number: (r.path, r.tag, sha(r.raw), r.line) for r in rows}


def verify(rows, folder, sheet, full):
    original = {}
    if sheet:
        if not re.fullmatch(r"[\w-]+", sheet):
            raise ValueError(("sheet", sheet))
        original = read_rows(BASE / ".localbuild/linebook" / (sheet + ".jsonl"))
    expected = baseline(original.values())
    index = folder / "中文定稿索引.tsv"
    owners = {}
    if index.is_file() or full or not sheet:
        for slot, code, path, tag, digest in tab(index, 5):
            n = int(slot)
            if n < 1 or n in owners or not re.fullmatch("[0-9a-f]{64}", digest):
                raise ValueError(("invalid index", slot))
            if sheet and (n not in original or expected[n][:2] != (path, tag)):
                raise ValueError(("different anchor", n, code, path, tag))
            owners[n] = code
            expected[n] = (path, tag, digest, original[n].line if sheet else None)
    decisions = reviews(folder)
    retired = sum(d.removed for d in decisions.values())
    if full and set(owners) != set(range(1, len(rows) + retired + 1)):
        raise ValueError(("incomplete index", len(owners), len(rows)))
    # The supplementary archive has its own number range. It never fills a main-book gap.
    corrections = {}
    delta = folder / "改稿.tsv"
    if delta.exists() or owners:
        for code, slot, owner, tag, prior, new in tab(delta, 6):
            n = int(slot)
            if owners.get(n) != code or n in corrections:
                raise ValueError(("unbound correction", n, code))
            path, key, digest, _ = expected[n]
            if (Path(path).stem, key, digest) != (owner, tag, sha(new)) or prior == new:
                raise ValueError(("different correction", n, code, owner, tag))
            if sheet and original[n].raw != prior:
                raise ValueError(("different predecessor", n, code))
            corrections[n] = new
    if sheet:
        for n in owners:
            if expected[n][2] != sha(corrections.get(n, original[n].raw)):
                raise ValueError(("unrecorded replacement", n))
    live = live_index(expected, rows, decisions)
    differences = diff(live, rows)
    if differences:
        raise ValueError((len(differences), "different or unreviewed slots", differences[:12]))
    print("ORDER_OK", len(rows), "indexed", len(owners), "changes", len(corrections),
          "reviews", dict(Counter(d.action for d in decisions.values())),
          "silence", sum(r.tag == "silence" for r in rows))
    return live


def load_json(path):
    def once(pairs):
        values = dict(pairs)
        if len(values) != len(pairs):
            raise ValueError((path, "duplicate key"))
        return values
    return json.loads((BASE / path).read_text(encoding="utf8"), object_pairs_hook=once)


def generated(path, function):
    """Read original literals (including raw escape sequences) without importing release tools."""
    src = (BASE / path).read_text(encoding="utf8")
    method = next(n for n in ast.parse(src).body if isinstance(n, ast.FunctionDef) and n.name == function)
    nodes = [n for n in ast.walk(method) if isinstance(n, ast.Constant)
             and isinstance(n.value, str) and re.search(r"[\u3400-\u9fff]", n.value)]
    for n in sorted(nodes, key=lambda node: (node.lineno, node.col_offset)):
        value = ast.get_source_segment(src, n)
        if not value or value[0] != '"' or value[-1] != '"':
            raise ValueError((path, function, n.lineno, "unexpected literal"))
        yield path, function, value[1:-1]


def supplement(folder):
    profiles = "tools/profiles.py"
    code = ast.parse((BASE / profiles).read_text(encoding="utf8"))
    clips = ast.literal_eval(next(n.value for n in code.body if isinstance(n, ast.Assign)
                                  and getattr(n.targets[0], "id", "") == "CLIPS"))
    gallery = load_json("tools/atelier/gestures.json")
    if len(clips) != len(set(clips)) or len(clips) != 8 or len(gallery) < len(clips):
        raise ValueError("wheel size")
    source = []
    for i, clip in enumerate(clips):
        path = "tools/emotes/" + clip + ".json"
        clip_data = load_json(path)
        if (gallery[i]["icon"] != clip or gallery[i]["name"] != clip_data["name"]
                or not clip_data["uuid"].endswith(f"{i + 1:04d}")):
            raise ValueError((path, "wheel order, UUID or gallery name"))
        source.extend((path, field, clip_data[field]) for field in ("name", "description"))
    source.extend(generated(profiles, "wheel_pack"))
    source.extend(generated("tools/atelier.py", "metadata"))
    key = "entity.blockcrown.ship"
    for locale in ("zh_cn", "en_us"):
        path = "src/main/resources/assets/blockcrown/lang/" + locale + ".json"
        source.append((path, key, load_json(path)[key]))
    expected = {}
    for slot, path, field, text in tab(folder / "附卷-动作与本地化.tsv", 4):
        n = int(slot)
        if n in expected:
            raise ValueError(("duplicate supplement", n))
        expected[n] = (path, field, text)
    live = dict(enumerate(source, 360001))
    if live != expected:
        invalid = sorted(i for i in live.keys() | expected.keys() if live.get(i) != expected.get(i))
        raise ValueError(("different supplementary slots", invalid))
    print("SUPPLEMENT_OK", len(live), "linked names", len(clips))


def self_test(rows, live=None):
    # An exact file/tag/value inventory cannot detect an exchange of labels.
    a, b = next((x, y) for x, y in zip(rows, rows[1:])
                if x.path == y.path and x.tag == y.tag == "string"
                and x.raw != y.raw and x.name == "PeopleBook")
    switched = list(rows)
    switched[a.number - 1] = replace(a, raw=b.raw)
    switched[b.number - 1] = replace(b, raw=a.raw)
    def count(items):
        return Counter((r.path, r.tag, sha(r.raw)) for r in items)
    expected = live or baseline(rows)
    origin = {p.number: n for n, p in align(expected, rows).items()}
    failed = diff(expected, switched)
    if count(switched) != count(rows) or [r[0] for r in failed] != [origin[a.number], origin[b.number]]:
        raise ValueError(("exchange not detected", a.number, b.number))
    print("SWAP_GUARD_OK", a.path, a.line, origin[a.number], origin[b.number])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sheet")
    parser.add_argument("--archive", type=Path, default=BASE / "design/agy/36")
    parser.add_argument("--full", action="store_true")
    parser.add_argument("--supplement", action="store_true")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if not any((args.sheet, args.full, args.supplement, args.self_test)):
        parser.error("choose --sheet NAME, --full, --supplement or --self-test")
    rows = scan(final=args.full)
    live = verify(rows, args.archive, args.sheet, args.full) if args.sheet or args.full else None
    if args.self_test:
        self_test(rows, live)
    if args.supplement:
        supplement(args.archive)
