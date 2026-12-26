# Feral Activity 1.2.2 | Live checks

## New in 1.2.2

- [ ] Open Tormented Demons under **Bosses**. Kills and loot should match RuneLite's Loot Tracker. Kill one and check that nothing counts twice.
- [ ] Click a drop, a stack of loot and something under supplies. Each should open its own Wiki page. Right-click should still work on drops.
- [ ] Look at older trips that had a staff or other gear under supplies. It should be gone, with a lower cost.
- [ ] Close the tips box, restart, and turn on **Trip messages** in the plugin settings to bring it back.

- [ ] After a Hueycoatl unique, check that it appears in Now, History and Bosses exactly once.
- [ ] Log in or hop with a part-finished bounty, courier or totem task. No Sailing or totem trip should start.
- [ ] Deposit something and close the bank in the same moment. It should not appear under supplies.

## Drop checks from 1.1.13

- [ ] During a fight, drop a whole stack, then pick it up. Check that Loot and Supplies used are unchanged.
- [ ] Drop one shark and eat another. Check that only one shark is charged in Now and in saved History.
- [ ] Leave the discard confirmation open for over ten seconds on an expendable item. Confirm and check for zero cost. Repeat with Cancel and then eat a food item to check that genuine use still counts.

## Fixes in 1.1.8

- [ ] Get a drop, then close RuneLite with the window's X straight away. Reopen it and check that the drop and the trip are still there.
- [ ] During a Slayer task, high alch a drop, fill a herb sack and eat one piece of food. Supplies should show only the food and the runes.
- [ ] Kill a superior on a task. The trip should continue under the normal monster's name with one more kill.
- [ ] Kill monsters that leave nothing on the ground, for example with a ring of wealth picking up the coins. Compare the kill count with your task counter.
- [ ] Barrage several monsters at once. Each should count once. Pickpocket an NPC and check that no kill appears.
- [ ] Kill one stray monster during a boss trip. The boss trip should carry on and the stray kill should appear separately in History.
- [ ] Finish an expert, hard or challenge mode raid and check that one completion is added.

## Team estimates and Nightmare trips

- [ ] At The Nightmare, fight through a shield and a totem. Wait for another spawn. Drink a dose after 15 seconds of inactivity, eat food and check the dose, food and cost in Now. Confirm the second kill stays in one trip. Check the trip ends on departure.
- [ ] Compare the team size, damage and MVP with the game messages. Check Phosani’s Nightmare remains separate. Compare a small party and a six-player or larger team.
- [ ] At Hueycoatl, compare damage and estimated rates with Huey Helper if installed. Check the older KC count before and after a new kill, a second log sync and a restart. Only the older KC should retain the assumed weight.
- [ ] At Nex, compare mage and summoned reaver damage to ordinary prison encounters. Confirm personal big bones affect the unique estimates only once. Check that Nexling remains a separate base rate.
- [ ] Verify that changing worlds or characters during an unfinished attempt clears its damage. Check both Now and Bosses for the same item estimates.

## Hueycoatl and saved records

- [ ] Note the current KC before going in. Fight through the body, tail and head. Check that phase changes keep the same session and that each confirmed kill adds one.
- [ ] During a gap between phases, eat one food and cast a combat spell. Compare the supply line and Magic XP with the game.
- [ ] Compare a personal reward to the ground pile. After 12 seconds, check the final quantities and value in Now and Bosses. Look for duplicate messages or uniques.
- [ ] Switch activities after a kill, then inspect History and the CSV. Confirm the reward stayed with the original trip.
- [ ] Hop worlds, then sign out and back in. Confirm saved sessions remain, and the login screen and a different character never show the prior character's data.

## New controls and scenarios

- [ ] Enable Activity while logged in. Confirm the first XP gain appears exactly once.
- [ ] Follow a Kraken pool into combat immediately after casting a spell. Check the name, supplies and KC through the next spawn.
- [ ] Enter a minigame, train two of its skills, leave and train an ordinary skill. Check Now, History and the CSV.
- [ ] Finish an Agility lap with chat enabled, then repeat without chat. Check each lap adds one.
- [ ] Check a raid or a Sailing task against the matching row in [the audit](REGISTRATION-AUDIT.md).

- [ ] Mine for approval in Miscellania. Note the XP and yield, then collect from Advisor Ghrim. Verify the session pauses and the payout adds no yield, value or cost.
- [ ] Bank, then decant both noted and loose potions at Bob Barter. Check the same totals and confirm there are no new supplies, materials or products. Return to mining and verify normal ore adds yield again.
- [ ] Pick up a Mark of grace after an obstacle, make a potion with Herblore XP and claim a minigame reward. Check each appropriate session in Now and History, then compare Copy for a spreadsheet.

