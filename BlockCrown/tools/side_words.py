"""Audit late, named dialogue in its own namespace without reindexing the frozen book.

Call check_side_words(ROOT) before linebook.scan(), checking both files outside the
numbered iterator. The dialogue and receipt are required unless optional=True is
explicitly passed for an older source tree. No project imports or output files.
"""
from __future__ import annotations

from collections import defaultdict
from pathlib import Path
import re
from typing import NamedTuple

SIDE_SOURCE = Path("src/main/java/cn/blockcrown/sim/SideWords.java")
SLOT_SOURCE = SIDE_SOURCE.with_name("FamilyText.java")
SIDE_TABLE = Path("design/agy/36/补遗.tsv")
_NAME = r"[A-Z][A-Z_0-9]*"
_SKIP = re.compile(r"(?:\s+|//[^\n]*|/\*[\s\S]*?\*/)*")
_HEAD = re.compile(r"package\s+cn\.blockcrown\.sim\s*;")
_CLASS = re.compile(r"(?:public\s+)?final\s+class\s+SideWords\s*\{")
_CTOR = re.compile(r"private\s+SideWords\s*\(\s*\)\s*\{\s*}")
_FIELD = re.compile(r'(?:public\s+)?static\s+final\s+String\s+(' + _NAME +
                    r')[ \t]*=[ \t]*"((?:[^"\\\r\n]|\\n)+)"[ \t]*;')
_QUOTED = re.compile(r'//[^\n]*|/\*[\s\S]*?\*/|"""(?:\\[\s\S]|[^"\\]|"(?!""))*"""|'
                     r'"(?:\\.|[^"\\\n])*"|'
                     r"'(?:\\.|[^'\\\n])*'")
_USE = re.compile(r"\s*\.\s*(" + _NAME + r")(?![\w$])")
_HAN = re.compile(r"[\u3400-\u9fff]")


class Entry(NamedTuple):
    key: str
    raw: str
    line: int
    uses: tuple[tuple[str, int], ...]


def _fields(path):
    # Parse the entire deliberately tiny grammar. Ignoring an extra field, an
    # initializer or a stray literal would silently move text outside both books.
    text = path.read_text(encoding="utf8")
    if re.search(r"\\u+[0-9a-fA-F]{4}", text):
        raise ValueError((SIDE_SOURCE, "Java Unicode escape"))
    pos = 0
    for pattern in (_HEAD, _CLASS):
        pos = _SKIP.match(text, pos).end()
        match = pattern.match(text, pos)
        if match is None:
            raise ValueError((SIDE_SOURCE, "class header", text.count("\n", 0, pos) + 1))
        pos = match.end()
    found = {}
    ctor = False
    while True:
        pos = _SKIP.match(text, pos).end()
        if text.startswith("}", pos) and _SKIP.match(text, pos + 1).end() == len(text):
            return found
        line = text.count("\n", 0, pos) + 1
        match = _CTOR.match(text, pos)
        if match and not ctor:
            pos, ctor = match.end(), True
            continue
        match = _FIELD.match(text, pos)
        if match is None:
            raise ValueError((SIDE_SOURCE, line, "unexpected declaration"))
        key, raw = match.groups()
        if key in found:
            raise ValueError((SIDE_SOURCE, line, "duplicate key", key))
        if (not (_HAN.search(raw) or raw == "……")
                or any(ord(ch) < 32 or ch in "\ufffd\u2028\u2029" for ch in raw)):
            raise ValueError((SIDE_SOURCE, line, "invalid dialogue", key))
        found[key] = (raw, line)
        pos = match.end()


def _table(path):
    header, *body = path.read_text(encoding="utf-8-sig").splitlines()
    if header != "来源键\t定稿" or not body:
        raise ValueError((SIDE_TABLE, "missing header or records"))
    found = {}
    for line, record in enumerate(body, 2):
        key, text = record.split("\t")
        if not re.fullmatch(_NAME, key) or key in found:
            raise ValueError((SIDE_TABLE, line, "invalid or duplicate key", key))
        found[key] = text
    return found


def _refs(root, kind="SideWords"):
    refs = defaultdict(list)
    type_pattern = re.compile(r"(?<![\w$])" + kind + r"(?![\w$])")
    imported = re.compile(r"\bimport\s+cn\.blockcrown\.sim\." + kind + r"\s*;")
    for path in sorted((root / "src/main/java").rglob("*.java")):
        if path == root / SIDE_SOURCE or path == root / SLOT_SOURCE:
            continue
        data = path.read_bytes()
        if kind.encode() not in data:
            continue
        source = data.decode("utf8")
        # Never count an occurrence in comments, Java literals or text tables.
        code = _QUOTED.sub(lambda m: " " * len(m[0]), source)
        code = imported.sub(lambda m: " " * len(m[0]), code)
        for name in type_pattern.finditer(code):
            match = _USE.match(code, name.end())
            where = (path.relative_to(root).as_posix(), source.count("\n", 0, name.start()) + 1)
            if match is None or re.search(r"\bimport\s+static\s+[\w.]*$", code[:name.start()]):
                raise ValueError((*where, f"use explicit {kind}.KEY"))
            refs[match[1]].append(where)
    return refs


