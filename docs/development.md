# Development and verification

Based on the [official template](https://github.com/runelite/example-plugin/tree/46e14f2c448fab6cbc599df1015b9631dcf1fc52). The unchanged wrapper uses Gradle 8.10. The template's `latest.release` resolved to RuneLite client and API **1.13.10** during release preparation. Recheck resolution before distribution. The macOS developer run task exports `com.apple.eawt` to support RuneLite's full-screen adapter on JDK 21. No client modification or extra runtime dependency is needed.

| Milestone | Implemented | Remaining verification |
| --- | --- | --- |
| M0 | Standard plugin metadata, development launcher, sidebar, resizable Swing window, native sprites, movable overlay, profile and NPC loot subscriptions | Real sprites, multiple monitors, resize and reopen under a live login |
| M1 | Account-scoped runs, reviewed baseline, 12 initial gear cards, catalog additions, manual decisions, pending drops, active grind, session estimate, signed ledger, archived history | Real account switching, drops, persistence on disk, logout, world hops and plugin reload |
| M2 | One-time starting imports, partial Collection Log preview, three gear overlays, item menus, optional equip blocking, worn warnings, observed ownership, quantity review and pickup matching | Full Collection Log coverage, marker positions, warnings, real drop timing and persistence across restarts |
| M3 implemented | Pickup valuation, supply costs, funded buys, quest scans, goal queue, session and lifetime stats, KC, optional probability and filters | In-game checks for transaction timing, KC formats, filter coverage and UI |
| M4 in progress | CI, packaging tests, dashboard performance pass, release checklist and local recovery | Accessibility, export, live performance and release review |

## Version 0.4.1 pickup verification

- [ ] Take drake bones into a partly filled heavy bone sack, empty it, then test normal backpack pickup with the sack full. Check each gain pays once.
- [ ] Pickpocket, open coin pouches, loot a Thieving chest and open a clue casket. Compare Loot and Finances to the actual gains. Leave a ground reward behind and check that it earns no credit.
- [ ] For CoX, ToB and ToA, preview a chest, take one stack and send the remainder to the bank. Check both claims individually, including gear unlocks. Reopening the bank must not credit anything. Check that discarding unwanted loot grants nothing.

## Version 0.4.0

- PvM rebuild credits matched pickups at estimated value and deducts observed supply costs. GE sales no longer credit the wallet. Funded gear purchases still unlock items.
- Barrows and Moons of Peril goals count matching reward chests and finish on any selected piece. Check inventory timing with a full backpack and verify a multi-piece chest counts once.
- Test sync conflict selection with backups on both devices. Update all clients before continuing a synced run. Older builds cannot replay the new chest and wallet events.

## Version 0.3.0

This update adds diary reward imports, automatic pickup matching, an offline drop browser and a grind-only progress overlay. It also filters starting gear, fixes unsupported font separators and reduces snapshot allocations. The first Hub release was 0.2.2.

Version 0.3.0 reads existing schema 1 journals. The older client cannot replay the new DIARY_REWARD event. Back up your local profile before switching between development and older Hub builds. Never overwrite an unreadable journal.

## Implementation limits

- A run stays active until cleared or replaced. Archived runs remain searchable in History. No restoring archived runs or automatic carryover. Manual overrides remain available in both.
- NPC pickup matching uses a Take click plus a raw inventory gain, bounded by recent observed NPC drops. Drop only also infers item unlocks from canonical inventory gains outside known transfer interfaces. The PvM wallet credits matched pickups and deducts tracked supply costs. Savings use signed ADJUST_GP events with a savings/ reference so older clients still see the reduced spending balance.
- The sole loot adapter is Loot Tracker's NPC event. It requires Loot Tracker to be running. No forced dependency or automatic setting changes. Matching stacks from the same source in one tick are collapsed regardless of order. Exact stored observation references are rejected on replay. RuneLite supplies no durable unique drop ID here. Distinct identical kills in that tick may merge, so the drop estimate may be low. A later delivery with a new timestamp and tick cannot be distinguished from a fresh drop reliably.
- Session estimates reset on a new run, logout or plugin restart. Activity and goal totals replay from the journal. Increasing kill-count messages in game and spam channels pair with NPC loot observations by normalized name within five seconds. New GRIND_LOOT references start with npc/ to distinguish them from older loot-only entries. Loot Tracker supplies the separate loot estimates.
- No plugin network calls, remote services, account credentials, bundled item art, gameplay automation or client frame changes. Reviewed [Plugin Hub guidance](https://github.com/runelite/plugin-hub), [review process](https://github.com/runelite/runelite/wiki/Plugin-Hub-Review) and [restricted features](https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features). The [Plugin Hub submission](https://github.com/runelite/plugin-hub/pull/22399) was merged on December 14, 2026.

## Architecture and recovery

- The client thread owns the Rebuild event journal. ConfigManager.getRSProfileKey and RuneScapeProfileChanged identify the account. GameStateChanged gates access. GameTick retries when the client reports login before the player name or profile is available. A pending read is never duplicated. Commands carry account-generation and run guards. A View snapshot feeds the EDT and OverlayPanel. ClientToolbar, NavigationButton and PluginPanel launch the plugin-owned JFrame. ItemManager.getImage and AsyncBufferedImage.addTo supply sprites.
- [WidgetItemOverlay](https://static.runelite.net/runelite-client/apidocs/net/runelite/client/ui/overlay/WidgetItemOverlay.html) registers bank, equipment and inventory drawing. [ItemContainerChanged](https://static.runelite.net/runelite-api/apidocs/net/runelite/api/events/ItemContainerChanged.html) updates cached gear and quantity snapshots. Session-only evidence is cleared on run or account transitions.
- The GE adapter uses [MenuOptionClicked.consume](https://static.runelite.net/runelite-api/apidocs/net/runelite/api/events/MenuOptionClicked.html), InterfaceID.GeOffers.SETUP_CONFIRM, VarbitID.GE_NEWOFFER_TYPE and VarPlayerID.TRADINGPOST_SEARCH. It only checks the active client-thread profile.
- LootReceived, LootRecordType.NPC, ItemStack, ItemManager.canonicalize, getItemComposition, getItemPrice and search were checked against the resolved client. The adapter stores raw and canonical IDs for candidates. Review confirmations carry the original reference. Manual money changes use checked long arithmetic.
- Setup reads InventoryID.INV, WORN and BANK on demand. Collection log previews read visible ITEMS_CONTENTS children with positive quantities and zero opacity. While setup is open the plugin also observes search callback 4100 via ScriptPreFired, following the argument convention in [WikiSync](https://github.com/weirdgloop/WikiSync/blob/1ff4ea0653395b552844d658d3668815d82e0a79/src/main/java/com/andmcadams/wikisync/WikiSyncPlugin.java). The Collection Log reader invokes no game script or menu action. This callback is version-sensitive and full coverage is never assumed. Verify after updates. The history records BANK_IMPORT with the individual container label, COLLECTION_LOG_IMPORT or STARTER.
- Local schema 1 uses one JSON journal per RuneScape profile in the plugin data directory returned by Plugin.getPluginDirectory() under `rebuild-mode`. Each START begins the next numbered run. Each event records time, kind, canonical and raw IDs, amount, reference and note. No earlier released schemas exist. Unknown versions or malformed journals stop loading. Future migrations must validate the old version before conversion.
- RuneLite Filepath and a serialized background queue write snapshots only on history changes. When several changes arrive before a write starts, the writer takes the latest complete snapshot for that profile. The next profile load has a separate queue. A temporary file replaces the current JSON atomically, retaining the preceding file as a sibling .bak. A crash before the queue drains can lose recent changes. Use one client per profile. For recovery, close RuneLite, preserve both files, copy the matching .bak over the damaged .json and reopen. Never rename a different account's file. Overlay preferences, GE restriction and window bounds use RuneLite configuration.

## Verification

Run the commands below from the repository root with a JDK that supports the Gradle wrapper. Development used JDK 21 with Java 11 output.

```sh
./gradlew clean test build
./gradlew dependencyInsight --dependency net.runelite:client --configuration compileClasspath
./gradlew run
```

On Windows use `gradlew.bat`. For sign-in follow [Using Jagex Accounts](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts).

The Gradle build and 87 automated tests passed, including reservation accounting, partial fills, banner rendering and expiry, goal replay, KC deduplication, session reset, equipment filters, probability, quest grants and re-locks, partial GE fills, concurrent budgets, stale reviews, coin credits, equip click filtering and cancellation, item menu choices, override replay, marker drawing and toggles, cooldowns, partial pickups, repeat observations, quantity removal, stale drops, switching modes without losing draft choices, GE policy and confirmation routing, run clearing and reload, draft selection across sources, exclusion rules, grouped GP amounts, import provenance and journal reload. Coverage includes two account keys, two runs, stale and repeated observations, reviewed grants, manual revocations, estimation, ledger bounds, missing prices and sprites, JSON replay and invalid data, goals, dashboard filtering and overlay rendering. Tests use synthetic data and in-memory JSON. They do not prove game behavior or filesystem durability.

The M3 development client initialized and registered the plugin and GE listener. Startup alone does not verify gameplay. Automated UI checks use synthetic data. No game input is automated.

### Offline data and performance review, December 14, 2026

The local build packages the drop table (124,425 compressed bytes) and toolbar icon. Source review and a scan of the compiled classes found one external URL, the item Wiki page opened by a user click through RuneLite LinkBrowser. The plugin has no HTTP client, telemetry, update polling or remote data fetch. RuneLite supplies its shared prices, item definitions, images and settings. RuneLite itself, including its settings sync, has separate network behavior.

Profile loading and the Drop sources tab share a bundled table loaded once on a background worker. Each goal keeps a set of normalized source names for KC lookups. Replaying the journal filters both loot and chat KC without changing the recorded events. The journal shares immutable completed pages between snapshots. The pickup matcher discards expired evidence without removing pending drops. Gear and progress overlays skip unused work and reuse display components. Run and profile transitions clear sprite references.

Local synthetic measurements used JDK 21 with a fixed 128 MiB heap. The index estimate is a post-GC heap difference after warming the loader. Allocations are calling-thread bytes per operation after 15 warmups. Searches used 500 repetitions of `whip`. The journal test started with 5,000 NPC observations, 2,500 confirmed pickups and 750 item names. Each of 350 iterations appended a GP adjustment and constructed a View using the same mutable name map. The test deliberately excludes the additional name and sprite snapshot reuse in the live session.

| Measurement | Before | After |
| --- | ---: | ---: |
| Drop index retained heap, approximate | 3,091,744 B | 1,010,480 B |
| Drop index search allocations | 77,254 B | 262 B |
| Journal update and view allocations | 85,304 B | 24,468 B |
| Journal update and view median | 41.1 µs | 12.1 µs |

These measurements exclude live game rendering, network traffic and storage latency. Save files remain compatible. Each background save still serializes the full history and backs up the previous file. At about 7,900 events, serialization alone allocated about 1.5 MB of temporary objects and took about 0.9 ms median with a null writer. Long-running profiles still need live storage and heap measurements. No history is pruned.

### Dashboard performance checks

A synthetic 760 × 470 Swing dashboard with 5,000 observed drops, 2,500 confirmed pickups and one active grind was measured on macOS with JDK 21. For each selected tab, nine successive 50-tick timer updates were timed on the Swing event thread. Timing included immutable view construction and synchronous dashboard refresh. Median times in milliseconds are shown below. These are local samples, excluding rendering, client callbacks, disk writes and actual gameplay.

| Tab | Before | After |
| --- | ---: | ---: |
| Equipment | 4.72 | 0.25 |
| Review | 3.30 | 0.13 |
| Finances | 22.31 | 0.15 |
| Goals | 12.94 | 0.84 |
| History | 11.78 | 0.09 |

Only the selected tab renders changed data. A hidden dashboard keeps its latest update for reopening. History displays 100 matches per page. A search with few matches can still scan the full journal. Saves still write a whole profile snapshot, so check large profiles on slower storage. Regression tests cover snapshot isolation, queued saves, identical GE fills and cross-run history navigation.

### Manual acceptance checks

- [ ] Compare setup and active diary scans against the in-game journal for mixed tiers, including Karamja and Kourend. Check images, partial selection, re-locks and history after reload. Verify the completion flags with claimed and unclaimed rewards. [DiaryReward](../src/main/java/com/rebuildmode/DiaryReward.java) uses named RuneLite varbits on the client thread only on request.

- [ ] Log in, check player name, start with one starter and zero GP. Move, resize, close and reopen the window. Verify native images and normal game focus.
- [x] Bank, inventory and equipment scans worked in a manual in-game test on December 13, 2026.
- [x] The Collection Log scan worked in a manual check on December 13, 2026. Full log coverage remains unverified.
- [ ] Check that bank placeholders are excluded, duplicate IDs count once and an excluded item stays locked after withdrawal.
- [ ] Scan an obtained and an unobtained Collection Log entry, test search and page scans, and verify the review list and History match your selections. Test cancel and logout during setup.
- [ ] Set a grind and check the sidebar, dashboard and overlay agree. Move, hide and restore the overlay.
- [ ] Observe a gear drop outside the initial catalog. Verify an exact pickup unlocks gear and credits its value once. Verify an exact coin pickup credits once. Disable Auto-confirm pickups in PvM and check that no wallet credit or review prompt appears. Re-lock, restart and check history.
- [ ] Add a manual credit and debit. Check that manual spending cannot exceed available GP.
- [ ] Hop worlds, switch accounts, disable and re-enable. Check isolation, no duplicate windows and restoration after restart.
- [ ] On a test profile, cancel a new run, then confirm one. Check the old history remains and no grants or balance carry over.

- [ ] Cancel **Clear run**, then confirm on a test run. Restart and check that only History is available until starting the next run.
- [ ] Verify the standard GE buy confirmation using an inexpensive locked item and a price you are willing to pay if the guard fails. Check the local message and that no offer was created. Test unlocked items, gear outside Equipment, supplies and selling separately.

- [ ] Check red locks, clear unlocked sprites and goal borders on a real item in the bank, inventory and equipment tab. Toggle each separately. Check that supplies and placeholders have no marker.
- [ ] Right-click an untracked item, add a goal, set a grind, cancel an unlock and verify it stays locked. Confirm the unlock and check History, the goal border and the absence of a check mark.
- [ ] Enable Block locked gear. Verify withdrawing and depositing still work, then try Wear or Wield on locked gear in the inventory and bank interface. Check the equipment slot stays unchanged. Unlock and retry, then verify removal.
- [ ] With blocking off, equip locked gear, remove it, wait 15 ticks, then re-equip. Verify the warning is informational, fires once per transition and respects the setting.
- [ ] Pick up a partial stack from an NPC. Verify the matched quantity, remove part and restart. Check remaining quantity, source, GP and permissions.
- [ ] Leave a drop on the ground. Withdraw that item from the bank later and confirm no automatic permission, eligible quantity or GP is granted.

- [ ] Scan completed quests on an active run, exclude one reward, confirm, re-lock another and rescan. Verify Sunspear and Hallowed flail after The Blood Moon Rises.
- [ ] Observe an existing offer at login, a partial fill, cancellation, collection, reuse and restart. Compare each reported delta with GE history. Confirm actual net proceeds only once.
- [ ] Verify a funded purchase against available GP, check Drop only rejects it and confirm a manual re-lock survives later fills.

- [ ] Start a named boss goal. Verify the first [game message](https://static.runelite.net/runelite-api/apidocs/net/runelite/api/events/ChatMessage.html) adds one kill, a multi-stack drop adds one loot event and the overlay agrees. Test a nonmatching source, pause, world hop and session reset.
- [ ] Check prioritization, progress bars, optional rate and auto-completion. Repeat a completed goal and check its older totals. Confirm the equipment ownership filter distinguishes unknown from absent before the bank is opened.
- [ ] Sell a matched pickup and collect the coins. Verify that no sale entry or extra credit appears.

- [ ] With a locked gear item in PvM mode, compare the in-game offer quantity and price with the reservation and actual debit. Check all GE slots, a rejected order, a partial fill, cancellation and a second offer. Confirm Drop only still blocks the purchase.
- [ ] Check a confirmed NPC pickup, manual unlock, quest grant and funded purchase for a single banner with the correct sprite and source. Confirm disabling notifications leaves the progress overlay intact.

The GE adapter reads GE_SELECTEDSLOT (one-based), GE_NEWOFFER_QUANTITY and GE_NEWOFFER_PRICE via the long varp API at confirmation. GE_RESERVE records the offer limit. Matching live GE_UPDATE and GE_BUY events are saved together. A confirmed fill establishes acquisition for this rule, independently of when the player collects it. The adapter never submits game actions. Verify the widget and variable mapping after client updates.

## Plugin Hub release checklist

1. Complete the in-game checks above on a test run. Verify that logout, world hops, stale events and disabled settings cannot affect another run. Check the equip and GE guards with other menu plugins enabled.
2. Run `./gradlew clean build` and verify the three GitHub Actions builds. Compare the resolved RuneLite dependency with [runelite.version](https://github.com/runelite/plugin-hub/blob/master/runelite.version). The Hub uses its own [standard build](https://github.com/runelite/plugin-hub-tooling/blob/v6/package/src/main/resources/net/runelite/pluginhub/packager/standard-build.gradle).
3. Review the [Hub rules](https://github.com/runelite/plugin-hub#reviewing). Disclose both client-side click guards, the local menu callbacks, the quest status query, Collection Log observation and local profile storage. No new menu action sends a request to the game server.
4. Follow the [submission instructions](https://github.com/runelite/plugin-hub#submitting-a-plugin). The only change in the Hub fork should be `plugins/rebuild-mode` with the HTTPS repository URL ending in `.git` and the full reviewed commit SHA. Refresh the SHA after each plugin change.
5. Verify upstream CI and address reviewer feedback before advertising Hub availability. The local build does not establish RuneLite approval.

## Resolving divergent histories

The profile I/O queue replays every distinct slot before offering a choice. Compatible histories still use the longest prefix. A genuine fork leaves the session unloaded, including on a new computer. This prevents idle ticks, GE observations and other events from extending an unwanted branch while the player decides.

The deciding installation archives the alternatives using Filepath, saves the winner, then publishes its own slot and a character-specific `saveChoice1` value via ConfigManager. The value records the selected event count, a SHA-256 fingerprint of its canonical JSON and fingerprints of the exact rejected copies. A second installation can recognize a continuation of the selected history. A new event on a rejected branch requires review again. No other device’s slot is rewritten. Upload timing remains under RuneLite’s control.

For a manual check, use the same updated version on both computers. Confirm that a normal handoff preserves the wallet, pots, gear and goal progress. On a test character with divergent copies, cancel Compare saves, reopen it, select a branch, close RuneLite normally and check the second computer. Verify that the selected balance appears once, the rejected history is backed up and subsequent progress returns to the first computer.

## Session profit in PvM rebuild

The [Plugin Hub version of Profit Tracker](https://github.com/mrhappyasthma/runelite-profit-tracker/tree/0fcc15d9bb6319f64be106729a76c6c2397786a6) compares item quantities across inventory, equipment, bank, rune pouch and GE offers. Its [usage notes](https://github.com/mrhappyasthma/runelite-profit-tracker#readme) describe gaps around bank baselines, charges and storage. The source uses BSD-2-Clause. Retain its notice and disclaimer if adapting code. No third-party code or runtime dependency was added.

SessionProfit receives the observed pickup quantities from Possessions. SupplyTracker combines canonical inventory and equipped quantities with rune pouch varbits once after a change. There is no extra bank scan, overlay calculation or HTTP request. The Finances tab updates the summary independently of the transaction ledger.

Eat and Drink clicks expire after four ticks and require a matching quantity decrease. A potion dose uses the four-dose variant price when identifiable, otherwise its current price divided by the remaining doses. While targeting an NPC, the estimate considers losses of up to two equipped missiles and twenty of each rune per tick. These conservative limits are heuristics. Transfers, death recovery and drop actions suppress estimates while updating the baseline. A simultaneous pickup and consumption of the same item can mask the loss.

## Pickup wallet and migration

New PvM pickups use one PICKUP_VALUE event. Its raw field stores the matched quantity, amount stores the total GP credit and reference links to the LOOT event holding the original variant. This lets replay recover the exact credited amount without looking up prices. Zero means no usable valuation. Drop only retains plain PICKUP events. Each tick with new tracked supply costs posts one signed SUPPLY_COST debit. Session counters reset independently.

The signed balance includes held GP. Available GP is the positive portion after subtracting holds. The negative portion is a shortfall. Manual expenses and new holds require available funds. A matching buy that already had a reservation can settle even after a supply debit creates a shortfall. Savings move only at the player’s request.

Existing journals retain prior PICKUP, CREDIT_COINS and GE_SELL records. Replay preserves those amounts without repricing any pickup. The live adapter ignores sell offers and has no payout listener. Older builds cannot decode PICKUP_VALUE or SUPPLY_COST. Keep the same updated build on both machines.

In-game checks still needed. Pick up a partial stack, use a potion dose, then sell the stack. Confirm the wallet changes only for the pickup and dose. Buy funded locked gear, check the unlock and actual debit, then log out and back in. Verify session counters reset while the wallet persists.
