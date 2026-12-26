package com.feralenterprises.trashpanda;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;
import net.runelite.api.Item;
import static net.runelite.api.gameval.ItemID.*;

/** Match a player's item movements to the inventory update that confirms them. */
final class InventoryMoves
{
	// Allow time for the game's drop warning or a short walk to a ground item.
	private static final long WINDOW_MS = 10_000;
	private final Map<Integer, Drop> drops = new HashMap<>();
	private Drop lastDiscard;
	private Drop confirmation;
	private static final long CLOSE_GRACE_MS = 1_800;
	private final Map<Integer, Long> takes = new HashMap<>();
	/** Things that hold other items. Filling one moves items, it does not use them up. */
	private static final Set<Integer> CONTAINERS = Set.of(SLAYER_HERB_SACK, SLAYER_HERB_SACK_OPEN,
		SLAYER_HERB_SACK_SILK, SLAYER_HERB_SACK_SILK_OPEN, GEM_BAG, GEM_BAG_OPEN, COAL_BAG, COAL_BAG_OPEN,
		SEED_BOX, SEED_BOX_OPEN, LOOTING_BAG, LOOTING_BAG_OPEN, XBOWS_BOLT_POUCH, FISH_BARREL_CLOSED,
		FISH_BARREL_OPEN, LOG_BASKET_CLOSED, LOG_BASKET_OPEN, FORESTRY_BASKET_CLOSED, FORESTRY_BASKET_OPEN,
		PLANK_SACK, BH_RUNE_POUCH, BH_RUNE_POUCH_TROUVER, DIVINE_RUNE_POUCH, DIVINE_RUNE_POUCH_TROUVER);
	private static final Set<Integer> RUNE_POUCHES = Set.of(BH_RUNE_POUCH, BH_RUNE_POUCH_TROUVER,
		DIVINE_RUNE_POUCH, DIVINE_RUNE_POUCH_TROUVER);
	private static final Set<Integer> RUNES = Set.of(AIRRUNE, WATERRUNE, EARTHRUNE, FIRERUNE, MINDRUNE, BODYRUNE,
		COSMICRUNE, CHAOSRUNE, NATURERUNE, LAWRUNE, DEATHRUNE, BLOODRUNE, SOULRUNE, ASTRALRUNE, WRATHRUNE,
		MISTRUNE, DUSTRUNE, MUDRUNE, SMOKERUNE, STEAMRUNE, LAVARUNE, SUNFIRERUNE, AETHERRUNE);
	private static final long FILL_MS = 3_000;
	private final Map<Integer, Long> alched = new HashMap<>();
	private final Map<Integer, Long> stored = new HashMap<>();
	private final Map<Integer, Long> eaten = new HashMap<>();
	private long filledAt = -1;
	private boolean runePouch;

	static boolean container(int id)
	{
		return CONTAINERS.contains(id);
	}

	private static final class Drop
	{
		final int slot;
		final int id;
		final int requested;
		int quantity;
		long expires;

		Drop(int slot, Item item, int requested, long now)
		{
			this.slot = slot;
			id = item.getId();
			quantity = item.getQuantity();
			this.requested = requested;
			expires = now + WINDOW_MS;
		}
	}

	/** Zero means the whole slot. A positive number is an explicit partial stack operation. */
	static int discardAmount(String option)
	{
		if ("Drop".equalsIgnoreCase(option) || "Destroy".equalsIgnoreCase(option)
			|| "Discard".equalsIgnoreCase(option) || "Drop-all".equalsIgnoreCase(option)
			|| "Drop all".equalsIgnoreCase(option)) return 0;
		if (option == null || !option.regionMatches(true, 0, "Drop-", 0, 5)) return -1;
		long amount = 0;
		for (int i = 5; i < option.length(); i++)
		{
			int digit = option.charAt(i) - '0';
			if (digit < 0 || digit > 9) return -1;
			amount = amount * 10 + digit;
			if (amount > Integer.MAX_VALUE) return -1;
		}
		return amount > 0 ? (int) amount : -1;
	}

	/** Only the latest actual discard can own the game's confirmation dialog. */
	void warning(boolean open, long now)
	{
		if (open)
		{
			if (lastDiscard != null && drops.get(lastDiscard.slot) == lastDiscard && now <= lastDiscard.expires)
				confirmation = lastDiscard;
			lastDiscard = null;
		}
		else if (confirmation != null)
		{
			// The inventory removal may arrive a tick after the dialog closes.
			confirmation.expires = now + CLOSE_GRACE_MS;
			confirmation = null;
		}
	}

	void decline()
	{
		if (confirmation != null) drops.remove(confirmation.slot, confirmation);
		confirmation = null;
	}

	void clear()
	{
		drops.clear();
		lastDiscard = confirmation = null;
		takes.clear();
		alched.clear();
		stored.clear();
		eaten.clear();
		filledAt = -1;
	}

