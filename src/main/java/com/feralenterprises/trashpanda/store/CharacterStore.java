package com.feralenterprises.trashpanda.store;

import com.feralenterprises.trashpanda.store.Records.Character;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.util.Filepath;

/**
 * One JSON file per character in the plugin's data folder, keyed by the account hash so names can change. Writes go
 * through a temporary file and a replace, on a background thread, so a crash never leaves half a file. A damaged file
 * is set aside rather than overwritten.
 */
@Slf4j
public final class CharacterStore
{
	/** Sessions kept per character; the oldest are dropped first. */
	public static final int MAX_SESSIONS = 2000;

	private final Filepath root;
	private final Gson gson;
	private final ExecutorService writer = Executors.newSingleThreadExecutor(r ->
	{
		Thread t = new Thread(r, "trash-panda-activity-store");
		t.setDaemon(true);
		return t;
	});

	public CharacterStore(Filepath root, Gson gson)
	{
		this.root = root;
		this.gson = gson;
	}

	private Filepath file(long account)
	{
		return root.joinSegment(Long.toUnsignedString(account) + ".json");
	}

	/** Reads a character's record on the store's thread, after any queued writes, then hands it over. */
	public void load(long account, Consumer<Character> then)
	{
		if (!writer.isShutdown())
		{
			writer.execute(() -> then.accept(read(account)));
		}
	}

	private Character read(long account)
	{
		Filepath f = file(account);
		if (f.exists())
		{
			try (Reader r = f.openBufferedReader())
			{
				Character c = gson.fromJson(r, Character.class);
				if (c != null)
				{
					return c;
				}
			}
			catch (IOException | JsonParseException e)
			{
				log.warn("Unreadable activity record; keeping it aside and starting fresh", e);
				try
				{
					f.moveTo(root.joinSegment(Long.toUnsignedString(account) + "-damaged-"
						+ System.currentTimeMillis() + ".json"));
				}
				catch (IOException moveFailed)
				{
					log.warn("Could not set the damaged record aside", moveFailed);
				}
			}
		}
		return new Character();
	}

	/** Queues a write of a snapshot. The caller must not change {@code snapshot} afterwards. */
	public void save(long account, Character snapshot)
	{
		if (writer.isShutdown())
		{
			return;
		}
		String json = gson.toJson(snapshot);
		writer.execute(() -> write(account, json));
	}

	private void write(long account, String json)
	{
		Filepath target = file(account);
		Filepath temp = null;
		try
		{
			root.createDirectories();
			temp = root.createTempFile("activity-", ".tmp");
			try (Writer w = temp.openBufferedWriter())
			{
				w.write(json);
			}
			try
			{
				temp.moveTo(target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			}
			catch (AtomicMoveNotSupportedException e)
			{
				temp.moveTo(target, StandardCopyOption.REPLACE_EXISTING);
			}
			temp = null;
		}
		catch (IOException e)
		{
			log.warn("Could not save the activity record", e);
		}
		finally
		{
			if (temp != null)
			{
				try
				{
					temp.deleteIfExists();
				}
				catch (IOException ignored)
				{
					// nothing more to do; the next save replaces the record
				}
			}
		}
	}

	/** Lets queued writes finish in the background and accepts no more. Never blocks. */
	public void close()
	{
		writer.shutdown();
	}
}
