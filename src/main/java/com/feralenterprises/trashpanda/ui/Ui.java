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

	/** One line in the game's lettering. A line without enough room ends in dots and says the rest when pointed at. */
	static class Text extends JLabel
	{
		private boolean cut;

		Text(String text, Font font, Color color)
		{
			super(text);
			setFont(font);
			setForeground(color);
		}

		Text centred()
		{
			setHorizontalAlignment(CENTER);
			return this;
		}

		int icon()
		{
			return getIcon() == null ? 0 : getIcon().getIconWidth() + 4;
		}

		@Override public JToolTip createToolTip()
		{
			return new Tip(this);
		}

		@Override public Dimension getPreferredSize()
		{
			Insets in = getInsets();
			return new Dimension(in.left + in.right + icon() + Type.width(getFont(), getText()) + 1,
				in.top + in.bottom + Math.max(Type.leading(getFont()), getIcon() == null ? 0 : getIcon().getIconHeight()));
		}

		@Override public Dimension getMinimumSize()
		{
			return new Dimension(10, getPreferredSize().height);
		}

		@Override public void setBounds(int x, int y, int w, int h)
		{
			super.setBounds(x, y, w, h);
			boolean tight = w > 0 && getPreferredSize().width > w + 1;
			if (tight == cut) return;
			cut = tight;
			setToolTipText(cut ? getText() : null);
		}

		@Override protected void paintComponent(Graphics graphics)
		{
			Graphics2D g = Kit.brush(graphics);
			Insets in = getInsets();
			int x = in.left, h = getHeight() - in.top - in.bottom, room = getWidth() - in.left - in.right - icon();
			if (getIcon() != null) getIcon().paintIcon(this, g, x, in.top + (h - getIcon().getIconHeight()) / 2);
			x += icon();
			String line = Type.fit(getFont(), getText(), room);
			int spare = room - Type.width(getFont(), line);
			if (getHorizontalAlignment() == CENTER) x += spare / 2;
			else if (getHorizontalAlignment() == RIGHT) x += spare;
			Type.draw(g, getFont(), line, x, Type.middle(getFont(), in.top, h), getForeground());
			g.dispose();
		}
	}

	/** Text over as many lines as it needs. On parchment it has no shadow. */
	static final class Words extends Text implements Stack.Tall
	{
		private final boolean ink;

		Words(String text, Font font, Color color)
		{
			super(text, font, color);
			ink = color == Art.INK || color == Art.INK_TITLE;
		}

		@Override public int heightFor(int width)
		{
			return Type.wrap(getFont(), getText(), width).size() * Type.leading(getFont());
		}

		@Override public Dimension getPreferredSize()
		{
			int wide = getWidth() > 0 ? getWidth() : 180;
			return new Dimension(wide, heightFor(wide));
		}

		@Override protected void paintComponent(Graphics graphics)
		{
			Graphics2D g = Kit.brush(graphics);
			int y = 0, lead = Type.leading(getFont());
			for (String line : Type.wrap(getFont(), getText(), getWidth()))
			{
				int x = getHorizontalAlignment() == CENTER ? (getWidth() - Type.width(getFont(), line)) / 2 : 0;
				int base = Type.middle(getFont(), y, lead);
				if (ink) Type.ink(g, getFont(), line, x, base, getForeground());
				else Type.draw(g, getFont(), line, x, base, getForeground());
				y += lead;
			}
			g.dispose();
		}
	}

	static Text label(String text, Font font, Color color)
	{
		return new Text(text, font, color);
	}

	static Text wrap(String text, Font font, Color color)
	{
		return new Words(text, font, color);
	}

	/** Text on the left, a value on the right. */
	static JPanel row(String left, String right, Color rightColor)
	{
		return row(label(left, Art.small(), Art.LABEL), label(right, Art.small(), rightColor));
	}

	static JPanel row(JComponent left, JComponent right)
	{
		JPanel p = new JPanel(new BorderLayout(GAP, 0));
		p.setOpaque(false);
		p.add(left, BorderLayout.CENTER);
		p.add(right, BorderLayout.EAST);
		return p;
	}

	/** A figure on a stone: what it is, how much, and a remark. Two or three of these share a row. */
	static JPanel tile(String caption, String value, String sub, Color color)
	{
		JPanel p = new JPanel(null)
		{
			@Override public void doLayout()
			{
				int y = 6, spare = getHeight() - getPreferredSize().height;
				y += spare / 2;
				for (Component c : getComponents())
				{
					int h = c.getPreferredSize().height;
					c.setBounds(3, y, getWidth() - 6, h);
					y += h + 1;
				}
			}

			@Override public Dimension getPreferredSize()
			{
				int h = 11;
				for (Component c : getComponents()) h += c.getPreferredSize().height + 1;
				return new Dimension(60, h);
			}

			@Override protected void paintComponent(Graphics graphics)
			{
				Graphics2D g = Kit.brush(graphics);
				Kit.KIT.lit(g, look -> Kit.KIT.art.button(g, 0, 0, getWidth(), getHeight(), false, false, look));
				g.dispose();
			}
		};
		p.setOpaque(false);
		p.add(label(caption, Art.small(), Art.LABEL).centred());
		p.add(label(value, Type.width(Art.bold(), value) < 56 ? Art.bold() : Art.small(), color).centred());
		if (sub != null) p.add(label(sub, Art.small(), Art.MUTED).centred());
		return p;
	}

	static JPanel tiles(JComponent... tiles)
	{
		JPanel p = new JPanel(new GridLayout(1, tiles.length, 2, 0));
		p.setOpaque(false);
		for (JComponent t : tiles)
		{
			p.add(t);
		}
		return p;
	}

	/** Progress in the game's own green and grey, filled to {@code value} (0..1). */
	static JComponent bar(double value, String text)
	{
		return new Bar(value, text, Glow.PLAIN);
	}

	enum Glow { PLAIN, GAINING, IDLE }

	static final class Bar extends JComponent
	{
		/** One soft pass of light, then a rest. */
		private static final long CYCLE = 4_000, SWEEP = 1_800;
		private final double value;
		final String text;
		final Glow glow;

		Bar(double value, String text, Glow glow)
		{
			this.value = Math.max(0, Math.min(1, value));
			this.text = text;
			this.glow = glow;
			setPreferredSize(new Dimension(10, 18));
			setMinimumSize(getPreferredSize());
			getAccessibleContext();
		}

		/** Where the light is, from 0 to 1 along the fill, or -1 while it rests. */
		static double sweep(long millis)
		{
			long at = Math.floorMod(millis, CYCLE);
			return at < SWEEP ? at / (double) SWEEP : -1;
		}

		@Override
		protected void paintComponent(Graphics graphics)
		{
			Graphics2D g = Kit.brush(graphics);
			int w = getWidth(), h = getHeight(), full = (int) Math.round((w - 2) * value);
			g.setColor(Color.BLACK);
			g.fillRect(0, 0, w, h);
			Kit.KIT.art.progress(g, 1, 1, w - 2, h - 2, value);
			g.setColor(new Color(0, 0, 0, 90));
			g.fillRect(1 + full, 1, w - 2 - full, h - 2);
			double at = glow == Glow.GAINING && !Kit.KIT.motion.still() ? sweep(System.currentTimeMillis()) : -1;
			if (glow == Glow.IDLE)
			{
				g.setColor(new Color(112, 112, 112, 232));
				g.fillRect(1, 1, full, h - 2);
			}
			else if (at >= 0)
			{
				Graphics2D clip = (Graphics2D) g.create();
				clip.clipRect(1, 1, full, h - 2);
				float mid = (float) (1 - 26 + at * (full + 52));
				Color none = new Color(255, 255, 220, 0);
				clip.setPaint(new LinearGradientPaint(mid - 26, 0, mid + 26, 0, new float[]{0, .5f, 1},
					new Color[]{none, new Color(255, 255, 220, 105), none}));
				clip.fillRect(1, 1, full, h - 2);
				clip.dispose();
			}
			if (text != null) Type.centre(g, Type.SMALL, Type.fit(Type.SMALL, text, w - 6), w / 2, Type.middle(Type.SMALL, 0, h),
				glow == Glow.IDLE ? Art.MUTED : Art.TEXT);
			g.dispose();
		}
	}

	/** A heading that shows or hides its content when clicked; the caller keeps the state across redraws. */
	static JComponent collapsible(String title, boolean open, Runnable toggle, JComponent content)
	{
		Stack s = Stack.column(4);
		JLabel head = heading((open ? "▾ " : "▸ ") + title);
		head.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		head.setToolTipText(open ? "Hide" : "Show");
		clickable(head, toggle);
		s.add(head);
		if (open)
		{
			s.add(content);
		}
		return s;
	}

	/** One line with its total. With something behind it, an arrow shows that a click opens it. */
	static JComponent fold(String title, String value, Color tone, boolean opens, boolean open, Runnable toggle)
	{
		JPanel line = new JPanel(new BorderLayout(4, 0))
		{
			@Override protected void paintComponent(Graphics graphics)
			{
				Graphics2D g = Kit.brush(graphics);
				Widgets.sunk(g, getWidth(), getHeight());
				boolean hot = Boolean.TRUE.equals(getClientProperty("hot")) || hasFocus();
				if (hot)
				{
					g.setColor(new Color(255, 255, 255, 22));
					g.fillRect(1, 1, getWidth() - 2, getHeight() - 2);
				}
				for (int i = 0; opens && i < 4; i++)
				{
					g.setColor(hot ? Art.TEXT : Art.LABEL);
					if (open) g.fillRect(6 + i, 9 + i, 8 - 2 * i, 1);
					else g.fillRect(8 + i, 7 + i, 1, 8 - 2 * i);
				}
				g.dispose();
			}
		};
		line.setOpaque(false);
		line.setBorder(new EmptyBorder(4, opens ? 18 : 6, 5, 6));
		line.add(label(title, Art.small(), Art.LABEL), BorderLayout.CENTER);
		line.add(label(value, Art.small(), tone), BorderLayout.EAST);
		line.getAccessibleContext().setAccessibleName(title + ", " + value + (opens ? open ? ". Click to hide" : ". Click to show what was used" : ""));
		if (opens) clickable(line, toggle);
		return line;
	}

	/** A small line of recent values, the latest on the right. */
	static JComponent sparkline(java.util.List<Double> values, Color color)
	{
		JComponent c = new JComponent()
		{
			@Override
			protected void paintComponent(Graphics graphics)
			{
				if (values.size() < 2)
				{
					return;
				}
				Graphics2D g = Kit.brush(graphics);
				int w = getWidth() - 7, h = getHeight() - 7;
				double max = values.stream().mapToDouble(Double::doubleValue).max().orElse(1);
				double min = values.stream().mapToDouble(Double::doubleValue).min().orElse(0);
				double span = Math.max(1e-9, max - min);
				int[] x = new int[values.size()], y = new int[values.size()];
				for (int i = 0; i < x.length; i++)
				{
					x[i] = 3 + w * i / (x.length - 1);
					y[i] = 3 + (int) Math.round(h - h * (values.get(i) - min) / span);
				}
				g.setColor(new Color(0, 0, 0, 120));
				g.translate(1, 1);
				g.drawPolyline(x, y, x.length);
				g.translate(-1, -1);
				g.setColor(color);
				g.drawPolyline(x, y, x.length);
				g.setColor(Art.GOLD);
				g.fillRect(x[x.length - 1] - 1, y[x.length - 1] - 1, 3, 3);
				g.dispose();
			}
		};
		c.setPreferredSize(new Dimension(10, 30));
		c.setMinimumSize(c.getPreferredSize());
		return c;
	}

	/** An orange heading with a line cut into the stone on both sides. */
	static JLabel heading(String text)
	{
		return new Text(text, Art.bold(), Art.LABEL)
		{
			@Override public Dimension getPreferredSize()
			{
				return new Dimension(180, 22);
			}

			@Override protected void paintComponent(Graphics graphics)
			{
				Graphics2D g = Kit.brush(graphics);
				boolean folds = text.startsWith("▾ ") || text.startsWith("▸ "), hot = Boolean.TRUE.equals(getClientProperty("hot"));
				String line = Type.fit(Type.BOLD, folds ? text.substring(2) : text, getWidth() - (folds ? 34 : 8));
				int w = getWidth(), left = (w - Type.width(Type.BOLD, line)) / 2 - 7, y = Type.middle(Type.BOLD, 2, 20);
				if (left > 4)
				{
					Kit.groove(g, 0, 12, left);
					Kit.groove(g, w - left + (folds ? 11 : 0), 12, left - (folds ? 11 : 0));
				}
				Color ink = hot || hasFocus() ? Art.TEXT : Art.LABEL;
				Type.centre(g, Type.BOLD, line, w / 2, y, ink);
				// A small arrow says that there is more, or that it can go away.
				for (int pass = 1; folds && pass >= 0; pass--)
				{
					g.setColor(pass == 1 ? Color.BLACK : ink);
					int x = w - left + pass, top = 9 + pass;
					for (int i = 0; i < 4; i++)
					{
						if (text.startsWith("▾")) g.fillRect(x + i, top + i + 1, 8 - 2 * i, 1);
						else g.fillRect(x + 2 + i, top + i - 1, 1, 8 - 2 * i);
					}
				}
				g.dispose();
			}
		};
	}

	/** A stone button. */
	static JButton button(String text, Runnable action)
	{
		return new Slab(text, action);
	}

	private static final class Slab extends Tap implements Stack.Tall
	{
		Slab(String text, Runnable action)
		{
			super(Kit.KIT, text, action);
			setPreferredSize(new Dimension(90, 26));
		}

		@Override public int heightFor(int width)
		{
			return 26;
		}

		@Override void draw(Graphics2D g, int w, int h)
		{
			ui.lit(g, look -> ui.art.button(g, 0, 0, w, h, false, hot(), look));
			Font font = Type.width(Type.PLAIN, getText()) <= w - 10 ? Type.PLAIN : Type.SMALL;
			Type.centre(g, font, Type.fit(font, getText(), w - 8), w / 2, Type.middle(font, 0, h), hot() ? Kit.WHITE : Kit.ORANGE);
			if (ringed()) Kit.ring(g, 3, 3, w - 6, h - 6);
		}
	}

	/** One line of a list that opens when clicked. */
	static final class Entry extends JPanel
	{
		Entry(LayoutManager layout)
		{
			super(layout);
			setOpaque(false);
			setBorder(new EmptyBorder(4, 4, 5, 4));
		}

		@Override
		protected void paintComponent(Graphics graphics)
		{
			Graphics2D g = Kit.brush(graphics);
			if (Boolean.TRUE.equals(getClientProperty("hot")) || hasFocus())
			{
				g.setColor(new Color(255, 255, 255, 18));
				g.fillRect(0, 0, getWidth(), getHeight());
			}
			Kit.groove(g, 0, getHeight() - 2, getWidth());
			g.dispose();
		}
	}

	/** Whoever had the keyboard before a line in this panel took it, usually the game. */
	private static Component typist;

	/** Remembers who to give the keyboard back to. */
	static void borrows(JTextField field)
	{
		field.addFocusListener(new java.awt.event.FocusAdapter()
		{
			@Override public void focusGained(java.awt.event.FocusEvent e)
			{
				Component from = e.getOppositeComponent();
				if (from != null && SwingUtilities.getAncestorOfClass(TrashPandaPanel.class, from) == null) typist = from;
			}
		});
	}

	/** Inspect only the components in the page being dismissed. */
	static boolean focusWithin(Component component)
	{
		if (component == null) return false;
		if (component.isFocusOwner()) return true;
		if (component instanceof Container)
			for (Component child : ((Container) component).getComponents())
				if (focusWithin(child)) return true;
		return false;
	}

	/** Restore the prior component only within the same window; otherwise let Swing handle traversal. */
	static void giveBack(Component leaving)
	{
		if (!focusWithin(leaving)) return;
		Component to = typist;
		typist = null;
		Window window = SwingUtilities.getWindowAncestor(leaving);
		if (window != null && to != null && to.isShowing() && SwingUtilities.getWindowAncestor(to) == window)
			to.requestFocusInWindow();
	}

	/** Lights up under the pointer, and runs an action on a left click or from the keyboard. */
	static void clickable(JComponent c, Runnable action)
	{
		Runnable click = () ->
		{
			Kit.KIT.click.run();
			action.run();
		};
		c.setFocusable(true);
		for (String key : new String[]{"ENTER", "SPACE"}) c.getInputMap().put(KeyStroke.getKeyStroke(key), "activate");
		c.getActionMap().put("activate", new AbstractAction()
		{
			@Override public void actionPerformed(java.awt.event.ActionEvent e) { click.run(); }
		});
		c.addFocusListener(new java.awt.event.FocusAdapter()
		{
			@Override public void focusGained(java.awt.event.FocusEvent e)
			{
				c.scrollRectToVisible(new Rectangle(0, 0, c.getWidth(), c.getHeight()));
				c.repaint();
			}
			@Override public void focusLost(java.awt.event.FocusEvent e) { c.repaint(); }
		});
		c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		c.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (e.getButton() == MouseEvent.NOBUTTON || SwingUtilities.isLeftMouseButton(e))
				{
					click.run();
				}
			}

			@Override
			public void mouseEntered(MouseEvent e)
			{
				c.putClientProperty("hot", true);
				c.repaint();
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				c.putClientProperty("hot", false);
				c.repaint();
			}
		});
	}
}
