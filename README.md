# Feral Activity 1.2.2 | Windows playtest

Feral Activity tracks your live session, boss drops and per-character history. It runs independently of Feral Gear and keeps its existing plugin ID and character files.

Extract the entire folder, close other RuneLite clients and double-click **PLAY-FERAL-ACTIVITY.cmd**. **BUILD-FERAL-ACTIVITY.cmd** runs tests and checks registration without opening the game. The first run can download Java 11, Gradle 8.10 and RuneLite 1.13.10. The Duo package can launch both plugins in one client.

## Changes in 1.2.2

- **RuneLite's Loot Tracker counts.** The kills and loot it has saved for a boss show in that boss's log from login on, and keep following while you play. **All loot** lists every item with its value. When the game or your collection log gives a kill count, that one is used.
- **Click any item to open its Wiki page** in your browser: drops, loot, supplies and the Big drop banner.
- **Gear is never a supply.** A weapon or armour that leaves your bag no longer adds to the cost of a trip. Older trips with this mistake are put right once at login. A copy of your file from before is kept next to it, with **before-tidy** in its name.
- **Close the tips box** with the cross. **Trip messages** in the plugin settings brings it back.
- With nothing going on, **Now** shows your last trips over the whole height. Level times of more than 100 hours are left out.

## Changes in 1.2.1

- **Supplies used (est.)** has its own line right under the trip's numbers, with the cost. Click it for the food and the potion doses. It is no longer under More.
- **Trip kills** and **Lifetime KC** have their own names. A count that only the plugin has seen says **tracked kills**, and no count says unknown.
- Supplies without a price say **Not priced**, and a trip without any says **None seen**. Neither shows a made-up profit.
- **History starts with the filters and your latest trips.** The calendar, totals and most played are under **Overview** below them. An opened boss trip shows its kills next to your lifetime KC.
- **Boss log** or **All bosses** is written on the picture where a click leads there.
- The picture and chatbox still have the same height as in Feral Gear. Tracking, saving and the CSV columns are unchanged.

## Changes in 1.2.0

The Activity panel now matches Feral Gear. The boss you fight stands in its lair as the game's own model, or you see what you are making or gathering. Under it is one row: Now, Bosses and History. Everything below uses the game's own stone, bars, boss icons and right-click menu, with a chatbox at the bottom.

- XP drops float up in the picture while you look at the panel, and a notable drop gets fireworks. **Boss effects** in the plugin settings turns all movement off.
- Click the picture during a boss trip to open that boss's log. Click it again for all bosses. Drag the boss to turn it.
- Buttons make the game's click at your own volume. **Click sound** in the plugin settings turns it off.
- History has one copy button. It includes the loot coverage columns.
- Boss models and interface pictures are read from your own running game and never leave its memory. Until they are there, simple stand-ins show.
- What is tracked, saved and worked out is unchanged.

## Changes in 1.1.13

- The tracker follows the clicked slot through a drop warning, stack changes and intervening inventory updates. It also checks the inventory operation behind renamed menu entries. A missing live slot needs a matching item ID in the last inventory snapshot.
- Dropping something leaves its original loot value intact. If you drop one shark and eat another, only one appears in Supplies used. Picking the dropped shark back up leaves the meal on the bill.
- This applies to new activity events. Older records lack the click history needed to repair them safely. If RuneLite supplies neither an identifiable inventory action nor a matching slot, an unexplained loss can still affect the estimate.
- Includes the private recovery work on Huey visits, reward overlap, stale XP and the optional CSV export with loot coverage. Equipment wear and charge tracking remain incomplete.

## Changes in 1.1.12

- Deaths are counted for each trip and shown on Now and in History. Items lost and collected afterwards are not supplies.
- Charging, topping up or emptying a weapon such as a trident or blowpipe is not a supply cost. The charges you then fire are not priced either.
- XP bars have a soft shine while a skill is gaining. A bar turns gray after a minute without XP in that skill, or when the trip pauses.

