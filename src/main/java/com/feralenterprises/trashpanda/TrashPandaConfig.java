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

	@ConfigItem(
		keyName = "showOverlay",
		name = "Show overlay",
		description = "Show the current activity and its rates on the game screen",
		position = 1
	)
	default boolean showOverlay()
	{
		return true;
	}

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
		description = "Sessions shorter than this are not saved to history, unless they have kills or drops",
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
}
