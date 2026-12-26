package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.odds.BossOdds;
import com.feralenterprises.trashpanda.odds.UniqueCount;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Drop;
import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.tracker.ActivityTracker.State;
import com.feralenterprises.trashpanda.tracker.Presentation;
import java.awt.*;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.List;
import java.util.function.IntToLongFunction;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import javax.swing.*;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;

/** What the player is doing right now, shown the way that suits the activity. */
@Slf4j
final class NowView
{
	/** A drop celebration stays this long; the trip total remains in the icon tooltip. */
	static final long CELEBRATE_MS = 90_000;
	private static final int MARK_OF_GRACE = 11849;
	/** Nobody plans further ahead than this. */
	static final long FAR_MS = 100 * 3_600_000L;

	private final ItemManager items;
	private final SkillIconManager skillIcons;
	private final DropTable drops;
	private final IntToLongFunction prices;
	private final IntPredicate knownPotion;
	private boolean refreshFailed;
	private boolean rendered;
	private Session renderedSession;
	private Character renderedData;
	private Map<String, Long> renderedXp = Collections.emptyMap();
	private String renderedStatus;
	private LocalDate renderedDay;
	private long nextDropTransition;
	/** A skill's bar turns gray after this long without XP. */
	static final long GAIN_MS = 60_000;
	private long gainSession = -1;
	private final Map<String, Long> gainXp = new java.util.HashMap<>();
	private final Map<String, Long> gainedAt = new java.util.HashMap<>();
	private Set<String> gaining = Collections.emptySet();
	private Set<String> renderedGaining = Collections.emptySet();
	private final List<Ui.Bar> bars = new java.util.ArrayList<>();
	private final Stack page = Stack.column(Ui.GAP);
	private final Set<String> open = new HashSet<>(Collections.singleton("uniques"));
	private JComponent hero;
	private Runnable redraw = () -> { };
	private int trips = 6;

	NowView(ItemManager items, SkillIconManager skillIcons, DropTable drops, IntToLongFunction prices,
		IntPredicate knownPotion)
	{
		this.knownPotion = knownPotion;
		this.items = items;
		this.skillIcons = skillIcons;
		this.drops = drops;
		this.prices = prices;
	}

	JComponent component()
	{
		return page;
	}

	/** How many of the last trips there is room for under today's totals. True when that changes what is on screen. */
	boolean fit(int height)
	{
		int next = Math.max(6, Math.min(24, (height - 134) / 30));
		if (next == trips) return false;
		trips = next;
		if (rendered && renderedSession != null) return false;
		rendered = false;
		return true;
	}

	void onRedraw(Runnable r)
	{
		redraw = r;
	}

	/** Repaints only the bars that are lit. */
	void animate()
	{
		for (Ui.Bar bar : bars)
		{
			if (bar.glow == Ui.Glow.GAINING && bar.isShowing())
			{
				bar.repaint();
			}
		}
	}

	private Set<String> gaining(Session s, State state, long now)
	{
		if (s == null)
		{
			return Collections.emptySet();
		}
		if (s.getStart() != gainSession)
		{
			gainSession = s.getStart();
			gainXp.clear();
			gainedAt.clear();
		}
		Set<String> live = new HashSet<>();
		s.getXp().forEach((skill, xp) ->
		{
			Long before = gainXp.put(skill, xp);
			if (before == null) gainedAt.put(skill, s.getEnd());
			else if (xp > before) gainedAt.put(skill, now);
			if (state != State.PAUSED && now - gainedAt.get(skill) <= GAIN_MS) live.add(skill);
		});
		return live;
	}

	/** Current session summary, retained when item detail is temporarily unavailable. */
	JComponent hero()
	{
		return hero;
	}

	void show(Session s, State state, Map<String, Long> totalXp, Character data)
	{
		show(s, state, totalXp, data, System.currentTimeMillis());
	}

