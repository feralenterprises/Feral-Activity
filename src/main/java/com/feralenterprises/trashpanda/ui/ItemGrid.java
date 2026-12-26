package com.feralenterprises.trashpanda.ui;

import java.awt.*;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.IntToLongFunction;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;
import javax.swing.*;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.AsyncBufferedImage;

/** Items laid out like the bag, most valuable stack first. */
final class ItemGrid
{
	private static final int COLUMNS = 5;

	private ItemGrid()
	{
	}

	/** An item as it lies in the bag. */
	private static JLabel slotLabel()
	{
		return new JLabel()
		{
			@Override public JToolTip createToolTip()
			{
				return new Tip(this);
			}

			@Override
			protected void paintComponent(Graphics g)
			{
				Icon sprite = getIcon();
				if (sprite == null) return;
				Graphics2D g2 = Kit.brush(g);
				sprite.paintIcon(this, g2, (getWidth() - sprite.getIconWidth()) / 2, (getHeight() - sprite.getIconHeight()) / 2);
				if (hasFocus()) Kit.ring(g2, 1, 1, getWidth() - 2, getHeight() - 2);
				g2.dispose();
			}
		};
	}

	static JPanel of(ItemManager items, IntToLongFunction prices, Map<Integer, Long> stacks,
		Map<Integer, String> names, int max)
	{
		Map<Integer, Long> values = new java.util.HashMap<>();
		for (int id : stacks.keySet())
		{
			values.put(id, prices.applyAsLong(id));
		}
		ToLongFunction<Map.Entry<Integer, Long>> worth = e ->
			Math.max(0, values.get(e.getKey())) * e.getValue();
		List<Map.Entry<Integer, Long>> top = stacks.entrySet().stream()
			.filter(e -> e.getValue() > 0)
			.sorted(Comparator.comparingLong(worth).reversed().thenComparing(Map.Entry::getKey))
			.limit(max)
			.collect(Collectors.toList());
		int rowsNeeded = Math.max(1, (top.size() + COLUMNS - 1) / COLUMNS);
		JPanel grid = new JPanel(new GridLayout(rowsNeeded, COLUMNS, 0, 2));
		grid.setOpaque(false);
		for (Map.Entry<Integer, Long> e : top)
		{
			JLabel icon = slotLabel();
			icon.setHorizontalAlignment(SwingConstants.CENTER);
			icon.setPreferredSize(new Dimension(36, 34));
			long q = e.getValue();
			AsyncBufferedImage img = items == null ? null
				: items.getImage(e.getKey(), (int) Math.min(Integer.MAX_VALUE, q), q > 1);
			if (img != null)
			{
				img.addTo(icon);
			}
			String name = names.getOrDefault(e.getKey(), "Item");
			icon.setToolTipText(name + " × " + Ui.exact(q) + " (" + (values.get(e.getKey()) < 0 ? "price unavailable" : Ui.gp(worth.applyAsLong(e))) + ")");
			Ui.clickable(icon, () -> Wiki.open(e.getKey(), names.getOrDefault(e.getKey(), "")));
			grid.add(icon);
		}
		for (int i = top.size(); i < rowsNeeded * COLUMNS; i++)
		{
			grid.add(slotLabel());
		}
		return grid;
	}
}
