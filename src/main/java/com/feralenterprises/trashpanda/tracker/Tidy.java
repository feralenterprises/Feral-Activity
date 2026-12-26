package com.feralenterprises.trashpanda.tracker;

import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntPredicate;
import java.util.function.IntToLongFunction;
import net.runelite.api.gameval.ItemID;

/** Older versions could count gear that left the bag as a supply. This puts such a trip right and leaves every other one alone. */
public final class Tidy
{
	/** Goes up when there is something new to put right. */
	public static final int VERSION = 1;
	/** Fewer kinds than this can be what a skill is really done with, such as the rings for an enchantment. */
	private static final int OUTFIT = 3;

	private Tidy()
	{
	}

	/** The trip as it should have been counted, or null when nothing is wrong with it. */
	public static Session trip(Session s, IntPredicate gear, IntToLongFunction price)
	{
		Map<Integer, Long> worn = new HashMap<>();
		s.getUsed().forEach((id, n) ->
		{
			if (gear.test(id)) worn.put(id, n);
		});
		boolean skilling = s.getKind() == Kind.SKILLING;
		// What a death takes can really be gone.
		boolean outfit = skilling ? worn.size() >= OUTFIT && worn.values().stream().allMatch(n -> n <= 2)
			&& !s.getItems().containsKey(ItemID.COINS) : !worn.isEmpty() && s.getDeaths() == 0;
		boolean strays = skilling && "Mining".equals(s.primarySkill())
			&& s.getItems().keySet().stream().anyMatch(id -> !SkillItems.accepts("Mining", id));
		if (!outfit && !strays) return null;
		Session fixed = s.copy();
		if (outfit)
		{
			fixed.getUsed().keySet().removeAll(worn.keySet());
			fixed.setCost(Math.min(s.getCost(), cost(fixed, s.getCost() - worth(worn, price), price)));
		}
		if (skilling)
		{
			Map<Integer, Long> out = new HashMap<>();
			s.getItems().forEach((id, n) ->
			{
				if (outfit && gear.test(id) || strays && !SkillItems.accepts("Mining", id)) out.put(id, n);
			});
			fixed.getItems().keySet().removeAll(out.keySet());
			long left = worth(fixed.getItems(), price);
			fixed.setValue(fixed.getItems().isEmpty() ? 0 : Math.min(s.getValue(), near(s.getValue() - worth(out, price), left)));
		}
		return fixed;
	}

	/** Prices moved since the trip, so what is left after taking the gear off is checked against what the rest is worth now. */
	private static long cost(Session s, long left, IntToLongFunction price)
	{
		long now = worth(s.getUsed(), price) + worth(s.getBuried(), price);
		for (Map.Entry<String, Long> dose : s.getPotionDoses().entrySet())
		{
			now += dose.getValue() * Math.max(0, price.applyAsLong(s.getPotionIcons().getOrDefault(dose.getKey(), 0)));
		}
		return near(left, now);
	}

	private static long near(long recorded, long now)
	{
		return recorded < now / 2 || recorded > now * 2 ? now : recorded;
	}

	private static long worth(Map<Integer, Long> items, IntToLongFunction price)
	{
		long sum = 0;
		for (Map.Entry<Integer, Long> e : items.entrySet()) sum += e.getValue() * Math.max(0, price.applyAsLong(e.getKey()));
		return sum;
	}
}
