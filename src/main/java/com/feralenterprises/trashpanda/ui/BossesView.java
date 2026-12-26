package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.odds.BossOdds;
import com.feralenterprises.trashpanda.odds.TeamOdds;
import com.feralenterprises.trashpanda.odds.DropOdds;
import com.feralenterprises.trashpanda.odds.UniqueCount;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.odds.DropTable.Encounter;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import java.util.function.IntToLongFunction;
import java.util.stream.Collectors;
import javax.swing.*;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.LinkBrowser;

/** Kill counts, drops received and the odds behind them, boss by boss, labelled by how much is known. */
final class BossesView
{
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy");

	private final ItemManager items;
	private final DropTable table;
	private final TrashPandaPanel.Actions actions;
	private final Stack page = Stack.column(Ui.GAP);
	private final Tiles results = new Tiles();
	private final Controls.Field find = new Controls.Field(Kit.KIT, "Name or nickname", "", t -> filter());
	private final JTextField search = find.input;
	/** Where the page is shown, so it can be moved. */
	private Scroller scroll;
	private List<Encounter> matches = List.of();
	private int cursor = -1;
	private int listPosition;
	private JLabel syncNote;
	/** The ones at the top of the list, with a kill on record. */
	private int lead;

	private Character data;
	private String selected;
	/** Kill count to show odds for in the detail view; null for the player's own. */
	private Integer whatIf;
	private Runnable onArea = () -> { };
	private final IntToLongFunction prices;
	/** The whole of a boss's loot is showing, not just the best. */
	private boolean everything;

	BossesView(ItemManager items, DropTable table, TrashPandaPanel.Actions actions)
	{
		this(items, table, id -> -1, actions);
	}

	BossesView(ItemManager items, DropTable table, IntToLongFunction prices, TrashPandaPanel.Actions actions)
	{
		this.prices = prices;
		this.items = items;
		this.table = table;
		this.actions = actions;
		Ui.borrows(search);
		search.addActionListener(e ->
		{
			if (!matches.isEmpty()) open(matches.get(Math.max(cursor, 0)).getEncounter());
		});
		bind("UP", () -> highlight(Math.max(0, cursor - 1)));
		bind("DOWN", () -> highlight(Math.min(cursor + 1, matches.size() - 1)));
		bind("ESCAPE", () -> search.setText(""));
		search.setToolTipText("Search by name, initials or nickname. Arrows select, Enter opens, Esc clears.");
	}

	void scroll(Scroller s)
	{
		scroll = s;
	}

	private void bind(String key, Runnable action)
	{
		search.getInputMap().put(KeyStroke.getKeyStroke(key), key);
		search.getActionMap().put(key, new AbstractAction()
		{
			@Override public void actionPerformed(java.awt.event.ActionEvent e) { action.run(); }
		});
	}

	void clear()
	{
		data = null;
		selected = null;
		whatIf = null;
		listPosition = 0;
		search.setText("");
		results.fill();
		matches = List.of();
		page.reset();
	}

	private void highlight(int index)
	{
		if (matches.isEmpty()) return;
		cursor = index;
		if (scroll != null) scroll.reveal(results.tiles.get(cursor));
		results.repaint();
	}

	void prepare(String encounter)
	{
		selected = encounter;
		listPosition = 0;
		whatIf = null;
	}

	/** Called after every render, so the panel can follow the boss being viewed. */
	void onArea(Runnable r)
	{
		onArea = r;
	}

	String selected()
	{
		return selected;
	}

	/** Opens a boss's page (used by tests and links). */
	void select(String encounter)
	{
		open(encounter);
	}

	JComponent component()
	{
		return page;
	}

	void show(Character data)
	{
		this.data = data;
		if (data != null && selected == null && find.getParent() == page)
		{
			// A fresh character snapshot can arrive during a search.
			filter();
			syncNote.setText(syncText());
			onArea.run();
			return;
		}
		render();
	}