	/** One item turned into coins. The coins replace it, so neither side is a supply cost. */
	void alch(int id, long now)
	{
		if (id > 0)
		{
			alched.put(id, now);
		}
	}

	/** One stack put into a container by using it on the container. */
	void store(int id, long now)
	{
		if (id > 0)
		{
			stored.put(id, now);
		}
	}

	void option(int slot, Item item, String option, long now)
	{
		if ("Examine".equalsIgnoreCase(option)) return;
		// A new action in this slot supersedes the pending one. Other identical items stay independent.
		drops.remove(slot);
		int amount = discardAmount(option);
		if (slot >= 0 && item != null && item.getId() > 0 && item.getQuantity() > 0
			&& (amount >= 0 || "Wear".equalsIgnoreCase(option) || "Wield".equalsIgnoreCase(option)
				|| "Equip".equalsIgnoreCase(option)))
		{
			Drop drop = new Drop(slot, item, Math.max(0, amount), now);
			drops.put(slot, drop);
			if (amount >= 0) lastDiscard = drop;
		}
		else if (item != null && "Fill".equalsIgnoreCase(option) && container(item.getId()))
		{
			filledAt = now;
			runePouch = RUNE_POUCHES.contains(item.getId());
		}
		else if (item != null && ("Eat".equalsIgnoreCase(option) || "Drink".equalsIgnoreCase(option)))
		{
			eaten.put(item.getId(), now);
		}
	}

	void take(int id, long now)
	{
		if (id > 0)
		{
			takes.put(id, now);
		}
	}

	void expire(long now)
	{
		drops.values().removeIf(drop -> drop != confirmation
			&& (now > drop.expires || now < drop.expires - WINDOW_MS));
		takes.values().removeIf(time -> now < time || now - time > WINDOW_MS);
		alched.values().removeIf(time -> now < time || now - time > WINDOW_MS);
		stored.values().removeIf(time -> now < time || now - time > WINDOW_MS);
		eaten.values().removeIf(time -> now < time || now - time > FILL_MS);
		if (filledAt >= 0 && (now < filledAt || now - filledAt > FILL_MS))
		{
			filledAt = -1;
		}
	}

	/** In a fight every unexplained loss is a supply. Items alched or put away are not. */
	void keepOwned(Map<Integer, Long> delta)
	{
		alched.keySet().removeIf(id ->
		{
			long change = delta.getOrDefault(id, 0L);
			if (change >= 0)
			{
				return false;
			}
			if (change == -1)
			{
				delta.remove(id);
			}
			else
			{
				delta.put(id, change + 1);
			}
			return true;
		});
		stored.keySet().removeIf(id ->
		{
			if (delta.getOrDefault(id, 0L) >= 0)
			{
				return false;
			}
			delta.remove(id);
			return true;
		});
		if (filledAt >= 0 && delta.entrySet().removeIf(e -> e.getValue() < 0 && !eaten.containsKey(e.getKey())
			&& RUNES.contains(e.getKey()) == runePouch))
		{
			filledAt = -1;
		}
	}

	/** Only adjust the delta. Keep the real inventory as the baseline for the next update. */
	void filter(Map<Integer, Long> delta, Item[] slots, IntPredicate keepPickup, long now)
	{
		expire(now);
		drops.values().removeIf(drop ->
		{
			long change = delta.getOrDefault(drop.id, 0L);
			int removed = drop.quantity;
			if (slots != null)
			{
				Item remaining = drop.slot < slots.length ? slots[drop.slot] : null;
				if (remaining != null && remaining.getId() == drop.id && remaining.getQuantity() > 0)
				{
					removed -= remaining.getQuantity();
					drop.quantity = remaining.getQuantity();
					// A partial loss while waiting to drop the whole stack can be a real cast.
					if (drop.requested == 0 || removed < drop.requested) return false;
				}
			}
			else
			{
				// Count-only samples have no slot signal. Keep waiting through unrelated
				// updates and charge smaller intervening losses to the activity as usual.
				if (change >= 0) return false;
				if (-change < (drop.requested == 0 ? removed : Math.min(removed, drop.requested)))
				{
					drop.quantity += (int) change;
					return false;
				}
			}

			int excluded = drop.requested == 0 ? removed : Math.min(removed, drop.requested);
			if (change < 0)
			{
				long otherLoss = change + excluded;
				if (otherLoss < 0) delta.put(drop.id, otherLoss);
				else delta.remove(drop.id);
			}
			return true;
		});

		// A ground pickup neither refunds earlier consumption nor creates a second product.
		// Agility course marks are an intentional exception.
		takes.keySet().removeIf(id ->
		{
			if (delta.getOrDefault(id, 0L) <= 0)
			{
				return false;
			}
			if (!keepPickup.test(id))
			{
				delta.remove(id);
			}
			return true;
		});
	}
}
