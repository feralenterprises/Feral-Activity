package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.odds.BossOdds;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.odds.UniqueCount;
import java.awt.*;
import javax.swing.*;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.AsyncBufferedImage;

final class UniqueGrid
{
	private static final int COLUMNS = 5;
	private static final int SIZE = 36;

	private UniqueGrid()
	{
	}

	static JPanel panel()
	{
		JPanel grid = new JPanel(new GridLayout(0, COLUMNS, 0, 2));
		grid.setOpaque(false);
		return grid;
	}

	static void finish(JPanel grid)
	{
		while (grid.getComponentCount() % COLUMNS != 0)
		{
			grid.add(Box.createRigidArea(new Dimension(SIZE, SIZE)));
		}
	}

	static JComponent slot(ItemManager items, int id, String name, long quantity, String tip)
	{
		JLabel tile = new JLabel()
		{
			@Override public JToolTip createToolTip()
			{
				return new Tip(this);
			}

			@Override
			protected void paintComponent(Graphics g)
			{
				Graphics2D g2 = Kit.brush(g);
				int size = Math.min(SIZE, Math.min(getWidth(), getHeight()));
				int x = (getWidth() - size) / 2;
				int y = (getHeight() - size) / 2;
				boolean hot = Boolean.TRUE.equals(getClientProperty("hot"));
				Kit.KIT.lit(g2, look -> Kit.KIT.art.button(g2, x, y, size, size, false, hot, look));
				Icon sprite = getIcon();
				if (sprite != null)
				{
					Graphics2D item = (Graphics2D) g2.create();
					item.translate(x + size / 2, y + size / 2);
					double scale = Math.min(1, size / (double) Math.max(sprite.getIconWidth(), sprite.getIconHeight()));
					if (scale < 1) item.scale(scale, scale);
					sprite.paintIcon(this, item, -sprite.getIconWidth() / 2, -sprite.getIconHeight() / 2);
					item.dispose();
				}
				else
				{
					Type.centre(g2, Type.SMALL, "?", x + size / 2, Type.middle(Type.SMALL, y, size), Art.MUTED);
				}
				if (quantity > 0)
				{
					Type.draw(g2, Type.SMALL, quantity > 999 ? "999+" : String.valueOf(quantity), x + 3, y + 12, Art.GOLD);
				}
				if (hasFocus())
				{
					Kit.ring(g2, x + 2, y + 2, size - 4, size - 4);
				}
				g2.dispose();
			}
		};
		tile.setPreferredSize(new Dimension(SIZE, SIZE));
		if (id > 0) Ui.clickable(tile, () -> Wiki.open(id, name));
		tile.setToolTipText(tip);
		tile.getAccessibleContext().setAccessibleName(name);
		tile.getAccessibleContext().setAccessibleDescription(tip.replaceAll("<br>", ". ").replaceAll("<[^>]+>", ""));
		AsyncBufferedImage sprite = items == null || id <= 0 ? null : items.getImage(id);
		if (sprite != null)
		{
			sprite.addTo(tile);
		}
		return tile;
	}

	static StringBuilder tooltip(DropTable.Encounter encounter, BossOdds.Row row, UniqueCount count, int kc)
	{
		DropTable.Drop item = row.getDrop();
		StringBuilder tip = new StringBuilder("<html><b>").append(html(item.getName())).append("</b>");
		if (encounter.variableOdds())
		{
			tip.append("<br>Base rate ").append(html(item.rateText()));
			tip.append("Hueycoatl".equals(encounter.getEncounter())
				? " at full contribution<br>Your chance varies with your share of damage."
				: "The Mimic".equals(encounter.getEncounter()) || "Doom of Mokhaiotl".equals(encounter.getEncounter())
					? "<br>Your chance depends on " + encounter.variesWith() + "."
					// The drop's own rule says it better, and it comes last.
					: item.getCondition() != null ? "" : "<br>Team size, damage or MVP rules can affect your chance.");
		}
		else
		{
			tip.append("<br>Per kill: ").append(html(item.rateText())).append(" (").append(html(Ui.percent(item.perKill())))
				.append(")<br>Chance by KC ").append(Ui.exact(kc)).append(": ").append(html(Ui.percent(row.getByKc())));
		}
		if (count.getAccountOrBoss() > 0 || count.isShared())
		{
			tip.append("<br>").append(html(count.label()));
		}
		else
		{
			tip.append("<br>No copies recorded");
		}
		if (count.isShared())
		{
			tip.append(" · ").append(html(count.bossLabel())).append("<br>").append(html(count.getSourceText()));
			if (count.isLootImported())
			{
				tip.append("<br>Source: saved Loot Tracker and live records");
			}
		}
		else if (!count.getSourceText().isEmpty())
		{
			if (count.isLootImported())
			{
				tip.append("<br>").append(html(count.bossLabel()));
			}
			tip.append("<br>Source: ").append(html(count.getSourceText()));
		}
		if (item.getCondition() != null)
		{
			tip.append("<br>").append(html(item.getCondition()));
		}
		return tip;
	}

	static String html(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
