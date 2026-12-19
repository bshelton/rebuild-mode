# Rebuild Mode

Start a gear rebuild on your existing account without clearing your bank. Choose your starting gear and GP, then earn new unlocks as you play. Gear you already own stays locked unless you select it.

## Choose your rules

- **PvM rebuild** uses a virtual GP wallet. Matched pickups and claimed rewards add their estimated value, supplies and reclaim fees reduce it, and funded GE buys unlock gear.
- **Drop only** uses Bronzeman-style unlocks for gear and supplies. Obtain an item once, then buy more on the GE. Selling it keeps the unlock. This mode has no wallet.

Both modes let you set goals, track your current grind on the overlay and manually correct unlocks.

Open **Drop sources** from an item or goal to compare monsters and drop rates. You can also search by item name or ID. [Drop data and credits](https://github.com/bshelton/rebuild-mode/blob/main/docs/drop-sources.md).

## What counts toward profit?

Enable RuneLite’s **Loot Tracker** and Rebuild Mode’s **Auto-confirm pickups**. The plugin matches game events locally.

- **NPC loot** counts when you take it and the quantity increases in your backpack or heavy bone sack. Emptying the sack does not pay again.
- **The Gauntlet and Corrupted Gauntlet** pause gear restrictions and supply tracking inside the instance. Restoring your inventory on exit earns no credit. With auto-confirm enabled, the reward chest credits only matching backpack gains, once per claim.
- **Thieving and clues** count on matching inventory gains for supported chests, pickpockets and all six clue tiers. Examples include stone, Rogues’, Dorgesh-Kaan and H.A.M. chests. Open coin pouches in the same session to count their payout. If you open old and new pouches together, only the share earned this session counts.
- **Chambers of Xeric, Theatre of Blood and Tombs of Amascut** count when you take rewards or send them straight to your bank. The plugin matches the collection action to quantities removed from the raid chest within eight ticks. Opening a preview, discarding a reward or withdrawing it later from your bank earns no credit. If RuneLite misses the preview or the chest update, the plugin cannot verify that claim.

## Chest grinds

In **Goals**, choose **Barrows** or **Moons of Peril**. The picker selects the pieces still locked in your run. Choose any combination, including repeats, then select **Start grind**. Starting a grind pauses your previous one.

With RuneLite’s **Loot Tracker** enabled, each matching reward screen counts once. The first chest containing a selected piece completes the grind. The completed card shows one matching piece, and **Loot** lists the entire chest. The overlay shows chests and chests per hour. With Auto-confirm pickups enabled or in Drop only, a personal Barrows or Moons set piece unlocks even if the backpack update is missed. A reward roll alone grants no GP.

With **Auto-confirm pickups** enabled, the wallet credits direct inventory gains matched within one tick of the reward screen. At Moons you can also read the rewards before collecting. The plugin matches Take or Bank actions to items removed from the Lunar Chest within eight ticks of the action.

For earlier missed Moons rewards, open **Finances → Recover Moons**. Select only chests you kept in full and haven't already credited manually. This adds the original grind values as wallet adjustments. Only fully uncredited chests with a complete recorded value in the current run are eligible.

Use the same plugin version on synced devices. Older builds cannot read runs containing chest goals.

## Start your first run

1. Log in and click the gold lock with the green arrow in RuneLite’s sidebar. Select **Open dashboard → Start run**.
2. Choose a mode and enter your starting GP. Use `1m` for one million. Pick gear individually or review a gear scan of your bank, inventory, equipment, Collection Log or Achievement Diaries.
3. Select **Start run**. Enable RuneLite’s **Loot Tracker**. The **Loot** tab compares estimated drops with matched pickups. Leave unwanted drops behind without reviewing them. Keep **Auto-confirm pickups** enabled for automatic wallet credits.

In PvM rebuild, **Finances → Breakdown** shows estimated session profit from matched pickups minus food, drinks, ammunition, combat runes and death reclaim fees. The session display resets on logout. Your wallet keeps the credits and costs.

**Death fees** shows item recovery charges reported by the game. The full fee counts once, including any amount covered by Death’s Coffer. A bank-only payment needs a reclaim interface, a recent reclaim action or a gravestone retrieval confirmation. Dying, opening the interface and reclaiming free items cost nothing in the plugin. If the fee exceeds available GP, future earnings cover the difference.

For example, picking up 1m of loot, using 150k in supplies and paying a 50k reclaim fee earns 800k eligible GP. A funded 500k upgrade leaves 300k. Selling loot has no effect.

**Upgrading an existing run?** Existing balances carry over. Old pickups are never repriced. Use the updated version on every computer before recording new activity. Older versions cannot read the new wallet records.

By default, the GE restriction covers gear. You can also enable equip blocking in Rebuild Mode settings.

## Continue on another computer

Use the same RuneLite account, RuneScape character and sync-capable plugin version on both computers. Sign in to RuneLite before playing. Open your existing run on the original computer first. The plugin keeps a local copy and adds your run history, including notes, to RuneLite's character-specific configuration for cloud sync.

Log out of the game and close RuneLite normally before starting it on the other computer. Check your unlocks, GP and goals before playing. If the run is missing, **do not start a new one**. Check the account and sidebar warnings, then restart RuneLite while online. RuneLite controls upload timing.

If one history extends the other, the plugin loads the longer one automatically. If the histories diverge, tracking pauses before any new events get recorded. While paused, the plugin cannot enforce gear restrictions or track purchases.

1. Close RuneLite on the other computer. In the Rebuild Mode sidebar, select **Compare saves**.
2. Check the unlock counts, available GP, savings and active grind. A newer timestamp can reflect idle grind time. If the copy you expect is missing, cancel and check sync before continuing.
3. Choose **Use selected save**. Rebuild Mode backs up the other branches as `.conflict-…json` files on this computer and resumes the selected run. It never combines balances or drops. Close RuneLite normally so the decision can sync before you switch computers.

Update both computers before switching. Small saves keep their original format. Larger histories use up to 16 parts of 60 KiB each. Older versions cannot read multipart saves. A missing or inconsistent part pauses sync and leaves the local file in place. Restart after RuneLite finishes syncing to retry. If a discarded branch has new activity, you’ll be asked again. The plugin saves locally above 960 KiB encoded or 8 MiB uncompressed.

The plugin keeps the first existing save it reads as `.before-sync` alongside the character's `.json` and rolling `.bak` in the `rebuild-mode` plugin data folder. Keep these files if you need help recovering progress.

[Player guide](https://github.com/bshelton/rebuild-mode/blob/main/docs/guide.md) · [Report a bug](https://github.com/bshelton/rebuild-mode/issues) · [Lumby Labs](https://bshelton.github.io/lumby-labs/)
