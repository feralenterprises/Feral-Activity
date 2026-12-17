package com.feralenterprises.trashpanda.ui;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.Duration;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.client.util.QuantityFormatter;

/** Small building blocks and number formats shared by the panel's views. */
final class Ui
{
	static final int GAP = 6;

	private Ui()
	{
	}

	// ---- formats ------------------------------------------------------------------------------------------------

	static String num(long n)
	{
		return QuantityFormatter.quantityToStackSize(n);
	}

	static String gp(long n)
	{
		return num(n) + " gp";
	}

	static String exact(long n)
	{
		return QuantityFormatter.formatNumber(n);
	}

	/** "1h 05m", "12m 30s" or "45s". */
	static String time(long ms)
	{
		Duration d = Duration.ofMillis(Math.max(0, ms));
		long h = d.toHours();
		long m = d.toMinutesPart();
		long s = d.toSecondsPart();
		if (h >= 100)
		{
			return String.format("%,dh", h);
		}
		if (h > 0)
		{
			return String.format("%dh %02dm", h, m);
		}
		return m > 0 ? String.format("%dm %02ds", m, s) : s + "s";
	}

	/** Amount per hour over {@code ms}, or null while there is too little time to say. */
	static Long perHour(double amount, long ms)
	{
		return ms < 30_000 ? null : Math.round(amount * 3_600_000d / ms);
	}

	static String rate(double amount, long ms)
	{
		Long r = perHour(amount, ms);
		return r == null ? "–" : num(r) + "/h";
	}

	static String percent(double p)
	{
		if (p <= 0)
		{
			return "0%";
		}
		if (p < 0.001)
		{
			return "<0.1%";
		}
		if (p > 0.999)
		{
			return ">99.9%";
		}
		return p < 0.1 ? String.format("%.1f%%", p * 100) : String.format("%.0f%%", p * 100);
	}

	static String kc(long n)
	{
		return n == Long.MAX_VALUE ? "never" : exact(n);
	}

	// ---- components ---------------------------------------------------------------------------------------------

	static JLabel label(String text, Font font, Color color)
	{
		JLabel l = new JLabel(text);
		l.setFont(font);
		l.setForeground(color);
		return l;
	}

	/**
	 * Lets a one-line label shrink: when there is no room it ends in "…" and the full text moves to the tooltip, so a
	 * long item or boss name never pushes the panel wider or hides the number beside it.
	 */
	static JLabel fit(JLabel source)
	{
		JLabel l = new Fit(source.getText());
		l.setFont(source.getFont());
		l.setForeground(source.getForeground());
		l.setIcon(source.getIcon());
		return l;
	}

	private static final class Fit extends JLabel
	{
		private final String full;

		Fit(String text)
		{
			super(text);
			full = text;
		}

		@Override
		public java.awt.Dimension getMinimumSize()
		{
			return new java.awt.Dimension(10, super.getPreferredSize().height);
		}

		@Override
		public void setBounds(int x, int y, int w, int h)
		{
			super.setBounds(x, y, w, h);
			java.awt.FontMetrics fm = getFontMetrics(getFont());
			int room = w - (getIcon() == null ? 0 : getIcon().getIconWidth() + getIconTextGap());
			String shown = full;
			if (room > 0 && fm.stringWidth(full) > room)
			{
				while (shown.length() > 1 && fm.stringWidth(shown + "…") > room)
				{
					shown = shown.substring(0, shown.length() - 1);
				}
				shown = shown.trim() + "…";
			}
			if (!shown.equals(getText()))
			{
				setText(shown);
				setToolTipText(shown.equals(full) ? null : full);
			}
		}

		@Override
		public java.awt.Dimension getPreferredSize()
		{
			java.awt.Dimension d = super.getPreferredSize();
			d.width = getFontMetrics(getFont()).stringWidth(full) + (getIcon() == null ? 0
				: getIcon().getIconWidth() + getIconTextGap());
			return d;
		}
	}

	/** A label that wraps onto several lines within the sidebar. */
	static JLabel wrap(String text, Font font, Color color, int width)
	{
		String safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
		return label("<html><div style='width:" + width + "px'>" + safe + "</div></html>", font, color);
	}

	/** Text on the left, a value on the right. */
	static JPanel row(String left, String right, Color rightColor)
	{
		return row(label(left, Art.small(), Art.MUTED), label(right, Art.small(), rightColor));
	}

	static JPanel row(JComponent left, JComponent right)
	{
		JPanel p = new JPanel(new BorderLayout(GAP, 0));
		p.setOpaque(false);
		p.add(left, BorderLayout.CENTER);
		p.add(right, BorderLayout.EAST);
		return p;
	}

