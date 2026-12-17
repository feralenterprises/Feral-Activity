package com.feralenterprises.trashpanda.ui;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.util.Map;
import javax.swing.JComponent;

/** The redesign's custom-painted pieces. Each one is a plain component sized by its preferred height. */
final class Widgets
{
	private Widgets()
	{
	}

	/** Shared pulse, 0..1, for things that breathe while something is live. */
	static float pulse()
	{
		return (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 300.0));
	}

	/** Base for scene-backed cards. */
	abstract static class SceneCard extends JComponent
	{
		final Theme theme;

		SceneCard(Theme theme, int height)
		{
			this.theme = theme;
			setPreferredSize(new Dimension(200, height));
		}

		@Override
		protected final void paintComponent(Graphics g)
		{
			Graphics2D g2 = Paint.smooth(g);
			int w = getWidth();
			int h = getHeight();
			g2.setClip(new Rectangle(3, 3, w - 6, h - 6));
			Paint.backdrop(g2, theme, w, h, focus(), darkness());
			paintContent(g2, w, h);
			// inner glow in the theme's colour, brighter while live or hovered
			float gl = Math.min(1.5f, glow());
			for (int i = 0; i < 4; i++)
			{
				g2.setColor(Paint.alpha(theme.getEdge(), (int) (gl * (36 - i * 8))));
				g2.drawRect(3 + i, 3 + i, w - 7 - 2 * i, h - 7 - 2 * i);
			}
			g2.setClip(null);
			Art.nine(g2, Art.FRAME_BRONZE, Art.BRONZE_CORNER, 0, 0, w, h, false);
			g2.dispose();
		}

		double focus()
		{
			return 0.4;
		}

		int darkness()
		{
			return 220;
		}

		float glow()
		{
			return 1;
		}

		abstract void paintContent(Graphics2D g, int w, int h);
	}

	/**
	 * The Now tab's hero: the activity's scene with its name, a headline rate and either a boss portrait or a ring
	 * gauge of progress to the next level around the skill's icon.
	 */
	static final class Hero extends SceneCard
	{
		private final String title;
		private final String subtitle;
		private final String metric;
		private final String metricCaption;
		private final BufferedImage portrait;
		private final BufferedImage icon;
		private final double ring;
		private final String ringText;
		private final boolean live;

		Hero(Theme theme, String title, String subtitle, String metric, String metricCaption, BufferedImage portrait,
			BufferedImage icon, double ring, String ringText, boolean live)
		{
			super(theme, 128);
			this.title = title;
			this.subtitle = subtitle;
			this.metric = metric;
			this.metricCaption = metricCaption;
			this.portrait = portrait;
			this.icon = icon;
			this.ring = ring;
			this.ringText = ringText;
			this.live = live;
		}

		@Override
		float glow()
		{
			return live ? 0.6f + 0.6f * pulse() : 0.4f;
		}

		@Override
		void paintContent(Graphics2D g, int w, int h)
		{
			int right = 0;
			if (portrait != null)
			{
				int ph = Math.min(96, portrait.getHeight() * 2);
				int pw = portrait.getWidth() * ph / portrait.getHeight();
				if (pw > w * 0.62)
				{
					pw = (int) (w * 0.62);
					ph = portrait.getHeight() * pw / portrait.getWidth();
				}
				g.setPaint(new RadialGradientPaint(w - pw / 2f - 6, h / 2f, pw * 0.7f, new float[]{0, 1},
					new Color[]{Paint.alpha(theme.getGlow(), 110), Paint.alpha(theme.getGlow(), 0)}));
				g.fillRect(w - pw - 30, 0, pw + 30, h);
				g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
				g.drawImage(portrait, w - pw - 6, (h - ph) / 2 - 6, pw, ph, null);
				right = (int) (pw * 0.35);
			}
			else if (icon != null)
			{
				int s = 46;
				int sx = w - s - 10;
				Art.draw(g, Art.SLOT, sx, 10, s, s);
				g.drawImage(icon, sx + (s - icon.getWidth()) / 2, 10 + (s - icon.getHeight()) / 2, null);
				g.setFont(Art.small());
				Paint.centred(g, ringText.isEmpty() ? "" : "Lv " + ringText.split(" ")[0], sx + s / 2f, 70,
					theme.getText());
				right = s + 14;
			}
			boolean levelBar = portrait == null && !ringText.isEmpty();
			int lift = levelBar ? 16 : 0;
			// LIVE badge
			if (live)
			{
				g.setFont(Art.small());
				Paint.badge(g, "   LIVE", 9, 9, new Color(0xE06A50));
				g.setColor(Paint.alpha(new Color(0x8A1A10), 120 + (int) (135 * pulse())));
				g.fill(new Ellipse2D.Float(16, 13, 7, 7));
			}
			int textWidth = w - 16 - right;
			g.setFont(Art.big(16f));
			Paint.engraved(g, fit(g, title, textWidth), 10, h - 58 - lift, theme.getText());
			g.setFont(Art.small());
			Paint.engraved(g, fit(g, subtitle, textWidth), 10, h - 44 - lift, Paint.alpha(theme.getText(), 190));
			g.setFont(Art.big(22f));
			Paint.engraved(g, metric, 10, h - 16 - lift, Art.GOLD);
			int mw = g.getFontMetrics().stringWidth(metric);
			g.setFont(Art.small());
			Paint.engraved(g, metricCaption, 14 + mw, h - 17 - lift, Paint.alpha(theme.getText(), 200));
			if (levelBar)
			{
				int bx = 8;
				int by = h - 22;
				int bw = w - 16;
				int bh = 14;
				Art.stretch(g, Art.TROUGH, bx, by, bw, bh);
				int fw = (int) Math.round(Math.max(0, Math.min(1, ring)) * (bw - 4));
				if (fw > 0)
				{
					Graphics2D clip = (Graphics2D) g.create();
					clip.clipRect(bx + 2, by + 2, fw, bh - 4);
					Art.stretch(clip, Art.barFill(theme.getEdge()), bx + 2, by + 2, Math.max(fw, bh - 4), bh - 4);
					clip.dispose();
				}
				FontMetrics fm = g.getFontMetrics();
				Paint.centred(g, ringText, w / 2f, by + (bh + fm.getAscent() - fm.getDescent()) / 2f, Art.TEXT);
			}
		}
	}

	/** Shortens text with an ellipsis to fit a width in the current font. */
	static String fit(Graphics2D g, String s, int width)
	{
		FontMetrics fm = g.getFontMetrics();
		if (s == null)
		{
			return "";
		}
		if (fm.stringWidth(s) <= width)
		{
			return s;
		}
		String t = s;
		while (t.length() > 1 && fm.stringWidth(t + "…") > width)
		{
			t = t.substring(0, t.length() - 1);
		}
		return t + "…";
	}

	/** A boss in the list: its arena, portrait, and observed totals. */
	static final class BossCard extends SceneCard
	{
		private final String name;
		private final String line;
		private final BufferedImage portrait;
		private boolean hover;

		BossCard(Theme theme, String name, String line, BufferedImage portrait)
		{
			super(theme, 48);
			this.name = name;
			this.line = line;
			this.portrait = portrait;
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			addMouseListener(new java.awt.event.MouseAdapter()
			{
				@Override
				public void mouseEntered(java.awt.event.MouseEvent e)
				{
					hover = true;
					repaint();
				}

				@Override
				public void mouseExited(java.awt.event.MouseEvent e)
				{
					hover = false;
					repaint();
				}
			});
		}

		@Override
		int darkness()
		{
			return hover ? 150 : 210;
		}

		@Override
		float glow()
		{
			return hover ? 1.2f : 0.35f;
		}

		@Override
		void paintContent(Graphics2D g, int w, int h)
		{
			if (portrait != null)
			{
				int ph = h - 6;
				int pw = portrait.getWidth() * ph / portrait.getHeight();
				g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
				g.drawImage(portrait, w - pw - 4, 2, pw, ph, null);
				g.setPaint(new GradientPaint(w - pw - 8, 0, Paint.alpha(theme.getInk(), 230), w - pw / 2f, 0,
					Paint.alpha(theme.getInk(), 0)));
				g.fillRect(w - pw - 8, 0, pw / 2 + 8, h);
			}
			g.setFont(Art.bold());
			Paint.engraved(g, fit(g, name, w - 70), 10, 20, theme.getText());
			g.setFont(Art.small());
			Paint.engraved(g, line, 10, 35, Paint.alpha(theme.getText(), 190));
		}
	}

	/** A large boss banner for the detail page. */
	static final class BossBanner extends SceneCard
	{
		private final String name;
		private final String kc;
		private final String caption;
		private final BufferedImage portrait;

		BossBanner(Theme theme, String name, String kc, String caption, BufferedImage portrait)
		{
			super(theme, 150);
			this.name = name;
			this.kc = kc;
			this.caption = caption;
			this.portrait = portrait;
		}

		@Override
		int darkness()
		{
			return 200;
		}

		@Override
		void paintContent(Graphics2D g, int w, int h)
		{
			if (portrait != null)
			{
				int ph = Math.min(110, portrait.getHeight() * 2);
				int pw = portrait.getWidth() * ph / portrait.getHeight();
				if (pw > w - 20)
				{
					pw = w - 20;
					ph = portrait.getHeight() * pw / portrait.getWidth();
				}
				g.setPaint(new RadialGradientPaint(w / 2f, 58, w * 0.5f, new float[]{0, 1},
					new Color[]{Paint.alpha(theme.getGlow(), 120), Paint.alpha(theme.getGlow(), 0)}));
				g.fillRect(0, 0, w, h);
				g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
				g.drawImage(portrait, (w - pw) / 2, 58 - ph / 2, pw, ph, null);
			}
			g.setPaint(new GradientPaint(0, h - 60, Paint.alpha(theme.getInk(), 0), 0, h, Paint.alpha(theme.getInk(), 240)));
			g.fillRect(0, h - 60, w, 60);
			g.setFont(Art.big(17f));
			Paint.engraved(g, fit(g, name, w - 90), 10, h - 26, theme.getText());
			g.setFont(Art.small());
			Paint.engraved(g, caption, 10, h - 11, Paint.alpha(theme.getText(), 180));
			g.setFont(Art.big(26f));
			int kw = g.getFontMetrics().stringWidth(kc);
			Paint.engraved(g, kc, w - kw - 10, h - 14, Art.GOLD);
			g.setFont(Art.small());
			Paint.engraved(g, "KC", w - kw - 26, h - 16, Paint.alpha(theme.getText(), 180));
		}
	}

	/**
	 * Twelve weeks of play as a calendar: one square a day, brighter for longer sessions, today at the bottom right.
	 */
	static final class Heatmap extends JComponent
	{
		private static final int WEEKS = 12;
		private final Map<LocalDate, Long> minutes;
		private final long max;

		Heatmap(Map<LocalDate, Long> minutes)
		{
			this.minutes = minutes;
			this.max = Math.max(30, minutes.values().stream().mapToLong(Long::longValue).max().orElse(0));
			setPreferredSize(new Dimension(200, 7 * 13 + 4));
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = Paint.smooth(g);
			int w = getWidth();
			int cell = Math.min(13, (w - 4) / WEEKS);
			int gap = 2;
			int ox = (w - cell * WEEKS) / 2;
			LocalDate today = LocalDate.now();
			LocalDate start = today.minusDays(today.getDayOfWeek().getValue() - 1L).minusWeeks(WEEKS - 1L);
			for (int week = 0; week < WEEKS; week++)
			{
				for (int d = 0; d < 7; d++)
				{
					LocalDate day = start.plusDays(week * 7L + d);
					if (day.isAfter(today))
					{
						continue;
					}
					long m = minutes.getOrDefault(day, 0L);
					double f = m == 0 ? 0 : 0.25 + 0.75 * Math.min(1, m / (double) max);
					Color c = m == 0 ? new Color(0x2A241D) : blend(new Color(0x5A3E16), Art.GOLD, f);
					g2.setColor(c);
					g2.fill(new RoundRectangle2D.Float(ox + week * cell, 2 + d * cell, cell - gap, cell - gap, 3, 3));
					if (day.equals(today))
					{
						g2.setColor(Art.TEXT);
						g2.draw(new RoundRectangle2D.Float(ox + week * cell, 2 + d * cell, cell - gap - 1, cell - gap - 1,
							3, 3));
					}
				}
			}
			g2.dispose();
		}

		private static Color blend(Color a, Color b, double f)
		{
			return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * f),
				(int) (a.getGreen() + (b.getGreen() - a.getGreen()) * f),
				(int) (a.getBlue() + (b.getBlue() - a.getBlue()) * f));
		}
	}

	/** A small square of a theme's scene with an icon in the middle, for list rows. */
	static final class Thumb extends JComponent
	{
		private final Theme theme;
		private final BufferedImage icon;

		Thumb(Theme theme, BufferedImage icon, int size)
		{
			this.theme = theme;
			this.icon = icon;
			setPreferredSize(new Dimension(size, size));
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = Paint.smooth(g);
			int w = getWidth();
			int h = getHeight();
			g2.setClip(new RoundRectangle2D.Float(0, 0, w, h, 8, 8));
			Paint.backdrop(g2, theme, w, h, 0.5, 120);
			if (icon != null)
			{
				int iw = Math.min(icon.getWidth(), w - 6);
				int ih = icon.getHeight() * iw / icon.getWidth();
				if (ih > h - 6)
				{
					ih = h - 6;
					iw = icon.getWidth() * ih / icon.getHeight();
				}
				g2.drawImage(icon, (w - iw) / 2, (h - ih) / 2, iw, ih, null);
			}
			g2.setClip(null);
			g2.setColor(Paint.alpha(theme.getEdge(), 160));
			g2.draw(new RoundRectangle2D.Float(0, 0, w - 1, h - 1, 8, 8));
			g2.dispose();
		}
	}

	/** The raccoon with a few lines of text: asleep when idle, cheering beside a drop. */
	static final class Mascot extends JComponent
	{
		private final BufferedImage img;
		private final int imgHeight;
		private final boolean beside;
		private final String[] lines;
		private final Color[] colors;

		Mascot(BufferedImage img, int imgHeight, boolean beside, String[] lines, Color[] colors)
		{
			this.img = img;
			this.imgHeight = imgHeight;
			this.beside = beside;
			this.lines = lines;
			this.colors = colors;
			setPreferredSize(new Dimension(200, beside ? Math.max(imgHeight, lines.length * 16 + 8)
				: imgHeight + 8 + lines.length * 16));
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = Paint.smooth(g);
			int w = getWidth();
			int iw = Math.round(imgHeight * img.getWidth() / (float) img.getHeight());
			if (beside)
			{
				Art.draw(g2, img, 0, 0, iw, imgHeight);
				int y = (getHeight() - lines.length * 16) / 2 + 12;
				for (int i = 0; i < lines.length; i++)
				{
					g2.setFont(i == 0 ? Art.big(17f) : Art.small());
					Paint.engraved(g2, fit(g2, lines[i], w - iw - 10), iw + 8, y + i * 16 + (i == 0 ? 0 : 2), colors[i]);
				}
			}
			else
			{
				Art.draw(g2, img, (w - iw) / 2, 0, iw, imgHeight);
				for (int i = 0; i < lines.length; i++)
				{
					g2.setFont(i == 0 ? Art.bold() : Art.small());
					Paint.centred(g2, fit(g2, lines[i], w - 8), w / 2f, imgHeight + 14 + i * 16, colors[i]);
				}
			}
			g2.dispose();
		}
	}
}
