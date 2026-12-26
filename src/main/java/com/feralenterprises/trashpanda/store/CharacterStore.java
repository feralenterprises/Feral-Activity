package com.feralenterprises.trashpanda.store;

import com.feralenterprises.trashpanda.store.Records.Character;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.JsonIOException;
import com.google.gson.stream.MalformedJsonException;
import java.io.EOFException;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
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
	// Accessed only in the serialized I/O queue. A failed read must never become a blank replacement.
	private final Set<Long> protectedFiles = new HashSet<>();
	/**
	 * One queue for every store, so a plugin that is switched off and on again reads its file only after the last
	 * write has finished. The thread goes away when there is nothing to do.
	 */
	private static final ExecutorService WRITER = queue();
	private volatile boolean closed;
	private volatile String problem;

	private static ExecutorService queue()
	{
		ThreadPoolExecutor pool = new ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r ->
		{
			Thread t = new Thread(r, "trash-panda-activity-store");
			t.setDaemon(true);
			return t;
		});
		pool.allowCoreThreadTimeOut(true);
		return pool;
	}

	/** Something the player should know about their file, once; null when all is well. */
	public String takeProblem()
	{
		String p = problem;
		problem = null;
		return p;
	}

	/** Runs once everything queued so far has been written. */
	public void afterWrites(Runnable then)
	{
		WRITER.execute(then);
	}

	public CharacterStore(Filepath root, Gson gson)
	{
		this.root = root;
		this.gson = gson;
	}

	private Filepath file(long account)
	{
		return root.joinSegment(Long.toUnsignedString(account) + ".json");
	}

	/** Keeps a copy of the saved record next to it, before old trips are changed. An earlier copy stays as it is. */
	public void keep(long account, String label)
	{
		WRITER.execute(() ->
		{
			Filepath from = file(account), to = root.joinSegment(Long.toUnsignedString(account) + "-" + label + ".json");
			try
			{
				if (from.exists() && !to.exists()) from.copyTo(to);
			}
			catch (IOException e)
			{
				log.warn("Could not keep a copy of the record", e);
			}
		});
	}

	/** Reads a character's record on the store's thread, after any queued writes, then hands it over. */
	public void load(long account, Consumer<Character> then)
	{
		if (!closed)
		{
			WRITER.execute(() -> then.accept(read(account)));
		}
	}

	private Character read(long account)
	{
		String trouble = null;
		Filepath f = file(account);
		protectedFiles.remove(account);
		if (f.exists())
		{
			try (Reader r = f.openBufferedReader())
			{
				Character c = gson.fromJson(r, Character.class);
				if (c == null || c.getSessions() == null || c.getBosses() == null || c.getItemNames() == null)
				{
					throw new JsonParseException("Missing activity data");
				}
				return c;
			}
			catch (IOException | JsonIOException e)
			{
				protectedFiles.add(account);
				log.warn("Read failed. Saving is paused until a successful reload", e);
				trouble = UNREADABLE;
			}
			catch (JsonParseException e)
			{
				if (diskError(e))
				{
					protectedFiles.add(account);
					log.warn("Read failed. Saving is paused until a successful reload", e);
					trouble = UNREADABLE;
				}
				else
				{
					log.warn("Invalid activity record. Preserving the original file", e);
					try
					{
						f.moveTo(root.joinSegment(Long.toUnsignedString(account) + "-damaged-"
							+ System.currentTimeMillis() + ".json"));
						trouble = DAMAGED;
					}
					catch (IOException moveFailed)
					{
						protectedFiles.add(account);
						log.warn("Could not preserve the original. Saving is paused for this account", moveFailed);
						trouble = UNREADABLE;
					}
				}
			}
		}
		Character fresh = new Character();
		fresh.setLoadProblem(trouble);
		problem = trouble;
		return fresh;
	}

	/** Gson reports a failing disk as a syntax error. Only genuinely malformed text means the file is damaged. */
	private static boolean diskError(JsonParseException e)
	{
		Throwable cause = e.getCause();
		return cause instanceof IOException && !(cause instanceof MalformedJsonException)
			&& !(cause instanceof EOFException);
	}

	static final String UNREADABLE = "Your saved record could not be read. It has been left alone, and nothing new"
		+ " will be saved until it loads. Log out and back in to try again.";
	static final String DAMAGED = "Your saved record was damaged. The old file was kept in the plugin folder and a"
		+ " new record was started.";

	/** Freeze on the owning thread, then do the slow work of serializing and writing on the store's thread. */
	public void save(long account, Character data)
	{
		if (closed)
		{
			return;
		}
		Character frozen = data.snapshot();
		WRITER.execute(() ->
		{
			try
			{
				write(account, gson.toJson(frozen));
			}
			catch (RuntimeException e)
			{
				failed(e);
			}
		});
	}

	private boolean failing;

	/** Mention a failing disk once, not at every save. */
	private void failed(Exception e)
	{
		log.warn("Could not save the activity record", e);
		if (!failing)
		{
			failing = true;
			problem = "Your activity could not be saved. Check free disk space. Saving will be retried.";
		}
	}

	private void write(long account, String json)
	{
		if (protectedFiles.contains(account)) return;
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
			failing = false;
		}
		catch (IOException e)
		{
			failed(e);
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
		closed = true;
	}
}
