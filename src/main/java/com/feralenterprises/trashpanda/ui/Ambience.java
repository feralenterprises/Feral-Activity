package com.feralenterprises.trashpanda.ui;

import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;

/**
 * Weather for an area, drawn from the clock alone: no particle state, so it costs nothing while the panel is hidden.
 * Snow drifts down at Vorkath, embers rise at Yama, bubbles and mist hang over Zulrah's swamp, shadowy wisps
 * crawl through the Nightmare's sanctuary.
 */
final class Ambience
{
	private Ambience()
	{
	}

	/** A repeatable pseudo-random number in [0, 1) for particle {@code i} and channel {@code k}. */
	private static double rnd(int i, int k)
	{
		double v = Math.sin(i * 12.9898 + k * 78.233) * 43758.5453;
		return v - Math.floor(v);
	}

	/** Paints the area's weather over a rectangle; {@code strength} scales its opacity (0..1). */
	static void paint(Graphics2D g, Theme t, int x, int y, int w, int h, long now, float strength)
	{
		if (w <= 0 || h <= 0)
		{
			return;
		}
		Graphics2D g2 = Paint.smooth(g);
		g2.clipRect(x, y, w, h);
		g2.translate(x, y);
		String weather = t.getWeather() == null ? "dust" : t.getWeather();
		int count = Math.max(8, w * h / 2600);
		double s = now / 1000.0;
		switch (weather)
		{
			case "snow":
				for (int i = 0; i < count; i++)
				{
					double speed = 14 + rnd(i, 1) * 22;
					double py = (rnd(i, 2) * (h + 20) + s * speed) % (h + 20) - 10;
					double px = rnd(i, 3) * w + Math.sin(s * 0.8 + i) * 9;
					float size = (float) (1.5 + rnd(i, 4) * 2.2);
					dot(g2, px, py, size, new Color(235, 245, 255), (int) (strength * (120 + rnd(i, 5) * 110)));
				}
				break;
			case "embers":
				for (int i = 0; i < count; i++)
				{
					double speed = 18 + rnd(i, 1) * 30;
					double phase = ((rnd(i, 2) * (h + 20) + s * speed) % (h + 20)) / (h + 20);
					double py = h + 10 - phase * (h + 20);
					double px = rnd(i, 3) * w + Math.sin(s * 1.7 + i * 2) * 6;
					float size = (float) (1.2 + rnd(i, 4) * 1.8);
					int flicker = (int) (40 * Math.sin(s * 9 + i));
					Color c = new Color(255, 120 + (int) (rnd(i, 5) * 110), 40);
					dot(g2, px, py, size, c, (int) (strength * (170 + flicker) * Math.sin(Math.PI * phase)));
				}
				break;
			case "bubbles":
				mist(g2, t, w, h, s, strength);
				for (int i = 0; i < count / 2; i++)
				{
					double speed = 10 + rnd(i, 1) * 16;
					double phase = ((rnd(i, 2) * (h + 20) + s * speed) % (h + 20)) / (h + 20);
					double py = h + 10 - phase * (h + 20);
					double px = rnd(i, 3) * w + Math.sin(s * 2 + i) * 4;
					float r = (float) (1.6 + rnd(i, 4) * 2.6);
					g2.setColor(Paint.alpha(t.getGlow(), (int) (strength * 150 * Math.sin(Math.PI * phase))));
					g2.draw(new Ellipse2D.Double(px - r, py - r, 2 * r, 2 * r));
				}
				break;
			case "wisps":
				for (int i = 0; i < 6; i++)
				{
					double px = (rnd(i, 1) * w + s * (6 + rnd(i, 2) * 8)) % (w + 120) - 60;
					double py = rnd(i, 3) * h + Math.sin(s * 0.5 + i) * 12;
					float r = (float) (35 + rnd(i, 4) * 45);
					g2.setPaint(new RadialGradientPaint((float) px, (float) py, r, new float[]{0, 1},
						new Color[]{Paint.alpha(new Color(20, 8, 30), (int) (strength * 110)),
							Paint.alpha(new Color(20, 8, 30), 0)}));
					g2.fill(new Ellipse2D.Double(px - r, py - r, 2 * r, 2 * r));
				}
				for (int i = 0; i < count / 3; i++)
				{
					double py = (rnd(i, 2) * h + Math.sin(s * 0.7 + i) * 15 + h) % h;
					double px = (rnd(i, 3) * w + s * 5) % w;
					dot(g2, px, py, 1.6f, t.getGlow(), (int) (strength * (80 + 80 * Math.sin(s * 2 + i))));
				}
				break;
			case "spores":
				for (int i = 0; i < count; i++)
				{
					double py = (rnd(i, 2) * h - s * (4 + rnd(i, 1) * 6) % h + h) % h;
					double px = rnd(i, 3) * w + Math.sin(s * 0.6 + i) * 14;
					float size = (float) (1.5 + rnd(i, 4) * 2);
					int a = (int) (strength * (90 + 90 * Math.sin(s * 1.5 + i * 3)));
					glow(g2, px, py, size, t.getGlow(), a);
				}
				break;
			case "sand":
				g2.setStroke(new BasicStroke(1f));
				for (int i = 0; i < count; i++)
				{
					double speed = 50 + rnd(i, 1) * 60;
					double px = (rnd(i, 3) * (w + 40) + s * speed) % (w + 40) - 20;
					double py = rnd(i, 2) * h + Math.sin(s + i) * 4;
					g2.setColor(Paint.alpha(new Color(222, 190, 130), (int) (strength * (90 + rnd(i, 5) * 80))));
					g2.drawLine((int) px, (int) py, (int) (px + 4 + rnd(i, 4) * 5), (int) (py + 1));
				}
				break;
			case "leaves":
				for (int i = 0; i < count / 2; i++)
				{
					double speed = 12 + rnd(i, 1) * 14;
					double py = (rnd(i, 2) * (h + 20) + s * speed) % (h + 20) - 10;
					double px = rnd(i, 3) * w + Math.sin(s * 1.1 + i) * 14;
					Color c = rnd(i, 4) < 0.5 ? new Color(120, 160, 60) : new Color(190, 130, 50);
					leaf(g2, px, py, s * 1.5 + i, Paint.alpha(c, (int) (strength * 190)));
				}
				break;
			case "sparkle":
				for (int i = 0; i < count / 2; i++)
				{
					double life = (s * 0.6 + rnd(i, 1)) % 1.0;
					double px = rnd(i + (int) (s * 0.6 + rnd(i, 1)), 3) * w;
					double py = rnd(i + (int) (s * 0.6 + rnd(i, 1)), 2) * h;
					int a = (int) (strength * 230 * Math.sin(Math.PI * life));
					star(g2, px, py, 2.5 + 2 * Math.sin(Math.PI * life), Paint.alpha(new Color(255, 240, 190), a));
				}
				break;
			default:
				for (int i = 0; i < count / 2; i++)
				{
					double py = (rnd(i, 2) * h - s * (3 + rnd(i, 1) * 5) % h + h) % h;
					double px = rnd(i, 3) * w + Math.sin(s * 0.4 + i) * 10;
					dot(g2, px, py, 1.4f, t.getGlow(), (int) (strength * (60 + 60 * Math.sin(s + i))));
				}
				break;
		}
		g2.dispose();
	}

