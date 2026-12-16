# Rebuild Mode player guide

Rebuild Mode tracks item permissions on an existing account. Choose a PvM wallet or Bronzeman-style item unlocks. A run begins with only the starting items you select.

Switching computers? [Check how to sync an existing run](../README.md#continue-on-another-computer) before starting a new one.

## Getting started

1. Log in, select the gold lock with a green arrow in the RuneLite toolbar and click **Open dashboard**. Enable RuneLite's **Loot Tracker** if you want NPC drop observations.
2. Click **Start run**. A run is one rebuild attempt with no time limit. Choose a rule and, for PvM, starting GP (default 0). Choose any starting permissions using the steps below. Click **Review run**, then **Start run** to confirm. Starting another run archives the previous history and starts fresh. Your bank and RuneLite loot history stay intact.
3. Search **Equipment** or use **Track another item**. Name lookup uses RuneLite's priced item list and shows up to 40 results. Use a numeric item ID for other items. Tracking an item leaves it locked. Use the card to add a goal, select a current grind, or confirm a manual unlock or re-lock with an optional note.
4. **Loot** shows matched pickups from the run and session estimates for drops and pickups. Leaving items behind requires no action.
5. In **PvM rebuild**, open **Finances** for the wallet, savings and GE transactions. **History** searches every run, newest first. Use **Older** and **Newer** to browse 100 matches per page.
6. Use RuneLite's normal Alt-drag controls to move the overlay. Toggle it in the sidebar or enable compact mode in plugin settings. Close the dashboard independently of the game.

## Goals and grinds

A goal is an item you want. Start a grind to track that goal in game. The progress overlay appears only for the active grind and disappears on pause, removal or completion. It shows progress toward your KC or available GP target. It shows grind KC from zero, including when you set a GP target. Both overlay sizes show **Kills/hr** for the current session. The rate uses matching kills and logged-in time with the grind selected, including idle time. Pausing stops the clock. The rate resets with the session and can fluctuate early on. Compact mode hides session KC and loot. Unlock banners work independently.

1. Choose **Add goal** on an equipment card or from an item's **Rebuild Mode** menu. Open **Goals** to prioritize, start, pause or complete it. Starting a different grind pauses the previous one.
2. **Edit goal** lets you select a listed drop source, type an exact in-game name or leave it blank. A blank field tracks loot from all activities and KC from all listed sources for the goal item. Set an optional KC target or an eligible GP balance target. The progress bar measures that target. Check **Complete when unlocked** to close the goal when permission is granted, including a manual grant. Leave it off to decide when to finish.
3. The session and since-start rows show observed kills, loot events, estimated value and active time. **Reset session** starts fresh counters for that goal only. Logout and plugin reload also reset session counters. Completed goals keep their totals even if you start another goal for the same item.
4. **Observed KC** counts increasing kill count messages and NPC loot events only for NPCs listed under **Drop sources** for the goal item. A Vyrewatch Sentinel counts toward a Blood shard even if it drops something else. A Shellbane Gryphon contributes loot but no Blood shard KC. Missing sources and unlisted names show **KC unavailable** when selected. The [offline table](drop-sources.md) covers direct drops and may omit indirect or conditional sources. Enable **Loot Tracker** for NPCs without chat KC. Each eligible NPC loot event counts once regardless of stack count. A matching chat message within five seconds counts toward the same kill. A message at 1,200 adds only one observed kill. Kills with neither signal are missed, and delayed or differently named messages can double-count. Earlier loot history is unchanged. Activity filtering uses exact names after normalizing case and spacing. Changing the selected activity refilters the observations collected while the goal was active.
5. Optional drop probability requires a named activity, observed KC and a user-entered denominator. Enter 512 for one chance in 512 per independent kill. Leave this blank for variable rates, multiple rolls or team loot. The displayed percentage describes the chance of at least one drop across observed kills. It does not change the next roll.

Time measures logged-in game ticks while the grind is selected, including idle time, across all activities. The timer checkpoints every 50 ticks and on goal changes. Abrupt shutdown can lose the last interval. The sidebar and expanded overlay show both total and session KC. The overlay loot estimate covers the entire session.

## Drop sources

Choose **Drop sources** on an Equipment or Goals card, or open the tab and search by item name or ID. The highest listed rate per roll appears first. Compare variants and roll counts before choosing a grind. An asterisk flags Wiki notes or extra conditions. **View on Wiki** opens the item page in your browser.

This offline [reference](drop-sources.md) covers direct NPC drops. A blank result can mean a crafted item, an indirect reward or missing data. Selecting a source does not change your goal, drop probability, permissions or overlay.

## Finding gear

Combine text, unlock status, goal, slot, style and ownership filters on **Equipment**. A positive attack or damage bonus qualifies an item for that style. Hybrid gear can appear in several styles. **Seen** uses the latest inventory, equipment and bank observations. **Absent** requires all three containers to have been observed. **Unknown** covers incomplete evidence. The bank snapshot can become stale until you open it again.

## Unlock notifications

A new permission shows a four-second **Item unlocked** banner at the top of the game with the item sprite, name and source. A confirmed pickup shows the NPC, a quest grant shows the quest, and a funded purchase shows the actual GP paid for that fill. Batch quest grants share one notification. Starting items, login, previously unlocked items and unconfirmed drops do not trigger the banner. Toggle **Rebuild Mode → Unlock notifications** independently of the progress overlay.

## Gear markers and ownership

Locked gear has a red lock. Unlocked gear keeps its original sprite. A gold border identifies goals in either state. Bank, inventory and equipment markers have independent switches in RuneLite settings.

During a run, right-click an item in the bank, inventory or equipment tab and open **Rebuild Mode**. **Add goal** tracks a new item without unlocking it. Existing goals have options to set or pause the current grind and remove the goal. **Unlock manually** and **Re-lock** take effect immediately, record the change in History and confirm it in game chat. To add an optional note, use the dashboard instead. The submenu only edits your rebuild history, which can sync through RuneLite.

In RuneLite settings under **Rebuild Mode**, **Block locked gear** is off by default. Enable it to cancel recognized Wear, Wield and Equip clicks on locked gear during a loaded run. The guard uses the GE gear classification, including items outside the dashboard and excluding ammunition. Withdrawals, deposits, equipment removal and gear already worn are unaffected. **Warn on locked equipment** separately reports newly observed locked equipment with a 15-tick cooldown for the same item.

This opt-in guard uses [MenuOptionClicked.consume](https://static.runelite.net/runelite-api/apidocs/net/runelite/api/events/MenuOptionClicked.html) on standard inventory, bank and equipment widget actions. Unidentified items, other action names, other interfaces and other clients can bypass it.

Equipment cards show last-observed inventory, worn and bank quantities for this session. A question mark means the container has not been observed. Bank quantities may be stale until the bank is opened again. Placeholder slots do not count, and bank transfers do not fund the wallet. Imports only apply to the explicit choices confirmed at the start of a run.

## Automatic loot tracking

1. Enable RuneLite’s **Loot Tracker** for NPC drops. **Loot** shows the estimated value dropped and picked up since login or plugin restart. For example, 2m dropped and 1m picked up means you collected items worth roughly 1m. Neither estimate funds the wallet.
2. With **Auto-confirm pickups** enabled, a **Take** click and a matching inventory gain within 8 ticks count up to the observed quantity of that exact item variant from the previous 200 ticks. Repeated stacks are matched newest first. Only the amount received counts. An unrelated identical stack can be mistaken for a pickup. Missing events, partial stacks taken later and items sent directly to storage can be missed.
3. There is no drop confirmation queue. Earlier history stays intact and old unconfirmed drops receive no retroactive credit. A missed unlock can be corrected through the right-click menu.
4. Search **Loot** by item, ID or source. In PvM, **Remove quantity** records losses or consumption without changing GP. Remaining quantities help attribute GE sales and can differ from what is in your bank.

Matched coin pickups immediately credit the PvM wallet once. Non-coin pickups only earn GP when sold. Use **Credit coins** only for an older uncredited coin lot. If an unmatched sale needs a manual entry, dismiss the sale first to avoid double counting.

## Achievement diary gear

During setup, choose **Achievement diaries → Scan** and select your starting gear. In an active run, use **Equipment → Scan diary rewards**. Review the item sprites and tiers, uncheck anything you have not claimed and confirm. Both modes support this import.

The scan offers the highest completed tier in each of the 12 regions, including Karamja gloves and Rada’s blessing. It reads completion flags on demand. It cannot verify ownership. It skips existing decisions in the current run, including manual re-locks. Each confirmed unlock records DIARY_REWARD in History without adding GP or loot. Lamps, other utility rewards and the purchasable diary cape are excluded.

## Quest rewards in an active run

Open **Equipment → Scan quest rewards**. The client checks 17 quests via [Quest.getState](https://github.com/runelite/runelite/blob/master/runelite-api/src/main/java/net/runelite/api/Quest.java) on the client thread. The preview preselects new rewards and shows native sprites and quest names. Uncheck any exceptions and confirm once. Scans are on demand, including after starting a run. Both modes allow this explicit import. It grants permission without adding GP or loot, skips existing decisions including re-locks, and records QUEST_REWARD in History.

The initial [reward mapping](../src/main/java/com/rebuildmode/QuestReward.java) covers 18 items, including Sunspear and Hallowed flail from [The Blood Moon Rises](https://oldschool.runescape.wiki/w/The_Blood_Moon_Rises). It uses a curated subset of [quest item rewards](https://oldschool.runescape.wiki/w/Quest_item_rewards). Completion establishes eligibility only. Purchased gear, optional choices and separately upgraded forms are outside the scan.

## PvM wallet and savings

**Available** is the amount you can spend. **Save GP** moves part of it to a named pot such as Whip or Boots. **Withdraw** moves savings back. Transfers never move in-game coins or count as earnings. Pots belong to the current run and start empty on a new run.

Use **Add income** or **Log expense** once per activity for amounts the plugin missed, including skilling, alchemy or supplies. Enter a positive amount such as 250k and optionally add a source. Include only GP that has not already been counted. The wallet does not follow your bank balance.

### How profitable was the trip?

Enable RuneLite’s **Loot Tracker** and Rebuild Mode’s **Auto-confirm pickups**. Open **Finances → Breakdown** to see the supplies counted since login. The estimate resets on logout, plugin restart or a new run. It’s available in PvM rebuild only.

If a Slayer task drops 2m, you collect 1m and use 150k of supplies, estimated profit is **850k**. Selling those items later adds the verified proceeds to your wallet once. Your estimate stays at 850k. Savings transfers and manual wallet adjustments also leave it unchanged.

- **Food and drinks** count when an Eat or Drink action matches an item decrease. Potions use one dose at a time. Multi-bite foods and unusual item variants can be inaccurate.
- **Ammunition and runes** count small stack decreases while targeting an NPC. Rune pouch quantities are included. Charged weapons, stored ammunition, indirect damage and spells without an NPC target can be missed.
- **Partial** means some items had missing prices or values that could not be counted. Skipped pickups, banked rewards and unobserved supplies can also affect the estimate.

### Transaction review

**Finances** can filter the ledger by credits, debits, manual entries and GE transactions. The review queue shows the slot, direction, new quantity and reported GP for each pending fill. Select a fill and choose **Review** or **Dismiss**. Dismissal leaves the ledger alone. Manual corrections require a reason and remain separate in History.

- **Sales** require enough remaining confirmed pickups observed by the fill time. For a live sale filled in one step, Rebuild Mode credits the observed coin stack once the sold slot clears. It checks the GE slot container or the coin stack you click in offer details. A chat message reports the credit. The sidebar flags outstanding sales. For split fills, missing payouts or other uncertainty, open **Finances**, select the sale and click **Review**. Confirm the items came from eligible loot and enter the collected net proceeds after tax for that fill only. The ledger consumes the oldest matching lots first. Dismiss mixed or prior stock. The client cannot identify individual copies.
- **Funded gear** in PvM rebuild can pass the active GE guard when available eligible GP covers the entire new offer. The plugin reserves quantity × unit price for that slot. A matching live purchase fill debits the actual cost and unlocks the item immediately, even on a partial fill. The game still handles collection. Price improvements and cancellations release unused GP. A subsequent re-lock keeps the remaining funds reserved and prevents later fills on that order from granting permission again.
- **Available GP** excludes holds. Finances shows the reserved amount. For example, with 1,000 GP, bidding 400 each for two helmets leaves 200 available. Buying the first for 350 leaves 250 available and 400 reserved. Cancelling the rest returns availability to 650.
- **Other purchases** still use the review queue. Confirm collection and actual cost before funding an eligible purchase. Prior debits reduce the budget for other pending fills. Income received later cannot retroactively fund them.

The [RuneLite offer API](https://static.runelite.net/runelite-api/apidocs/net/runelite/api/GrandExchangeOffer.html) exposes cumulative quantity and spending. The plugin takes a baseline after three game ticks, persists slot snapshots in the run journal, and processes [offer changes](https://static.runelite.net/runelite-api/apidocs/net/runelite/api/events/GrandExchangeOfferChanged.html) as deltas. Partial fills survive cancellation. An observed empty slot permits reuse. Existing, discontinuous, offline and bond fills are excluded from settlement when detected. The API provides no durable offer ID, proof of collection or guaranteed net proceeds. Missed transitions, login timing and identical replacements can be ambiguous. Automatic purchase grants require a reserved order with the same slot, item, quantity and limit price, plus a positive, consistent increase in purchased quantity and cost. The reported sale price alone never triggers a credit. Sales already pending before the update still need review.

## Choosing a mode

In **Drop only**, you can sell freely and rebuy unlocked items without a wallet. New inventory gains can unlock supplies, drops, shop purchases and crafted items. Starting inventory, known bank, GE and trade transfers and detected unequips are excluded. This is an inference. Unusual storage interfaces and timing can cause incorrect unlocks. Use **Re-lock** or **Unlock manually** to correct them.

| Mode | Can eligible GP unlock new gear? |
| --- | --- |
| PvM rebuild | Yes, on a matching funded GE fill or a qualifying reviewed purchase |
| Drop only | No |

## Clearing a run

Click **Clear run** in the dashboard and confirm to stop the current run without starting a replacement. The active balance, unlocks, goals, pending drops and session estimate reset, and the overlay and GE restriction stop. **History** remains searchable. Restarting the client leaves that run archived. **Start run** uses the next number. Clearing does not change in-game items or existing GE offers.

## Grand Exchange buy restriction

In RuneLite settings open **Rebuild Mode → PvM GE buy restriction**. This setting applies only to PvM rebuild. **All locked gear** is the default. Drop only requires an unlock for every GE item, including supplies, regardless of this setting.

| Setting | What a locked item means for a buy offer |
| --- | --- |
| All locked gear | Block equipment, including gear outside the Equipment tab. Exclude ammunition and ordinary supplies. Equippable tools and cosmetics can count as gear. The 12 starter gear IDs are recognized even when stats are missing. If equipment metadata is missing, non-stackable items with Wear, Wield or Equip actions also count as gear. Unidentifiable items pass through. |
| Locked dashboard items | Block only items shown in the Equipment tab, including the starter catalog, imported items and additions via Track another item. |
| Every locked item | Require an unlock for all items, including supplies. |
| Off | Leave GE clicks unchanged. |

The table describes the scope of the guard. **PvM rebuild** allows the funded gear exception above for locked gear in that scope. **Drop only** blocks all locked purchases. An unlocked item passes through without an automatic debit. With the PvM guard off, purchases remain available for manual review. New reservations require a verified empty slot. For a different price or quantity, cancel and collect the previous offer first. If no offer appears after ten ticks, the plugin rechecks the slot and releases the hold if empty.

This is a local guard on the standard GE confirmation widget. It cancels a blocked click and explains why in game chat. It never places, modifies or cancels offers. Sales, collection and existing offers are unaffected. It cannot prevent purchases outside this client, before a run is loaded or through any path that bypasses that widget. Live GE behavior and Plugin Hub acceptance remain unverified.

## Starting permissions

Starting gear lists and searches exclude supplies, coins and ammunition. Set starting GP separately in PvM.

The left panel shows the rule, starting GP in PvM and a live breakdown of selected items by source. Use **View selected items** to check the combined list. The item list, final review, tracked item search and pickups use native RuneLite sprites. A preview below the source counts shows up to five selected items. Hover over an icon to check its name. Larger scans request sprites as rows enter the viewport.

Starting GP accepts whole amounts such as `1,000,000` and case-insensitive shortcuts. Use `100k` for 100,000 GP, `1m` for 1,000,000 GP or `1.5b` for 1,500,000,000 GP. The expanded value appears as you type and in the final review. Negative amounts, fractional GP and values above the signed 64-bit limit are rejected.

The setup window stays open while you use the game. Switch sources using the dropdown. Each source starts unchecked. **Select shown** and **Clear shown** apply to the current filter. An item appearing in multiple sources is counted once, with the first selected source recorded. Clearing it anywhere removes it from the selection.

| Source | How to preview |
| --- | --- |
| Starter | Choose from the current catalog or enter a name or numeric ID and click **Find item**. Name lookup uses up to 100 matching pieces of priced gear. |
| Inventory or Equipment | Choose the source and click **Scan**. |
| Bank | Open the bank in game and click **Scan**. Zero quantities and placeholders are skipped. |
| Collection log | With setup open, open the log and click its Search icon yourself, then click **Scan** in setup. You can also open an individual log page and scan it. Scanned pages accumulate during setup. Coverage is partial and should be reviewed. |
| Achievement diaries | Click **Scan** to see the highest completed reward tier per region. |
| Selected items | Review or remove selections from any source, including items from earlier scans. |

Scans are one-time previews. Rescanning a container refreshes the offered list and preserves explicit selections for review. Neither item values nor coin stacks increase eligible GP. Only the starting amount field sets the initial balance. Cancel discards the draft. The setup dialog closes when the profile clears. Old journals use the same START boundaries and need no conversion.