	private void render()
	{
		Ui.giveBack(page);
		page.reset();
		if (data == null)
		{
			page.add(NowView.message("Log in to see your boss log.", "Kill counts and drops are kept per character."));
		}
		else if (selected != null)
		{
			table.find(selected).ifPresent(this::detail);
		}
		else
		{
			list();
		}
		page.revalidate();
		page.repaint();
		onArea.run();
	}

	private Boss record(Encounter e)
	{
		Boss b = data.getBosses().get(e.getEncounter());
		if (b == null)
		{
			b = new Boss();
			b.setEncounter(e.getEncounter());
		}
		return b;
	}

	private void open(String encounter)
	{
		if (encounter != null && selected == null) listPosition = scroll == null ? 0 : scroll.offset();
		selected = encounter;
		whatIf = null;
		everything = false;
		render();
		int y = encounter == null ? listPosition : 0;
		if (scroll != null)
		{
			scroll.validate();
			scroll.jump(y);
		}
	}

	// ---- list ---------------------------------------------------------------------------------------------------

	private String syncText()
	{
		return data.getBulkLogRead() > 0 ? "Log synced " + DATE.format(Instant.ofEpochMilli(data.getBulkLogRead())
			.atZone(ZoneId.systemDefault())) : "Open your collection log in game, then sync it";
	}

	private void list()
	{
		page.add(Ui.heading("Boss log"));
		page.add(find);
		JButton log = Ui.button("Sync log", actions::syncLog), loot = Ui.button("Import loot", actions::importLoot);
		log.setToolTipText("Reads the item counts from your open collection log");
		loot.setToolTipText("Reads the kills and loot that RuneLite's Loot Tracker has saved");
		page.add(Ui.tiles(log, loot));
		syncNote = Ui.label(syncText(), Art.small(), Art.MUTED).centred();
		page.add(syncNote);
		page.add(results);
		filter();
	}

	private static int rank(Encounter e, String query)
	{
		String name = e.getEncounter();
		int rank = EncounterSearch.rank(name, EncounterSearch.searchKey(name), query);
		return rank == 2 && (DropTable.key(name).contains(DropTable.key(query))
			|| DropTable.key(e.getBoss()).contains(DropTable.key(query))) ? 1 : rank;
	}

	// Leave the field attached while typing, including when there are no hits.
	private void filter()
	{
		if (selected != null || data == null) return;
		cursor = -1;
		String query = EncounterSearch.searchKey(search.getText()).replace(" ", "");
		Comparator<Encounter> order = Comparator.comparingInt(e -> rank(e, query));
		matches = table.getEncounters().stream()
			.filter(e -> rank(e, query) < 2)
			.sorted(order.thenComparingLong(e -> -record(e).getLastKill()).thenComparing(Encounter::getEncounter))
			.collect(Collectors.toList());
		int killed = query.isEmpty() ? (int) matches.stream().filter(e -> record(e).getLastKill() > 0).count() : 0;
		// Whole rows, and no more than two, or the last few would leave a hole and everything would be recent.
		lead = killed < COLUMNS ? killed : Math.min(2 * COLUMNS, killed - killed % COLUMNS);
		if (lead > 0) matches.subList(lead, matches.size()).sort(Comparator.comparing(Encounter::getEncounter));
		results.fill();
		if (!query.isEmpty() && !matches.isEmpty()) highlight(0);
		results.revalidate();
		results.repaint();
	}

	private static final int COLUMNS = 3, TILE = 80, PICTURE = 50, LABEL = 16;

	/** What players call it, where the full name is too long for a tile. */
	static String brief(String name)
	{
		switch (name)
		{
			case "Thermonuclear smoke devil": return "Smoke devil";
			case "Crazy archaeologist": return "Crazy arch.";
			case "Deranged archaeologist": return "Deranged arch.";
			case "Grotesque Guardians": return "Grotesque Guard.";
			default: return name;
		}
	}

	private static int rows(int tiles)
	{
		return (tiles + COLUMNS - 1) / COLUMNS;
	}

	/** The bosses three to a row, those with a kill first, as in Feral Gear. */
	private final class Tiles extends Part implements Stack.Tall
	{
		private final List<Tile> tiles = new ArrayList<>();
		private final Map<String, Tile> made = new HashMap<>();

