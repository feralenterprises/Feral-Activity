package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.TrashPandaPlugin;
import com.feralenterprises.trashpanda.odds.DropTable;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.ImageUtil;

/** The Trash Panda look: colours, fonts and the bundled artwork. */
public final class Art
{
	public static final Color BACKGROUND = new Color(0x1B1713);
	public static final Color CARD = new Color(0x27211A);
	public static final Color CARD_HOVER = new Color(0x332A20);
	public static final Color INSET = new Color(0x15120F);
	public static final Color TEXT = new Color(0xE8D9B5);
	public static final Color MUTED = new Color(0xA39882);
	public static final Color FAINT = new Color(0x6E6556);
	public static final Color GOLD = new Color(0xE0A93B);
	public static final Color GREEN = new Color(0x7FBF5A);
	public static final Color RED = new Color(0xD0624A);
	public static final Color BLUE = new Color(0x6FA8DC);
	public static final Color PURPLE = new Color(0xB48EDB);

	public static BufferedImage ICON;
	public static BufferedImage TAB_NOW;
	public static BufferedImage TAB_BOSSES;
	public static BufferedImage TAB_HISTORY;
	public static BufferedImage SLOT;
	public static BufferedImage SLOT_GLOW;
	public static BufferedImage PILL;
	public static BufferedImage DIVIDER;
	public static BufferedImage TROUGH;
	public static BufferedImage MASCOT_SLEEP;
	public static BufferedImage MASCOT_CHEER;
	private static final Map<String, BufferedImage> BARS = new HashMap<>();
	private static final Map<Integer, BufferedImage> TINTED = new HashMap<>();

	/** Painted frames and textures, stored at twice their drawn size so they stay sharp on high-DPI screens. */
	public static BufferedImage FRAME_STONE;
	public static BufferedImage FRAME_BRONZE;
	public static BufferedImage LEATHER;
	public static BufferedImage PARCHMENT;
	public static BufferedImage SLATE;
	private static final Map<String, BufferedImage> PLAQUES = new HashMap<>();
	/** Corner sizes of the frames and plaques, in their image's pixels. */
	static final int STONE_CORNER = 32;
	static final int BRONZE_CORNER = 20;
	static final int PLAQUE_CORNER = 14;
	/** Ink colour for text on parchment. */
	public static final Color INK = new Color(0x3B2A14);
	public static final Color INK_SOFT = new Color(0x6B5333);

	private static final Map<String, Optional<BufferedImage>> PORTRAITS = new HashMap<>();

	private Art()
	{
	}

	public static void load()
	{
		ICON = image("art/icon.png");
		TAB_NOW = image("ui/tab-now.png");
		TAB_BOSSES = image("ui/tab-bosses.png");
		TAB_HISTORY = image("ui/tab-history.png");
		SLOT = image("ui/slot.png");
		SLOT_GLOW = image("ui/slot-glow.png");
		PILL = image("ui/pill.png");
		DIVIDER = image("ui/divider.png");
		TROUGH = image("ui/bar-trough.png");
		MASCOT_SLEEP = image("ui/mascot-sleep.png");
		MASCOT_CHEER = image("ui/mascot-cheer.png");
		for (String c : new String[]{"gold", "green", "blue", "red"})
		{
			BARS.put(c, image("ui/bar-" + c + ".png"));
		}
		FRAME_STONE = image("ui/frame-stone.png");
		FRAME_BRONZE = image("ui/frame-bronze.png");
		LEATHER = image("ui/tex-leather.jpg");
		PARCHMENT = image("ui/tex-parchment.jpg");
		SLATE = image("ui/tex-slate.jpg");
		for (String m : new String[]{"stone", "wood", "moss"})
		{
			for (String st : new String[]{"normal", "light", "dark", "dim"})
			{
				PLAQUES.put(m + "-" + st, image("ui/plaque-" + m + "-" + st + ".png"));
			}
		}
	}

	private static BufferedImage image(String path)
	{
		return ImageUtil.loadImageResource(TrashPandaPlugin.class, path);
	}

	/** A boss portrait, or empty when the boss has none. */
	public static synchronized Optional<BufferedImage> portrait(String boss)
	{
		return PORTRAITS.computeIfAbsent(boss, b ->
		{
			String path = "/com/feralenterprises/trashpanda/portraits/" + DropTable.slug(b) + ".png";
			if (TrashPandaPlugin.class.getResource(path) == null)
			{
				return Optional.empty();
			}
			return Optional.of(ImageUtil.loadImageResource(TrashPandaPlugin.class, path));
		});
	}

	public static Font small()
	{
		return FontManager.getRunescapeSmallFont();
	}

	public static Font body()
	{
		return FontManager.getRunescapeFont();
	}

	public static Font bold()
	{
		return FontManager.getRunescapeBoldFont();
	}

	/** The bold game font at a larger size, for headline numbers. */
	public static Font big(float size)
	{
		return FontManager.getRunescapeBoldFont().deriveFont(size);
	}

