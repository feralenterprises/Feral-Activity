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
	private static final int COLUMNS = 4;
	private static final int SIZE = 36;

	private UniqueGrid()
	{
	}

	static JPanel panel()
	{
		JPanel grid = new JPanel(new GridLayout(0, COLUMNS, 3, 3));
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
			@Override
			protected void paintComponent(Graphics g)
			{
				Graphics2D g2 = Paint.smooth(g);
				int size = Math.min(getWidth(), getHeight());
				int x = (getWidth() - size) / 2;
				int y = (getHeight() - size) / 2;
				Art.draw(g2, Art.SLOT, x, y, size, size);
				Icon sprite = getIcon();
				if (sprite != null)
				{
					Graphics2D item = (Graphics2D) g2.create();
					item.translate(x + size / 2.0, y + size / 2.0);
					double scale = Math.min(1, (size - 6.0) / Math.max(sprite.getIconWidth(), sprite.getIconHeight()));
					item.scale(scale, scale);
					sprite.paintIcon(this, item, -sprite.getIconWidth() / 2, -sprite.getIconHeight() / 2);
					item.dispose();
				}
				else
				{
					g2.setFont(Art.small());
					Paint.engraved(g2, "?", x + size / 2 - 2, y + size / 2 + 4, Art.MUTED);
				}
				if (quantity > 0)
				{
					g2.setFont(Art.small());
					String count = quantity > 999 ? "999+" : String.valueOf(quantity);
					int width = g2.getFontMetrics().stringWidth(count);
					g2.setColor(new Color(15, 13, 10, 220));
					g2.fillRoundRect(x + 2, y + 2, width + 5, 12, 4, 4);
					Paint.engraved(g2, count, x + 4, y + 11, Art.GOLD);
				}
				if (hasFocus())
				{
					g2.setColor(Art.TEXT);
					g2.drawRect(x + 1, y + 1, size - 3, size - 3);
				}
				g2.dispose();
			}
		};
		tile.setPreferredSize(new Dimension(SIZE, SIZE));
		tile.setFocusable(true);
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

	static StringBuilder tooltip(BossOdds.Row row, UniqueCount count, int kc)
	{
		DropTable.Drop item = row.getDrop();
		StringBuilder tip = new StringBuilder("<html><b>").append(html(item.getName())).append("</b>")
			.append("<br>Per kill: ").append(html(item.rateText())).append(" (").append(html(Ui.percent(item.perKill())))
			.append(")<br>Chance by KC ").append(Ui.exact(kc)).append(": ").append(html(Ui.percent(row.getByKc())));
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
