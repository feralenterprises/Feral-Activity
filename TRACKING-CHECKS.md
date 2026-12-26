# Feral Activity 1.1.3 tracking checks

Private build · December 20, 2026 · RuneLite 1.13.10 · Java 11

**The Mining replay retained 600 XP and recorded zero items, zero GP and no bank trip from the later errands.** In 1.1.2 the same sequence credited two stacks of herbs, decanted potions and a vial to Mining. The replay used sample stacks and fixed test prices. It did not reconstruct the account’s actual 1.23M GP total.

The fix separates the activity timer from the evidence for producing items. Collecting from Advisor Ghrim or decanting at Bob Barter pauses the previous activity. Returning to Mining for 35 more XP with one iron ore yielded a session with 635 XP and one ore. The intervening bank and service time stayed out of the rate.

## Test coverage by activity

Each cell comes from a separate passing JUnit case in ActivityCategoryTest. The same cases passed in standalone Activity, the Duo launcher project and the private Hub candidate.

| Activity | NPCs | Service windows | Drop and Take | Bank and shop | 16 screens | Decant | Saved totals |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Gathering | Pass | Pass | Pass | Pass | Pass | Pass | Pass |
| Production | Pass | Pass | Pass | Pass | Pass | Pass | Pass |
| Agility | Pass | Pass | Pass | Pass | Pass | Pass | Pass |
| Minigames | Pass | Pass | Pass | Pass | Pass | Pass | Pass |
| Combat | Pass | Pass | Pass | Pass | Pass | Pass | Pass |
| Slayer | Pass | Pass | Pass | Pass | Pass | Pass | Pass |
| Bosses | Pass | Pass | Pass | Pass | Pass | Pass | Pass |

The NPC checks cover three Ghrim IDs and Bob Barter. Window checks cover Kingdom management, Kingdom collection and decanting, including inventory updates after close. Drop and Take verifies explicit item movement. Decant verifies that repacking the same family into different potion strengths does not consume or produce doses. Saved totals checks the live item grids, a JSON round trip, the History view, lifetime and per-activity figures, and the XP, kill, value and cost fields in CSV.

| Activity | Positive check |
| --- | --- |
| Gathering | Iron ore adds yield. Approval XP alone adds nothing. |
| Production | A longbow counts as made. One yew log counts as used. |
| Agility | A rooftop mark counts once, including a pickup between obstacles. |
| Minigames | A completion and the following reward both count. |
| Combat | One shark eaten counts once. Loot and a later pickup stay separate. |
| Slayer | Slayer XP and the original kill stay with the task. |
| Bosses | A Kraken tentacle gives no kill. Main loot and the kill message give one. |

## Transfers and timing

- Each of the seven activity categories ran through 16 transfer screens. The four bank routes were the main bank, deposit box, shared bank and deposit imp. The twelve other routes were shops, exchange offers, exchange collection, trade, trade confirmation, seed vault, seed vault deposit, farming tools, tackle box, looting bag, costume storage and the pre-pot device. That gives 112 screen and category combinations inside seven parameterized tests.
- The three Kingdom and decanting windows bring the total to 19. A separate headless replay exercised the RuneLite open, container change and close callbacks, plus the Kingdom reward container. A nested-window test checked that closing a child leaves the parent protected.
- All ten production skills were checked for bank and trade leakage. The stale-gain checks covered Fishing, Woodcutting, Mining, Hunter, Farming, Thieving, Sailing and Agility.
- Other tests exercised inventory arriving before XP, switching skills, ore and gem drops, a genuine Herblore product mixed with decanting, another family being drunk during a split, delayed marks and completion rewards, world changes and account changes.
- The original 13 drop and pickup tests and six Kraken tests still pass. The on-screen overlay remains removed. Gear is unchanged.

## Encounter trace

The 62 catalogue tests start with an identified encounter. Each checks one kill, one reward worth 1,700 GP at test prices, a 900 GP supply cost, a pickup, a dropped stack, and later Kingdom and decanting transfers. The tests verify the session and boss totals. They do not establish live NPC phase recognition for all 62 fights. Separate Kraken tests exercise whirlpools, tentacles, the central NPC, explosives, cave krakens and duplicate events.

**NPC loot · 56 passed**

Vorkath, Zulrah, Scurrius, Giant Mole, Sarachnis, Phantom Muspah, Grotesque Guardians, Dagannoth Rex, Dagannoth Prime, Dagannoth Supreme, Amoxliatl, Hueycoatl, Brutus, Kalphite Queen, Corporeal Beast, General Graardor, Kree'arra, Commander Zilyana, K'ril Tsutsaroth, Cerberus, Alchemical Hydra, Kraken, Thermonuclear smoke devil, Abyssal Sire, Araxxor, Duke Sucellus, Vardorvis, The Leviathan, The Whisperer, Royal Titans, Yama, Phosani's Nightmare, Skotizo, Shellbane gryphon, Deranged archaeologist, Maggot King, Mad Angel, Hespori, Tormented Demons, Demonic Gorillas, Lizardman Shamans, Callisto, Artio, Venenatis, Spindel, Vet'ion, Calvar'ion, King Black Dragon, Chaos Elemental, Chaos Fanatic, Crazy archaeologist, Scorpia, Nex, The Nightmare, Doom of Mokhaiotl, The Mimic.

**Chest reward · 6 passed**

Obor, Bryophyta, Barrows, Eclipse Moon, Blood Moon, Blue Moon.

## Build and limits

- Activity passed 215 tests and Gear passed 266. The 481 total counts each test once. The 123 additional Activity cases comprise 49 category cases, 62 encounter cases and 12 targeted tests. The private candidate also compiled using the standard build template. No release was published.
- Windows launch, live RuneLite gameplay and Plugin Hub CI remain unverified. These tests ran on Linux using cached dependencies and simulated events.
- Ordinary skilling inventory changes need matching XP within 1.2 seconds, or a matching XP event later in the same tick. Completion rewards get a longer window and Agility marks have a separate rule. Mining uses recognized item IDs. Unusual resources, missed menu events or late rewards can still affect estimates.
- Earlier saved totals are unchanged. They lack the action history needed to reconstruct which items were earned. Rune pouch contents and equipment charges remain separate work.

## Live spot checks

1. Mine for Kingdom approval. Record XP, yield and value. Collect resources and bank. Check that the earlier Mining totals stay intact.
2. Decant both noted and unnoted potions with Bob Barter. Check the previous session for extra vials, doses, materials and GP. Return to Mining and collect an ore.
3. Drop loot and eat food on the same tick during a fight. Check that only the food affects supplies. Compare Now, History and the copied CSV after the session ends.
