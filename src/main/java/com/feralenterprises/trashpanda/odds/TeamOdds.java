package com.feralenterprises.trashpanda.odds;

import com.feralenterprises.trashpanda.odds.DropTable.Drop;
import com.feralenterprises.trashpanda.odds.DropTable.Encounter;
import com.feralenterprises.trashpanda.store.Records.Boss;
import java.util.HashMap;
import java.util.Map;
import lombok.Getter;

/** Per-character, per-encounter estimates. Only the last result can still receive a late team or award message. */
public final class TeamOdds
{
	public static final String HUEY = "Hueycoatl";
	public static final String NEX = "Nex";
	public static final String NIGHTMARE = "The Nightmare";

	public static boolean supported(String name)
	{
		return HUEY.equals(name) || NEX.equals(name) || NIGHTMARE.equals(name);
	}

	@Getter
	public static final class Kill
	{
		private int direct;
		private int secondary;
		private int room;
		private int team;
		private boolean mvp;
		private boolean penalty;
		private boolean excluded;
		private boolean noBones;

		public Kill(int direct, int secondary, int room, int team, boolean penalty, boolean excluded)
		{
			this.direct = direct;
			this.secondary = secondary;
			this.room = room;
			this.team = team;
			this.penalty = penalty;
			this.excluded = excluded;
		}

		Kill copy()
		{
			Kill k = new Kill(direct, secondary, room, team, penalty, excluded);
			k.mvp = mvp;
			k.noBones = noBones;
			return k;
		}

		public void size(int size)
		{
			if (size >= 1 && size <= 80) team = size;
		}

		public void award(boolean bigBones, boolean bones)
		{
			mvp = bigBones;
			noBones = !bigBones && !bones;
		}

		public void notice(boolean ineligible)
		{
			if (ineligible) excluded = true;
			else penalty = true;
		}

		/** Positive hits only. Use conservative floors for missing peer hitsplats. */
		public double share(String name)
		{
			if (excluded) return 0;
			double damage = direct + (double) secondary;
			if (damage <= 0) return -1;
			switch (name)
			{
				case HUEY:
					return Math.min(1, damage / 4050);
				case NEX:
					return Math.min(1, damage / Math.max(3400, room));
				case NIGHTMARE:
					if (direct == 0 || secondary == 0 || team == 0) return -1;
					// Three shields and four totems per phase. Extra players increase both requirements.
					int extra = Math.max(0, team - 5);
					int pool = 3 * (2000 + 200 * extra + 4 * (300 + 30 * extra));
					return Math.min(1, damage / Math.max(pool, room));
				default:
					return -1;
			}
		}

		public double chance(String name, Drop d)
		{
			if (excluded) return 0;
			boolean pet = d.getGroup().startsWith("t:");
			double p = d.perRoll();
			if (NIGHTMARE.equals(name) && pet)
			{
				if (team <= 0) return -1; // -1 means one to five, without an exact count.
				return (mvp && team >= 5 ? 1.05 : 1) / (800.0 * Math.min(5, team));
			}
			if (NEX.equals(name) && pet) return -1; // Separate roll. No assumed unique-table bonus.
			double weight = share(name);
			if (weight < 0) return -1;
			switch (name)
			{
				case HUEY:
					// Huey Helper estimates a minimum weight for a qualifying rare roll.
					return p * Math.max(0.05, weight) * (pet && (penalty || direct < 25) ? 0.05 : 1);
				case NEX:
					return p * weight * (mvp ? 1.1 : 1);
				case NIGHTMARE:
					if (noBones) return 0;
					double once = p * weight;
					double again = Math.min(0.75, Math.max(0, team - 5) / 100.0);
					return once + (1 - once) * again * once;
				default:
					return -1;
			}
		}
	}

	private static final class History
	{
		int samples;
		double sum;
		double logMiss;

		void add(double p, int n)
		{
			if (n <= 0 || !(p >= 0 && p < 1)) return;
			samples += n;
			sum += n * p;
			logMiss += n * Math.log1p(-p);
		}
	}

	/** An independent copy for the panel or the file writer. */
	public TeamOdds copy()
	{
		TeamOdds t = new TeamOdds();
		history.forEach((id, h) ->
		{
			History n = new History();
			n.samples = h.samples;
			n.sum = h.sum;
			n.logMiss = h.logMiss;
			t.history.put(id, n);
		});
		t.last = last == null ? null : last.copy();
		t.recorded = recorded;
		t.measured = measured;
		t.shareSum = shareSum;
		return t;
	}

	private Map<Integer, History> history = new HashMap<>();
	@Getter private Kill last;
	@Getter private int recorded;
	@Getter private int measured;
	private double shareSum;

	public void append(Encounter e, Kill next)
	{
		if (last != null)
		{
			for (Drop d : e.getDrops())
			{
				history.computeIfAbsent(d.getId(), ignored -> new History()).add(last.chance(e.getEncounter(), d), 1);
			}
			double weight = last.share(e.getEncounter());
			if (weight >= 0)
			{
				shareSum += weight;
				measured++;
			}
		}
		recorded++;
		last = next;
	}

	public double averageShare(String name)
	{
		double weight = last == null ? -1 : last.share(name);
		int n = measured + (weight >= 0 ? 1 : 0);
		return n == 0 ? -1 : (shareSum + Math.max(0, weight)) / n;
	}

	/** No guessed universal floor. KC without any damage history stays separate from incomplete live samples. */
	public static int prior(Boss b)
	{
		return Math.max(0, b.kc() - (b.getTeamOdds() == null ? 0 : b.getTeamOdds().recorded));
	}

	@Getter
	public static final class Estimate
	{
		private final int samples;
		private final int assumed;
		private final double average;
		private final double atLeastOne;
		private final double latest;

		Estimate(History h, int assumed, double latest)
		{
			this.samples = h.samples;
			this.assumed = assumed;
			this.average = samples == 0 ? -1 : h.sum / samples;
			this.atLeastOne = samples == 0 ? -1 : -Math.expm1(h.logMiss);
			this.latest = latest;
		}
	}

	public static Estimate estimate(String name, Boss b, Drop d)
	{
		TeamOdds t = b.getTeamOdds();
		History h = new History();
		double latest = -1;
		if (t != null)
		{
			History past = t.history.get(d.getId());
			if (past != null)
			{
				h.samples = past.samples;
				h.sum = past.sum;
				h.logMiss = past.logMiss;
			}
			if (t.last != null)
			{
				latest = t.last.chance(name, d);
				h.add(latest, 1);
			}
		}
		int before = h.samples;
		boolean pet = d.getGroup().startsWith("t:");
		if (HUEY.equals(name)) h.add(d.perRoll() * 0.05 * (pet ? 0.05 : 1), prior(b));
		if (NIGHTMARE.equals(name) && pet) h.add(1.0 / 4000, prior(b));
		return new Estimate(h, h.samples - before, latest);
	}
}
