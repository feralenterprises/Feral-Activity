package com.feralenterprises.trashpanda.odds;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import lombok.Getter;

/**
 * Notable drops for boss encounters, read from the bundled {@code drops.json}. Every rate was transcribed from the
 * OSRS Wiki page linked on its encounter. Drops sharing a {@code group} are exclusive on one roll; {@code rolls} is how
 * many times that group is rolled per kill. Different groups are independent.
 */
public final class DropTable
{
	@Getter
	public static final class Drop
	{
		private int id;
		private String name;
		private double num;
		private double den;
		private String group;
		private int rolls = 1;
		private String condition;
		/** The dropped item this one is made from, or null. Rates are still per kill and include the parent's. */
		private String per;

		/** The parent drop already stands for this one in any "at least one drop" figure. */
		public boolean chained()
		{
			return per != null;
		}

		public double perRoll()
		{
			return num / den;
		}

		/** Chance of at least one per kill. */
		public double perKill()
		{
			return 1 - Math.pow(1 - perRoll(), rolls);
		}

		public String rateText()
		{
			String base = num == 1 ? "1/" + format(den) : format(num) + "/" + format(den);
			return rolls > 1 ? rolls + "×" + base : base;
		}

		private static String format(double v)
		{
			// Big odds read better rounded: 1/13,107 rather than 1/13,107.36. The exact value stays in the maths.
			if (v >= 100 || v == Math.rint(v))
			{
				return String.format("%,d", Math.round(v));
			}
			return String.format("%,.2f", v).replaceAll("\\.?0+$", "");
		}
	}

	@Getter
	public static final class Encounter
	{
		private String boss;
		private String encounter;
		private String wiki;
		private String readDate;
		private String note;
		private String kcUnit;
		private List<Drop> drops = new ArrayList<>();
		private List<String> notModelled = new ArrayList<>();
		private List<String> gaps = new ArrayList<>();

		/** The bundled table supplies reference rates. KC alone is insufficient for the player's chance. */
		public boolean variableOdds()
		{
			return TEAM_RATES.contains(encounter) || VARIABLE.containsKey(encounter);
		}

		/** What the player's own chance depends on, when the kill count alone cannot say. */
		public String variesWith()
		{
			return VARIABLE.getOrDefault(encounter, "the team rules for this fight");
		}

		/** Drops that come straight from the kill. */
		public List<Drop> direct()
		{
			return drops.stream().filter(d -> !d.chained()).collect(java.util.stream.Collectors.toList());
		}

		/** Drops that no other listed drop is made from: owning all of these implies owning the whole table. */
		public List<Drop> finals()
		{
			return drops.stream().filter(d -> drops.stream().noneMatch(x -> d.name.equals(x.per)))
				.collect(java.util.stream.Collectors.toList());
		}

		public Optional<Drop> drop(int itemId)
		{
			return drops.stream().filter(d -> d.id == itemId).findFirst();
		}
	}

	private static final Set<String> TEAM_RATES = Set.of("Hueycoatl", "Nex", "The Nightmare", "Yama",
		"Callisto", "Venenatis", "Vet'ion", "Scurrius");

	/** One kill count covers rolls at several different rates. */
	private static final Map<String, String> VARIABLE = Map.of("Doom of Mokhaiotl", "how deep you delve",
		"The Mimic", "the casket tier and attempt");

	private static final class Root
	{
		List<Encounter> encounters;
	}

	/** Names the game uses in chat or on NPCs that differ from the encounter name. */
	private static final Map<String, String> ALIASES = Map.of(
		"dawn", "grotesqueguardians",
		"dusk", "grotesqueguardians",
		"doomofmokhaiotlshielded", "doomofmokhaiotl",
		"doomofmokhaiotlburrowed", "doomofmokhaiotl",
		"brandathefirequeen", "royaltitans",
		"eldrictheiceking", "royaltitans",
		"tormenteddemon", "tormenteddemons",
		"demonicgorilla", "demonicgorillas",
		"lizardmanshaman", "lizardmanshamans",
		"barrowschest", "barrows");

	private static final Set<String> MOONS = Set.of("bluemoon", "bloodmoon", "eclipsemoon");

	@Getter
	private final List<Encounter> encounters;
	private final Map<String, Encounter> byKey = new HashMap<>();
	private final Set<Integer> sharedItems = new HashSet<>();
	private final Set<Integer> notableItems = new HashSet<>();

	DropTable(List<Encounter> encounters)
	{
		this.encounters = Collections.unmodifiableList(encounters);
		
		for (Encounter e : encounters)
		{
			byKey.put(key(e.encounter), e);
			for (Drop d : e.drops)
			{
				if (!notableItems.add(d.id))
				{
					sharedItems.add(d.id);
				}
			}
		}
	}

	public boolean notable(int itemId)
	{
		return notableItems.contains(itemId);
	}

	public boolean shared(int itemId)
	{
		return sharedItems.contains(itemId);
	}

	public static DropTable load(Gson gson) throws IOException
	{
		try (InputStream in = DropTable.class.getResourceAsStream("/com/feralenterprises/trashpanda/drops.json"))
		{
			if (in == null)
			{
				throw new IOException("drops.json missing");
			}
			try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8))
			{
				Root root = gson.fromJson(r, Root.class);
				return new DropTable(root.encounters);
			}
		}
	}

	/** Lower-case letters and digits only, without a leading "the" and without colour tags. */
	public static String key(String name)
	{
		if (name == null)
		{
			return "";
		}
		String k = name.replaceAll("<[^>]*>", "").trim().replaceFirst("(?i)^the\\s+", "")
			.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
		return ALIASES.getOrDefault(k, k);
	}

	/** File name slug used for portraits, e.g. "K'ril Tsutsaroth" becomes "k-ril-tsutsaroth". */
	public static String slug(String name)
	{
		return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
	}

	public static boolean isMoon(String name)
	{
		return MOONS.contains(key(name));
	}

	public Optional<Encounter> find(String name)
	{
		String k = key(name);
		Encounter e = byKey.get(k);
		if (e == null && k.endsWith("s"))
		{
			e = byKey.get(k.substring(0, k.length() - 1));
		}
		return Optional.ofNullable(e);
	}

	/**
	 * Which encounter a received item belongs to, given the loot source's name. Lunar Chest loot is matched to the
	 * moon whose set the item belongs to.
	 */
	public Optional<Encounter> encounterForLoot(String source, int itemId)
	{
		String k = key(source);
		if (k.equals("lunarchest"))
		{
			return encounters.stream()
				.filter(e -> MOONS.contains(key(e.encounter)) && e.drop(itemId).isPresent())
				.findFirst();
		}
		return find(source).filter(e -> e.drop(itemId).isPresent());
	}
}
