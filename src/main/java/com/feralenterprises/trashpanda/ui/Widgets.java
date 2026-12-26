package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.store.Records.Drop;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.util.Map;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.AsyncBufferedImage;

/** The drawn pieces that only this panel has. Each one is a plain component sized by its preferred height. */
final class Widgets
{
	private Widgets()
	{
	}

	/** The figure the trip is about in letters twice the size, and how it compares with the last one. */
	static final class Rate extends Part
	{
		private final String unit, value, note, detail;
		private final Color tone;

		Rate(Pace pace, String detail)
		{
			this(pace.unit, pace.value, detail, pace.note, pace.color);
			setToolTipText(pace.hint() + (detail == null ? "" : " · " + detail));
		}

		Rate(String unit, String value, String detail, String note, Color tone)
		{
			this.unit = unit;
			this.value = value;
			this.detail = detail == null ? "" : detail;
			this.note = note;
			this.tone = tone;
			setPreferredSize(new Dimension(180, 58));
			getAccessibleContext().setAccessibleName(value + " " + unit + ". " + this.detail + ". " + note);
		}

		@Override protected void paintComponent(Graphics graphics)
		{
			Graphics2D g = Kit.brush(graphics);
			int w = getWidth(), h = getHeight();
			sunk(g, w, h);
			int big = 2 * Type.width(Type.BOLD, value);
			Graphics2D twice = (Graphics2D) g.create();
			twice.scale(2, 2);
			Type.draw(twice, Type.BOLD, value, 4, 17, Kit.YELLOW);
			twice.dispose();
			int x = 8 + big + 8, room = w - x - 6;
			Type.draw(g, Type.PLAIN, Type.fit(Type.PLAIN, unit, room), x, 19, Kit.ORANGE);
			Type.draw(g, Type.SMALL, Type.fit(Type.SMALL, detail, room), x, 33, Kit.WHITE);
			Type.centre(g, Type.SMALL, Type.fit(Type.SMALL, note, w - 8), w / 2, Type.middle(Type.SMALL, 40, 14), tone);
			g.dispose();
		}
	}

	/** A dark field cut into the wall. */
	static void sunk(Graphics2D g, int w, int h)
	{
		g.setColor(new Color(0, 0, 0, 105));
		g.fillRect(0, 0, w, h);
		g.setColor(new Color(0, 0, 0, 170));
		g.drawRect(0, 0, w - 1, h - 1);
		g.setColor(new Color(255, 255, 255, 30));
		g.drawLine(1, h - 1, w - 1, h - 1);
	}

	/**
	 * Twelve weeks of play as a calendar: one square a day, brighter for longer sessions, today at the bottom right.
	 */
	static final class Heatmap extends Part
	{
		private static final int WEEKS = 12, CELL = 15;
		private final Map<LocalDate, Long> minutes;
		private final long max;

		Heatmap(Map<LocalDate, Long> minutes)
		{
			this.minutes = minutes;
			this.max = Math.max(30, minutes.values().stream().mapToLong(Long::longValue).max().orElse(0));
			setPreferredSize(new Dimension(180, 7 * CELL + 2));
			setToolTipText("");
		}

		private static LocalDate first()
		{
			LocalDate today = LocalDate.now();
			return today.minusDays(today.getDayOfWeek().getValue() - 1L).minusWeeks(WEEKS - 1L);
		}

		private int left()
		{
			return (getWidth() - CELL * WEEKS + 2) / 2;
		}

		/** The day under the pointer. */
		@Override public String getToolTipText(java.awt.event.MouseEvent e)
		{
			int week = Math.floorDiv(e.getX() - left(), CELL), d = (e.getY() - 1) / CELL;
			if (week < 0 || week >= WEEKS || d < 0 || d > 6) return null;
			LocalDate day = first().plusDays(week * 7L + d);
			if (day.isAfter(LocalDate.now())) return null;
			long played = minutes.getOrDefault(day, 0L);
			return HistoryView.DAY.format(day) + ": " + (played == 0 ? "not played" : Ui.time(played * 60_000));
		}

		@Override
		protected void paintComponent(Graphics graphics)
		{
			Graphics2D g = Kit.brush(graphics);
			LocalDate today = LocalDate.now(), start = first();
			for (int i = 0; i < WEEKS * 7; i++)
			{
				LocalDate day = start.plusDays(i);
				if (day.isAfter(today)) break;
				int x = left() + i / 7 * CELL, y = 1 + i % 7 * CELL, size = CELL - 2;
				long m = minutes.getOrDefault(day, 0L);
				g.setColor(new Color(0, 0, 0, 120));
				g.fillRect(x, y, size, size);
				if (m > 0)
				{
					g.setColor(Place.mix(new Color(0x5E3A0E), Kit.ORANGE, .2 + .8 * Math.min(1, m / (double) max)));
					g.fillRect(x + 1, y + 1, size - 2, size - 2);
				}
				if (day.equals(today))
				{
					g.setColor(Kit.WHITE);
					g.drawRect(x, y, size - 1, size - 1);
				}
			}
			g.dispose();
		}
	}