	void show(Session s, State state, Map<String, Long> totalXp, Character data, long now)
	{
		String status = s == null ? "" : stateWords(state, now - s.getEnd());
		LocalDate day = s == null && data != null ? LocalDate.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault()) : null;
		gaining = gaining(s, state, now);
		if (rendered && !refreshFailed && gaining.equals(renderedGaining) && renderedData == data && Objects.equals(renderedSession, s)
			&& renderedXp.equals(totalXp) && status.equals(renderedStatus) && Objects.equals(day, renderedDay)
			&& now < nextDropTransition)
		{
			return;
		}
		// Assemble the next frame off-screen. A failed optional card must not erase the active session.
		bars.clear();
		Stack next = Stack.column(Ui.GAP);
		JComponent nextHero = null;
		try
		{
			if (data == null)
			{
				next.add(empty());
			}
			else if (s == null)
			{
				next.add(today(data, day));
				next.add(recent(data));
			}
			else
			{
				Presentation p = Presentation.of(s);
				nextHero = hero(s, p, data, totalXp);
				next.add(nextHero);
				Drop latest = s.getDrops().isEmpty() ? null : s.getDrops().get(s.getDrops().size() - 1);
				if (latest != null && now - latest.getTime() < CELEBRATE_MS
					&& !Theme.big(latest.getEncounter(), latest.getItemId(), prices.applyAsLong(latest.getItemId())))
				{
					next.add(celebrate(s, latest));
				}
				for (Drop d : s.getDrops())
				{
					long price = prices.applyAsLong(d.getItemId());
					if (Theme.big(d.getEncounter(), d.getItemId(), price)) next.add(new Widgets.DropBanner(items, d, price));
				}
				next.add(figures(s, p));
				if (p == Presentation.BOSS || p == Presentation.COMBAT || p == Presentation.SLAYER)
				{
					next.add(supplies(s, data));
				}
				if (s.getDeaths() > 0)
				{
					JPanel deaths = Ui.row("Deaths", Ui.exact(s.getDeaths()), Art.RED);
					deaths.setBorder(new javax.swing.border.EmptyBorder(0, 4, 0, 4));
					next.add(deaths);
				}
				JComponent special = special(s, p, data, now);
				if (special != null)
				{
					next.add(special);
				}
				if (!s.getXp().isEmpty())
				{
					next.add(experience(s, totalXp));
				}
				if (!s.getItems().isEmpty() || !s.getBuried().isEmpty())
				{
					Stack card = Stack.card();
					card.add(Ui.heading(p == Presentation.PRODUCTION ? "Made" : p == Presentation.GATHERING
						|| p == Presentation.AGILITY ? "Gathered" : "Loot"));
					card.add(ItemGrid.of(items, prices, s.getItems(), data.getItemNames(), 15));
					buried(card, s, data.getItemNames());
					next.add(card);
				}
				next.add(more(s, p, data));
			}
			refreshFailed = false;
		}
		catch (RuntimeException | AssertionError e)
		{
			if (!refreshFailed)
			{
				log.warn("Could not refresh the Activity details", e);
			}
			refreshFailed = true;
			next.reset();
			if (nextHero != null)
			{
				next.add(nextHero);
				next.add(figures(s, Presentation.of(s)));
			}
			next.add(Ui.wrap("Some details could not be shown. Trying again.", Art.small(), Art.MUTED).centred());
		}
		page.reset();
		for (Component child : next.getComponents())
		{
			page.add((JComponent) child);
		}
		hero = nextHero;
		if (!refreshFailed)
		{
			rendered = true;
			renderedSession = s == null ? null : s.copy();
			renderedData = data;
			renderedXp = Map.copyOf(totalXp);
			renderedStatus = status;
			renderedGaining = gaining;
			renderedDay = day;
			nextDropTransition = s == null ? Long.MAX_VALUE : s.getDrops().stream()
				.mapToLong(d -> d.getTime() + CELEBRATE_MS).filter(expiry -> expiry > now)
				.min().orElse(Long.MAX_VALUE);
		}
		page.revalidate();
		page.repaint();
	}

	// ---- hero ---------------------------------------------------------------------------------------------------

	private JComponent hero(Session s, Presentation p, Character data, Map<String, Long> totalXp)
	{
		Pace pace = Pace.of(s, p, data);
		String detail = topItem(s, data);
		if (p == Presentation.BOSS)
		{
			Boss boss = drops.find(s.getEncounter()).map(e -> data.getBosses().get(e.getEncounter())).orElse(null);
			detail = lifetime(boss);
		}
		else if (p == Presentation.SLAYER) detail = Ui.exact(s.getSlayerLeft()) + " left";
		else if (p == Presentation.MINIGAME) detail = s.getCounts().keySet().iterator().next();
		String skill = s.primarySkill();
		Long total = skill == null ? null : totalXp.get(skill);
		if (detail == null && total != null)
			detail = "Level " + Experience.getLevelForXp((int) Math.min(total, Experience.MAX_SKILL_XP));
		return new Widgets.Rate(pace, detail);
	}

	/** The lifetime count next to the trip's own. What only the plugin has counted is not passed off as one. */
	static String lifetime(Boss boss)
	{
		if (boss == null || boss.kc() <= 0) return "Lifetime KC unknown";
		return Math.max(boss.getLogKc(), boss.getGameKc()) < 0 && !boss.kcFromPast() ? Ui.exact(boss.kc()) + " tracked kills" : "Lifetime KC " + Ui.exact(boss.kc());
	}

	static String stateWords(State state, long idle)
	{
		switch (state)
		{
			case BANKING:
				return "banking";
			case AFK:
				return idle < 60_000 ? "AFK" : "AFK " + Ui.time(idle);
			case PAUSED:
				return "paused";
			default:
				return "active";
		}
	}

	// ---- figures ------------------------------------------------------------------------------------------------

	private static JComponent figures(Session s, Presentation p)
	{
		long t = s.elapsed();
		switch (p)
		{
			case BOSS:
				boolean missing = s.getRewardsSeen() != null && s.getRewardsSeen() < s.getKills();
				String time = s.getKillTimes().isEmpty() ? "session"
					: Ui.time((long) (Presentation.average(s.getKillTimes()) * 1000)) + " avg";
				return Ui.tiles(
					Ui.tile("Trip kills", Ui.exact(s.getKills()), time, Art.TEXT),
					Ui.tile("Loot", missing && s.getValue() == 0 ? "–" : Ui.num(s.getValue()),
						missing ? s.getRewardsSeen() + "/" + s.getKills() + " seen"
							: s.isEstimatedLoot() ? "estimate" : Ui.rate(s.getValue(), t), Art.GOLD),
					missing ? Ui.tile("Profit", "–", "loot missing", Art.MUTED) : profitTile(s, t));
			case SLAYER:
				return Ui.tiles(
					Ui.tile("Task", Ui.exact(s.getSlayerLeft()) + " left", s.getSlayerStart() > 0
						? "of " + Ui.exact(s.getSlayerStart()) : null, Art.PURPLE),
					Ui.tile("Kills", Ui.exact(s.getKills()), Ui.rate(s.getKills(), t), Art.TEXT),
					Ui.tile("Loot", Ui.num(s.getValue()), Ui.rate(s.getValue(), t), Art.GOLD));
			case COMBAT:
				return Ui.tiles(
					Ui.tile("Kills", Ui.exact(s.getKills()), Ui.rate(s.getKills(), t), Art.TEXT),
					Ui.tile("Loot", Ui.num(s.getValue()), Ui.rate(s.getValue(), t), Art.GOLD),
					Ui.tile("XP", Ui.num(s.totalXp()), Ui.rate(s.totalXp(), t), Art.GREEN));
			case AGILITY:
				double lap = Presentation.average(s.getLapTimes());
				long marks = s.getItems().getOrDefault(MARK_OF_GRACE, 0L);
				return Ui.tiles(
					Ui.tile("Laps", Ui.exact(s.getLaps()), Ui.rate(s.getLaps(), t), Art.GREEN),
					Ui.tile("Lap time", lap > 0 ? Ui.time((long) lap) : "–", lap > 0 ? "average" : "after 2 laps",
						Art.BLUE),
					Ui.tile("Marks", Ui.exact(marks), Ui.rate(marks, t), Art.GOLD));
			case PRODUCTION:
				long made = s.getItems().values().stream().mapToLong(Long::longValue).sum();
				long profit = s.getValue() - s.getCost();
				return Ui.tiles(
					Ui.tile("Made", Ui.num(made), Ui.rate(made, t), Art.GREEN),
					Ui.tile("Profit", Ui.num(profit), Ui.rate(profit, t), profit >= 0 ? Art.GREEN : Art.RED),
					Ui.tile("Materials", Ui.num(s.getCost()), "gp used", Art.MUTED));
			case MINIGAME:
				Map.Entry<String, Integer> c = s.getCounts().entrySet().iterator().next();
				return Ui.tiles(
					Ui.tile(shortName(c.getKey()), Ui.exact(c.getValue()), Ui.rate(c.getValue(), t), Art.PURPLE),
					Ui.tile("XP", Ui.num(s.totalXp()), Ui.rate(s.totalXp(), t), Art.GREEN),
					Ui.tile("Rewards", Ui.num(s.getValue()), "gp", Art.GOLD));
			default:
				long yield = s.getItems().values().stream().mapToLong(Long::longValue).sum();
				return Ui.tiles(
					Ui.tile("Yield", Ui.num(yield), Ui.rate(yield, t), Art.GREEN),
					Ui.tile("Value", Ui.num(s.getValue()), Ui.rate(s.getValue(), t), Art.GOLD),
					Ui.tile("Per trip", s.getTrips() > 0 ? Ui.time(t / s.getTrips()) : "–",
						s.getTrips() > 0 ? s.getTrips() + (s.getTrips() == 1 ? " trip" : " trips") : "no bank", Art.BLUE));
		}
	}

	/** The first word of a long name, for a tile caption. */
	private static String shortName(String name)
	{
		return name.length() <= 10 ? name : name.split(" ")[0];
	}

	/** Loot less supplies used, when supplies were seen; otherwise the supplies are simply unknown. */
	private static JComponent profitTile(Session s, long t)
	{
		if (s.getCost() <= 0)
		{
			return Ui.tile("Profit", "–", usedUp(s) ? "not priced" : "cost unknown", Art.MUTED);
		}
		long profit = s.getValue() - s.getCost();
		return Ui.tile(s.isEstimatedLoot() ? "Est. profit" : "Profit", Ui.num(profit), Ui.rate(profit, t), profit >= 0 ? Art.GREEN : Art.RED);
	}

	private static boolean usedUp(Session s)
	{
		return !s.getUsed().isEmpty() || s.getPotionDoses().values().stream().anyMatch(n -> n > 0);
	}

	/** What the trip has cost so far, in one line. A click shows the food and the doses behind it. */
	private JComponent supplies(Session s, Character data)
	{
		boolean any = usedUp(s), expanded = any && open.contains("supplies");
		String total = !any ? "None seen" : s.getCost() <= 0 ? "Not priced" : Ui.gp(s.getCost());
		Stack body = Stack.column(4);
		if (expanded)
		{
			if (!s.getPotionDoses().isEmpty())
			{
				body.add(Ui.label("Potion doses", Art.small(), Art.MUTED));
				JPanel potions = UniqueGrid.panel();
				s.getPotionDoses().entrySet().stream().filter(e -> e.getValue() > 0)
					.sorted(Map.Entry.comparingByKey()).forEach(e ->
					{
						String family = e.getKey();
						long n = e.getValue();
						int icon = s.getPotionIcons().getOrDefault(family, PotionSprite.oneDose(family));
						String tip = "<html><b>" + UniqueGrid.html(family) + "</b><br>" + Ui.exact(n)
							+ (n == 1 ? " dose used" : " doses used") + "</html>";
						potions.add(UniqueGrid.slot(items, icon, family, n, tip));
					});
				UniqueGrid.finish(potions);
				body.add(potions);
			}
			Map<Integer, Long> nonPotions = new LinkedHashMap<>(s.getUsed());
			boolean hasOldPotionCounts = nonPotions.keySet().removeIf(knownPotion::test);
			if (!nonPotions.isEmpty())
			{
				body.add(Ui.label("Food and other items", Art.small(), Art.MUTED));
				body.add(ItemGrid.of(items, prices, nonPotions, data.getItemNames(), 10));
				if (s.getCost() > 0 && nonPotions.keySet().stream().anyMatch(id -> prices.applyAsLong(id) < 0))
				{
					body.add(Ui.wrap("Some prices are unknown, so it was more than this.", Art.small(), Art.MUTED));
				}
			}
			if (hasOldPotionCounts)
			{
				body.add(Ui.wrap("Earlier potion use has no dose count.", Art.small(), Art.MUTED));
			}
		}
		Stack card = Stack.card();
		card.add(Ui.fold("Supplies used (est.)", total, s.getCost() > 0 ? Art.RED : Art.MUTED, any, expanded, () ->
		{
			if (!open.remove("supplies"))
			{
				open.add("supplies");
			}
			rendered = false;
			redraw.run();
		}));
		if (expanded)
		{
			card.add(body);
		}
		return card;
	}

	/** The part only this kind of activity has. */
	private JComponent special(Session s, Presentation p, Character data, long now)
	{
		switch (p)
		{
			case BOSS:
				return drops.find(s.getEncounter()).map(e -> boss(e, data, s, now))
					.orElse(null);
			case SLAYER:
				if (s.getSlayerStart() <= 0)
				{
					return null;
				}
				Stack card = Stack.card();
				card.add(Ui.heading(s.getSlayerTask() != null ? "Task · " + s.getSlayerTask() : "Slayer task"));
				int done = s.getSlayerStart() - s.getSlayerLeft();
				card.add(Ui.bar(done / (double) s.getSlayerStart(), Ui.exact(done) + " of "
					+ Ui.exact(s.getSlayerStart()) + " done"));
				Long per = Ui.perHour(s.getKills(), s.elapsed());
				if (per != null && per > 0 && s.getSlayerLeft() > 0)
				{
					card.add(Ui.row("Time to finish", "~" + Ui.time(s.getSlayerLeft() * 3_600_000L / per), Art.TEXT));
				}
				return card;
			case MINIGAME:
				if (s.getCounts().size() < 2)
				{
					return null;
				}
				Stack counts = Stack.card();
				counts.add(Ui.heading("Completions"));
				s.getCounts().forEach((name, n) -> counts.add(Ui.row(name, Ui.exact(n), Art.TEXT)));
				return counts;
			case PRODUCTION:
				if (s.getUsed().isEmpty())
				{
					return null;
				}
				Stack used = Stack.card();
				used.add(Ui.heading("Materials used"));
				used.add(ItemGrid.of(items, prices, s.getUsed(), data.getItemNames(), 10));
				return used;
			default:
				return null;
		}
	}

	private JComponent boss(DropTable.Encounter e, Character data, Session s, long now)
	{
		Boss b = data.getBosses().getOrDefault(e.getEncounter(), new Boss());
		boolean expanded = open.contains("uniques");
		Stack content = Stack.column(4);
		if (expanded)
		{
			BossOdds o = BossOdds.of(e, b, Math.max(0, b.kc()), e.getDrops().stream().anyMatch(d -> drops.shared(d.getId())));
			if (e.variableOdds())
			{
				content.add(Ui.row("Drop rates", "Doom of Mokhaiotl".equals(e.getEncounter()) ? "By delve"
					: "The Mimic".equals(e.getEncounter()) ? "By casket" : "Team scaled", Art.GOLD));
				content.add(Ui.row("Kills tracked", Ui.exact(b.getTrackedKills()), Art.MUTED));
				TeamView.summary(content, e.getEncounter(), b, false);
			}
			else
			{
				content.add(Ui.row("Next kill, any notable drop", Ui.percent(o.getNextKill()), Art.TEXT));
				content.add(dryRow(o));
			}
			JPanel grid = UniqueGrid.panel();
			for (BossOdds.Row r : o.getRows())
			{
				DropTable.Drop d = r.getDrop();
				UniqueCount count = UniqueCount.of(drops, data, b, r);
				long trip = s.getDrops().stream().filter(x -> x.getItemId() == d.getId())
					.mapToLong(x -> Math.max(1, x.getQuantity())).sum();
				StringBuilder tip = UniqueGrid.tooltip(e, r, count, o.getKc());
				TeamView.add(tip, e.getEncounter(), b, d);
				if (trip > 0)
				{
					tip.append("<br>This trip: ").append(Ui.exact(trip));
				}
				grid.add(UniqueGrid.slot(items, d.getId(), d.getName(), count.getAccountOrBoss(),
					tip.append("</html>").toString()));
			}
			UniqueGrid.finish(grid);
			content.add(grid);
		}
		Stack card = Stack.card();
		card.add(Ui.collapsible("Uniques", expanded, () ->
		{
			if (!open.remove("uniques"))
			{
				open.add("uniques");
			}
			rendered = false;
			redraw.run();
		}, content));
		return card;
	}

	/** The dry streak as far as it is known. */
	static JComponent dryRow(BossOdds o)
	{
		switch (o.getDryKind())
		{
			case EXACT:
				return Ui.row("Dry streak", Ui.exact(o.getDry()) + " kills", Art.MUTED);
			case AT_LEAST:
				return Ui.row("Dry streak, at least", Ui.exact(o.getDry()) + " kills", Art.MUTED);
			default:
				return Ui.row("Dry streak", "unknown", Art.MUTED);
		}
	}

	private JComponent experience(Session s, Map<String, Long> totalXp)
	{
		Stack card = Stack.card();
		card.add(Ui.heading("Experience"));
		List<Map.Entry<String, Long>> skills = s.getXp().entrySet().stream()
			.sorted(Map.Entry.<String, Long>comparingByValue().reversed())
			.collect(Collectors.toList());
		for (Map.Entry<String, Long> e : skills)
		{
			JLabel name = Ui.label(e.getKey(), Art.small(), Art.LABEL);
			skill(e.getKey()).ifPresent(sk -> name.setIcon(new ImageIcon(skillIcons.getSkillImage(sk, true))));
			card.add(Ui.row(name, Ui.label("+" + Ui.num(e.getValue()) + "  " + Ui.rate(e.getValue(), s.elapsed()),
				Art.small(), Art.GREEN)));
			Long total = totalXp.get(e.getKey());
			if (total != null)
			{
				Ui.Bar bar = level(total, Ui.perHour(e.getValue(), s.elapsed()),
					gaining.contains(e.getKey()) ? Ui.Glow.GAINING : Ui.Glow.IDLE);
				bars.add(bar);
				card.add(bar);
			}
		}
		return card;
	}

	/** One line for each kind of bone buried or ashes scattered. */
	static void buried(Stack to, Session s, Map<Integer, String> names)
	{
		s.getBuried().forEach((id, n) ->
		{
			String name = names.getOrDefault(id, "Bones");
			boolean ashes = name.toLowerCase(java.util.Locale.ROOT).endsWith("ashes");
			to.add(Ui.row(name, Ui.exact(n) + (ashes ? " scattered" : " buried"), Art.TEXT));
		});
	}

	/** Secondary figures, folded away until asked for. */
	private JComponent more(Session s, Presentation p, Character data)
	{
		Stack body = Stack.column(3);
		long t = s.elapsed();
		body.add(Ui.row("Elapsed", Ui.time(t), Art.TEXT));
		body.add(Ui.row("Active", Ui.time(s.getActiveMs()) + (t > 0 ? " · " + Math.round(100.0 * s.getActiveMs() / t)
			+ "%" : ""), Art.TEXT));
		if (s.getBankMs() > 0)
		{
			body.add(Ui.row("Banking", Ui.time(s.getBankMs()), Art.TEXT));
		}
		if (s.getPausedMs() > 0)
		{
			body.add(Ui.row("Paused (not counted)", Ui.time(s.getPausedMs()), Art.MUTED));
		}
		if (s.totalXp() > 0 && s.getActiveMs() > 60_000)
		{
			body.add(Ui.row("XP per active hour", Ui.rate(s.totalXp(), s.getActiveMs()), Art.GREEN));
		}
		if (s.getTrips() > 0)
		{
			body.add(Ui.row("Bank trips", s.getTrips() + " · ~" + Ui.time(t / s.getTrips()) + " each", Art.BLUE));
			if (s.getKills() > 0)
			{
				body.add(Ui.row("Kills per bank trip", String.format("%.1f", s.getKills() / (double) s.getTrips()),
					Art.TEXT));
			}
		}
		if (!s.getKillTimes().isEmpty())
		{
			int best = Collections.min(s.getKillTimes());
			body.add(Ui.row("Kill time", Ui.time((long) (Presentation.average(s.getKillTimes()) * 1000)) + " avg · "
				+ Ui.time(best * 1000L) + " best", Art.TEXT));
		}
		if (s.getRewardsSeen() != null)
		{
			if (s.isEstimatedLoot())
			{
				body.add(Ui.row("Ground loot", "Estimated", Art.GOLD));
			}
			body.add(Ui.row("Loot reports", s.getRewardsSeen() + " of " + s.getKills() + " kills", Art.MUTED));
		}
		if (!s.getLapTimes().isEmpty())
		{
			body.add(Ui.row("Best lap", Ui.time(Collections.min(s.getLapTimes())), Art.TEXT));
		}
		Stack card = Stack.card();
		boolean isOpen = open.contains("more");
		card.add(Ui.collapsible("More", isOpen, () ->
		{
			if (!open.remove("more"))
			{
				open.add("more");
			}
			rendered = false;
			redraw.run();
		}, body));
		return card;
	}

	// ---- small parts --------------------------------------------------------------------------------------------

	/** A new drop that is no fortune. After a while it is only counted among the uniques. */
	private JComponent celebrate(Session s, Drop d)
	{
		Stack words = Stack.column(1);
		words.add(Ui.label("New drop", Art.body(), Art.LABEL));
		words.add(Ui.label(d.getName(), Art.small(), Art.TEXT));
		words.add(Ui.label((d.getKc() > 0 ? "KC " + Ui.exact(d.getKc()) : "") + (s.getDrops().size() > 1 ? (d.getKc() > 0 ? " · " : "")
			+ s.getDrops().size() + " this trip" : ""), Art.small(), Art.MUTED));
		JPanel card = new JPanel(new BorderLayout(6, 0));
		card.setOpaque(false);
		card.setBorder(new javax.swing.border.EmptyBorder(0, 4, 0, 4));
		card.add(UniqueGrid.slot(items, d.getItemId(), d.getName(), 0, d.getName()), BorderLayout.WEST);
		card.add(words, BorderLayout.CENTER);
		return card;
	}

	static String title(Session s, Character data)
	{
		String top = topItem(s, data);
		return top == null ? s.getLabel() : s.getLabel() + " · " + top;
	}

	/** The item gathered or made most in a skilling session, by count. */
	static String topItem(Session s, Character data)
	{
		return data == null ? null : topItem(s).map(id -> data.getItemNames().get(id)).orElse(null);
	}

	static Optional<Integer> topItem(Session s)
	{
		return s.getKind() != Kind.SKILLING ? Optional.empty()
			: s.getItems().entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey);
	}

	private static double progress(long xp, int lvl)
	{
		long from = Experience.getXpForLevel(lvl);
		long to = Experience.getXpForLevel(lvl + 1);
		return (xp - from) / (double) (to - from);
	}

	/** Progress to the next level and the time it will take at the current rate. */
	private static Ui.Bar level(long xp, Long perHour, Ui.Glow glow)
	{
		int lvl = Experience.getLevelForXp((int) Math.min(xp, Experience.MAX_SKILL_XP));
		if (lvl >= Experience.MAX_VIRT_LEVEL)
		{
			return new Ui.Bar(1, "Level " + lvl, glow);
		}
		long to = Experience.getXpForLevel(lvl + 1);
		long left = perHour == null || perHour <= 0 ? Long.MAX_VALUE : (to - xp) * 3_600_000L / perHour;
		// A few stray points in another skill would take months.
		String eta = left > FAR_MS ? "" : " · " + Ui.time(left);
		double progress = progress(xp, lvl);
		return new Ui.Bar(progress, "Level " + (lvl + 1) + " · " + (int) (100 * progress) + "%" + eta, glow);
	}

	static Optional<Skill> skill(String name)
	{
		for (Skill s : Skill.values())
		{
			if (s.getName().equals(name))
			{
				return Optional.of(s);
			}
		}
		return Optional.empty();
	}

	private static List<Session> todaySessions(Character data, LocalDate day)
	{
		return data.getSessions().stream()
			.filter(s -> Instant.ofEpochMilli(s.getStart()).atZone(ZoneId.systemDefault()).toLocalDate().equals(day))
			.collect(Collectors.toList());
	}

	/** Totals for today from saved sessions. */
	private static JComponent today(Character data, LocalDate day)
	{
		List<Session> list = todaySessions(data, day);
		Stack card = Stack.card();
		card.add(Ui.heading("Today"));
		if (list.isEmpty())
		{
			card.add(Ui.wrap("Kill something or train a skill to start a trip.", Art.small(), Art.MUTED).centred());
			return card;
		}
		long xp = list.stream().mapToLong(Session::totalXp).sum();
		long gp = list.stream().mapToLong(Session::getValue).sum();
		long time = list.stream().mapToLong(Session::elapsed).sum();
		card.add(Ui.tiles(Ui.tile("Played", Ui.time(time), list.size() == 1 ? "1 trip" : list.size() + " trips", Art.TEXT),
			Ui.tile("XP", Ui.num(xp), null, Art.GREEN), Ui.tile("Value", Ui.num(gp), null, Art.GOLD)));
		return card;
	}

	/** What a trip will look like, before there is one. */
	private static JComponent empty()
	{
		Stack page = Stack.column(Ui.GAP);
		page.add(new Ui.Bar(0, "Log in to start", Ui.Glow.PLAIN));
		page.add(Ui.label("Your trips show here", Art.small(), Art.MUTED).centred());
		page.add(Ui.tiles(Ui.tile("Kills", "-", null, Art.MUTED), Ui.tile("Loot", "-", null, Art.MUTED), Ui.tile("XP", "-", null, Art.MUTED)));
		for (String part : new String[]{"Uniques", "Loot"})
		{
			Stack card = Stack.card();
			card.add(Ui.heading(part));
			card.add(new Widgets.Slots(part.equals("Loot") ? 6 : 2));
			page.add(card);
		}
		return page;
	}

	/** More than a moment, and something came of it. */
	static boolean worthNaming(Session s)
	{
		return !s.empty() && s.duration() >= 60_000 && (s.getKind() == Kind.SKILLING || s.getKills() > 0 || s.getValue() > 0);
	}

	/** The last few trips that were more than a moment. */
	private JComponent recent(Character data)
	{
		Stack card = Stack.card();
		card.add(Ui.heading("Last trips"));
		List<Session> all = data.getSessions();
		int shown = 0;
		for (int i = all.size() - 1; i >= 0 && shown < trips; i--)
		{
			Session s = all.get(i);
			if (!worthNaming(s)) continue;
			shown++;
			Stack words = Stack.column(0);
			words.add(Ui.row(s.getLabel(), Ui.time(s.duration()), Art.TEXT));
			words.add(Ui.label((s.getKind() == Kind.SKILLING ? Ui.num(s.totalXp()) + " xp" : Ui.exact(s.getKills()) + (s.getKills() == 1 ? " kill" : " kills"))
				+ (s.getValue() > 0 ? " · " + Ui.gp(s.getValue()) : ""), Art.small(), Art.MUTED));
			JPanel line = new JPanel(new BorderLayout(6, 0));
			line.setOpaque(false);
			line.add(new Widgets.Badge(Place.of(s), skill(s.primarySkill()).map(k -> skillIcons.getSkillImage(k, false)).orElse(null)), BorderLayout.WEST);
			line.add(words, BorderLayout.CENTER);
			card.add(line);
		}
		if (shown == 0) card.add(Ui.wrap("Finished trips show here.", Art.small(), Art.MUTED).centred());
		return card;
	}

	static JComponent message(String title, String body)
	{
		Stack card = Stack.parchment();
		card.add(Ui.wrap(title, Art.bold(), Art.INK_TITLE).centred());
		card.add(Ui.wrap(body, Art.body(), Art.INK).centred());
		return card;
	}
}
