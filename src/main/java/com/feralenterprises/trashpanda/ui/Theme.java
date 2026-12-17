package com.feralenterprises.trashpanda.ui;

import com.feralenterprises.trashpanda.TrashPandaPlugin;
import com.feralenterprises.trashpanda.odds.DropTable;
import com.feralenterprises.trashpanda.store.Records.Kind;
import com.feralenterprises.trashpanda.store.Records.Session;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.util.ImageUtil;

/**
 * Each skill and boss has a scene and a palette from the Trash Panda art pack: Vorkath is frozen stone in ice blues,
 * Zulrah a Morytanian swamp in mossy greens. Unknown activities get the burrow's warm stone.
 */
@Slf4j
@Value
public class Theme
{
	BufferedImage scene;
	Color ink;
	Color face;
	Color edge;
	Color glow;
	Color text;
	/** The area's weather: snow, embers, bubbles, wisps, spores, sand, leaves, sparkle or dust. */
	String weather;

	/** One entry of {@code themes.json}. */
	private static final class Entry
	{
		String scene;
		String ink;
		String face;
		String edge;
		String glow;
		String text;
		String weather;
	}

	private static final Map<String, Entry> ENTRIES = new HashMap<>();
	private static final Map<String, Theme> CACHE = new HashMap<>();
	public static final Theme BURROW = new Theme(null, new Color(0x2A1F14), new Color(0x5A4630),
		new Color(0xC89B5A), new Color(0xE0A93B), Art.TEXT, "dust");

	private static DropTable table;

	/** Reads the palette table. Images load lazily, the first time a theme is shown. */
	public static void load(Gson gson, DropTable drops)
	{
		table = drops;
		try (InputStream in = TrashPandaPlugin.class.getResourceAsStream("/com/feralenterprises/trashpanda/themes.json");
			Reader r = new InputStreamReader(in, StandardCharsets.UTF_8))
		{
			Map<String, Entry> m = new HashMap<>();
			JsonObject root = gson.fromJson(r, JsonObject.class);
			root.entrySet().forEach(e -> m.put(e.getKey(), gson.fromJson(e.getValue(), Entry.class)));
			synchronized (Theme.class)
			{
				ENTRIES.putAll(m);
			}
		}
		catch (Exception e)
		{
			log.warn("Could not read themes; using the default look", e);
		}
	}

	/** The theme for a boss name or a skill name. */
	public static synchronized Theme of(String name)
	{
		if (name == null)
		{
			return BURROW;
		}
		String slug = DropTable.slug(name);
		return CACHE.computeIfAbsent(slug, s ->
		{
			Entry e = ENTRIES.get(s);
			if (e == null)
			{
				return BURROW;
			}
			BufferedImage img = null;
			if (e.scene != null)
			{
				String path = "/com/feralenterprises/trashpanda/scenes/" + e.scene + ".png";
				if (TrashPandaPlugin.class.getResource(path) != null)
				{
					img = ImageUtil.loadImageResource(TrashPandaPlugin.class, path);
				}
			}
			return new Theme(img, Color.decode(e.ink), Color.decode(e.face), Color.decode(e.edge),
				Color.decode(e.glow), Color.decode(e.text), e.weather);
		});
	}

	private static Theme idle;

	/** The area the panel is showing right now, or null for the plain burrow look. Swing thread only. */
	static Theme area;

	/** Heading colour: the area's light, or gold in the burrow. */
	static Color accent()
	{
		return area == null ? Art.GOLD : area.edge;
	}

	/** The adventurers' camp, for when nothing is going on. */
	public static synchronized Theme idle()
	{
		if (idle == null)
		{
			String path = "/com/feralenterprises/trashpanda/scenes/PR-026_adventurer_camp.png";
			BufferedImage img = TrashPandaPlugin.class.getResource(path) == null ? null
				: ImageUtil.loadImageResource(TrashPandaPlugin.class, path);
			idle = new Theme(img, BURROW.ink, BURROW.face, BURROW.edge, BURROW.glow, BURROW.text, "dust");
		}
		return idle;
	}

	/** The theme for a session: its boss, its main skill, or its kind. */
	public static Theme of(Session s)
	{
		if (s == null)
		{
			return BURROW;
		}
		if (s.getKind() == Kind.BOSS && s.getEncounter() != null)
		{
			Theme t = of(s.getEncounter());
			return t != BURROW || table == null ? t
				: table.find(s.getEncounter()).map(e -> of(e.getBoss())).orElse(BURROW);
		}
		String skill = s.primarySkill();
		if (s.getKind() == Kind.COMBAT)
		{
			return of(skill != null && !"Hitpoints".equals(skill) ? skill : "Attack");
		}
		return of(skill != null ? skill : s.getSubject());
	}
}
