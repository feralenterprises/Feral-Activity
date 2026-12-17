package com.feralenterprises.trashpanda.ui;

import java.awt.*;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

/** Drawing helpers for the redesigned panel: scenes, glows, gauges and engraved text. */
final class Paint
{
	/** Scaled scene crops, most recently used last; a sidebar only ever needs a handful at once. */
	private static final Map<String, BufferedImage> SCALED = new LinkedHashMap<String, BufferedImage>(32, 0.75f, true)
	{
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest)
		{
			return size() > 48;
		}
	};

	private Paint()
	{
	}

	static Graphics2D smooth(Graphics g)
	{
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		return g2;
	}

	static Color alpha(Color c, int a)
	{
		return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, a)));
	}

	/** Draws an image to cover a rectangle, cropped from {@code focusY} (0 top, 1 bottom), cached per size. */
	static void cover(Graphics2D g, BufferedImage img, int x, int y, int w, int h, double focusY)
	{
		if (img == null || w <= 0 || h <= 0)
		{
			return;
		}
		String key = System.identityHashCode(img) + ":" + w + "x" + h + ":" + focusY;
		BufferedImage scaled;
		synchronized (SCALED)
		{
			scaled = SCALED.get(key);
		}
		if (scaled == null)
		{
			double s = Math.max(w / (double) img.getWidth(), h / (double) img.getHeight());
			int sw = (int) Math.ceil(img.getWidth() * s);
			int sh = (int) Math.ceil(img.getHeight() * s);
			int ox = (sw - w) / 2;
			int oy = (int) ((sh - h) * focusY);
			scaled = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
			Graphics2D sg = scaled.createGraphics();
			sg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			sg.drawImage(img, -ox, -oy, sw, sh, null);
			sg.dispose();
			synchronized (SCALED)
			{
				SCALED.put(key, scaled);
			}
		}
		g.drawImage(scaled, x, y, null);
	}

	/** A scene backdrop toned into its theme, darkened towards the bottom and the edges so text stays legible. */
	static void backdrop(Graphics2D g, Theme t, int w, int h, double focusY, int darkness)
	{
		g.setColor(t.getInk());
		g.fillRect(0, 0, w, h);
		cover(g, t.getScene(), 0, 0, w, h, focusY);
		g.setPaint(new GradientPaint(0, 0, alpha(t.getInk(), darkness / 3), 0, h, alpha(t.getInk(), darkness)));
		g.fillRect(0, 0, w, h);
		float r = Math.max(w, h) * 0.75f;
		g.setPaint(new RadialGradientPaint(new Point2D.Float(w / 2f, h * 0.45f), r, new float[]{0.45f, 1f},
			new Color[]{alpha(Color.BLACK, 0), alpha(Color.BLACK, 150)}));
		g.fillRect(0, 0, w, h);
	}

	/** Text with a dark drop shadow, readable over any scene. */
	static void engraved(Graphics2D g, String s, float x, float y, Color c)
	{
		g.setColor(alpha(Color.BLACK, 200));
		g.drawString(s, x + 1, y + 1);
		g.setColor(c);
		g.drawString(s, x, y);
	}

	static void centred(Graphics2D g, String s, float cx, float y, Color c)
	{
		engraved(g, s, cx - g.getFontMetrics().stringWidth(s) / 2f, y, c);
	}

	/** A small badge on a tinted pill. */
	static void badge(Graphics2D g, String text, float x, float y, Color tint)
	{
		FontMetrics fm = g.getFontMetrics();
		int w = fm.stringWidth(text) + 16;
		int h = 15;
		Art.stretch(g, Art.pill(tint), Math.round(x), Math.round(y), w, h);
		g.setColor(new Color(255, 255, 255, 60));
		g.drawString(text, x + 8, y + 12);
		g.setColor(new Color(0x1A120A));
		g.drawString(text, x + 8, y + 11);
	}

	private static Theme blurTheme;
	private static BufferedImage blur;

	/**
	 * The area's scene as a soft, dark backdrop for the whole panel: covered to size, blurred and toned with the
	 * area's ink. Kept until the area or the panel size changes.
	 */
	static synchronized BufferedImage blurred(Theme t, int w, int h)
	{
		if (blur != null && blurTheme == t && blur.getWidth() == w && blur.getHeight() == h)
		{
			return blur;
		}
		int sw = Math.max(1, w / 4);
		int sh = Math.max(1, h / 4);
		BufferedImage small = new BufferedImage(sw, sh, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = small.createGraphics();
		g.setColor(t.getInk());
		g.fillRect(0, 0, sw, sh);
		if (t.getScene() != null)
		{
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			double s = Math.max(sw / (double) t.getScene().getWidth(), sh / (double) t.getScene().getHeight());
			int dw = (int) Math.ceil(t.getScene().getWidth() * s);
			int dh = (int) Math.ceil(t.getScene().getHeight() * s);
			g.drawImage(t.getScene(), (sw - dw) / 2, (sh - dh) / 2, dw, dh, null);
		}
		g.dispose();
		float[] k = new float[25];
		java.util.Arrays.fill(k, 1 / 25f);
		java.awt.image.ConvolveOp op = new java.awt.image.ConvolveOp(new java.awt.image.Kernel(5, 5, k),
			java.awt.image.ConvolveOp.EDGE_NO_OP, null);
		small = op.filter(op.filter(small, null), null);
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(small, 0, 0, w, h, null);
		g.setPaint(new GradientPaint(0, 0, alpha(t.getInk(), 120), 0, h, alpha(Color.BLACK, 200)));
		g.fillRect(0, 0, w, h);
		g.dispose();
		blurTheme = t;
		blur = out;
		return out;
	}
}