		void fill()
		{
			removeAll();
			tiles.clear();
			for (Encounter e : matches)
			{
				Tile t = made.computeIfAbsent(e.getEncounter(), k -> new Tile(e));
				t.kc = data == null ? 0 : record(e).kc();
				tiles.add(t);
				add(t);
			}
		}

		private boolean split()
		{
			return lead > 0 && lead < tiles.size();
		}

		@Override public int heightFor(int width)
		{
			return tiles.isEmpty() ? 90 : !split() ? rows(tiles.size()) * TILE
				: 2 * LABEL + (rows(lead) + rows(tiles.size() - lead)) * TILE;
		}

		@Override public Dimension getPreferredSize()
		{
			return new Dimension(180, heightFor(180));
		}

		@Override public void doLayout()
		{
			int w = getWidth();
			for (int i = 0; i < tiles.size(); i++)
			{
				boolean first = split() && i < lead;
				int k = split() && !first ? i - lead : i, c = k % COLUMNS, left = w * c / COLUMNS, right = w * (c + 1) / COLUMNS;
				int top = !split() ? 0 : first ? LABEL : 2 * LABEL + rows(lead) * TILE;
				tiles.get(i).setBounds(left, top + k / COLUMNS * TILE, right - left, TILE);
			}
		}

		@Override protected void paintComponent(Graphics graphics)
		{
			Graphics2D g = Kit.brush(graphics);
			if (tiles.isEmpty())
			{
				Type.centre(g, Type.PLAIN, "No boss by that name", getWidth() / 2, 40, Kit.ORANGE);
				Type.centre(g, Type.SMALL, "Try initials, or part of the name", getWidth() / 2, 56, Kit.SOFT);
			}
			else if (split())
			{
				Type.centre(g, Type.SMALL, "Recent", getWidth() / 2, Type.middle(Type.SMALL, 0, LABEL), Kit.SOFT);
				Type.centre(g, Type.SMALL, "All the others", getWidth() / 2, Type.middle(Type.SMALL, LABEL + rows(lead) * TILE, LABEL), Kit.SOFT);
			}
			g.dispose();
		}
	}

	private final class Tile extends Tap
	{
		private final Place place;
		private final List<String> lines;
		private int kc;

		Tile(Encounter e)
		{
			super(Kit.KIT, e.getEncounter(), () -> open(e.getEncounter()));
			place = Place.of(e.getEncounter());
			hint(e.getEncounter() + " · " + (e.variableOdds() ? "Drop rates vary with " + e.variesWith()
				: Ui.percent(DropOdds.perKillAny(e.direct())) + " chance of any listed unique per kill"));
			setFocusable(false);
			List<String> wrapped = Type.wrap(Type.SMALL, brief(e.getEncounter()), 62);
			lines = wrapped.size() <= 2 ? wrapped
				: List.of(wrapped.get(0), Type.fit(Type.SMALL, String.join(" ", wrapped.subList(1, wrapped.size())), 62));
		}

		@Override void draw(Graphics2D g, int w, int h)
		{
			boolean aimed = cursor >= 0 && matches.get(cursor).getEncounter().equals(getText());
			if (aimed || hot()) ui.lit(g, look -> ui.art.button(g, 0, 0, w, h, false, hot(), look));
			BufferedImage art = place.picture > 0 ? ui.art.icon(place.picture) : null;
			if (art != null) Kit.centre(g, art, 0, 1, w, PICTURE);
			else place.badge(g, (w - PICTURE) / 2, 1, PICTURE);
			// The kill count sits where the game puts how many you have.
			if (kc > 0) Type.draw(g, Type.SMALL, Ui.exact(kc), 3, 12, Kit.YELLOW);
			int y = Type.middle(Type.SMALL, lines.size() == 1 ? 57 : 51, 13);
			for (String line : lines)
			{
				Type.centre(g, Type.SMALL, line, w / 2, y, aimed || hot() ? Kit.WHITE : Kit.ORANGE);
				y += 11;
			}
		}
	}

