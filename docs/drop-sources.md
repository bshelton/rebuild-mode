# Drop sources

The **Drop sources** tab uses an offline snapshot from December 10, 2026. It includes 16,369 rows for 1,787 item IDs. Each row represents a direct NPC table entry. A monster can have multiple variants or rolls.

The table gives published or reduced fractions per roll. For example, [General Graardor](https://oldschool.runescape.wiki/w/General_Graardor) has a 1/381 Bandos chestplate roll. [Zulrah](https://oldschool.runescape.wiki/w/Zulrah) rolls twice for a Tanzanite fang at 1/1,024 per roll. A roll rate alone cannot establish a personal chance per kill. For additional conditions, group rewards or game updates, check the item page.

The index omits entries with assumed or invalid odds and conditional weights without a published rate. It does not expand shared subtables, reward chains, crafting recipes or raid mechanics. The generator extracts explicit Slayer task rates from simple notes and marks other notes with an asterisk. An absent item or monster does not rule out a drop.

## Attribution

The [bundled drop data](../src/main/resources/com/rebuildmode/drop-sources.tsv) is adapted from [Old School RuneScape Wiki contributors](https://oldschool.runescape.wiki/w/RuneScape:Drop_Rate_Project) via [OSRSReboxed's NPC drop tables](https://github.com/RSPSApp/osrsreboxed-db/blob/98d504025a65b37a2373d37c48fb593b2060c774/docs/drops-json/npc-drops.json). The data is distributed under [CC BY-NC-SA 3.0](https://creativecommons.org/licenses/by-nc-sa/3.0/). Changes include reindexing by item, filtering, deduplication, reducing fractions and labeling variants. The plugin code remains BSD-2-Clause.

## Maintenance

Save the linked JSON file locally, then run the following commands from the repository root. This is a maintainer step. Building and running the plugin require no drop data download.

```sh
python3 tools/drop_sources.py /path/to/npc-drops.json
./gradlew clean build
```

When updating the snapshot, verify the license and source revision, spot-check the tables against the Wiki and update these counts. The dashboard and grind KC tracker share the packaged resource, loaded once on a background worker. Its Wiki button opens an external browser only when clicked.
