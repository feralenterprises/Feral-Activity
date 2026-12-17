package com.feralenterprises.trashpanda.log;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Receives a single native Collection Log search response. Owned by the RuneLite client thread. */
public final class BulkLogScan
{
	private final long account;
	private final Map<Integer, Integer> items = new LinkedHashMap<>();
	private int ticks;
	private int lastItemTick;

	public BulkLogScan(long account)
	{
		this.account = account;
	}

	public void accept(Object[] args)
	{
		if (args == null || args.length < 3 || !(args[1] instanceof Integer) || !(args[2] instanceof Integer))
		{
			return;
		}
		int id = (Integer) args[1];
		int quantity = (Integer) args[2];
		if (id > 0 && quantity > 0)
		{
			items.merge(id, quantity, Math::max);
			lastItemTick = ticks;
		}
	}

	/** Empty optional = still collecting; an empty map = no usable reply or account changed. */
	public Optional<Map<Integer, Integer>> tick(long currentAccount)
	{
		if (currentAccount != account)
		{
			return Optional.of(Map.of());
		}
		ticks++;
		if ((!items.isEmpty() && ticks - lastItemTick >= 3) || ticks >= 12)
		{
			return Optional.of(Map.copyOf(items));
		}
		return Optional.empty();
	}
}
