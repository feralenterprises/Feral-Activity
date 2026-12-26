# Feral Activity 1.1.4 registration audit

23 December 2026 · Private playtest · RuneLite 1.13.10 · Java 11

**All 124 entries registered in the scripted replays.** The set covers 24 skills, 62 encounters and 38 specific activities. It includes every key in the 117-entry artwork catalog. Three Dagannoth Kings share a scene. Prison of Ræun, Chambers of Xeric, Theatre of Blood, Tombs of Amascut and the Gauntlet use skill or combat artwork.

A pass here means the tested signal reached the correct session in a simulated client. No live account was used. RuneLite can emit different names, events and timing in a real fight. These results do not certify every possible activity in Old School RuneScape.

## What the audit caught

- The first XP gain could become a baseline after login or enabling the plugin. Binding now reads available skill totals before the first gain. An unavailable level still needs an initial reading.
- The original encounter accounting checks started after selecting a boss. The new checks start at the client callback and include a previous unrelated skill. Confirmed encounters switch immediately. A passive NPC conversation cannot make the next spell combat.
- Thirty-three specific activities had art but no dedicated session of their own. They now use active game interfaces, local animations, task progress, harvests, targets or completion messages. Each specific activity has its own history key.
- The first switch sweep found eight failures. Bolt enchanting, Chompy hunting and Sailing bounties could take back Kraken’s Magic XP. Herbiboar could hold Hunter and Herblore, salvaging could hold Sailing, and trawling could hold Fishing or Sailing. A confirmed fight clears the previous action. Shorter evidence windows and checks for a continuing animation keep stale actions from claiming unrelated XP.
- Helper deaths do not grant boss kills. Loot from an unrelated NPC cannot fall back to the previous boss. Matching NPC and reward reports for Maggot King and Doom of Mokhaiotl no longer count the pile twice. A cash-out by itself cannot prove how many kills it represents.
- A kill message now pairs with the observed kill. Seeing a chat count earlier in a trip no longer disables subsequent loot-only kills. Unrecognized counters cannot turn the current skill into a minigame.
- Agility laps can register without chat. The tracker combines positive Agility XP with a finish tile or checks the Colossal Wyrm progress event. Duplicate messages and overlapping finish signals count once.

## How to read the results

Each row passed the first-gain test, a switch from another skill, a repeated XP total, an active session longer than one minute, JSON save and reload, sidebar rendering, history and CSV totals. The table gives one tested route per entry. The line number refers to the fixture in `RegistrationTest.java`. Attack, Strength, Defence, Ranged and Hitpoints use the generic Combat session without a target. A hostile target or a task can give the session a more specific name.

All **15,252 ordered transitions** passed after the fixes. Each entry was followed by each of the other 123. A prior game interface closed before the change. The replay used a two-second gap for specific evidence. For ordinary skill XP it used a 20-second gap and three gains to allow the 15-second combat target memory and switch threshold to work. It checked the destination session and zero invented kills. This does not cover arbitrary event order, simultaneous actions or every gap.

The private callback harness used RuneLite event classes with simulated actors and a client. It ran against the Windows, Duo and private candidate classes. Additional checks covered all 34 registered interfaces, 32 animations, 31 progress counters, 77 encounter parts and 25 course finish tiles. A transfer sequence included Kingdom collection, decanting, bank and trade on each entry. Separate tests cover drops, pickups, doses, minigame counters, ordinary combat, Slayer and state changes between characters.

## Code trace

The file names below are relative to the plugin’s Java package. The cited line numbers refer to the 1.1.4 Windows source.

| Stage | Source and starting line | What is checked |
| --- | --- | --- |
| Bind and XP | TrashPandaPlugin.java 387 and 460, ActivityService.java 226 | Starting totals, actual gains, location |
| Input | TrashPandaPlugin.java 210, 471, 480, 493, 525 and 538 | Object, local animation, local target, interface, inventory, progress |
| Specific activities | ActivitySignals.java 25, tracker/Activity.java 9 | Matching context and allowed skills |
| Fight | ActivityService.java 342, EncounterParts.java 12, odds/DropTable.java 83 | Boss forms, linked parts, display-name aliases |
| Chat and rewards | ActivityService.java 719, 803, 848 and 926 | Counts, NPC loot, duplicate reports, chest sources |
| Session | tracker/ActivityTracker.java 115, 137, 216, 442, 708 and 796 | Confirm, attribute XP, lap, switch, save |
| Display | tracker/Presentation.java 11 and ui/Theme.java 132 | Presentation and matching artwork |
| Repeatable checks | RegistrationTest.java and SignalIntegrityTest.java | Coverage, switches, counters, accounts, persistence and totals |

