package com.feralenterprises.trashpanda.store;

import com.feralenterprises.trashpanda.store.Records.Character;
import com.google.gson.Gson;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.util.Filepath;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

public class CharacterStoreTest
{
	@PluginDescriptor(name = "Activity storage test", internalName = "feral-activity-storage-test")
	private static class Fixture extends Plugin
	{
		Filepath temp() throws IOException
		{
			Filepath parent = getPluginDirectory();
			parent.createDirectories();
			return parent.createTempDir("isolated-");
		}
	}

	private CharacterStore store;
	private Filepath root;

	@Before public void start() throws IOException
	{
		root = new Fixture().temp();
		store = new CharacterStore(root, new Gson());
	}

	@After public void finish() throws Exception
	{
		if (store != null)
		{
			store.close();
			CompletableFuture<Void> idle = new CompletableFuture<>();
			store.afterWrites(() -> idle.complete(null));
			idle.get(10, TimeUnit.SECONDS);
		}
		if (root != null) root.deleteRecursively();
	}

	private Character load(long account) throws Exception
	{
		CompletableFuture<Character> loaded = new CompletableFuture<>();
		store.load(account, loaded::complete);
		return loaded.get(10, TimeUnit.SECONDS);
	}

	@Test public void savesFreezeImmediatelyAndStayWithTheRightCharacter() throws Exception
	{
		Character data = load(1);
		data.setName("First");
		data.boss("Hueycoatl").setTrackedKills(12);
		store.save(1, data);
		data.setName("Second");
		data.boss("Hueycoatl").setTrackedKills(5);
		store.save(2, data);
		Character first = load(1);
		assertEquals("First", first.getName());
		assertEquals(12, first.boss("Hueycoatl").kc());
		assertEquals("Second", load(2).getName());
		assertEquals(5, load(2).boss("Hueycoatl").kc());
	}

	@Test public void nullAndTruncatedRecordsArePreservedBeforeReplacing() throws Exception
	{
		for (String input : new String[]{"null", "{", "{\"sessions\":null}"})
		{
			long account = input.length();
			root.joinSegment(account + ".json").write(input);
			Character fresh = load(account);
			assertNotNull(fresh.getSessions());
			store.save(account, fresh);
			assertNotNull(load(account));
			try (var paths = root.walk())
			{
				Filepath old = paths.filter(p -> p.getFileName().startsWith(account + "-damaged-")).findFirst().orElseThrow();
				try (var reader = old.openBufferedReader())
				{
					assertEquals(input, reader.readLine());
				}
			}
		}
	}

	@Test public void switchingOffAndOnReadsTheLastWrite() throws Exception
	{
		for (int i = 0; i < 40; i++)
		{
			Character data = load(9);
			assertEquals(i, data.boss("Hueycoatl").getTrackedKills());
			for (int n = 0; n < 2000; n++) data.getItemNames().put(n, "Padding to make the write slow " + n);
			data.boss("Hueycoatl").setTrackedKills(i + 1);
			store.save(9, data);
			store.close();
			store = new CharacterStore(root, new Gson());
		}
	}

	@Test public void afterWritesRunsOnceTheFileIsComplete() throws Exception
	{
		Character data = load(3);
		data.setName("Saved");
		store.save(3, data);
		CompletableFuture<Boolean> done = new CompletableFuture<>();
		store.close();
		store.afterWrites(() -> done.complete(root.joinSegment("3.json").exists()));
		assertTrue(done.get(10, TimeUnit.SECONDS));
	}

	@Test public void theOwnerIsToldOnceAboutADamagedFile() throws Exception
	{
		assertNull(load(4).getLoadProblem());
		assertNull(store.takeProblem());
		root.joinSegment("5.json").write("{");
		Character fresh = load(5);
		assertEquals(CharacterStore.DAMAGED, fresh.getLoadProblem());
		assertEquals(CharacterStore.DAMAGED, store.takeProblem());
		assertNull(store.takeProblem());
		store.save(5, fresh);
		assertNull("the notice is never written", load(5).getLoadProblem());
	}

	@Test public void anUnreadableFileIsLeftAloneAndReported() throws Exception
	{
		root.joinSegment("6.json").createDirectories();
		Character fresh = load(6);
		assertEquals(CharacterStore.UNREADABLE, fresh.getLoadProblem());
		store.save(6, fresh);
		load(4);
		assertTrue(root.joinSegment("6.json").isDirectory());
	}
}
