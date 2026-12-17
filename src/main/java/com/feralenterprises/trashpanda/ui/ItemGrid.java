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
import net.runelite.client.util.ImageUtil;

/** A grid of item icons with quantities, most valuable stack first. */
final class ItemGrid
{
	private static final int COLUMNS = 5;

	private ItemGrid()
	{
	}

	/** Puts a small version of an item's icon on a label once the image has loaded. */
	static void smallIcon(ItemManager items, int itemId, JLabel target)
	{
		AsyncBufferedImage img = items == null ? null : items.getImage(itemId);
		if (img == null)
		{
			return;
		}
		Runnable apply = () -> target.setIcon(new ImageIcon(ImageUtil.resizeImage(img, 18, 16)));
		img.onLoaded(() -> SwingUtilities.invokeLater(apply));
		apply.run();
	}

	/** An item in an inventory-style slot; a received drop glows. */
	static JComponent slot(ItemManager items, int itemId, Color edge, boolean glow)
	{
		JLabel icon = new JLabel()
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				Graphics2D g2 = Paint.smooth(g);
				int s = Math.min(getWidth(), getHeight());
				Art.draw(g2, glow ? Art.SLOT_GLOW : Art.SLOT, (getWidth() - s) / 2, (getHeight() - s) / 2, s, s);
				g2.dispose();
				super.paintComponent(g);
			}
		};
		icon.setHorizontalAlignment(SwingConstants.CENTER);
		icon.setPreferredSize(new Dimension(40, 40));
		AsyncBufferedImage img = items == null ? null : items.getImage(itemId);
		if (img != null)
		{
			img.addTo(icon);
		}
		return icon;
	}

	/** A label drawn on a dark stone plaque, like an inventory slot. */
	private static JLabel slotLabel()
	{
		return new JLabel()
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				int s = Math.min(getWidth(), getHeight());
				Art.draw((Graphics2D) g, Art.SLOT, (getWidth() - s) / 2, (getHeight() - s) / 2, s, s);
				super.paintComponent(g);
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
		JPanel grid = new JPanel(new GridLayout(rowsNeeded, COLUMNS, 2, 2));
		grid.setOpaque(false);
		for (Map.Entry<Integer, Long> e : top)
		{
			JLabel icon = slotLabel();
			icon.setHorizontalAlignment(SwingConstants.CENTER);
			icon.setPreferredSize(new Dimension(38, 38));
			long q = e.getValue();
			AsyncBufferedImage img = items == null ? null
				: items.getImage(e.getKey(), (int) Math.min(Integer.MAX_VALUE, q), q > 1);
			if (img != null)
			{
				img.addTo(icon);
			}
			String name = names.getOrDefault(e.getKey(), "Item");
			icon.setToolTipText(name + " × " + Ui.exact(q) + " (" + (values.get(e.getKey()) < 0 ? "price unavailable" : Ui.gp(worth.applyAsLong(e))) + ")");
			grid.add(icon);
		}
		for (int i = top.size(); i < rowsNeeded * COLUMNS; i++)
		{
			grid.add(slotLabel());
		}
		return grid;
	}
}
