package com.feralenterprises.trashpanda.ui;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import net.runelite.client.util.LinkBrowser;

/** The OSRS Wiki page of an item, in the player's own browser. */
final class Wiki
{
	/** Where a page opens. Tests look at the address instead. */
	static Consumer<String> browser = LinkBrowser::browse;

	private Wiki()
	{
	}

	/** The Wiki finds the page by the item's number, and by its name when it does not know the number. */
	static void open(int id, String name)
	{
		browser.accept("https://oldschool.runescape.wiki/w/Special:Lookup?type=item&id=" + id + "&name=" +
			URLEncoder.encode(name, StandardCharsets.UTF_8));
	}
}