## Changes in 1.1.11

- Burying bones or scattering ashes counts toward the fight. The Prayer XP joins the trip, and a line under Loot shows how many you buried. Before this, both went to a temporary Prayer session that the next hit threw away.
- You can also bury during a lull, up to the number of bones that trip dropped. Bones from the bank still count as Prayer training.
- Loot still shows everything that dropped. The price of a buried bone is taken off the profit.
- Prayer XP from a bonecrusher or an offering spell joins the fight as well.

## Changes in 1.1.10

A drop worth 1M or more, a pet, or anything with a rate of 1 in 1,000 or rarer gets a gold **Big drop** banner with its picture, value and KC. It stays on Now for the whole trip and on the trip in History. Other notable drops keep the short line.

## Changes in 1.1.9

- A boss reward can reach the client in several parts, and the server's list can leave out the unique. Every part of one kill is now added once, and a rare drop on the ground is always kept. Before this, a second report within 12 seconds of a Hueycoatl kill was thrown away.
- After a login or world hop the game resends saved task counters. They are now a starting point for the first five ticks, so an old bounty, courier or totem task cannot start a trip or end the current one.
- Items deposited with the last click before closing a bank or shop no longer count as supplies used.
- History compares rates only between trips of at least five minutes. Sessions with nothing in them are not saved, and existing ones are hidden from the list.
- Item icons in Now and History shrink to fit, so stack counts are readable.

## Changes in 1.1.8

**Odds**
- Abyssal Sire treated the dagger and pet rates per Unsired as rates per kill, which showed a 25% chance of a drop on every kill. It now shows 1%. The dagger is 1/492 and the pet 1/2,560 per kill, and an Unsired and what it turns into count as one drop.
- Muphin, Ikkle hydra, Baron, the Jar of chemicals and the Alchemical hydra heads are now listed.
- Doom of Mokhaiotl and The Mimic show reference rates only. Their chances depend on the delve level or the casket, which a kill count cannot tell.

**Kills and trips**
- Ordinary monsters count from the server's loot report as well as the ground pile. The two are paired, so a kill counts once and the server's item list wins. Pickpocketed loot is ignored.
- A superior Slayer monster stays in the trip for the monster it replaces.
- One stray kill no longer ends a boss trip. It is filed in History as its own session. The trip ends when the boss has been left alone for 45 seconds.
- Entry, hard, expert and challenge mode raids and the Corrupted Gauntlet add a completion.

**Supplies**
- Alching an item, filling a container or using an item on one no longer counts the item as used up. The runes you cast still count. Alch coins are not added to loot, because the item was already valued when it dropped.

**Saving**
- Closing the client saves first. A notable drop is saved on the next tick.
- A temporary disk error no longer replaces your record with an empty one. If a record cannot be read or saved, the plugin says so in chat and at the top of History.
- Turning the plugin off and on again always reads the last save.
- Kills no longer copy the whole history on the game thread, and saves are written in the background.

History shows portraits for the Dagannoth Kings. Earlier sessions keep their recorded totals.

## Changes in 1.1.7

**The Nightmare** keeps one group trip open through the fight, respawn and the nearby waiting area. Start by engaging the boss. Moving between the shield, totems and respawns keeps the same supply totals. The trip clock includes the wait. Individual fight times still come from game messages. The client checks for the boss, totems and nearby entrance NPCs while the trip is active. A new trip begins after a confirmed exit. Phosani's Nightmare retains its separate solo record.

**Personal odds** appear on the drop icons in Now and Bosses. Hover an icon for the most recent estimate, the average per kill and the chance of at least one over the included kills. The average is the mean of the probabilities. The cumulative chance is one minus the product of the miss probabilities. Neither predicts the next roll. Confirmed counts and obtained items stay separate. Each character keeps the last observed fight and small running totals by item, without saving individual hits.

