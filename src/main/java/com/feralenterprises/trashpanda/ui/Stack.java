package com.feralenterprises.trashpanda.ui;

import java.awt.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Lays its children top to bottom at full width. As a card it paints the stone frame; as a page it fills the
 * scroll view's width so nothing ever scrolls sideways.
 */
class Stack extends JPanel implements Scrollable
{
	private final boolean framed;
	private boolean parchment;
	private int gap;

	Stack(boolean framed, int gap)
	{
		this.framed = framed;
		this.gap = gap;
		setLayout(new Column());
		setOpaque(false);
		setBackground(Art.CARD);
		setBorder(framed ? new EmptyBorder(9, 10, 9, 10) : new EmptyBorder(0, 0, 0, 0));
	}

	/** A stone-framed card. */
	static Stack card()
	{
		return new Stack(true, 4);
	}

	/** A parchment note in a bronze frame, for reading matter. Use {@link Art#INK} for its text. */
	static Stack parchment()
	{
		Stack s = new Stack(true, 4);
		s.parchment = true;
		s.setBorder(new EmptyBorder(10, 11, 10, 11));
		return s;
	}

	/** A plain column. */
	static Stack column(int gap)
	{
		return new Stack(false, gap);
	}

	Stack add(JComponent c)
	{
		super.add(c);
		return this;
	}

	/** Kept for readability at call sites; the column already packs to the top. */
	Stack end()
	{
		return this;
	}

	void reset()
	{
		removeAll();
	}

	/** Every child gets the full width and its preferred height, top to bottom. */
	private final class Column implements LayoutManager
	{
		@Override
		public void addLayoutComponent(String name, Component comp)
		{
		}

		@Override
		public void removeLayoutComponent(Component comp)
		{
		}

		@Override
		public Dimension preferredLayoutSize(Container parent)
		{
			Insets in = parent.getInsets();
			int width = parent.getWidth() > 0 ? parent.getWidth() : 200;
			int inner = width - in.left - in.right;
			int h = in.top + in.bottom;
			Component[] kids = parent.getComponents();
			for (int i = 0; i < kids.length; i++)
			{
				h += height(kids[i], inner) + (i > 0 ? gap : 0);
			}
			return new Dimension(width, h);
		}

		@Override
		public Dimension minimumLayoutSize(Container parent)
		{
			return preferredLayoutSize(parent);
		}

		@Override
		public void layoutContainer(Container parent)
		{
			Insets in = parent.getInsets();
			int inner = parent.getWidth() - in.left - in.right;
			int y = in.top;
			for (Component c : parent.getComponents())
			{
				int h = height(c, inner);
				c.setBounds(in.left, y, inner, h);
				y += h + gap;
			}
		}

		/** Preferred height at a given width, so nested columns and wrapped text size correctly. */
		private int height(Component c, int width)
		{
			if (c instanceof Stack && c.getWidth() != width)
			{
				c.setSize(width, c.getHeight());
			}
			return c.getPreferredSize().height;
		}
	}

	@Override
	protected void paintComponent(Graphics g)
	{
		if (!framed)
		{
			return;
		}
		Graphics2D g2 = (Graphics2D) g.create();
		int w = getWidth();
		int h = getHeight();
		int inset = parchment ? 4 : 3;
		Paint.cover(g2, parchment ? Art.PARCHMENT : Art.SLATE, inset, inset, w - 2 * inset, h - 2 * inset, 0.5);
		if (!parchment)
		{
			// Darken the slate towards the bottom so light text always reads.
			g2.setPaint(new GradientPaint(0, 0, new Color(10, 8, 6, 90), 0, h, new Color(10, 8, 6, 170)));
			g2.fillRect(inset, inset, w - 2 * inset, h - 2 * inset);
			if (Theme.area != null)
			{
				// The area's colour soaks into the slate: icy at Vorkath, swamp-green at Zulrah.
				g2.setColor(Paint.alpha(Theme.area.getInk(), 120));
				g2.fillRect(inset, inset, w - 2 * inset, h - 2 * inset);
				g2.setPaint(new GradientPaint(0, 0, Paint.alpha(Theme.area.getGlow(), 26), 0, h / 2f,
					Paint.alpha(Theme.area.getGlow(), 0)));
				g2.fillRect(inset, inset, w - 2 * inset, h / 2);
			}
			// A slim bronze rim: lighter than the stone blocks, so cards stop competing with their content.
			Art.nine(g2, Art.FRAME_BRONZE, Art.BRONZE_CORNER, 6, 0, 0, w, h, false);
		}
		else
		{
			Art.nine(g2, Art.FRAME_BRONZE, Art.BRONZE_CORNER, 0, 0, w, h, false);
		}
		g2.dispose();
	}

	@Override
	public Dimension getPreferredScrollableViewportSize()
	{
		return getPreferredSize();
	}

	@Override
	public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction)
	{
		return 16;
	}

	@Override
	public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction)
	{
		return visible.height - 32;
	}

	@Override
	public boolean getScrollableTracksViewportWidth()
	{
		return true;
	}

	@Override
	public boolean getScrollableTracksViewportHeight()
	{
		return getParent() instanceof JViewport && getParent().getHeight() > getPreferredSize().height;
	}
}
