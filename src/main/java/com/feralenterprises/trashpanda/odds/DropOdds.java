package com.feralenterprises.trashpanda.odds;

import com.feralenterprises.trashpanda.odds.DropTable.Drop;
import java.util.*;

/**
 * Drop probability that respects shared loot rolls. Items in one group are exclusive on a roll, so the chance of none of
 * a set from that group over n kills is (1 - sum p)^(rolls * n). Groups are independent, so their terms multiply.
 * A probabilistic drop is never reported as certain.
 */
public final class DropOdds
{
	public static final double[] MILESTONES = {0.5, 0.75, 0.9, 0.99};

	private DropOdds()
	{
	}

	/** Per-group {sum of per-roll chances, rolls per kill}. */
	private static Collection<double[]> groups(Collection<Drop> drops)
	{
		Map<String, double[]> groups = new LinkedHashMap<>();
		for (Drop d : drops)
		{
			double[] g = groups.computeIfAbsent(d.getGroup(), k -> new double[]{0, d.getRolls()});
			g[0] = Math.min(1, g[0] + d.perRoll());
		}
		return groups.values();
	}

	/** log P(none of the drops) on a single kill. */
	private static double logNonePerKill(Collection<Drop> drops)
	{
		double log = 0;
		for (double[] g : groups(drops))
		{
			log += g[1] * Math.log1p(-Math.min(g[0], 1 - 1e-15));
		}
		return log;
	}

	/** Chance of at least one of the drops within {@code kills} kills. */
	public static double chanceAny(Collection<Drop> drops, long kills)
	{
		if (drops.isEmpty() || kills <= 0)
		{
			return 0;
		}
		return Math.min(1 - 1e-12, -Math.expm1(kills * logNonePerKill(drops)));
	}

	/** Chance of at least one of the drops on one kill. */
	public static double perKillAny(Collection<Drop> drops)
	{
		return chanceAny(drops, 1);
	}

	/** Chance of receiving every one of the drops at least once within {@code kills} kills (inclusion-exclusion). */
	public static double chanceAll(List<Drop> drops, long kills)
	{
		int n = drops.size();
		if (n == 0 || kills <= 0)
		{
			return 0;
		}
		if (n > 16)
		{
			throw new IllegalArgumentException("too many drops for an exact completion chance");
		}
		double sum = 0;
		for (int mask = 0; mask < (1 << n); mask++)
		{
			List<Drop> subset = new ArrayList<>();
			for (int i = 0; i < n; i++)
			{
				if ((mask & (1 << i)) != 0)
				{
					subset.add(drops.get(i));
				}
			}
			double none = subset.isEmpty() ? 1 : Math.exp(kills * logNonePerKill(subset));
			sum += (Integer.bitCount(mask) % 2 == 0 ? 1 : -1) * none;
		}
		return Math.max(0, Math.min(1 - 1e-12, sum));
	}

	/** Mean number of the drops expected within {@code kills} kills. */
	public static double expected(Collection<Drop> drops, long kills)
	{
		double perKill = 0;
		for (Drop d : drops)
		{
			perKill += d.perRoll() * d.getRolls();
		}
		return perKill * Math.max(0, kills);
	}

	/** Smallest kill count at which the chance of at least one reaches {@code target}. */
	public static long killsFor(Collection<Drop> drops, double target)
	{
		double log = logNonePerKill(drops);
		if (drops.isEmpty() || log >= 0)
		{
			return Long.MAX_VALUE;
		}
		return (long) Math.ceil(Math.log1p(-target) / log);
	}

	/** Chance a player goes {@code kills} kills without any of the drops: how unusual a dry streak is. */
	public static double dryChance(Collection<Drop> drops, long kills)
	{
		return kills <= 0 ? 1 : Math.exp(kills * logNonePerKill(drops));
	}

	/**
	 * Share of players, at the same kill count, who received fewer of these drops than you (counting half of those
	 * with exactly as many). 0.5 is perfectly average; above it you are luckier than most.
	 */
	public static double luck(long received, double expected)
	{
		if (expected <= 0)
		{
			return 0.5;
		}
		double below = 0;
		double term = Math.exp(-expected);
		for (long k = 0; k < received; k++)
		{
			below += term;
			term *= expected / (k + 1);
			if (term == 0 && k > expected)
			{
				break;
			}
		}
		return Math.max(0, Math.min(1, below + term / 2));
	}

	/** Plain-language luck label. */
	public static String luckLabel(double luck)
	{
		if (luck >= 0.95)
		{
			return "Spooned";
		}
		if (luck >= 0.75)
		{
			return "Lucky";
		}
		if (luck > 0.25)
		{
			return "On rate";
		}
		if (luck > 0.05)
		{
			return "Dry";
		}
		return "Bone dry";
	}
}