	/** The painted bar fill closest in hue to a colour: red, gold, green or blue. */
	public static BufferedImage barFill(Color c)
	{
		float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
		float h = hsb[0];
		String name = h < 0.04f || h > 0.92f ? "red" : h < 0.17f ? "gold" : h < 0.45f ? "green" : h < 0.75f ? "blue"
			: "gold";
		return BARS.get(name);
	}

	/** The silver pill tinted towards a colour, cached per colour. */
	public static synchronized BufferedImage pill(Color c)
	{
		return TINTED.computeIfAbsent(c.getRGB(), k ->
		{
			BufferedImage out = new BufferedImage(PILL.getWidth(), PILL.getHeight(), BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < PILL.getHeight(); y++)
			{
				for (int x = 0; x < PILL.getWidth(); x++)
				{
					int p = PILL.getRGB(x, y);
					int a = p >>> 24;
					int grey = ((p >> 16 & 255) + (p >> 8 & 255) + (p & 255)) / 3;
					int r = Math.min(255, c.getRed() * grey / 170);
					int gg = Math.min(255, c.getGreen() * grey / 170);
					int b = Math.min(255, c.getBlue() * grey / 170);
					out.setRGB(x, y, a << 24 | r << 16 | gg << 8 | b);
				}
			}
			return out;
		});
	}

	/** Draws an image at a size, smoothly; images are stored at twice their usual size. */
	public static void draw(Graphics2D g, BufferedImage img, int x, int y, int w, int h)
	{
		if (img == null)
		{
			return;
		}
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		g2.drawImage(img, x, y, w, h, null);
		g2.dispose();
	}

	/**
	 * Draws a horizontally stretchable image (rounded ends, plain middle) across a width at a height; the ends keep
	 * their shape.
	 */
	public static void stretch(Graphics2D g, BufferedImage img, int x, int y, int w, int h)
	{
		if (img == null || w <= 0)
		{
			return;
		}
		int src = img.getHeight() / 2;
		int cap = Math.min(h / 2, w / 2);
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		int iw = img.getWidth();
		int ih = img.getHeight();
		g2.drawImage(img, x, y, x + cap, y + h, 0, 0, src, ih, null);
		g2.drawImage(img, x + cap, y, x + w - cap, y + h, src, 0, iw - src, ih, null);
		g2.drawImage(img, x + w - cap, y, x + w, y + h, iw - src, 0, iw, ih, null);
		g2.dispose();
	}

	/** The ornamental rule: its lines stretch, its centre diamond keeps its shape. */
	public static void divider(Graphics2D g, int x, int y, int w, int h)
	{
		if (DIVIDER == null || w <= 0)
		{
			return;
		}
		int iw = DIVIDER.getWidth();
		int ih = DIVIDER.getHeight();
		int half = ih / 2 + 4;
		int cw = Math.round(2f * half * h / ih);
		int cx = x + (w - cw) / 2;
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g2.drawImage(DIVIDER, x, y, cx, y + h, 0, 0, iw / 2 - half, ih, null);
		g2.drawImage(DIVIDER, cx, y, cx + cw, y + h, iw / 2 - half, 0, iw / 2 + half, ih, null);
		g2.drawImage(DIVIDER, cx + cw, y, x + w, y + h, iw / 2 + half, 0, iw, ih, null);
		g2.dispose();
	}

	/** A plaque image by material (stone, wood, moss) and state (normal, light, dark, dim). */
	public static BufferedImage plaque(String material, String state)
	{
		return PLAQUES.get(material + "-" + state);
	}

	/** Paints the stone frame around a rectangle. */
	public static void frame(Graphics2D g, int x, int y, int w, int h)
	{
		nine(g, FRAME_STONE, STONE_CORNER, x, y, w, h, false);
	}

	/**
	 * Draws a nine-slice image into a rectangle at half the image's size: corners keep their shape, edges stretch.
	 * The middle is drawn only when {@code centre} is set (plaques), not for frames.
	 */
	public static void nine(Graphics2D g, BufferedImage img, int corner, int x, int y, int w, int h, boolean centre)
	{
		nine(g, img, corner, corner / 2, x, y, w, h, centre);
	}

	/** As {@link #nine}, with the corners drawn {@code c} pixels wide: smaller makes a thinner frame. */
	public static void nine(Graphics2D g, BufferedImage img, int corner, int c, int x, int y, int w, int h,
		boolean centre)
	{
		if (img == null)
		{
			return;
		}
		int fw = img.getWidth();
		int fh = img.getHeight();
		if (w < 2 * c || h < 2 * c)
		{
			return;
		}
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		int[] sx = {0, corner, fw - corner, fw};
		int[] sy = {0, corner, fh - corner, fh};
		int[] dx = {x, x + c, x + w - c, x + w};
		int[] dy = {y, y + c, y + h - c, y + h};
		for (int i = 0; i < 3; i++)
		{
			for (int j = 0; j < 3; j++)
			{
				if (i == 1 && j == 1 && !centre)
				{
					continue;
				}
				g2.drawImage(img, dx[i], dy[j], dx[i + 1], dy[j + 1], sx[i], sy[j], sx[i + 1], sy[j + 1], null);
			}
		}
		g2.dispose();
	}
}
