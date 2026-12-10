/*
 * Copyright 2026 FrozenBlock
 * This file is part of SubPacks.
 *
 * This program is free software; you can modify it under
 * the terms of version 1 of the FrozenBlock Modding Oasis License
 * as published by FrozenBlock Modding Oasis.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * FrozenBlock Modding Oasis License for more details.
 *
 * You should have received a copy of the FrozenBlock Modding Oasis License
 * along with this program; if not, see <https://github.com/FrozenBlock/Licenses>.
 */

package net.frozenblock.subpacks.impl;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.mehvahdjukaar.candlelight.api.ClientOnly;

// Times are in milliseconds; not thread-safe, only the client thread uses it.
@ClientOnly
final class ReloadPacing {
	static final long MIN_GAP = 5_000L;
	private static final long WINDOW = 60_000L;
	private static final int TOO_OFTEN = 4;
	private final Map<String, Deque<Long>> changes = new HashMap<>();
	private final Set<String> warned = new HashSet<>();
	private boolean reloaded;
	private long lastReload;

	boolean ready(long now) {
		return !this.reloaded || now - this.lastReload >= MIN_GAP;
	}

	void reloaded(long now) {
		this.reloaded = true;
		this.lastReload = now;
	}

	boolean tooOften(String cause, long now) {
		final Deque<Long> times = this.changes.computeIfAbsent(cause, key -> new ArrayDeque<>());
		times.addLast(now);
		while (now - times.getFirst() > WINDOW) times.removeFirst();
		return times.size() >= TOO_OFTEN && this.warned.add(cause);
	}
}