	// ---- detail -------------------------------------------------------------------------------------------------

	private void detail(Encounter e)
	{
		Boss own = record(e);
		int kc = whatIf != null ? whatIf : Math.max(0, own.kc());
		BossOdds o = BossOdds.of(e, own, kc, e.getDrops().stream().anyMatch(d -> table.shared(d.getId())));

		String kcSource = own.kc() > 0 && own.kc() == own.getGameKc() ? "From the game"
			: own.kc() > 0 && own.kc() == own.getLogKc() ? "From your collection log"
			: own.kc() > Math.max(own.getLogKc(), own.getGameKc())
				&& Math.max(own.getLogKc(), own.getGameKc()) >= 0 ? "Includes tracked kills"
			: own.kcFromPast() ? "From your Loot Tracker"
			: own.getTrackedKills() > 0 ? "Lifetime KC unknown" : "No kills recorded";
		boolean seenOnly = own.getTrackedKills() > 0 && Math.max(own.getLogKc(), own.getGameKc()) < 0 && !own.kcFromPast();
		JButton back = Ui.button("All bosses", () -> open(null));
		page.add(back);
		page.add(new Widgets.Rate(seenOnly ? "Tracked kills" : "Lifetime KC", own.kc() > 0 ? Ui.exact(own.kc()) : "0", null, kcSource, Art.MUTED));
		page.add(dropRows(e, o, own, kc));
		allLoot(own);
		page.add(odds(o, own, kc));
		page.add(evidence(o, own));
		page.add(notes(e));
	}

	/** How much is known about this boss, its collection log progress, and the "what if" kill count. */
	private JComponent evidence(BossOdds o, Boss own)
	{
		Stack card = Stack.card();
		card.add(Ui.heading("Your record"));
		switch (o.getEvidence())
		{
			case VERIFIED: card.add(Ui.row("Drop history", "Verified", Art.GREEN)); break;
			case PARTIAL: card.add(Ui.row("Drop history", "Partial", Kit.AMBER)); break;
			default: card.add(Ui.row("Drop history", "Unknown", Art.MUTED));
		}
		card.add(Ui.wrap(evidenceText(o, own), Art.small(), Art.MUTED));
		if (own.getLogListed() > 0)
		{
			card.add(Ui.bar(own.getLogObtained() / (double) own.getLogListed(), "Collection log "
				+ own.getLogObtained() + " / " + own.getLogListed()));
		}
		card.add(Ui.tiles(
			Ui.tile("Seen kills", Ui.exact(own.getTrackedKills()), "by the plugin", Art.TEXT),
			Ui.tile("Loot seen", Ui.num(own.getLootValue()), "gp", Art.GOLD)));
		return card;
	}

	private static String evidenceText(BossOdds o, Boss own)
	{
		switch (o.getEvidence())
		{
			case VERIFIED:
				return "Collection log imported " + DATE.format(Instant.ofEpochMilli(own.getLogRead())
					.atZone(ZoneId.systemDefault())) + ". Shared items show your account total separately from drops seen here.";
			case PARTIAL:
				if (own.kcFromPast())
					return "Kills and loot from RuneLite's Loot Tracker, plus what Feral Activity has seen since.";
				return "Feral Activity saw " + Ui.exact(o.getWindow()) + " kills. Open this boss's collection log page to import older drops.";
			default:
				return "No kills seen yet. Odds below are the boss's own rates.";
		}
	}

