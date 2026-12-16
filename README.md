# Rebuild Mode

Start a gear rebuild on your existing account without clearing your bank. Choose your starting gear and GP, then earn new unlocks as you play. Gear you already own stays locked unless you select it.

## Choose your rules

- **PvM rebuild** uses a virtual GP wallet. Set aside savings, log income or expenses and unlock locked gear when a funded GE purchase fills.
- **Drop only** uses Bronzeman-style unlocks for gear and supplies. Obtain an item once, then buy more on the GE. Selling it keeps the unlock. This mode has no wallet.

Both modes let you set goals, track your current grind on the overlay and manually correct unlocks.

Open **Drop sources** from an item or goal to compare monsters and drop rates. You can also search by item name or ID. [Drop data and credits](https://github.com/bshelton/rebuild-mode/blob/main/docs/drop-sources.md).

## Start your first run

1. Log in and click the gold lock with the green arrow in RuneLite’s sidebar. Select **Open dashboard → Start run**.
2. Choose a mode and enter your starting GP. Use `1m` for one million. Pick gear individually or review a gear scan of your bank, inventory, equipment, Collection Log or Achievement Diaries.
3. Select **Review run → Start run**. Enable RuneLite’s **Loot Tracker**. The **Loot** tab compares estimated drops with matched pickups. Leave unwanted drops behind without reviewing them. Only collected coins and verified sale proceeds automatically fund the PvM wallet.

By default, the GE restriction covers gear. You can also enable equip blocking in Rebuild Mode settings.

## Continue on another computer

Use the same RuneLite account, RuneScape character and sync-capable plugin version on both computers. Sign in to RuneLite before playing. Open your existing run on the original computer first. The plugin keeps a local copy and adds your run history, including notes, to RuneLite's character-specific configuration for cloud sync.

Log out of the game and close RuneLite normally before starting it on the other computer. Check your unlocks, GP and goals before playing. If the run is missing, **do not start a new one**. Check the account and sidebar warnings, then restart RuneLite while online. RuneLite controls upload timing.

If one history includes all the events in the other, the plugin uses the longer one. If they disagree, sync pauses and each computer keeps its own progress. A computer with no local save waits for the conflict to be resolved. An unreadable synced history or one over the plugin's size budget (60 KiB encoded or 8 MiB uncompressed) also pauses sync. Keep playing on the original computer only until the issue is resolved.

The plugin keeps the first existing save it reads as `.before-sync` alongside the character's `.json` and rolling `.bak` in the `rebuild-mode` plugin data folder. Keep these files if you need help recovering progress.

[Player guide](https://github.com/bshelton/rebuild-mode/blob/main/docs/guide.md) · [Report a bug](https://github.com/bshelton/rebuild-mode/issues) · [Lumby Labs](https://bshelton.github.io/lumby-labs/)
