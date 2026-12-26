package com.feralenterprises.trashpanda;

import javax.imageio.ImageIO;
import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;
import net.runelite.client.plugins.PluginDescriptor;

/** Local playtest entry point. This class is excluded from the plugin JAR. */
public final class ActivityLauncher
{
    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception
    {
        PluginDescriptor info = TrashPandaPlugin.class.getAnnotation(PluginDescriptor.class);
        if (info == null || !"trash-panda-activity".equals(info.internalName()) || !"Feral Activity".equals(info.name()))
            throw new IllegalStateException("Unexpected Feral Activity descriptor");
        if (ImageIO.read(TrashPandaPlugin.class.getResource("art/icon.png")) == null)
            throw new IllegalStateException("Unreadable sidebar icon");
        ExternalPluginManager.loadBuiltin(TrashPandaPlugin.class);
        if (args.length == 1 && "--check".equals(args[0]))
        {
            System.out.println("PASS solo Feral Activity descriptor, icon and registration");
            return;
        }
        if (args.length > 0) throw new IllegalArgumentException("Unexpected arguments");
        RuneLite.main(new String[]{"--developer-mode", "--disable-telemetry"});
    }
}