	/** Any kill count to work the odds out for. */
	private JComponent whatIfRow(Boss own)
	{
		int start = whatIf != null ? whatIf : Math.max(0, own.kc());
		JTextField field = new JTextField(String.valueOf(start))
		{
			@Override protected void paintComponent(Graphics graphics)
			{
				Graphics2D g = Kit.brush(graphics);
				Widgets.sunk(g, getWidth(), getHeight());
				Type.centre(g, Type.PLAIN, getText() + (isFocusOwner() ? "*" : ""), getWidth() / 2, Type.middle(Type.PLAIN, 0, getHeight()), Kit.YELLOW);
				g.dispose();
			}

			@Override public JToolTip createToolTip()
			{
				return new Tip(this);
			}
		};
		field.setOpaque(false);
		field.setBorder(null);
		field.setPreferredSize(new Dimension(62, 24));
		field.getCaret().setVisible(false);
		field.getCaret().setBlinkRate(0);
		field.setToolTipText("Type a kill count and press Enter");
		field.getAccessibleContext().setAccessibleName("Kill count to work the odds out for");
		((javax.swing.text.AbstractDocument) field.getDocument()).setDocumentFilter(new javax.swing.text.DocumentFilter()
		{
			@Override public void replace(FilterBypass by, int at, int length, String text, javax.swing.text.AttributeSet a)
				throws javax.swing.text.BadLocationException
			{
				String digits = text == null ? "" : text.replaceAll("[^0-9]", "");
				if (by.getDocument().getLength() - length + digits.length() <= 7) super.replace(by, at, length, digits, a);
			}

			@Override public void insertString(FilterBypass by, int at, String text, javax.swing.text.AttributeSet a)
				throws javax.swing.text.BadLocationException
			{
				replace(by, at, 0, text, a);
			}
		});
		Ui.borrows(field);
		field.addActionListener(ev -> suppose(own, field.getText().isEmpty() ? Math.max(0, own.kc()) : Integer.parseInt(field.getText())));
		JButton less = Ui.button("-", () -> suppose(own, Math.max(0, start - 50)));
		JButton more = Ui.button("+", () -> suppose(own, start + 50));
		less.setPreferredSize(new Dimension(24, 24));
		more.setPreferredSize(new Dimension(24, 24));
		less.setToolTipText("50 fewer");
		more.setToolTipText("50 more");
		JPanel step = new JPanel(new BorderLayout(2, 0));
		step.setOpaque(false);
		step.add(less, BorderLayout.WEST);
		step.add(field, BorderLayout.CENTER);
		step.add(more, BorderLayout.EAST);
		return Ui.row(Ui.label(whatIf == null ? "At your KC" : "What if", Art.small(), Art.LABEL), step);
	}

	private void suppose(Boss own, int kc)
	{
		whatIf = kc == Math.max(0, own.kc()) ? null : kc;
		SwingUtilities.invokeLater(() ->
		{
			if (data != null && selected != null) render();
		});
	}

	/**
	 * The odds, each labelled for what it is: a chance on the next kill, a cumulative chance by a kill count, an
	 * observed streak. None is drawn as progress.
	 */
	private JComponent odds(BossOdds o, Boss own, int kc)
	{
		Stack card = Stack.card();
		card.add(Ui.heading("Odds"));
		if (o.getEncounter().variableOdds())
		{
			String name = o.getEncounter().getEncounter();
			if (TeamOdds.supported(name))
			{
				TeamView.summary(card, name, own, true);
				return card;
			}
			String message = "Your chance depends on " + o.getEncounter().variesWith() + ". Hover a drop for its base rate.";
			card.add(Ui.wrap(message, Art.small(), Art.MUTED));
			return card;
		}
		card.add(whatIfRow(own));
		card.add(Ui.row("Next kill: any of them", Ui.percent(o.getNextKill()), Art.TEXT));
		card.add(Ui.row("Have one by KC " + Ui.exact(kc), Ui.percent(o.getByKc()), Art.TEXT));
		card.add(Ui.row("Half / most players by", Ui.kc(o.getKcFor50()) + " / " + Ui.kc(o.getKcFor90()), Art.MUTED));
		card.add(NowView.dryRow(o));
		if (o.getCompletion() >= 0)
		{
			card.add(Ui.row("Whole table by KC " + Ui.exact(kc), Ui.percent(o.getCompletion()), Art.MUTED));
		}
		return card;
	}

