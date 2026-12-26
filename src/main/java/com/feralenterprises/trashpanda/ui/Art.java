package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.TrashPandaPlugin;
import java.awt.Color;
import java.awt.Font;
import java.awt.image.BufferedImage;
import net.runelite.client.util.ImageUtil;

/** What the colours of the game's text mean in this panel, its three sizes of lettering, and the button in RuneLite's own bar. */
public final class Art
{
	public static final Color TEXT = Kit.WHITE;
	public static final Color LABEL = Kit.ORANGE;
	public static final Color MUTED = Kit.SOFT;
	public static final Color FAINT = Kit.FAINT;
	public static final Color GOLD = Kit.YELLOW;
	public static final Color GREEN = Kit.GREEN;
	public static final Color RED = Kit.RED;
	public static final Color BLUE = new Color(0x5FD8FF);
	public static final Color PURPLE = new Color(0xD79BFF);
	/** Ink on parchment, as in the chatbox. */
	static final Color INK = Color.BLACK;
	static final Color INK_TITLE = new Color(0x800000);

	public static BufferedImage ICON;

	private Art()
	{
	}

	public static void load()
	{
		ICON = ImageUtil.loadImageResource(TrashPandaPlugin.class, "art/icon.png");
	}

	static Font small()
	{
		return Type.SMALL;
	}

	static Font body()
	{
		return Type.PLAIN;
	}

	static Font bold()
	{
		return Type.BOLD;
	}
}