	/** Labelled figure in a small tile: two or three of these share a row. */
	static JPanel tile(String caption, String value, String sub, Color color)
	{
		JPanel p = new Plaque("stone", "dim", new GridLayout(sub == null ? 2 : 3, 1, 0, 0));
		p.setBorder(new EmptyBorder(5, 8, 5, 6));
		p.add(label(caption, Art.small(), Art.FAINT));
		p.add(label(value, Art.bold(), color));
		if (sub != null)
		{
			p.add(label(sub, Art.small(), Art.MUTED));
		}
		return p;
	}

	static JPanel tiles(JComponent... tiles)
	{
		JPanel p = new JPanel(new GridLayout(1, tiles.length, 4, 0));
		p.setOpaque(false);
		for (JComponent t : tiles)
		{
			p.add(t);
		}
		return p;
	}

	/** A small badge on a silver pill tinted to {@code color}. */
	static JLabel chip(String text, Color color)
	{
		JLabel l = new JLabel(text)
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				Graphics2D g2 = Paint.smooth(g);
				Art.stretch(g2, Art.pill(color), 0, 0, getWidth(), getHeight());
				g2.setFont(getFont());
				FontMetrics fm = g2.getFontMetrics();
				int y = (getHeight() + fm.getAscent() - fm.getDescent()) / 2;
				g2.setColor(new Color(255, 255, 255, 60));
				g2.drawString(getText(), (getWidth() - fm.stringWidth(getText())) / 2f, y + 1);
				g2.setColor(new Color(0x1A120A));
				g2.drawString(getText(), (getWidth() - fm.stringWidth(getText())) / 2f, y);
				g2.dispose();
			}
		};
		l.setFont(Art.small());
		l.setBorder(new EmptyBorder(3, 9, 3, 9));
		return l;
	}

	/** A painted bar in a bronze trough, filled to {@code value} (0..1) with the fill closest to {@code color}. */
	static JComponent bar(double value, Color color, String text, double... markers)
	{
		JComponent c = new JComponent()
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				Graphics2D g2 = Paint.smooth(g);
				int w = getWidth();
				int h = getHeight();
				Art.stretch(g2, Art.TROUGH, 0, 0, w, h);
				int inset = Math.max(2, h / 7);
				int fw = (int) Math.round(Math.max(0, Math.min(1, value)) * (w - 2 * inset));
				if (fw > 0)
				{
					int fh = h - 2 * inset;
					Graphics2D clip = (Graphics2D) g2.create();
					clip.clipRect(inset, inset, fw, fh);
					Art.stretch(clip, Art.barFill(color), inset, inset, Math.max(fw, fh), fh);
					clip.dispose();
				}
				g2.setColor(new Color(255, 240, 200, 90));
				for (double m : markers)
				{
					int x = inset + (int) Math.round(m * (w - 2 * inset));
					g2.drawLine(x, inset + 1, x, h - inset - 2);
				}
				if (text != null)
				{
					g2.setFont(Art.small());
					FontMetrics fm = g2.getFontMetrics();
					Paint.centred(g2, text, w / 2f, (h + fm.getAscent() - fm.getDescent()) / 2f, Art.TEXT);
				}
				g2.dispose();
			}
		};
		c.setPreferredSize(new Dimension(10, text == null ? 10 : 16));
		c.setMinimumSize(c.getPreferredSize());
		return c;
	}

	/**
	 * A figure with a painted bar: a big number on the left, a title and a note beside it, and the bar underneath.
	 */
	static JComponent meter(String big, Color bigColor, String title, String note, double value, Color barColor,
		String barText, double... markers)
	{
		Stack s = Stack.column(3);
		JLabel number = label(big, Art.big(18f), bigColor);
		number.setPreferredSize(new Dimension(Math.max(56, number.getPreferredSize().width + 4), 30));
		JPanel words = new JPanel(new GridLayout(2, 1));
		words.setOpaque(false);
		words.add(label(title, Art.bold(), Art.TEXT));
		words.add(label(note, Art.small(), Art.MUTED));
		JPanel top = new JPanel(new BorderLayout(6, 0));
		top.setOpaque(false);
		top.add(number, BorderLayout.WEST);
		top.add(words, BorderLayout.CENTER);
		s.add(top);
		s.add(bar(value, barColor, barText, markers));
		return s;
	}

	/** A heading that shows or hides its content when clicked; the caller keeps the state across redraws. */
	static JComponent collapsible(String title, boolean open, Runnable toggle, JComponent content)
	{
		Stack s = Stack.column(4);
		JLabel head = heading((open ? "▾ " : "▸ ") + title);
		head.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		head.setToolTipText(open ? "Hide" : "Show more");
		head.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				toggle.run();
			}
		});
		s.add(head);
		if (open)
		{
			s.add(content);
		}
		return s;
	}

	/** A small line chart of recent values, the latest on the right and highlighted. */
	static JComponent sparkline(java.util.List<Double> values, Color color)
	{
		JComponent c = new JComponent()
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				if (values.size() < 2)
				{
					return;
				}
				Graphics2D g2 = Paint.smooth(g);
				int w = getWidth() - 6;
				int h = getHeight() - 6;
				double max = values.stream().mapToDouble(Double::doubleValue).max().orElse(1);
				double min = values.stream().mapToDouble(Double::doubleValue).min().orElse(0);
				double span = Math.max(1e-9, max - min);
				java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();
				for (int i = 0; i < values.size(); i++)
				{
					double x = 3 + w * i / (double) (values.size() - 1);
					double y = 3 + h - h * (values.get(i) - min) / span;
					if (i == 0)
					{
						p.moveTo(x, y);
					}
					else
					{
						p.lineTo(x, y);
					}
				}
				g2.setStroke(new BasicStroke(1.5f));
				g2.setColor(Paint.alpha(color, 200));
				g2.draw(p);
				double ly = 3 + h - h * (values.get(values.size() - 1) - min) / span;
				g2.setColor(Art.GOLD);
				g2.fillOval(3 + w - 3, (int) ly - 3, 6, 6);
				g2.dispose();
			}
		};
		c.setPreferredSize(new Dimension(10, 30));
		c.setMinimumSize(c.getPreferredSize());
		return c;
	}

	/** A section heading in gold small caps with a fading rule after it. */
	static JLabel heading(String text)
	{
		JLabel l = new JLabel(text.toUpperCase())
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				Graphics2D g2 = Paint.smooth(g);
				g2.setFont(getFont());
				FontMetrics fm = g2.getFontMetrics();
				int y = fm.getAscent() + 2;
				Paint.engraved(g2, getText(), 0, y, Theme.accent());
				int x = fm.stringWidth(getText()) + 6;
				int ly = y - fm.getAscent() / 2 + 1;
				int dh = 12;
				Art.divider(g2, x, ly - dh / 2, getWidth() - x, dh);
				g2.dispose();
			}
		};
		l.setFont(Art.small());
		l.setForeground(Art.GOLD);
		l.setBorder(new EmptyBorder(2, 0, 2, 0));
		return l;
	}

	/** A wooden plaque button that brightens on hover and sinks when pressed. */
	static JButton button(String text, Runnable action)
	{
		JButton b = new JButton(text)
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				ButtonModel m = getModel();
				String state = m.isPressed() ? "dark" : m.isRollover() ? "light" : "normal";
				Art.nine((Graphics2D) g, Art.plaque("wood", state), Art.PLAQUE_CORNER, 0, 0, getWidth(), getHeight(),
					true);
				Graphics2D g2 = Paint.smooth(g);
				g2.setFont(getFont());
				FontMetrics fm = g2.getFontMetrics();
				int y = (getHeight() + fm.getAscent() - fm.getDescent()) / 2 + (m.isPressed() ? 1 : 0);
				Paint.centred(g2, getText(), getWidth() / 2f, y, Art.TEXT);
				g2.dispose();
			}
		};
		b.setFont(Art.small());
		b.setContentAreaFilled(false);
		b.setBorderPainted(false);
		b.setFocusPainted(false);
		b.setRolloverEnabled(true);
		b.setOpaque(false);
		b.setBorder(new EmptyBorder(5, 12, 5, 12));
		b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		b.addActionListener(e -> action.run());
		return b;
	}

	/** A panel painted as one of the plaques; clickable rows brighten it on hover. */
	static class Plaque extends JPanel
	{
		private final String material;
		private final String state;
		private boolean hover;

		Plaque(String material, String state, LayoutManager layout)
		{
			super(layout);
			this.material = material;
			this.state = state;
			setOpaque(false);
		}

		void hover(boolean on)
		{
			hover = on;
			repaint();
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			String s = hover ? ("dim".equals(state) ? "dark" : "light") : state;
			Art.nine((Graphics2D) g, Art.plaque(material, s), Art.PLAQUE_CORNER, 0, 0, getWidth(), getHeight(), true);
		}
	}

	/** Highlights a component on hover and runs an action on a left click. */
	static void clickable(JComponent c, Runnable action)
	{
		c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		c.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (SwingUtilities.isLeftMouseButton(e))
				{
					action.run();
				}
			}

			@Override
			public void mouseEntered(MouseEvent e)
			{
				hover(true);
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				hover(false);
			}

			private void hover(boolean on)
			{
				if (c instanceof Plaque)
				{
					((Plaque) c).hover(on);
				}
				else
				{
					c.setBackground(on ? Art.CARD_HOVER : Art.CARD);
					c.repaint();
				}
			}
		});
	}
}