	private JComponent dropRows(Encounter e, BossOdds o, Boss own, int kc)
	{
		Stack card = Stack.card();
		card.add(Ui.heading("Drops"));
		JPanel grid = UniqueGrid.panel();
		for (BossOdds.Row r : o.getRows())
		{
			DropTable.Drop d = r.getDrop();
			UniqueCount count = UniqueCount.of(table, data, own, r);
			StringBuilder tip = UniqueGrid.tooltip(e, r, count, kc);
			TeamView.add(tip, e.getEncounter(), own, d);
			own.getDrops().stream().filter(x -> x.getItemId() == d.getId()).forEach(x -> tip.append("<br>Received ")
				.append(x.isManual() ? "before tracking (added by hand)" : (x.getKc() > 0 ? "at KC " + Ui.exact(x.getKc()) : "KC unknown") + ", "
					+ DATE.format(Instant.ofEpochMilli(x.getTime()).atZone(ZoneId.systemDefault()))));
			if (!own.logImported())
			{
				tip.append("<br><i>Right-click to record an earlier drop</i>");
			}
			JComponent tile = UniqueGrid.slot(items, d.getId(), d.getName(), count.getAccountOrBoss(),
				tip.append("</html>").toString());
			if (!own.logImported())
			{
				tile.addMouseListener(menu(e, d, own));
			}
			grid.add(tile);
		}
		UniqueGrid.finish(grid);
		card.add(grid);
		return card;
	}

	private static final int LOOT = 15;

	/** Everything the Loot Tracker has for this boss, the best of it first. */
	private void allLoot(Boss own)
	{
		Map<Integer, Long> all = own.pastItems();
		if (all.isEmpty()) return;
		long worth = 0;
		for (Map.Entry<Integer, Long> i : all.entrySet()) worth += Math.max(0, prices.applyAsLong(i.getKey())) * i.getValue();
		Stack card = Stack.card();
		card.add(Ui.heading("All loot"));
		card.add(Ui.row(Ui.exact(own.pastKills()) + " kills", Ui.gp(worth), Art.GOLD));
		card.add(ItemGrid.of(items, prices, all, data.getItemNames(), everything ? all.size() : LOOT));
		if (all.size() > LOOT)
		{
			card.add(Ui.button(everything ? "Show less" : "Show all " + all.size(), () ->
			{
				everything = !everything;
				SwingUtilities.invokeLater(() ->
				{
					if (data != null && selected != null) render();
				});
			}));
		}
		page.add(card);
	}

	private MouseAdapter menu(Encounter e, DropTable.Drop d, Boss own)
	{
		return new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent ev)
			{
				popup(ev);
			}

			@Override
			public void mouseReleased(MouseEvent ev)
			{
				popup(ev);
			}

			private void popup(MouseEvent ev)
			{
				if (!ev.isPopupTrigger())
				{
					return;
				}
				Choices menu = new Choices();
				menu.with("Add one from before tracking", "", () -> actions.mark(e.getEncounter(), d.getId(), true));
				if (own.manual(d.getId()) > 0)
				{
					menu.with("Remove one added by hand", "", () -> actions.mark(e.getEncounter(), d.getId(), false));
				}
				menu.show(ev.getComponent(), ev.getX(), ev.getY());
			}
		};
	}

	private JComponent notes(Encounter e)
	{
		Stack card = Stack.parchment();
		card.add(Ui.wrap("About these odds", Art.bold(), Art.INK_TITLE).centred());
		if (e.getNote() != null)
		{
			card.add(Ui.wrap(e.getNote(), Art.small(), Art.INK));
		}
		for (String n : e.getNotModelled())
		{
			card.add(Ui.wrap("Not counted: " + n, Art.small(), Art.INK));
		}
		for (String g : e.getGaps())
		{
			card.add(Ui.wrap("Missing: " + g, Art.small(), Art.INK));
		}
		card.add(Ui.wrap("Each kill is a fresh roll: a long dry streak does not make the next drop more likely.",
			Art.small(), Art.INK));
		card.add(Ui.wrap("Rates from the OSRS Wiki, read " + e.getReadDate() + ".", Art.small(), Art.INK));
		page.add(card);
		return Ui.button("Open the Wiki page", () -> LinkBrowser.browse(e.getWiki()));
	}
}