	private static void dot(Graphics2D g, double x, double y, float size, Color c, int alpha)
	{
		if (alpha <= 0)
		{
			return;
		}
		g.setColor(Paint.alpha(c, alpha));
		g.fill(new Ellipse2D.Double(x - size / 2, y - size / 2, size, size));
	}

	private static void glow(Graphics2D g, double x, double y, float size, Color c, int alpha)
	{
		if (alpha <= 0)
		{
			return;
		}
		float r = size * 3;
		g.setPaint(new RadialGradientPaint((float) x, (float) y, r, new float[]{0, 1},
			new Color[]{Paint.alpha(c, Math.min(255, alpha)), Paint.alpha(c, 0)}));
		g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
	}

	/** Low banks of mist sliding along the bottom. */
	private static void mist(Graphics2D g, Theme t, int w, int h, double s, float strength)
	{
		for (int i = 0; i < 4; i++)
		{
			double px = (rnd(i, 1) * w + s * (5 + i * 2)) % (w + 160) - 80;
			double py = h - 20 - rnd(i, 2) * h * 0.4;
			float r = (float) (60 + rnd(i, 3) * 40);
			g.setPaint(new RadialGradientPaint((float) px, (float) py, r, new float[]{0, 1},
				new Color[]{Paint.alpha(t.getGlow(), (int) (strength * 45)), Paint.alpha(t.getGlow(), 0)}));
			g.fill(new Ellipse2D.Double(px - r, py - r * 0.5, 2 * r, r));
		}
	}

	private static void leaf(Graphics2D g, double x, double y, double turn, Color c)
	{
		Path2D.Double p = new Path2D.Double();
		p.moveTo(0, -3);
		p.quadTo(2.5, 0, 0, 3);
		p.quadTo(-2.5, 0, 0, -3);
		Graphics2D g2 = (Graphics2D) g.create();
		g2.translate(x, y);
		g2.rotate(turn);
		g2.setColor(c);
		g2.fill(p);
		g2.dispose();
	}

	private static void star(Graphics2D g, double x, double y, double r, Color c)
	{
		g.setColor(c);
		g.setStroke(new BasicStroke(1f));
		g.draw(new java.awt.geom.Line2D.Double(x - r, y, x + r, y));
		g.draw(new java.awt.geom.Line2D.Double(x, y - r, x, y + r));
		g.fill(new Ellipse2D.Double(x - 1, y - 1, 2, 2));
	}
}
