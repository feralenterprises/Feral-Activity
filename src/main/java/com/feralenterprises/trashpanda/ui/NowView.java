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
import java.awt.image.BufferedImage;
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
import net.runelite.client.util.ImageUtil;

/** What the player is doing right now, shown the way that suits the activity. */
@Slf4j
final class NowView
{
	/** A drop celebration stays this long; the trip total remains in the icon tooltip. */
	static final long CELEBRATE_MS = 90_000;
	private static final int MARK_OF_GRACE = 11849;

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
	private final Stack page = Stack.column(Ui.GAP);
	private final Set<String> open = new HashSet<>(Collections.singleton("uniques"));
	private JComponent hero;
	private Runnable redraw = () -> { };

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

	void onRedraw(Runnable r)
	{
		redraw = r;
	}

	/** The animated part of the page, repainted by the panel's timer. */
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
		if (rendered && !refreshFailed && renderedData == data && Objects.equals(renderedSession, s)
			&& renderedXp.equals(totalXp) && status.equals(renderedStatus) && Objects.equals(day, renderedDay)
			&& now < nextDropTransition)
		{
			return;
		}
		// Assemble the next frame off-screen. A failed optional card must not erase the active session.
		Stack next = Stack.column(Ui.GAP);
		JComponent nextHero = null;
		try
		{
			if (data == null)
			{
				next.add(asleep("Log in to wake the raccoon", "Each character keeps its own notes"));
			}
			else if (s == null)
			{
				next.add(asleep("The raccoon is napping", "Skill or fight to wake it up"));
				next.add(today(data, day));
			}
			else
			{
				Presentation p = Presentation.of(s);
				nextHero = hero(s, p, state, data, totalXp, now);
				next.add(nextHero);
				Drop latest = s.getDrops().isEmpty() ? null : s.getDrops().get(s.getDrops().size() - 1);
				if (latest != null && now - latest.getTime() < CELEBRATE_MS)
				{
					next.add(celebrate(s, latest));
				}
				next.add(figures(s, p));
				JComponent special = special(s, p, data, now);
				if (special != null)
				{
					next.add(special);
				}
				if (!s.getXp().isEmpty())
				{
					next.add(experience(s, totalXp));
				}
				if (!s.getItems().isEmpty())
				{
					Stack card = Stack.card();
					card.add(Ui.heading(p == Presentation.PRODUCTION ? "Made" : p == Presentation.GATHERING
						|| p == Presentation.AGILITY ? "Gathered" : "Loot"));
					card.add(ItemGrid.of(items, prices, s.getItems(), data.getItemNames(), 15));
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
			next.add(asleep("Activity details unavailable", "Retrying on the next update"));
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
			renderedDay = day;
			nextDropTransition = s == null ? Long.MAX_VALUE : s.getDrops().stream()
				.mapToLong(d -> d.getTime() + CELEBRATE_MS).filter(expiry -> expiry > now)
				.min().orElse(Long.MAX_VALUE);
		}
		page.revalidate();
		page.repaint();
	}

	// ---- hero ---------------------------------------------------------------------------------------------------

	private JComponent hero(Session s, Presentation p, State state, Character data, Map<String, Long> totalXp,
		long now)
	{
		Theme theme = Theme.of(s);
		String sub = Ui.time(s.elapsed()) + " · " + stateWords(state, now - s.getEnd());
		String top = p == Presentation.GATHERING || p == Presentation.PRODUCTION ? topItem(s, data) : null;
		if (top != null)
		{
			// The painted subtitle has one line: the product and the state; the clock is in "More".
			sub = top + " · " + stateWords(state, now - s.getEnd());
		}
		String metric;
		String caption;
		switch (p)
		{
			case BOSS:
			case COMBAT:
				boolean kills = s.getKills() > 0;
				metric = rate(kills ? s.getKills() : s.totalXp(), s);
				caption = kills ? "kills/h" : "xp/h";
				break;
			case SLAYER:
				metric = Ui.exact(s.getSlayerLeft());
				caption = "left on task";
				break;
			case AGILITY:
				metric = rate(s.getLaps(), s);
				caption = "laps/h";
				break;
			default:
				metric = rate(s.totalXp(), s);
				caption = "xp/h";
				break;
		}
		boolean live = state == State.ACTIVE || state == State.BANKING;
		if (p == Presentation.BOSS)
		{
			BufferedImage portrait = drops.find(s.getEncounter()).flatMap(e -> Art.portrait(e.getBoss())).orElse(null);
			return new Widgets.Hero(theme, s.getLabel(), sub, metric, caption, portrait, null, 0, "", live);
		}
		String skill = s.primarySkill();
		BufferedImage icon = skill(skill).map(sk -> skillIcons.getSkillImage(sk, false)).orElse(null);
		double ring = 0;
		String ringText = "";
		Long total = skill == null ? null : totalXp.get(skill);
		if (total != null)
		{
			int lvl = Experience.getLevelForXp((int) Math.min(total, Experience.MAX_SKILL_XP));
			ring = lvl >= Experience.MAX_VIRT_LEVEL ? 1 : progress(total, lvl);
			ringText = lvl >= Experience.MAX_VIRT_LEVEL ? lvl + " · max" : lvl + " → " + (lvl + 1) + " · "
				+ Math.round(ring * 100) + "%";
		}
		String name = p == Presentation.MINIGAME && !s.getCounts().isEmpty()
			? s.getCounts().keySet().iterator().next() : s.getLabel();
		return new Widgets.Hero(theme, name, sub, metric, caption, null, icon, ring, ringText, live);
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

	/** A headline rate over elapsed time (banking and travel included), or "…" while too early to tell. */
	private static String rate(double amount, Session s)
	{
		Long r = Ui.perHour(amount, s.elapsed());
		return r == null ? "…" : Ui.num(r);
	}

	// ---- figures ------------------------------------------------------------------------------------------------

	private static JComponent figures(Session s, Presentation p)
	{
		long t = s.elapsed();
		switch (p)
		{
			case BOSS:
				return Ui.tiles(
					Ui.tile("Kills", Ui.exact(s.getKills()), Ui.rate(s.getKills(), t), Art.RED),
					Ui.tile("Loot", Ui.num(s.getValue()), Ui.rate(s.getValue(), t), Art.GOLD),
					profitTile(s, t));
			case SLAYER:
				return Ui.tiles(
					Ui.tile("Task", Ui.exact(s.getSlayerLeft()) + " left", s.getSlayerStart() > 0
						? "of " + Ui.exact(s.getSlayerStart()) : null, Art.PURPLE),
					Ui.tile("Kills", Ui.exact(s.getKills()), Ui.rate(s.getKills(), t), Art.RED),
					Ui.tile("Loot", Ui.num(s.getValue()), Ui.rate(s.getValue(), t), Art.GOLD));
			case COMBAT:
				return Ui.tiles(
					Ui.tile("Kills", Ui.exact(s.getKills()), Ui.rate(s.getKills(), t), Art.RED),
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
						s.getTrips() > 0 ? s.getTrips() + " trips" : "no bank yet", Art.BLUE));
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
			return Ui.tile("Supplies", "–", "none seen", Art.MUTED);
		}
		long profit = s.getValue() - s.getCost();
		return Ui.tile("Profit", Ui.num(profit), Ui.rate(profit, t), profit >= 0 ? Art.GREEN : Art.RED);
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
				card.add(Ui.bar(done / (double) s.getSlayerStart(), Art.PURPLE, Ui.exact(done) + " of "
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
			content.add(Ui.row("Next kill, any notable drop", Ui.percent(o.getNextKill()), Art.TEXT));
			content.add(dryRow(o));
			JPanel grid = UniqueGrid.panel();
			for (BossOdds.Row r : o.getRows())
			{
				DropTable.Drop d = r.getDrop();
				UniqueCount count = UniqueCount.of(drops, data, b, r);
				long trip = s.getDrops().stream().filter(x -> x.getItemId() == d.getId())
					.mapToLong(x -> Math.max(1, x.getQuantity())).sum();
				StringBuilder tip = UniqueGrid.tooltip(r, count, o.getKc());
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
				return Ui.row("Dry streak (since tracking)", "≥ " + Ui.exact(o.getDry()), Art.MUTED);
			default:
				return Ui.row("Dry streak", "unknown", Art.MUTED);
		}
	}

	private JComponent experience(Session s, Map<String, Long> totalXp)
	{
		Stack card = Stack.card();
		card.add(Ui.heading("Experience"));
		Theme theme = Theme.of(s);
		List<Map.Entry<String, Long>> skills = s.getXp().entrySet().stream()
			.sorted(Map.Entry.<String, Long>comparingByValue().reversed())
			.collect(Collectors.toList());
		for (Map.Entry<String, Long> e : skills)
		{
			JLabel name = Ui.label(e.getKey(), Art.small(), Art.TEXT);
			skill(e.getKey()).ifPresent(sk -> name.setIcon(new ImageIcon(skillIcons.getSkillImage(sk, true))));
			card.add(Ui.row(name, Ui.label("+" + Ui.num(e.getValue()) + "  " + Ui.rate(e.getValue(), s.elapsed()),
				Art.small(), Art.GREEN)));
			Long total = totalXp.get(e.getKey());
			if (total != null)
			{
				card.add(level(total, Ui.perHour(e.getValue(), s.elapsed()), theme.getFace()));
			}
		}
		return card;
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
			body.add(Ui.row("Trips", s.getTrips() + " · ~" + Ui.time(t / s.getTrips()) + " each", Art.BLUE));
			if (s.getKills() > 0)
			{
				body.add(Ui.row("Kills per trip", String.format("%.1f", s.getKills() / (double) s.getTrips()),
					Art.RED));
			}
		}
		if (!s.getKillTimes().isEmpty())
		{
			int best = Collections.min(s.getKillTimes());
			body.add(Ui.row("Kill time", Ui.time((long) (Presentation.average(s.getKillTimes()) * 1000)) + " avg · "
				+ Ui.time(best * 1000L) + " best", Art.TEXT));
		}
		else if (s.getKills() > 1 && p == Presentation.BOSS)
		{
			body.add(Ui.row("Time per kill (with banking)", Ui.time(t / s.getKills()), Art.MUTED));
		}
		if (!s.getLapTimes().isEmpty())
		{
			body.add(Ui.row("Best lap", Ui.time(Collections.min(s.getLapTimes())), Art.TEXT));
		}
		if (open.contains("more") && (p == Presentation.BOSS || p == Presentation.COMBAT || p == Presentation.SLAYER)
			&& (!s.getUsed().isEmpty() || !s.getPotionDoses().isEmpty()))
		{
			body.add(Ui.row("Supplies used (est.)", Ui.gp(s.getCost()), Art.RED));
			if (!s.getPotionDoses().isEmpty())
			{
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
				body.add(ItemGrid.of(items, prices, nonPotions, data.getItemNames(), 10));
			}
			if (hasOldPotionCounts)
			{
				body.add(Ui.wrap("Earlier potion use has no dose count.", Art.small(), Art.MUTED, 150));
			}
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

	private static JComponent asleep(String title, String sub)
	{
		Stack card = Stack.card();
		card.add(new Widgets.Mascot(Art.MASCOT_SLEEP, 72, false, new String[]{title, sub},
			new Color[]{Art.TEXT, Art.MUTED}));
		return card;
	}

	/** A cheering raccoon for a new notable drop; after a while it folds into the session's list. */
	private static JComponent celebrate(Session s, Drop d)
	{
		Stack card = Stack.card();
		String more = s.getDrops().size() > 1 ? " · " + s.getDrops().size() + " this session" : "";
		card.add(new Widgets.Mascot(Art.MASCOT_CHEER, 66, true, new String[]{"Drop!", d.getName(),
			(d.getKc() > 0 ? "at KC " + Ui.exact(d.getKc()) : "") + more}, new Color[]{Art.GOLD, Art.GREEN, Art.MUTED}));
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
		if (s.getKind() != Kind.SKILLING || s.getItems().isEmpty() || data == null)
		{
			return null;
		}
		return s.getItems().entrySet().stream()
			.max(Map.Entry.comparingByValue())
			.map(e -> data.getItemNames().get(e.getKey()))
			.orElse(null);
	}

	private static double progress(long xp, int lvl)
	{
		long from = Experience.getXpForLevel(lvl);
		long to = Experience.getXpForLevel(lvl + 1);
		return (xp - from) / (double) (to - from);
	}

	/** Progress to the next level and the time it will take at the current rate. */
	private static JComponent level(long xp, Long perHour, Color color)
	{
		int lvl = Experience.getLevelForXp((int) Math.min(xp, Experience.MAX_SKILL_XP));
		if (lvl >= Experience.MAX_VIRT_LEVEL)
		{
			return Ui.bar(1, Art.GOLD, "Level " + lvl);
		}
		long to = Experience.getXpForLevel(lvl + 1);
		String eta = perHour == null || perHour <= 0 ? "" : " · " + Ui.time((to - xp) * 3_600_000L / perHour);
		return Ui.bar(progress(xp, lvl), color, lvl + " → " + (lvl + 1) + eta);
	}

	private static Optional<Skill> skill(String name)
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
			card.add(Ui.label("No sessions yet today.", Art.small(), Art.MUTED));
			return card;
		}
		long xp = list.stream().mapToLong(Session::totalXp).sum();
		long gp = list.stream().mapToLong(Session::getValue).sum();
		long time = list.stream().mapToLong(Session::elapsed).sum();
		card.add(Ui.tiles(Ui.tile("Played", Ui.time(time), list.size() == 1 ? "1 run" : list.size() + " runs", Art.TEXT),
			Ui.tile("XP", Ui.num(xp), null, Art.GREEN), Ui.tile("Value", Ui.num(gp), null, Art.GOLD)));
		return card;
	}

	static JComponent message(String title, String body)
	{
		Stack card = Stack.parchment();
		card.add(Ui.wrap(title, Art.bold(), Art.INK, 150));
		card.add(Ui.wrap(body, Art.small(), Art.INK_SOFT, 150));
		return card;
	}

	static JComponent picture(BufferedImage img, int maxHeight)
	{
		int h = Math.min(maxHeight, img.getHeight());
		int w = img.getWidth() * h / img.getHeight();
		JLabel l = new JLabel(new ImageIcon(ImageUtil.resizeImage(img, w, h)));
		l.setHorizontalAlignment(SwingConstants.CENTER);
		return l;
	}
}
