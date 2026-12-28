"""Verify the eight-seed sea ledger against the frozen tenth review.
Usage: python VerifyHails.py [UTF-8 combined stdout from BalanceProbe 56 8 ledger]
No project files are changed. With no arguments, check the archived results.
"""
from collections import Counter, defaultdict
from csv import DictReader
from pathlib import Path
import sys

root = Path(__file__).resolve().parent


def table(name):
    with (root / (name + ".tsv")).open(encoding="utf-8-sig") as f:
        return list(DictReader(f, delimiter="\t"))


def read():
    if len(sys.argv) == 1:
        return table("hail-careers"), table("hail-probe"), table("hail-encounters")
    raw = Path(sys.argv[1]).read_text(encoding="utf-8-sig").splitlines()
    def select(tag):
        return list(DictReader([line[len(tag):] for line in raw if line and
                                (line.startswith(tag) if tag else line[0] not in "!@")], delimiter="\t"))
    return select(""), select("@"), select("!")


def key(row):
    return row["plan"], int(row["seed"])


if not __debug__:
    raise SystemExit("Do not run with -O. This test uses assertions.")
ledgers, probes, meetings = read()
seeds = {143748, 143749, 1, 35, 42, 2026, 81745, 832457}
plans = {"SEA_BOW", "SEA_FLEET", "SEA_LOOSE", "SEA_WING", "SEA_MIX", "SEA_PAY"}
expected = {(p, k) for p in plans for k in seeds}
for group, original in ((ledgers, "daunts"), (probes, "daunts-probe")):
    index = {key(row): row for row in group}
    assert len(group) == 48 and set(index) == expected
    baseline = table(original)
    assert len(baseline) == 24
    for row in baseline:
        same = index[key(row)]
        assert same == row, (key(row), [(f, x, same.get(f)) for f, x in row.items() if same.get(f) != x])

samples = defaultdict(list)
income = Counter()
cuts = Counter()
for m in meetings:
    samples[key(m)].append(m)
assert set(samples) == expected

for l in ledgers:
    ident = key(l)
    p = ident[0]
    voyage = samples[ident]
    assert int(l["checks"]) == 8 and len(voyage) == int(l["pirate"])
    income[p] += int(l["cash"])
    counts = Counter(m["decision"] for m in voyage)
    result = Counter(m["end"] for m in voyage)
    for action, field in (("喊退", "yield"), ("交战", "duels"), ("付钱", "tollCount"), ("撤回", "withdraw")):
        assert counts[action] == int(l[field]), (ident, action)
    assert result["敌沉"] == int(l["wins"])
    assert result["我沉"] + result["接舷"] + result["脚本停手"] == int(l["losses"])
    assert result["接舷"] == int(l["board"])
    # Independently reconstruct per-slot memory from only the input orders,
    # events and timestamps. A payment changes the opening, never the count.
    state = {}
    wins = 0
    for seq, meeting in enumerate(voyage, 1):
        t, slot, prior, crew, nerve, need = (int(meeting[k]) for k in ("time", "ship", "previous", "manned", "nerve", "need"))
        heavy = meeting["hull"] == "重弩船"
        escort = meeting["escort"] == "1"
        action = meeting["decision"]
        assert seq == int(meeting["event"]) and wins == int(meeting["winsBefore"])
        assert slot in (0, 1, 2) and (not slot or heavy == (slot == 2))
        assert escort == (meeting["route"] in {"常规护航", "随船单"})
        assert not escort or p == "SEA_FLEET"
        n, recent, method, paid = state.get(slot, (0, 0, "", False))
        if t - recent >= 14 * 240:
            n = 0
        assert prior == n and need == min(6, 3 + heavy + escort + min(2, n)), meeting
        if slot == 0:
            opening = "开口无名重弩" if heavy else "开口无名"
        else:
            head = "撤后" if method == "撤回" else "再喊" if method == "喊退" and n else "再遇" if paid else "开口"
            opening = head + ("重弩" if heavy else "快艇")
        assert meeting["opening"] == opening, (meeting, opening)
        if slot:
            if action == "喊退":
                n += 1
                recent = t
            if action == "交战":
                state.pop(slot, None)
            else:
                state[slot] = (n, recent, action, paid or action == "付钱")
        assert (action == "交战") == (meeting["end"] != "-") == (int(meeting["ticks"]) > 0)
        if p == "SEA_BOW" and nerve == 3:
            assert (action == "喊退") == (not heavy and not prior), meeting
            cuts[("bow", slot, heavy, prior, action)] += 1
        if p == "SEA_WING" and wins >= 2:
            assert crew == 1 and nerve == 4
            assert (action == "喊退") == (prior == 0 if heavy else prior <= 1), meeting
            cuts[("wing", slot, heavy, prior, action)] += 1
        if p == "SEA_MIX":
            assert (wins < 2) == (action == "交战"), meeting
        wins += meeting["end"] == "敌沉"

for group in ("bow", "wing"):
    total = sum(n for (g, *_), n in cuts.items() if g == group)
    assert total == (240 if group == "bow" else 235), (group, total)
assert income["SEA_BOW"] >= income["SEA_PAY"] and income["SEA_MIX"] >= income["SEA_PAY"]
print("HAIL_LEDGER_OK plans=6 seeds=8 reloads=384 priorRows=24 events=" + str(len(meetings)))
for plan in sorted(plans):
    print(plan, income[plan] / 8, dict(Counter(r["end"] for r in meetings if r["plan"] == plan)))