# This file names replacement fields, not utterances. A fixed grammar protects
# against accidentally adding unreviewed labels to an excluded source file.
_FAMILY = {"PERSON": "人", "SITE": "地", "DAY": "日", "CHILD": "孩", "YEARS": "岁",
           "COUNT": "次", "TUTOR": "师", "CRAFT": "业", "ROLE": "职"}
_TOKEN_DECL = re.compile(r"(" + _NAME + r")\s*=\s*slot\s*\(\s*'([^'\\\r\n])'\s*\)\s*([,;])")
_TOKEN_FN = re.compile(
    r'private\s+static\s+String\s+slot\s*\(\s*char\s+c\s*\)\s*\{\s*'
    r'return\s*"\{"\s*\+\s*c\s*\+\s*"\}"\s*;\s*}\s*}')


def _tokens(path):
    text = path.read_text(encoding="utf8")
    if path.is_symlink() or re.search(r"\\u+[0-9a-fA-F]{4}", text):
        raise ValueError((SLOT_SOURCE, "link or Java Unicode escape"))
    pos = 0
    def consume(pattern):
        nonlocal pos
        pos = _SKIP.match(text, pos).end()
        found = pattern.match(text, pos)
        if not found:
            raise ValueError((SLOT_SOURCE, text.count("\n", 0, pos)+1, "unexpected declaration"))
        pos = found.end()
        return found
    consume(_HEAD)
    consume(re.compile(r"(?:public\s+)?final\s+class\s+FamilyText\s*\{"))
    consume(re.compile(r"private\s+FamilyText\s*\(\s*\)\s*\{\s*}"))
    values = {}
    while not _TOKEN_FN.match(text, _SKIP.match(text, pos).end()):
        consume(re.compile(r"(?:public\s+)?static\s+final\s+String\s+"))
        while True:
            name, char, sep = consume(_TOKEN_DECL).groups()
            if name in values or _FAMILY.get(name) != char:
                raise ValueError((SLOT_SOURCE, name, "unknown, repeated or incorrect field"))
            values[name] = char
            if sep == ";":
                break
    consume(_TOKEN_FN)
    if _SKIP.match(text, pos).end() != len(text) or not values:
        raise ValueError((SLOT_SOURCE, "unexpected content"))
    return values


def _family(root, signed, final):
    fields = root / SLOT_SOURCE
    names = _tokens(fields) if fields.is_file() else {}
    uses = _refs(root, "FamilyText")
    required = set()
    for key, words in signed.items():
        clean = re.sub(r"\{[\u3400-\u9fff]\}", "", words)
        if "{" in clean or "}" in clean:
            raise ValueError((key, "malformed field"))
        required.update(re.findall(r"\{([\u3400-\u9fff])\}", words))
    if (uses.keys() - names.keys() or required != {names[k] for k in uses}
            or final and names.keys() != uses.keys()):
        raise ValueError((SLOT_SOURCE, "declared", names, "referenced", sorted(uses),
                          "required by signed dialogue", sorted(required)))


def check_side_words(root, *, optional=False, final=False):
    """Exact, one-to-one keyed source / receipt join, with at least one live reference per key."""
    root = Path(root)
    java, tsv = root / SIDE_SOURCE, root / SIDE_TABLE
    if optional and not java.exists() and not tsv.exists() and not (root / SLOT_SOURCE).exists() and not _refs(root):
        return []
    if not java.is_file() or not tsv.is_file() or java.is_symlink() or tsv.is_symlink():
        raise ValueError(("missing or linked supplementary input", SIDE_SOURCE, SIDE_TABLE))
    actual, signed = _fields(java), _table(tsv)
    if list(actual) != list(signed):
        raise ValueError(("different keys or order", sorted(actual.keys() ^ signed.keys())))
    _family(root, signed, final)
    uses = _refs(root)
    if set(uses) != set(actual):
        raise ValueError(("unused", sorted(actual.keys() - uses.keys()),
                          "unknown", {k: uses[k] for k in uses.keys() - actual.keys()}))
    result = []
    for key, (raw, line) in actual.items():
        if signed[key] != raw:
            raise ValueError((SIDE_SOURCE, line, "text mismatch", key))
        result.append(Entry(key, raw, line, tuple(uses[key])))
    return result


if __name__ == "__main__":
    base = next(p for p in Path(__file__).resolve().parents if (p / "tools/linebook.py").is_file())
    entries = check_side_words(base, final=True)
    print("SIDE_WORDS_OK", len(entries), "references", sum(len(e.uses) for e in entries))