## Skills

| Entry | Tested evidence | Fixture line | Result |
| --- | --- | ---: | --- |
| Attack | Attack XP → Combat | 28 | Pass |
| Defence | Defence XP → Combat | 28 | Pass |
| Strength | Strength XP → Combat | 28 | Pass |
| Hitpoints | Hitpoints XP → Combat | 28 | Pass |
| Ranged | Ranged XP → Combat | 28 | Pass |
| Prayer | Prayer XP | 28 | Pass |
| Magic | Magic XP | 28 | Pass |
| Cooking | Cooking XP | 28 | Pass |
| Woodcutting | Woodcutting XP | 28 | Pass |
| Fletching | Fletching XP | 28 | Pass |
| Fishing | Fishing XP | 28 | Pass |
| Firemaking | Firemaking XP | 28 | Pass |
| Crafting | Crafting XP | 28 | Pass |
| Smithing | Smithing XP | 28 | Pass |
| Mining | Mining XP | 28 | Pass |
| Herblore | Herblore XP | 28 | Pass |
| Agility | Agility XP | 28 | Pass |
| Thieving | Thieving XP | 28 | Pass |
| Slayer | Slayer XP | 28 | Pass |
| Farming | Farming XP | 28 | Pass |
| Runecraft | Runecraft XP | 28 | Pass |
| Hunter | Hunter XP | 28 | Pass |
| Construction | Construction XP | 28 | Pass |
| Sailing | Sailing XP | 28 | Pass |

## Encounters

