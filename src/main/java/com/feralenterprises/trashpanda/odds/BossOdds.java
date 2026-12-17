package com.feralenterprises.trashpanda.odds;

import com.feralenterprises.trashpanda.odds.DropTable.Drop;
import com.feralenterprises.trashpanda.odds.DropTable.Encounter;
import com.feralenterprises.trashpanda.store.Records.Boss;
import java.util.ArrayList;
import java.util.List;
import lombok.Value;

/**
 * What can honestly be said about one boss's notable drops, given the evidence:
 * <ul>
 *   <li>VERIFIED: the collection log was imported, so every drop up to the lifetime kill count is known;</li>
 *   <li>PARTIAL: only the kills the plugin watched are known; earlier kills are not counted as failed attempts;</li>
 *   <li>UNKNOWN: no kills observed and no log; only the boss's own rates can be shown.</li>
 * </ul>
 * Chances that depend only on a kill count (next kill, by kill count N) are always available.
 */
@Value
public class BossOdds
{
	public enum Evidence
	{
		VERIFIED, PARTIAL, UNKNOWN
	}

	/** How far a dry streak is known: exactly, as a lower bound, or not at all. */
	public enum DryKind
	{
		EXACT, AT_LEAST, UNKNOWN
	}

	@Value
	public static class Row
	{
		Drop drop;
		/** Everything known to have been received, including log imports and hand entries. */
		long received;
		/** Received within the evidence window, the count luck is judged on. */
		long receivedInWindow;
		/** Where the count comes from: "collection log", "seen", "by hand" or a mix. */
		String source;
		/** Chance a player has at least one by the lifetime kill count. */
		double byKc;
		long dry;
		DryKind dryKind;
		long kcFor90;
	}

	Encounter encounter;
	Evidence evidence;
	/** Lifetime kill count as best known. */
	int kc;
	/** Kills the luck and expected count are based on. */
	int window;
	List<Row> rows;
	/** Chance of at least one notable drop on the next kill. */
	double nextKill;
	/** Chance of at least one notable drop by the lifetime kill count. */
	double byKc;
	/** Mean notable drops over the evidence window. */
	double expected;
	/** Notable drops received in the evidence window. */
	long received;
	/** Share of players with fewer notable drops over the same kills; 0.5 is average; -1 when unknown. */
	double luck;
	long dry;
	DryKind dryKind;
	/** Chance of a dry streak at least this long. */
	double dryChance;
	/** Average kills per notable drop. */
	double killsPerUnique;
	/** Chance of every listed drop by the lifetime kill count, or -1 when the table is too large. */
	double completion;
	long kcFor50;
	long kcFor90;

	public boolean luckKnown()
	{
		return luck >= 0;
	}

	public double dryRatio()
	{
		return killsPerUnique > 0 && dryKind != DryKind.UNKNOWN ? dry / killsPerUnique : 0;
	}

	public static BossOdds of(Encounter e, Boss b)
	{
		return of(e, b, Math.max(0, b.kc()));
	}

	/** The odds as they would be at a chosen lifetime kill count; evidence-based figures stay as they are. */
	public static BossOdds of(Encounter e, Boss b, int kc)
	{
		return of(e, b, kc, false);
	}

	public static BossOdds of(Encounter e, Boss b, int kc, boolean ambiguousHistory)
	{
		Evidence ev = b.logImported() ? Evidence.VERIFIED : b.getTrackedKills() > 0 ? Evidence.PARTIAL
			: Evidence.UNKNOWN;
		int window = ev == Evidence.VERIFIED ? Math.max(0, b.kc()) : ev == Evidence.PARTIAL ? b.getTrackedKills() : 0;
		// The plugin saw every kill when the game's count matches its own: then a streak with no drop is exact.
		boolean sawAll = b.getGameKc() >= 0 && b.getGameKc() <= b.getTrackedKills();
		List<Drop> drops = e.getDrops();
		List<Row> rows = new ArrayList<>();
		long received = 0;
		long loggedTotal = 0;
		int lastAny = 0;
		for (Drop d : drops)
		{
			long inWindow = ev == Evidence.VERIFIED ? b.received(d.getId()) : b.observed(d.getId(), false);
			received += inWindow;
			long logged = b.getLogged().getOrDefault(d.getId(), 0);
			loggedTotal += logged;
			int last = b.lastObserved(d.getId()).orElse(0);
			lastAny = Math.max(lastAny, last);
			Streak s = streak(ev, b, last, logged, sawAll);
			List<Drop> one = List.of(d);
			rows.add(new Row(d, b.received(d.getId()), inWindow, source(b, d.getId()), DropOdds.chanceAny(one, kc),
				s.dry, s.kind, DropOdds.killsFor(one, 0.9)));
		}
		Streak all = streak(ev, b, lastAny, ambiguousHistory ? Math.max(1, loggedTotal) : loggedTotal, sawAll);
		double expected = DropOdds.expected(drops, window);
		double perKill = DropOdds.perKillAny(drops);
		return new BossOdds(e, ev, kc, window, rows, perKill, DropOdds.chanceAny(drops, kc), expected, received,
			window > 0 ? DropOdds.luck(received, expected) : -1, all.dry, all.kind,
			all.kind == DryKind.UNKNOWN ? 1 : DropOdds.dryChance(drops, all.dry), perKill > 0 ? 1 / perKill : 0,
			drops.size() <= 12 ? DropOdds.chanceAll(drops, kc) : -1, DropOdds.killsFor(drops, 0.5),
			DropOdds.killsFor(drops, 0.9));
	}

	private static final class Streak
	{
		final long dry;
		final DryKind kind;

		Streak(long dry, DryKind kind)
		{
			this.dry = dry;
			this.kind = kind;
		}
	}

	/**
	 * Kills since the last drop. Exact when a dated drop was seen, or when no drop was ever received over a fully
	 * known history; a lower bound (kills watched without one) when earlier history is not known.
	 */
	private static Streak streak(Evidence ev, Boss b, int lastObservedKill, long logged, boolean sawAll)
	{
		if (lastObservedKill > 0)
		{
			return new Streak(b.getTrackedKills() - lastObservedKill, DryKind.EXACT);
		}
		if (ev == Evidence.VERIFIED && logged == 0)
		{
			return new Streak(b.kc(), DryKind.EXACT);
		}
		if (b.getTrackedKills() > 0)
		{
			boolean exact = ev == Evidence.PARTIAL && sawAll;
			return new Streak(b.getTrackedKills(), exact ? DryKind.EXACT : DryKind.AT_LEAST);
		}
		return new Streak(0, DryKind.UNKNOWN);
	}

	private static String source(Boss b, int itemId)
	{
		long log = b.logImported() ? b.getLogged().getOrDefault(itemId, 0) : 0;
		long seen = b.observed(itemId, b.logImported());
		long hand = b.logImported() ? 0 : b.manual(itemId);
		List<String> parts = new ArrayList<>();
		if (log > 0)
		{
			parts.add("collection log");
		}
		if (seen > 0)
		{
			parts.add("seen");
		}
		if (hand > 0)
		{
			parts.add("by hand");
		}
		return String.join(" + ", parts);
	}
}