- **Hueycoatl** uses your observed body, tail and head hits divided by 4,050. An eligible unique roll has at least 5% weight in this model. It follows the rare-roll approach in [Jufinda's Huey Helper](https://github.com/Jufinda/Huey-Helper/tree/2920826a73fde71efda4814625225a92be6aa06c), using RuneLite hits directly. Feral requires no additional plugin and reads no external logs. Earlier synced KC assumes 5% weight on uniques and the extra 95% pet penalty. The old estimates are deliberately conservative. Only confirmed rewards and KC events add kills.
- **Nex** estimates the damage share for the boss, four mages and encounter reavers from visible hits. The denominator uses at least 3,400 boss damage plus observed add damage. Personal big bones apply the 10% MVP bonus to uniques. Nexling keeps its separate reference rate because its exact personal scaling is uncertain.
- **The Nightmare** estimates a share from shield and totem hits. Party size affects the shield, totems and chance of an extra roll for equipment and orbs. Personal bones indicate eligibility. The pet uses a separate party-size rate. A missing team size can sometimes be recovered from totem capacity. A five-person base capacity alone cannot tell a solo from a party of five.
- **Missing evidence** stays visible. Older Nex and Nightmare kills remain in KC and are omitted from equipment odds because no minimum share was verified. Older Little Nightmare rolls assume 1 in 4,000. New kills without the required signals are marked as unknown and excluded from the affected estimates. Reopening the collection log does not reapply the historical assumption to measured kills.

These are client estimates. Overkill, missed or invisible hits, private loot events, team messages and a late start can affect them. Group fights still need live validation. See the OSRS Wiki for [Hueycoatl](https://oldschool.runescape.wiki/w/The_Hueycoatl#Drops), [Nex](https://oldschool.runescape.wiki/w/Nex#Drops) and [The Nightmare](https://oldschool.runescape.wiki/w/The_Nightmare#Drops).

## Changes in 1.1.6

- A late personal Hueycoatl reward updates the original fight, including a finished trip and its lifetime totals. A ground report can appear in the panel first. The plugin waits up to 12 seconds for the server before announcing a provisional Huey unique in chat. A world hop preserves the recorded pile and clears unmatched reports.
- During a phase transition in the arena, Magic XP and consumed food stay with the fight for up to 45 seconds after contact. A confirmed kill or leaving the arena ends that grace period. Normal combat still pauses after 15 seconds.
- The tracker retries a late account ID. Switching accounts invalidates the old load request. Corrupt records are set aside before replacement. An unreadable file stays protected if the plugin cannot save a backup.
- The event replay checks run as part of the regular test suite. The older tracking and registration reports describe the releases named in their titles.

## Changes in 1.1.5

Hueycoatl follows your own attacks across body, tail and head. The personal reward takes priority when RuneLite also reports ground loot. Boss averages use game-reported durations. Eight team encounters show reference rates. Click Show records to expand adjacent short boss entries in History. Original records and CSV stay intact.

## Changes in 1.1.4

**Now** can identify 38 named activities alongside the 24 skills and 62 encounters. A local action, active game interface, progress change or matching completion identifies the activity. The first XP drop after loading counts when the client has supplied a starting level. Strong evidence switches immediately. Ordinary skill changes during an active session still need three gains to filter stray XP.

Kraken pools and other encounter parts keep their parent fight. A helper death does not award boss KC. The tracker now pairs loot with its own kill message, handles laps without chat on supported courses and keeps unknown counters out of the previous session. Earlier records stay as saved.

The [registration audit](REGISTRATION-AUDIT.md) lists each entry and its tested signal. These checks use simulated client events. Live account testing remains open.

## Changes in 1.1.3

Collecting Kingdom resources and decanting at Bob Barter pause the previous activity. Inventory transfers leave its yield, materials, loot and supply costs intact. Earn Mining XP for approval without receiving an item and the session records the XP alone. Bank visits still count as trips during a normal session.

Skilling inventory changes now follow the matching skill’s XP, with separate handling for Agility marks and minigame completions. Mining also checks known resource IDs. A delayed reward or an unfamiliar resource can be missed. Existing sessions keep their earlier totals. See [tracking checks](TRACKING-CHECKS.md) for coverage and limitations.

## Changes in 1.1.2

**Dropped loot stays in Loot.** Activity checks the clicked inventory slot before counting a loss. Dropping or destroying a stack no longer charges its value as supplies. You can drop one shark and eat another in the same update. Taking an item from the ground keeps the cost of previously used supplies intact.

The normal matching window is ten seconds. From 1.1.13 the corresponding discard warning extends this for the selected slot. Earlier sessions keep their recorded totals because they lack the click history needed to separate drops from consumption.

## Changes in 1.1.1

Session stats now appear only in the sidebar. You can close the sidebar while you play and reopen **Now** to check your progress.

## Changes in 1.1.0

- **Kraken** stays one encounter through the main whirlpool, tentacle pools, surfaced tentacles and boss. The plugin uses the local player's interaction and RuneLite NPC IDs. A fishing explosive aimed at the main pool can also confirm the start when one leaves inventory. Dormant pools do not keep the timer running. A resumed fight continues the same trip within your session timeout. Cave krakens stay separate.
- A tentacle interaction never awards a kill. The central NPC's loot and the game kill count are paired within three seconds. A duplicate pile inside that window is ignored. When the game confirms a count after its loot, the saved drop gets the confirmed count. This applies going forward. Existing history is left intact.
- The banner shows the real tracker state. On **Now**, click a live boss to go straight to its log. In **Bosses**, the banner returns to the list or focuses search. Try Bandos, GGs or Thermy. Arrow keys and Enter select a match. Escape clears a query.
- The headline compares the current pace with the previous matching session once both have five minutes of elapsed time. Paused time is excluded. The percentage uses unrounded rates.
- The header and tabs share Feral Gear's visuals and controls. The illustrated scene still follows the current activity. Animation pauses when the sidebar is hidden.

## Features

**Now**: what you're doing right now, detected on its own.
- Skilling, combat, Slayer, boss, agility and minigame sessions start on their own, each with its own layout.
- Supplies used and their cost, one click from the food and potion doses.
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
- All supported bosses are listed automatically. Open your in-game Collection Log and click **Bosses → Sync log** to import item counts in one pass, locally. Individual pages can still supply lifetime boss KC. Imports are safe to repeat.
- **Bosses → Import loot** reads saved boss loot for the current regular RuneLite character. It fills known drop sources without duplicating live records. It cannot recover loot not saved by RuneLite, including mobile drops. It never edits the Loot Tracker, and never lowers a kill count. This also happens by itself at login.
- Each boss shows how much of its history is known: Verified (collection log), Partial (kills the plugin saw) or
  Unknown. Unseen kills are never counted as misses.
- Shared drops, like dragon pickaxes and draconic visages, show the known account count separately from copies actually seen at that encounter. A collection log import never guesses which boss dropped earlier copies.
- Without a collection log, right-click a drop to add one you received earlier.
- Notable drops appear as item sprites in **Now → Uniques** and **Bosses → Drops**. Hover for the name, odds and count history. Collapse Uniques to hide it without stopping tracking.

**History**: every finished session, saved per character.
- Totals for today, the last 7 days and all time; lifetime totals survive old sessions being trimmed.
- Most played activities, rate trends, change against your previous session, and a CSV copy to the clipboard.
- Filter by skilling, combat or bosses. Click a session for its details.
- **Best rate** marks your best trip for each activity.

**In game**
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

Artwork is from the Project Raccoon art pack; see `LICENSE`. RuneScape and Old School RuneScape are trademarks of
Jagex Limited. This is a free, unofficial fan plugin.
