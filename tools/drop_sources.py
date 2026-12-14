"""Build the optional offline reference from a local OSRSReboxed npc-drops.json."""
from collections import defaultdict
from fractions import Fraction
import json
from pathlib import Path
import re
import sys

data = json.loads(Path(sys.argv[1]).read_text(encoding="utf8"))
output = Path(__file__).resolve().parents[1] / "src/main/resources/com/rebuildmode/drop-sources.tsv"
items = defaultdict(set)
names = {}
for table in data["tables"].values():
    for group in ("entries", "tertiary"):
        for entry in table[group]:
            item = entry.get("item_id")
            if not item or entry.get("assumed_rarity"):
                continue
            # Conditional weights are not standalone odds. Prefer the Wiki's
            # printed fraction, including group access where applicable.
            if entry.get("published_rarity"):
                a, b = entry["published_rarity"].split("/")
                rate = Fraction(a) / Fraction(b)
            elif entry.get("weight_basis"):
                continue
            elif entry.get("always"):
                rate = Fraction(1)
            else:
                rate = Fraction(str(entry["weight"])) / Fraction(str(entry["out_of"]))
            if not 0 < rate <= 1:
                continue
            rolls = 1 if group == "tertiary" or any(entry.get(k) for k in
                ("always", "pre_roll", "separate_roll", "once_per_kill")) else table.get("rolls", 1)
            if table["table_id"] == "zulrah" and entry.get("section") == "Uniques":
                rolls = table["rolls"]
            variant = table["label"] if table["label"] != "Drops" else ""
            notes = " ".join(entry.get("notes", []))
            # Keep exceptions such as special tasks and Wilderness rules on the Wiki.
            task = re.search(r"1/([0-9,]+) while on an? .+ Slayer task[.]$", notes)
            if task:
                boosted = Fraction(1, int(task[1].replace(",", "")))
                items[item].add((boosted, table["wiki_page"], ("On task " + variant).strip(), rolls))
                variant = ("Off task " + variant).strip()
            elif notes == "Only dropped while on an applicable bounty task.":
                variant = ("Bounty task " + variant).strip()
            elif notes:
                variant = (variant + " *").strip()
            items[item].add((rate, table["wiki_page"], variant, rolls))
            names[item] = entry["name"]

with output.open("w", encoding="utf8", newline="\n") as out:
    print("# OSRS Wiki contributors via OSRSReboxed | CC BY-NC-SA 3.0 |", data["meta"]["generated"], file=out)
    for item in sorted(items, key=lambda i: (names[i].lower(), i)):
        for rate, npc, variant, rolls in sorted(items[item], key=lambda r: (-r[0], r[1:])):
            row = (str(item), names[item], npc, variant, str(rate), str(rolls))
            assert not any(c in field for field in row for c in "\t\r\n")
            print(*row, sep="\t", file=out)
print(len(items), "items,", sum(map(len, items.values())), "sources")
