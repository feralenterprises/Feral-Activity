package com.feralenterprises.trashpanda;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

/** Starts RuneLite with the plugin loaded, for in-game testing ({@code ./gradlew run}). */
public class TrashPandaPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(TrashPandaPlugin.class);
		RuneLite.main(args);
	}
}
