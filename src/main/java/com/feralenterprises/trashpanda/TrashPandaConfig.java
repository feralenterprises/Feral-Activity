package com.feralenterprises.trashpanda;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup(TrashPandaConfig.GROUP)
public interface TrashPandaConfig extends Config
{
	String GROUP = "trashpandaactivity";

	@Range(min = 1, max = 60)
	@Units(Units.MINUTES)
	@ConfigItem(
		keyName = "idleMinutes",
		name = "Pause skilling after idle",
		description = "A session pauses when nothing happens for this long; paused time does not count against its rates",
		position = 2
	)
	default int idleMinutes()
	{
		return 5;
	}

	@Range(min = 5, max = 480)
	@Units(Units.MINUTES)
	@ConfigItem(
		keyName = "endMinutes",
		name = "End paused session after",
		description = "A paused session (idle or logged out) is saved to history if it does not resume within this time",
		position = 3
	)
	default int endMinutes()
	{
		return 30;
	}

	@Range(min = 0, max = 30)
	@Units(Units.MINUTES)
	@ConfigItem(
		keyName = "minimumMinutes",
		name = "Shortest saved session",
		description = "Sessions shorter than this are not saved to history, unless they have kills, notable drops, laps or completions",
		position = 4
	)
	default int minimumMinutes()
	{
		return 1;
	}

	@ConfigItem(
		keyName = "dropMessages",
		name = "Notable drop messages",
		description = "When a notable boss drop arrives, show the drop and its source in chat",
		position = 5
	)
	default boolean dropMessages()
	{
		return true;
	}

	@ConfigItem(
		keyName = "logMessages",
		name = "Collection log import messages",
		description = "Say in chat when a collection log page updates your kill counts and drops",
		position = 7
	)
	default boolean logMessages()
	{
		return true;
	}

	@ConfigItem(
		keyName = "effects",
		name = "Boss effects",
		description = "Moving scenery, bosses and XP drops in the panel",
		position = 8
	)
	default boolean effects()
	{
		return true;
	}

	@ConfigItem(
		keyName = "chatbox",
		name = "Trip messages",
		description = "The box at the bottom of the panel that sums up your trip",
		position = 10
	)
	default boolean chatbox()
	{
		return true;
	}

	@ConfigItem(
		keyName = "clickSound",
		name = "Click sound",
		description = "The game's own click when a button in the panel is pressed, at your volume",
		position = 9
	)
	default boolean clickSound()
	{
		return true;
	}
}