| Entry | Tested evidence | Fixture line | Result |
| --- | --- | ---: | --- |
| Vorkath | Vorkath (8061) and Magic XP | 35 | Pass |
| Zulrah | Zulrah (2042) and Magic XP | 36 | Pass |
| Scurrius | Scurrius (7221) and Magic XP | 37 | Pass |
| Giant Mole | Giant Mole (5779) and Magic XP | 38 | Pass |
| Sarachnis | Sarachnis (8713) and Magic XP | 39 | Pass |
| Phantom Muspah | Phantom Muspah (12077) and Magic XP | 40 | Pass |
| Grotesque Guardians | Dawn (7852) and Magic XP | 41 | Pass |
| Dagannoth Rex | Dagannoth Rex (2267) and Magic XP | 42 | Pass |
| Dagannoth Prime | Dagannoth Prime (2266) and Magic XP | 43 | Pass |
| Dagannoth Supreme | Dagannoth Supreme (2265) and Magic XP | 44 | Pass |
| Amoxliatl | Amoxliatl (13685) and Magic XP | 45 | Pass |
| Hueycoatl | The Hueycoatl (14009) and Magic XP | 46 | Pass |
| Brutus | Brutus (15626) and Magic XP | 47 | Pass |
| Kalphite Queen | Kalphite Queen (963) and Magic XP | 48 | Pass |
| Corporeal Beast | Corporeal Beast (319) and Magic XP | 49 | Pass |
| General Graardor | General Graardor (2215) and Magic XP | 50 | Pass |
| Kree'arra | Kree'arra (3162) and Magic XP | 51 | Pass |
| Commander Zilyana | Commander Zilyana (2205) and Magic XP | 52 | Pass |
| K'ril Tsutsaroth | K'ril Tsutsaroth (3129) and Magic XP | 53 | Pass |
| Cerberus | Cerberus (5862) and Magic XP | 54 | Pass |
| Alchemical Hydra | Alchemical Hydra (8615) and Magic XP | 55 | Pass |
| Kraken | Kraken (494) and Magic XP · pool IDs 496 and 5534, tentacle 5535 also tested | 56 | Pass |
| Thermonuclear smoke devil | Thermonuclear smoke devil (499) and Magic XP | 57 | Pass |
| Abyssal Sire | Abyssal Sire (5890) and Magic XP | 58 | Pass |
| Araxxor | Araxxor (13668) and Magic XP | 59 | Pass |
| Duke Sucellus | Duke Sucellus (12191) and Magic XP | 60 | Pass |
| Vardorvis | Vardorvis (12223) and Magic XP | 61 | Pass |
| The Leviathan | The Leviathan (12214) and Magic XP | 62 | Pass |
| The Whisperer | The Whisperer (12204) and Magic XP | 63 | Pass |
| Royal Titans | Branda the Fire Queen (12596) and Magic XP | 64 | Pass |
| Yama | Yama (14176) and Magic XP | 65 | Pass |
| Phosani's Nightmare | Phosani's Nightmare (9416) and Magic XP | 66 | Pass |
| Skotizo | Skotizo (7286) and Magic XP | 67 | Pass |
| Shellbane gryphon | Shellbane gryphon (14860) and Magic XP | 68 | Pass |
| Deranged archaeologist | Deranged archaeologist (7806) and Magic XP | 69 | Pass |
| Maggot King | Maggot King (15742) and Magic XP | 70 | Pass |
| Mad Angel | Mad Angel (16305) and Magic XP | 71 | Pass |
| Hespori | Hespori (8583) and Magic XP | 72 | Pass |
| Tormented Demons | Tormented Demon (13599) and Magic XP | 73 | Pass |
| Demonic Gorillas | Demonic gorilla (7144) and Magic XP | 74 | Pass |
| Lizardman Shamans | Lizardman shaman (6766) and Magic XP | 75 | Pass |
| Callisto | Callisto (6609) and Magic XP | 76 | Pass |
| Artio | Artio (11992) and Magic XP | 77 | Pass |
| Venenatis | Venenatis (6610) and Magic XP | 78 | Pass |
| Spindel | Spindel (11998) and Magic XP | 79 | Pass |
| Vet'ion | Vet'ion (6611) and Magic XP | 80 | Pass |
| Calvar'ion | Calvar'ion (11993) and Magic XP | 81 | Pass |
| King Black Dragon | King Black Dragon (239) and Magic XP | 82 | Pass |
| Chaos Elemental | Chaos Elemental (2054) and Magic XP | 83 | Pass |
| Chaos Fanatic | Chaos Fanatic (6619) and Magic XP | 84 | Pass |
| Crazy archaeologist | Crazy archaeologist (6618) and Magic XP | 85 | Pass |
| Scorpia | Scorpia (6615) and Magic XP | 86 | Pass |
| Obor | Obor (7416) and Magic XP | 87 | Pass |
| Bryophyta | Bryophyta (8195) and Magic XP | 88 | Pass |
| Barrows | Dharok the Wretched (1673) and Magic XP · Barrows chest | 89 | Pass |
| Eclipse Moon | Eclipse Moon (13012) and Magic XP · Lunar Chest | 90 | Pass |
| Blood Moon | Blood Moon (13011) and Magic XP · Lunar Chest | 91 | Pass |
| Blue Moon | Blue Moon (13013) and Magic XP · Lunar Chest | 92 | Pass |
| Nex | Nex (11278) and Magic XP | 93 | Pass |
| The Nightmare | The Nightmare (9425) and Magic XP | 94 | Pass |
| Doom of Mokhaiotl | Doom of Mokhaiotl (14707) and Magic XP | 95 | Pass |
| The Mimic | The Mimic (8633) and Magic XP | 96 | Pass |

## Specific activities

