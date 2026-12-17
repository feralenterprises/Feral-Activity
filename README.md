# Feral Activity

A RuneLite plugin that keeps notes on what you do: live sessions with rates, a saved history, and a boss log
with the odds behind every drop.

## Features

Every skill and boss has its own scene and colours from the Trash Panda art pack: Vorkath fights happen on frozen
stone, woodcutting in the Gnome Stronghold. The header's lantern flickers while you play; animation only runs while the
panel is on screen.

**Now**: what you're doing right now, detected on its own.
- Skilling, combat, Slayer, boss, agility and minigame sessions start on their own, each with its own layout.
- Headline rates use elapsed time, banking and travel included; active-time rates are under "More".
- A live NPC target keeps the same fight active through misses. After 15 seconds without combat activity the trip pauses in place, keeping kills, loot, and supplies. Returning to that fight resumes it; a long pause or a confirmed change of activity files it to History. Skilling keeps its configured idle timeout.
- A session survives a client crash or restart and carries on, or is saved to history if it was long ago.
- XP and XP/hour per skill, progress to the next level and the time it will take.
- Items gathered or looted, their value and value/hour; for skilling, materials used and profit.
- Supplies show one single-dose icon per potion family with the number of doses actually used.
- Kills and kills/hour, bank trips and average trip length.
- At a boss: kill count, chance of a unique on the next kill, and your current dry streak.

**Bosses**: a kill and drop log for 62 boss encounters.
- Kill counts read from the game's own kill-count messages, plus kills tracked by the plugin.
- Every notable drop you receive, with the kill count and date.
- For each drop: its rate, the share of players who have one by your kill count, kills since the last observed drop when known, and the kill count by which 90% of players have one.
- For each boss: chance of any unique by now, kills per unique, the 50% and 90% kill counts, chance of the whole
  table.
- "What if": see the odds at any kill count.
- All supported bosses are listed automatically. Open your in-game Collection Log and click **Bosses → Sync collection log** to import item counts in one pass, locally. Individual pages can still supply lifetime boss KC. Imports are safe to repeat.
- **Bosses → Import Loot Tracker** reads saved boss loot for the current regular RuneLite character. It fills known drop sources without duplicating live records. It cannot recover loot not saved by RuneLite, including mobile drops. It does not edit the loot tab or change KC.
- Each boss shows how much of its history is known: Verified (collection log), Partial (kills the plugin saw) or
  Unknown. Unseen kills are never counted as misses.
- Shared drops, like dragon pickaxes and draconic visages, show the known account count separately from copies actually seen at that encounter. A collection log import never guesses which boss dropped earlier copies.
- Without a collection log, right-click a drop to add one you received earlier.
- Notable drops appear as item sprites in **Now → Uniques** and **Bosses → Drops**. Hover for the name, odds and count history. Collapse Uniques to hide it without stopping tracking.

**History**: every finished session, saved per character.
- Totals for today, the last 7 days and all time; lifetime totals survive old sessions being trimmed.
- Most played activities, rate trends, change against your previous session, and a CSV copy to the clipboard.
- Filter by skilling, combat or bosses. Click a session for its details.
- A star marks your best rate for each activity.

**In game**
- An optional overlay with the current activity and its rates.
- Optional chat messages name the notable drop and where it was seen.

## How the odds work

Drop rates come from the OSRS Wiki and are bundled with the plugin; each boss page shows the date they were read
and links to its Wiki page. Drops that share a roll are treated as exclusive on that roll, and separate rolls as
independent, so combined chances are exact for the model rather than approximations. Drops with special rules
(guaranteed at a kill count, contribution-based, fewest-owned) are listed under "About these odds" and are not
counted. Odds never show a drop as certain.

## Notes

- Data is stored per character in RuneLite's plugin data folder, keyed by account, never online.
- Barrows and Lunar Chest rewards are read from RuneLite's Loot Tracker event, so keep the Loot Tracker plugin on.
- Open the relevant collection log page to import prior drops. Shared items from before tracking cannot be attributed to a boss by the log.

## Development

```
./gradlew run     # RuneLite in developer mode with the plugin loaded
./gradlew test    # odds, drop table and session tests
```

Artwork and source attribution are detailed in the [asset notices](src/main/resources/META-INF/FERAL-ACTIVITY-NOTICES.md). RuneScape and Old School RuneScape are trademarks of
Jagex Limited. This is a free, unofficial fan plugin.