- [ ] During a fight, pick up a stack of loot. Drop the stack with Shift and check that **Loot** stays the same and **Supplies used** stays unchanged.
- [ ] Drop one shark and eat a second shark. Only the eaten shark should count. Take the dropped shark from the ground and check that the earlier cost remains.
- [ ] Cast with loose runes, drop the remaining stack, pick it up, then cast again. Only the runes spent on casts should count.
- [ ] Cancel a drop warning. Eat the item and verify that the cost appears exactly once.

- [ ] Close the sidebar and fight Kraken. Check that the game view remains clear. Reopen **Now** and check elapsed time, XP, kills and loot.

- [ ] Wake Kraken with a fishing explosive. Verify the title remains Kraken through the kill and the next spawn. Check the explosive count, Magic XP, supplies and one kill against the game.
- [ ] Wake the four small pools manually. Check that tentacles never add kills. Wait at a dormant pool for 15 seconds. Return to the fight and confirm the same session resumes.
- [ ] Fight an ordinary cave kraken. Boss KC and boss loot must stay unchanged. Verify that the previous trip appears as one Kraken entry in History.
- [ ] Open the live boss banner, return to the list, search by nickname and navigate with arrows, Enter and Escape. Confirm the status follows banking and pausing across tabs.
- [ ] Compare two sessions of the same activity of at least five minutes each. Check that paused time is excluded.

## Checklist (things only the live game can prove)

Tick each, and note anything odd with a screenshot.

**Activities on Now**
- [ ] Woodcut or fish one inventory, bank, repeat. Layout "Gathering"; yield counts logs/fish only; trips go up; banked
      items and withdrawals are not counted.
- [ ] Fletch or cook from the bank. Layout "Production"; materials used and profit look right.
- [ ] A rooftop course for 5+ laps. Laps, lap time and marks of grace.
- [ ] Get a Slayer task and kill a few. Task bar shows done / assigned and drops each kill.
- [ ] A boss trip (any). Kills, kills/h, kill times, supplies used (food/potions eaten), banking.
- [ ] Wintertodt or another minigame with a completion message: completions counted.
- [ ] Bury a bone or teleport mid-trip: the activity must not change.
- [ ] Leave a fight for 15 seconds: Now pauses without clearing the trip. Resume the same boss and confirm kills, loot, and supplies carry on. Skilling uses the configured pause delay.

**Bosses**
- [ ] KC after each kill matches the game's message; it does not jump by 2 on the first kill.
- [ ] Open the collection log at a boss page. Chat says "Imported …", the boss shows **Verified**, KC and drops match
      the log. Open it again: nothing changes, no second message.
- [ ] A boss you have killed but not opened in the log shows **Partial** and says how many kills it covers.
- [ ] **Now → Uniques** lists the current boss’s known notable drops automatically. Collapse it, kill the boss, and reopen it to check that tracking continued.
- [ ] Barrows or Lunar Chest with the Loot Tracker plugin on: loot recorded once.

**History and data**
- [ ] Log out, log in to another character, then back: each sees only its own data; an open session carries on.
- [ ] Hop worlds mid-activity: nothing jumps.
- [ ] Close RuneLite from Task Manager mid-session, restart within 30 min: the session continues.
- [ ] History: Today / 7 days / Lifetime. Copy for a spreadsheet pastes into one.

**Trip**
- [ ] Drop one shark and eat another. **Supplies used (est.)** on Now should cost one shark, and a click should show one shark.
- [ ] Check that **Trip kills** counts this trip and **Lifetime KC** matches the game.
- [ ] Open History. The filters and the latest trip should be the first things there, and **Overview** below them.

**Look**
- [ ] Before login, the panel shows a camp, empty slots and the first steps.
- [ ] Fight a boss: its model stands in the picture, with its name on top and the state and time in the corner. Start a skill: its item or icon takes the boss's place.
- [ ] Point at the panel while gaining XP: the drops float up. They rest when you have been away from the panel for a while.
- [ ] Go back and forth between Feral Gear and Feral Activity: the picture and the chatbox stay the same height.
- [ ] Click the picture during a boss trip, then again. Search a boss, press Enter, and check that the game has the keyboard back.
- [ ] No cut-off text at your sidebar width; scenes and weather match the area; animation stops when the panel is hidden.
- [ ] Die once during a trip. Check that **Deaths** shows 1, and that collecting your items does not change the supplies used.
- [ ] Charge a trident during a trip. Check that the runes and scales are not added to supplies used.
