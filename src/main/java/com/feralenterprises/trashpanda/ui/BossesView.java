package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.odds.BossOdds;
import com.feralenterprises.trashpanda.odds.DropOdds;
import com.feralenterprises.trashpanda.odds.BossOdds.Evidence;
import com.feralenterprises.trashpanda.odds.UniqueCount;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.odds.DropTable.Encounter;
import com.feralenterprises.trashpanda.store.Records.Boss;
import com.feralenterprises.trashpanda.store.Records.Character;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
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
	private final JTextField search = new JTextField();

	private Character data;
	private String selected;
	/** Kill count to show odds for in the detail view; null for the player's own. */
	private Integer whatIf;
	private Runnable onArea = () -> { };

	BossesView(ItemManager items, DropTable table, TrashPandaPanel.Actions actions)
	{
		this.items = items;
		this.table = table;
		this.actions = actions;
		search.setFont(Art.small());
		search.setBackground(Art.INSET);
		search.setForeground(Art.TEXT);
		search.setCaretColor(Art.TEXT);
		search.setBorder(new EmptyBorder(4, 6, 4, 6));
		search.setToolTipText("Filter bosses by name");
		search.getDocument().addDocumentListener(new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				render();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				render();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				render();
			}
		});

	}

	/** Called after every render, so the panel can follow the boss being viewed. */
	void onArea(Runnable r)
	{
		onArea = r;
	}

	/** The boss page being viewed, as an area, or null on the list. */
	Theme area()
	{
		return selected == null ? null : table.find(selected).map(e -> Theme.of(e.getBoss())).orElse(null);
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
		render();
	}

	private void render()
	{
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
		selected = encounter;
		whatIf = null;
		render();
	}

	// ---- list ---------------------------------------------------------------------------------------------------

	private void list()
	{
		Stack sync = Stack.card();
		sync.add(Ui.button("Sync collection log", actions::syncLog));
		sync.add(Ui.button("Import Loot Tracker", actions::importLoot));
		sync.add(Ui.wrap(data.getBulkLogRead() > 0 ? "Last synced " + DATE.format(Instant.ofEpochMilli(data.getBulkLogRead())
			.atZone(ZoneId.systemDefault())) : "Open your in-game collection log, then sync all item counts at once.",
			Art.small(), Art.MUTED, 150));
		page.add(sync);
		page.add(search);

		String filter = DropTable.key(search.getText());
		Comparator<Encounter> order = Comparator.comparingLong(e -> -record(e).getLastKill());
		List<Encounter> shown = table.getEncounters().stream()
			.filter(e -> filter.isEmpty() || DropTable.key(e.getEncounter()).contains(filter)
				|| DropTable.key(e.getBoss()).contains(filter))
			.sorted(order.thenComparing(Encounter::getEncounter))
			.collect(Collectors.toList());
		if (shown.isEmpty())
		{
			page.add(NowView.message("No match.", "Try another name."));
		}
		for (Encounter e : shown)
		{
			page.add(listRow(e));
		}
	}

	private JComponent listRow(Encounter e)
	{
		Boss b = record(e);
		boolean fought = b.kc() > 0;
		double rate = DropOdds.perKillAny(e.getDrops());
		String line = fought ? "KC " + Ui.exact(b.kc()) : "KC not recorded";
		Widgets.BossCard card = new Widgets.BossCard(Theme.of(e.getBoss()), e.getEncounter(), line,
			Art.portrait(e.getBoss()).orElse(null));
		card.setToolTipText(e.getEncounter() + " · " + Ui.percent(rate) + " chance of any listed unique per kill");
		Ui.clickable(card, () -> open(e.getEncounter()));
		return card;
	}

	// ---- detail -------------------------------------------------------------------------------------------------

	private void detail(Encounter e)
	{
		Boss own = record(e);
		int kc = whatIf != null ? whatIf : Math.max(0, own.kc());
		BossOdds o = BossOdds.of(e, own, kc, e.getDrops().stream().anyMatch(d -> table.shared(d.getId())));

		JButton back = Ui.button("◀ All bosses", () ->
		{
			selected = null;
			whatIf = null;
			render();
		});
		JPanel top = new JPanel(new BorderLayout());
		top.setOpaque(false);
		top.add(back, BorderLayout.WEST);
		page.add(top);

		Theme theme = Theme.of(e.getBoss());
		String kcSource = own.getGameKc() >= 0 ? "Lifetime KC, from the game"
			: own.logImported() ? "Lifetime KC, from the log"
			: own.getTrackedKills() > 0 ? "Kills the plugin has seen" : "Not fought yet";
		page.add(new Widgets.BossBanner(theme, e.getEncounter(), own.kc() > 0 ? Ui.exact(own.kc()) : "–", kcSource,
			Art.portrait(e.getBoss()).orElse(null)));
		page.add(evidence(o, own));
		page.add(odds(o, kc));
		page.add(dropRows(e, o, own, kc));
		page.add(notes(e));
	}

	/** How much is known about this boss, its collection log progress, and the "what if" kill count. */
	private JComponent evidence(BossOdds o, Boss own)
	{
		Stack card = Stack.card();
		Color c = o.getEvidence() == Evidence.VERIFIED ? Art.GREEN : o.getEvidence() == Evidence.PARTIAL ? Art.GOLD
			: Art.MUTED;
		String chip = o.getEvidence() == Evidence.VERIFIED ? "Verified" : o.getEvidence() == Evidence.PARTIAL
			? "Partial" : "Unknown";
		card.add(Ui.row(Ui.heading("History"), Ui.chip(chip, c)));
		card.add(Ui.wrap(evidenceText(o, own), Art.small(), Art.MUTED, 150));
		if (own.getLogListed() > 0)
		{
			card.add(Ui.bar(own.getLogObtained() / (double) own.getLogListed(), Art.GOLD, "Collection log "
				+ own.getLogObtained() + " / " + own.getLogListed()));
		}
		card.add(Ui.tiles(
			Ui.tile("Seen kills", Ui.exact(own.getTrackedKills()), "by the plugin", Art.TEXT),
			Ui.tile("Loot seen", Ui.num(own.getLootValue()), "gp", Art.GOLD)));
		card.add(whatIfRow(own));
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
				return "Feral Activity saw " + Ui.exact(o.getWindow()) + " kills. Open this boss's collection log page to import older drops.";
			default:
				return "No kills seen yet. Odds below are the boss's own rates.";
		}
	}

	private JComponent whatIfRow(Boss own)
	{
		int start = whatIf != null ? whatIf : Math.max(0, own.kc());
		JSpinner kc = new JSpinner(new SpinnerNumberModel(start, 0, 1_000_000, 50));
		kc.setFont(Art.small());
		kc.setToolTipText("See the chances at any kill count");
		kc.addChangeListener(ev ->
		{
			int v = (Integer) kc.getValue();
			whatIf = v == Math.max(0, own.kc()) ? null : v;
			SwingUtilities.invokeLater(this::render);
		});
		JLabel caption = Ui.label(whatIf == null ? "Chances at KC" : "What if KC", Art.small(),
			whatIf == null ? Art.MUTED : Art.GOLD);
		return Ui.row(caption, kc);
	}

	/**
	 * The odds, each labelled for what it is: a chance on the next kill, a cumulative chance by a kill count, an
	 * observed streak. None is drawn as progress.
	 */
	private JComponent odds(BossOdds o, int kc)
	{
		Stack card = Stack.card();
		card.add(Ui.heading("Notable drops"));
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
			StringBuilder tip = UniqueGrid.tooltip(r, count, kc);
			own.getDrops().stream().filter(x -> x.getItemId() == d.getId()).forEach(x -> tip.append("<br>Received ")
				.append(x.isManual() ? "before tracking (added by hand)" : "at KC " + Ui.exact(x.getKc()) + ", "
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
				JPopupMenu menu = new JPopupMenu();
				if (!own.logImported())
				{
					JMenuItem add = new JMenuItem("I got one before tracking");
					add.addActionListener(a -> actions.mark(e.getEncounter(), d.getId(), true));
					menu.add(add);
					if (own.manual(d.getId()) > 0)
					{
						JMenuItem remove = new JMenuItem("Remove one added by hand");
						remove.addActionListener(a -> actions.mark(e.getEncounter(), d.getId(), false));
						menu.add(remove);
					}
				}
				menu.show(ev.getComponent(), ev.getX(), ev.getY());
			}
		};
	}

	private JComponent notes(Encounter e)
	{
		Stack card = Stack.parchment();
		card.add(Ui.label("About these odds", Art.bold(), Art.INK));
		if (e.getNote() != null)
		{
			card.add(Ui.wrap(e.getNote(), Art.small(), Art.INK, 150));
		}
		for (String n : e.getNotModelled())
		{
			card.add(Ui.wrap("Not counted: " + n, Art.small(), Art.INK_SOFT, 150));
		}
		for (String g : e.getGaps())
		{
			card.add(Ui.wrap("Missing: " + g, Art.small(), Art.INK_SOFT, 150));
		}
		card.add(Ui.wrap("Each kill is a fresh roll: a long dry streak does not make the next drop more likely.",
			Art.small(), Art.INK_SOFT, 150));
		card.add(Ui.wrap("Rates from the OSRS Wiki, read " + e.getReadDate() + ".", Art.small(), Art.INK_SOFT, 150));
		JPanel links = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		links.setOpaque(false);
		links.add(Ui.button("Open Wiki page", () -> LinkBrowser.browse(e.getWiki())));
		card.add(links);
		return card;
	}
}
