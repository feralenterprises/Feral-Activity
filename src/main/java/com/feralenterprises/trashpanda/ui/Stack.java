package com.feralenterprises.trashpanda.ui;

import java.awt.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Lays its children top to bottom at full width. A section leaves a little air above and below; a sheet of parchment
 * is the paper of the game's chatbox.
 */
class Stack extends JPanel
{
	/** A part whose height follows from the width it is given. */
	interface Tall
	{
		int heightFor(int width);
	}

	private boolean parchment;
	private final int gap;

	Stack(int gap)
	{
		this.gap = gap;
		setLayout(new Column());
		setOpaque(false);
		setBorder(new EmptyBorder(0, 0, 0, 0));
	}

	/** One section of a page. */
	static Stack card()
	{
		Stack s = new Stack(4);
		s.setBorder(new EmptyBorder(0, 4, 2, 4));
		return s;
	}

	/** Paper, for reading matter. Use {@link Art#INK} for its text. */
	static Stack parchment()
	{
		Stack s = new Stack(4);
		s.parchment = true;
		s.setBorder(new EmptyBorder(11, 13, 13, 13));
		return s;
	}

	/** A plain column. */
	static Stack column(int gap)
	{
		return new Stack(gap);
	}

	Stack add(JComponent c)
	{
		super.add(c);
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
			if (c instanceof Tall)
			{
				return ((Tall) c).heightFor(width);
			}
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
		if (!parchment)
		{
			return;
		}
		Graphics2D g2 = Kit.brush(g);
		Kit.KIT.art.paper(g2, 0, 0, getWidth(), getHeight());
		g2.dispose();
	}
}
