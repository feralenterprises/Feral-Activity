package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.feralenterprises.trashpanda.tracker.ActivityTracker;
import java.awt.*;
import java.awt.event.HierarchyEvent;
import javax.swing.Timer;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.Map;
import java.util.function.IntToLongFunction;
import java.util.function.IntPredicate;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.PluginPanel;

/** The sidebar: a lantern-lit header, three tabs and a scrolling page. All methods run on the Swing thread. */
public class TrashPandaPanel extends PluginPanel
{
	/** What the panel asks the plugin to do for the player. */
	public interface Actions
	{
		/** Adds or removes a drop received before tracking began. */
		void mark(String encounter, int itemId, boolean add);

		default void syncLog() { }

		default void importLoot() { }

	}

	private enum Tab
	{
		NOW, BOSSES, HISTORY
	}

	private final NowView now;
	private final BossesView bosses;
	private final HistoryView history;
	private final Header header = new Header();
	private final JScrollPane scroll;
	private final JPanel tabs = new JPanel(new GridLayout(1, 3, 3, 0));
	private Tab tab = Tab.NOW;

	/** Drives the lantern, the embers and the live pulse; runs only while the panel is on screen. */
	private final Timer animation = new Timer(40, e -> animate());
	private long lastFullPaint;

	private Character data;
	private Session live;
	private ActivityTracker.State state = ActivityTracker.State.PAUSED;
	private Map<String, Long> totalXp = Collections.emptyMap();

