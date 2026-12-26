package com.feralenterprises.trashpanda;

import java.util.Set;
import net.runelite.api.coords.WorldPoint;

/** Course finish tiles cross-checked against RuneLite 1.13.10 Courses. A tile alone never records a lap. */
final class CourseEnds
{
	private static final Set<WorldPoint> FINISH = Set.of(
		new WorldPoint(2484, 3437, 0), new WorldPoint(2487, 3437, 0), // Gnome
		new WorldPoint(1554, 3640, 0), new WorldPoint(1522, 3625, 0), // Shayzien
		new WorldPoint(3103, 3261, 0), new WorldPoint(3299, 3194, 0), // Draynor, Al Kharid
		new WorldPoint(3364, 2830, 0), new WorldPoint(3236, 3417, 0), // Pyramid, Varrock
		new WorldPoint(2652, 4039, 1), new WorldPoint(2543, 3553, 0), // Penguin, Barbarian
		new WorldPoint(3510, 3485, 0), new WorldPoint(2770, 2747, 0), // Canifis, Ape Atoll
		new WorldPoint(3029, 3332, 0), new WorldPoint(3029, 3333, 0), // Falador
		new WorldPoint(3029, 3334, 0), new WorldPoint(3029, 3335, 0),
		new WorldPoint(2993, 3933, 0), new WorldPoint(2994, 3933, 0), new WorldPoint(2995, 3933, 0), // Wilderness
		new WorldPoint(3528, 9873, 0), new WorldPoint(2704, 3464, 0), // Werewolf, Seers
		new WorldPoint(3363, 2998, 0), new WorldPoint(2653, 3676, 0), // Pollnivneach, Rellekka
		new WorldPoint(3240, 6109, 0), new WorldPoint(2668, 3297, 0)); // Prifddinas, Ardougne

	static boolean matches(WorldPoint tile)
	{
		return tile != null && FINISH.contains(tile);
	}

	private CourseEnds()
	{
	}
}