| Entry | Tested evidence | Fixture line | Result |
| --- | --- | ---: | --- |
| Herbiboar | Counter increase 5767 and Hunter XP | 97 | Pass |
| Bolt enchanting | Local animation 4462 and Magic XP | 98 | Pass |
| Gem cutting | Local animation 888 and Crafting XP | 99 | Pass |
| Wintertodt | Interface 396 and Firemaking XP | 100 | Pass |
| Tempoross | Interface 437 and Fishing XP | 101 | Pass |
| Guardians of the Rift | Interface 746 and Runecraft XP | 102 | Pass |
| Motherlode Mine | Interface 382 and Mining XP | 103 | Pass |
| Mahogany Homes | Counter increase 10554 and Construction XP | 104 | Pass |
| Hallowed Sepulchre | Interface 668 and Agility XP | 105 | Pass |
| Pyramid Plunder | Interface 428 and Thieving XP | 106 | Pass |
| Barbarian Assault | Interface 485 and Ranged XP | 107 | Pass |
| Nightmare Zone | Interface 202 and Strength XP | 108 | Pass |
| Pest Control | Interface 408 and Attack XP | 109 | Pass |
| Giants' Foundry | Interface 754 and Smithing XP | 110 | Pass |
| Tithe Farm | Interface 241 and Farming XP | 111 | Pass |
| Castle Wars | Interface 58 and Magic XP | 112 | Pass |
| Soul Wars | Interface 375 and Prayer XP | 113 | Pass |
| Vale Totems | Counter increase 17622 and Fletching XP | 114 | Pass |
| Trouble Brewing | Interface 415 and Cooking XP | 115 | Pass |
| Fishing Trawler | Interface 366 and Fishing XP | 116 | Pass |
| Rogues' Den | Local animation 2244 and Thieving XP | 117 | Pass |
| Blast Furnace | Interface 474 and Smithing XP | 118 | Pass |
| Sorceress's Garden | Harvest 10845 and Farming XP | 119 | Pass |
| Last Man Standing | Interface 328 and Ranged XP | 120 | Pass |
| Mage Training Arena | Interface 198 and Magic XP | 121 | Pass |
| Chompy bird hunting | Local target 1475 and Ranged XP | 122 | Pass |
| Volcanic Mine | Interface 611 and Mining XP | 123 | Pass |
| Sailing · Salvaging | Local animation 13596 and Sailing XP | 124 | Pass |
| Sailing · Courier | Counter increase 19576 and Sailing XP | 125 | Pass |
| Sailing · Bounty | Counter increase 14662 and Sailing XP | 126 | Pass |
| Sailing · Trials | Interface 931 and Sailing XP | 127 | Pass |
| Sailing · Charting | Local animation 13301 and Sailing XP | 128 | Pass |
| Sailing · Trawling | Local animation 13451 and Fishing XP | 129 | Pass |
| Prison of Ræun | Object action 63570 and Agility XP | 130 | Pass |
| Chambers of Xeric | Interface 513 and Attack XP | 131 | Pass |
| Theatre of Blood | Interface 28 and Magic XP | 132 | Pass |
| Tombs of Amascut | Interface 481 and Ranged XP | 133 | Pass |
| The Gauntlet | Interface 637 and Fishing XP | 134 | Pass |

## Alternate routes

The registered IDs below were also replayed through their respective callbacks. Each used a matching skill. Some match interfaces can identify play before XP. The role or active match interface matters for activities where the game may award no XP. The progression checks start from a sampled value and require an increase.

| Activity | Interface IDs | Local animation IDs | Progress IDs |
| --- | --- | --- | --- |
| Barbarian Assault | 485, 486, 487, 488 | — | — |
| Blast Furnace | 474 | — | — |
| Bolt enchanting | — | 4462, 10096 | — |
| Castle Wars | 58, 59 | — | — |
| Chambers of Xeric | 513 | — | — |
| Fishing Trawler | 366 | — | — |
| Gem cutting | — | 885, 886, 887, 888, 889, 890, 891, 892, 2717, 7185 | — |
| Giants' Foundry | 754 | — | — |
| Guardians of the Rift | 746, 745 | — | — |
| Hallowed Sepulchre | 668 | — | — |
| Herbiboar | — | — | 5767 |
| Last Man Standing | 328 | — | — |
| Mage Training Arena | 194, 195, 196, 198 | — | — |
| Mahogany Homes | — | — | 10554, 10555, 10556, 10557, 10558, 10559, 10560 |
| Motherlode Mine | 382 | — | — |
| Nightmare Zone | 202 | — | — |
| Pest Control | 408 | — | — |
| Pyramid Plunder | 428 | — | — |
| Rogues' Den | 290, 688 | 2244, 2245, 2246, 2247 | — |
| Sailing · Bounty | — | — | 14662, 14663, 14819, 15370, 15397 |
| Sailing · Charting | — | 13301, 13302, 13303, 13304, 13305 | — |
| Sailing · Courier | — | — | 19575, 19578, 19581, 19584, 19587, 19576, 19579, 19582, 19585, 19588 |
| Sailing · Salvaging | — | 13569, 13576, 13583, 13596, 13598, 13593 | — |
| Sailing · Trawling | — | 13451, 13474, 13449, 13472, 13436 | — |
| Sailing · Trials | 931 | — | — |
| Soul Wars | 375 | — | — |
| Tempoross | 437 | — | — |
| The Gauntlet | 637 | — | — |
| Theatre of Blood | 28 | — | — |
| Tithe Farm | 241 | — | — |
| Tombs of Amascut | 481 | — | — |
| Trouble Brewing | 415 | — | — |
| Vale Totems | — | — | 17622, 17640, 17658, 17676, 17694, 17712, 17730, 17748 |
| Volcanic Mine | 611 | — | — |
| Wintertodt | 396 | — | — |

## Encounter parts

Each of these 77 IDs retained the parent encounter and added zero boss kills in the helper replay. Kraken pools and tentacles have their own activation and inactivity tests.