	/** A drop worth remembering, lying in its own light. */
	static final class DropBanner extends Part
	{
		private final String name;
		private final String detail;
		private final BufferedImage sprite;

		DropBanner(ItemManager items, Drop drop, long price)
		{
			int count = Math.max(1, drop.getQuantity());
			name = drop.getName() + (count > 1 ? " × " + count : "");
			String worth = price > 0 ? Ui.gp(price * count) : "";
			String kc = drop.getKc() > 0 ? "KC " + Ui.exact(drop.getKc()) : "";
			detail = worth + (worth.isEmpty() || kc.isEmpty() ? "" : "  ·  ") + kc;
			AsyncBufferedImage image = items == null ? null : items.getImage(drop.getItemId());
			sprite = image;
			if (image != null)
			{
				image.onLoaded(this::repaint);
			}
			setPreferredSize(new Dimension(150, 56));
			setToolTipText("Big drop · " + name + (detail.isEmpty() ? "" : " · " + detail));
			getAccessibleContext().setAccessibleName(getToolTipText());
			Ui.clickable(this, () -> Wiki.open(drop.getItemId(), drop.getName()));
		}

		@Override
		protected void paintComponent(Graphics graphics)
		{
			Graphics2D g = Kit.brush(graphics);
			int w = getWidth(), h = getHeight();
			g.setColor(new Color(0x1C1408));
			g.fillRect(0, 0, w, h);
			Graphics2D light = (Graphics2D) g.create(2, 2, w - 4, h - 4);
			light.setPaint(new RadialGradientPaint(26, h / 2f - 2, 74, new float[]{0, .5f, 1},
				new Color[]{new Color(255, 200, 70, 170), new Color(255, 150, 20, 70), new Color(255, 150, 20, 0)}));
			light.fillRect(0, 0, w, h);
			light.setColor(new Color(255, 220, 120, 34));
			for (int i = 0; i < 12; i++)
			{
				double a = i * Math.PI / 6 + .1;
				light.fillPolygon(new int[]{26, 26 + (int) (Math.cos(a) * 220), 26 + (int) (Math.cos(a + 0.22) * 220)},
					new int[]{h / 2 - 2, h / 2 + (int) (Math.sin(a) * 220), h / 2 + (int) (Math.sin(a + 0.22) * 220)}, 3);
			}
			light.dispose();
			g.setColor(Color.BLACK);
			g.drawRect(0, 0, w - 1, h - 1);
			g.setColor(new Color(0xD9A520));
			g.drawRect(1, 1, w - 3, h - 3);
			Kit.centre(g, sprite, 10, 0, 36, h);
			int x = 52, room = w - x - 5;
			Type.draw(g, Type.BOLD, "Big drop!", x, Type.middle(Type.BOLD, 5, 14), Kit.ORANGE);
			java.awt.Font font = Type.width(Type.PLAIN, name) <= room ? Type.PLAIN : Type.SMALL;
			Type.draw(g, font, Type.fit(font, name, room), x, Type.middle(font, 20, 15), Kit.WHITE);
			Type.draw(g, Type.SMALL, Type.fit(Type.SMALL, detail, room), x, Type.middle(Type.SMALL, 36, 13), Kit.YELLOW);
			g.dispose();
		}
	}

	/** Rows of empty slots, waiting for something. */
	static final class Slots extends Part
	{
		private final int rows;

		Slots(int rows)
		{
			this.rows = rows;
			setPreferredSize(new Dimension(180, rows * 38));
		}

		@Override protected void paintComponent(Graphics graphics)
		{
			Graphics2D g = Kit.brush(graphics);
			Kit.shade(g, .4, () ->
			{
				for (int i = 0; i < rows * 5; i++)
				{
					int x = i % 5 * getWidth() / 5, y = i / 5 * 38;
					Kit.KIT.lit(g, look -> Kit.KIT.art.button(g, x, y, 36, 36, false, false, look));
				}
			});
			g.dispose();
		}
	}

	/** The game's own icon of a boss, or a skill or item, in front of a line of a list. */
	static final class Badge extends Part
	{
		static final int SIZE = 26;
		private final Place place;
		private final BufferedImage icon;

		Badge(Place place, BufferedImage icon)
		{
			this.place = place;
			this.icon = icon;
			setPreferredSize(new Dimension(SIZE, SIZE));
		}

		static void paint(Graphics2D g, Place place, BufferedImage icon, Rectangle box)
		{
			BufferedImage own = place.icon > 0 ? Kit.KIT.art.icon(place.icon) : null;
			if (place.portrait.isEmpty()) Kit.centre(g, icon, box.x, box.y, box.width, box.height);
			else if (own != null) Kit.centre(g, own, box.x, box.y, box.width, box.height);
			else place.badge(g, box.x, box.y, box.width);
		}

		@Override
		protected void paintComponent(Graphics graphics)
		{
			Graphics2D g = Kit.brush(graphics);
			paint(g, place, icon, new Rectangle(0, 0, SIZE, SIZE));
			g.dispose();
		}
	}
}