	public TrashPandaPanel(ItemManager items, SkillIconManager skillIcons, DropTable table,
		IntToLongFunction prices, IntPredicate knownPotion, Actions actions)
	{
		super(false);
		now = new NowView(items, skillIcons, table, prices, knownPotion);
		bosses = new BossesView(items, table, actions);
		bosses.onArea(this::area);
		history = new HistoryView(items, skillIcons, prices);

		setLayout(new BorderLayout());
		setBackground(Art.BACKGROUND);
		JPanel top = new JPanel(new BorderLayout(0, 4));
		top.setOpaque(false);
		top.setBorder(new EmptyBorder(0, 0, 6, 0));
		top.add(header, BorderLayout.NORTH);
		tabs.setOpaque(false);
		tabs.setBorder(new EmptyBorder(0, 6, 0, 6));
		top.add(tabs, BorderLayout.CENTER);
		add(top, BorderLayout.NORTH);

		scroll = new JScrollPane();
		scroll.setBorder(new EmptyBorder(0, 6, 6, 6));
		scroll.setOpaque(false);
		scroll.getViewport().setOpaque(false);
		scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		add(scroll, BorderLayout.CENTER);

		animation.setCoalesce(true);
		addHierarchyListener(e ->
		{
			if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0)
			{
				if (isShowing())
				{
					animation.start();
					refresh();
				}
				else
				{
					animation.stop();
				}
			}
		});
		select(Tab.NOW);
		now.onRedraw(this::refresh);
	}

	private void animate()
	{
		if (!isShowing())
		{
			return;
		}
		long frameNanos = System.nanoTime();
		if (Theme.area != null && frameNanos - lastFullPaint >= 100_000_000L)
		{
			// The scene-wide weather is expensive. The smaller light and hero repaints can run faster.
			lastFullPaint = frameNanos;
			repaint();
			return;
		}
		header.repaint();
		JComponent hero = now.hero();
		if (tab == Tab.NOW && hero != null && live != null)
		{
			hero.repaint();
		}
	}

	private void buildTabs()
	{
		tabs.removeAll();
		tabs.add(tabButton(Tab.NOW, "Now", Art.TAB_NOW));
		tabs.add(tabButton(Tab.BOSSES, "Bosses", Art.TAB_BOSSES));
		tabs.add(tabButton(Tab.HISTORY, "History", Art.TAB_HISTORY));
		tabs.revalidate();
		tabs.repaint();
	}

	private JComponent tabButton(Tab t, String text, BufferedImage icon)
	{
		boolean active = tab == t;
		JLabel b = new JLabel(text, icon == null ? null : new HalfIcon(icon, 26), SwingConstants.CENTER)
		{
			private boolean hover;

			{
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

					@Override
					public void mouseClicked(java.awt.event.MouseEvent e)
					{
						select(t);
					}
				});
			}

			@Override
			protected void paintComponent(Graphics g)
			{
				String state = active ? "normal" : hover ? "dark" : "dim";
				Art.nine((Graphics2D) g, Art.plaque("stone", state), Art.PLAQUE_CORNER, 0, 0, getWidth(), getHeight(),
					true);
				if (active)
				{
					Graphics2D g2 = Paint.smooth(g);
					g2.setPaint(new RadialGradientPaint(getWidth() / 2f, getHeight() * 0.4f, getWidth() * 0.6f,
						new float[]{0, 1}, new Color[]{new Color(255, 200, 110, 60), new Color(255, 200, 110, 0)}));
					g2.fillRect(0, 0, getWidth(), getHeight());
					g2.dispose();
				}
				super.paintComponent(g);
			}
		};
		b.setVerticalTextPosition(SwingConstants.BOTTOM);
		b.setHorizontalTextPosition(SwingConstants.CENTER);
		b.setFont(Art.small());
		b.setForeground(active ? Art.GOLD : Art.MUTED);
		b.setBorder(new EmptyBorder(5, 0, 6, 0));
		b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		return b;
	}

	@Override
	protected void paintComponent(Graphics g)
	{
		Graphics2D g2 = (Graphics2D) g.create();
		int w = getWidth();
		int h = getHeight();
		if (Theme.area != null)
		{
			g2.drawImage(Paint.blurred(Theme.area, w, h), 0, 0, null);
		}
		else
		{
			Paint.cover(g2, Art.LEATHER, 0, 0, w, h, 0);
			g2.setPaint(new GradientPaint(0, 0, new Color(0, 0, 0, 40), 0, h, new Color(0, 0, 0, 120)));
			g2.fillRect(0, 0, w, h);
		}
		g2.dispose();
	}

	private void select(Tab t)
	{
		tab = t;
		buildTabs();
		JComponent view = t == Tab.NOW ? now.component() : t == Tab.BOSSES ? bosses.component() : history.component();
		if (scroll.getViewport().getView() != view)
		{
			scroll.setViewportView(view);
			scroll.getVerticalScrollBar().setValue(0);
		}
		refresh();
	}

	private void refresh()
	{
		area();
		switch (tab)
		{
			case NOW:
				now.show(live, state, totalXp, data);
				break;
			case BOSSES:
				bosses.show(data);
				break;
			case HISTORY:
				history.show(data);
				break;
		}
	}

	/**
	 * Follows the area the page is about: the boss or skill being done on Now, the boss being viewed on Bosses.
	 * The whole panel takes on its scene, colours and weather.
	 */
	private void area()
	{
		Theme next = null;
		String place = null;
		if (tab == Tab.NOW && live != null)
		{
			next = Theme.of(live);
		}
		else if (tab == Tab.BOSSES && bosses.area() != null)
		{
			next = bosses.area();
			place = bosses.selected();
		}
		boolean changed = next != Theme.area;
		Theme.area = next;
		header.place(place);
		if (changed)
		{
			header.update(data, live);
			repaint();
		}
	}

	@Override
	protected void paintChildren(Graphics g)
	{
		super.paintChildren(g);
		if (Theme.area != null)
		{
			Rectangle r = scroll.getBounds();
			Ambience.paint((Graphics2D) g, Theme.area, r.x, r.y, r.width, r.height, System.currentTimeMillis(), 0.55f);
		}
	}

	/** A fresh copy of the character's saved record, or null when logged out. */
	public void show(Character data, Session live, ActivityTracker.State state, Map<String, Long> totalXp)
	{
		this.data = data;
		this.live = live;
		this.state = state;
		this.totalXp = totalXp;
		header.update(data, live);
		refresh();
	}

	/** The current session, a few times a second. Only the Now page and the header follow it. */
	public void live(Session live, ActivityTracker.State state, Map<String, Long> totalXp)
	{
		this.live = live;
		this.state = state;
		this.totalXp = totalXp;
		if (tab == Tab.NOW)
		{
			area();
		}
		header.update(data, live);
		if (tab == Tab.NOW && isShowing())
		{
			now.show(live, state, totalXp, data);
		}
	}

	/** The banner with the character's name and what they are doing. */
	private static final class Header extends JComponent
	{
		private String name = "Feral Activity";
		private String headline = "Not logged in";
		private boolean active;
		private Theme theme = Theme.idle();
		private String place;

		void place(String p)
		{
			place = p;
		}

		Header()
		{
			setPreferredSize(new Dimension(PANEL_WIDTH, 100));
		}

		void update(Character data, Session live)
		{
			String n = data == null || data.getName() == null ? "Feral Activity" : data.getName();
			String d = place != null ? place : data == null ? "Not logged in"
				: live == null ? "Resting at camp" : NowView.title(live, data);
			boolean a = live != null && System.currentTimeMillis() - live.getEnd() < 20_000;
			Theme t = Theme.area != null ? Theme.area : live == null ? Theme.idle() : Theme.of(live);
			if (!n.equals(name) || !d.equals(headline) || a != active || t != theme)
			{
				name = n;
				headline = d;
				active = a;
				theme = t;
				repaint();
			}
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = Paint.smooth(g);
			int w = getWidth();
			int plate = 24;
			int bh = getHeight() - plate - 2;
			long now = System.currentTimeMillis();
			// The scene of what you are doing, framed in bronze, with motes drifting up in its light.
			Graphics2D scene = (Graphics2D) g2.create();
			scene.clipRect(3, 3, w - 6, bh - 4);
			Paint.backdrop(scene, theme, w, bh, 0.45, 120);
			Ambience.paint(scene, theme, 0, 0, w, bh, now, 1f);
			scene.setFont(Art.big(15f));
			Paint.engraved(scene, Widgets.fit(scene, headline, w - 24), 11, bh - 12, theme.getText());
			scene.dispose();
			Art.nine(g2, Art.FRAME_BRONZE, Art.BRONZE_CORNER, 0, 0, w, bh, false);
			// The nameplate: a slim stone plaque under the scene.
			Art.nine(g2, Art.plaque("stone", "dim"), Art.PLAQUE_CORNER, 2, bh + 1, w - 4, plate, true);
			int iy = bh + 1 + (plate - 16) / 2;
			if (Art.ICON != null)
			{
				g2.drawImage(Art.ICON, 9, iy, 16, 16, null);
			}
			g2.setFont(Art.bold());
			FontMetrics fm = g2.getFontMetrics();
			int ty = bh + 1 + (plate + fm.getAscent() - fm.getDescent()) / 2;
			int right = active ? 60 : 10;
			Paint.engraved(g2, Widgets.fit(g2, name, w - 30 - right), 29, ty, Art.GOLD);
			if (active)
			{
				g2.setFont(Art.small());
				Paint.badge(g2, "   LIVE", w - 56, bh + 1 + (plate - 15) / 2f, new Color(0xE06A50));
				g2.setColor(Paint.alpha(new Color(0x8A1A10), 120 + (int) (135 * Widgets.pulse())));
				g2.fill(new java.awt.geom.Ellipse2D.Float(w - 48, bh + 1 + (plate - 15) / 2f + 4, 7, 7));
			}
			g2.dispose();
		}
	}

	/** Draws a large image at a fixed height, smoothly, so twice-size art stays crisp. */
	private static final class HalfIcon implements Icon
	{
		private final BufferedImage img;
		private final int w;
		private final int h;

		HalfIcon(BufferedImage img, int height)
		{
			this.img = img;
			this.h = height;
			this.w = Math.round(height * img.getWidth() / (float) img.getHeight());
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y)
		{
			Art.draw((Graphics2D) g, img, x, y, w, h);
		}

		@Override
		public int getIconWidth()
		{
			return w;
		}

		@Override
		public int getIconHeight()
		{
			return h;
		}
	}
}