| Encounter | Additional NPC IDs |
| --- | --- |
| Abyssal Sire | 5914, 5912, 5916, 5918 |
| Araxxor | 13671, 13673, 13675, 13670, 13672, 13674 |
| Barrows | 1672, 1673, 1674, 1675, 1676, 1677 |
| Blood Moon | 13021 |
| Calvar'ion | 12107, 12108 |
| Commander Zilyana | 2206, 2207, 2208 |
| Eclipse Moon | 13019, 13020 |
| General Graardor | 2216, 2217, 2218 |
| Hespori | 8584 |
| Hueycoatl | 14014, 14017, 14015, 14018 |
| K'ril Tsutsaroth | 3130, 3131, 3132 |
| Kree'arra | 3163, 3164, 3165 |
| Nex | 11283, 11284, 11285, 11286, 11294 |
| Phosani's Nightmare | 9470, 9466, 9467, 9468, 9469 |
| Royal Titans | 14150, 14151 |
| Sarachnis | 8714, 8715 |
| Scorpia | 6616, 6617 |
| Scurrius | 7223 |
| Spindel | 12001 |
| The Nightmare | 9446, 9447, 9448, 9449, 9450, 9451, 9452, 9453, 9454, 9455 |
| The Whisperer | 12208, 12211, 12212 |
| Venenatis | 12000 |
| Vet'ion | 6613, 6614 |
| Vorkath | 8063 |
| Yama | 14180, 14181 |
| Zulrah | 2045, 2046 |

## Agility finish checks

The 25 tiles below match the older TPT course list and the RuneLite 1.13.10 course definitions. Positive Agility XP at each tile produced one lap. Unchanged XP produced none. Colossal Wyrm uses progress value 6 on 11292 or 11293. A chat lap within three seconds of another lap signal is suppressed.

| Course | Finish tiles (x, y, plane) |
| --- | --- |
| Gnome | (2484, 3437, 0) · (2487, 3437, 0) |
| Shayzien basic | (1554, 3640, 0) |
| Draynor | (3103, 3261, 0) |
| Al Kharid | (3299, 3194, 0) |
| Agility Pyramid | (3364, 2830, 0) |
| Varrock | (3236, 3417, 0) |
| Penguin | (2652, 4039, 1) |
| Barbarian | (2543, 3553, 0) |
| Canifis | (3510, 3485, 0) |
| Ape Atoll | (2770, 2747, 0) |
| Shayzien advanced | (1522, 3625, 0) |
| Falador | (3029, 3332, 0) · (3029, 3333, 0) · (3029, 3334, 0) · (3029, 3335, 0) |
| Wilderness | (2993, 3933, 0) · (2994, 3933, 0) · (2995, 3933, 0) |
| Werewolf | (3528, 9873, 0) |
| Seers’ Village | (2704, 3464, 0) |
| Pollnivneach | (3363, 2998, 0) |
| Rellekka | (2653, 3676, 0) |
| Prifddinas | (3240, 6109, 0) |
| Ardougne | (2668, 3297, 0) |


## Build and limits

- Clean offline builds used cached RuneLite 1.13.10 dependencies on Linux. Activity passed 599 JUnit cases and Gear passed 266, counted once across packages. All class files target Java 11. The separate standard-template compile and bytecode checks ran locally. Official Plugin Hub CI, Windows launch and live gameplay remain unverified.
- The Java compiler scanner counted 67,093 main-source tokens in Windows Activity and 62,833 in Gear. Comments, whitespace, tests and resources are excluded. These are local measurements against the previous 200,000-token review threshold.
- Ordinary skill switches can take three gains while another activity is active. Short sessions without kills, notable drops, laps or completions can appear in Now and still fall below the configured history minimum. Paused time is excluded.
- Boss callback replays use representative NPC IDs, an assumed hostile target and synthetic chat and loot. Testing a normalized name or count does not establish that the live client will send that text. Some encounters pay out through a chest or multiple events. Enabling RuneLite Loot Tracker is necessary for its reward events. A Lunar Chest without an observed moon gets a separate reward session and no guessed moon KC.
- Registering a session does not guarantee a round count, every item, or all costs. A missing signal, a different phase, delayed rewards, silent skilling, multiple activities at once and other timing differences can still leave gaps. Loose inventory use is estimated. Rune pouch contents, staff charges, scales and equipment wear were outside this registration update.
- The old TPT playtest at 32019c1 supplied course and message references. The prior 1.1.3 tracking checks remain in each source package as historical evidence. No saved character data was changed during testing. Both plugins remain private.
