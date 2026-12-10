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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.frozenblock.subpacks.api.SubPackDeclaration.Setting;
import net.frozenblock.subpacks.impl.gui.SubPackWidgets;
import net.mehvahdjukaar.candlelight.api.ClientOnly;

@ClientOnly
public final class SubPackState {
	// Bumped on every change; answers from an older generation are never reused.
	private static final AtomicLong GENERATION = new AtomicLong();
	private static final Map<String, Active> ACTIVE = new ConcurrentHashMap<>();
	private static final ThreadLocal<Set<String>> COMPUTING = ThreadLocal.withInitial(HashSet::new);

	public static Map<String, String> active(DeclaredPack pack) {
		final long generation = GENERATION.get();
		final Active cached = ACTIVE.get(pack.id());
		if (cached != null && cached.generation() == generation) return cached.values();

		// Breaks loops between packs that read each other's settings.
		final Set<String> computing = COMPUTING.get();
		if (!computing.add(pack.id())) return Map.of();
		try {
			final Map<String, String> active = Collections.unmodifiableMap(
				Conditions.active(pack, setting -> SubPackStore.value(pack, setting), SubPackTracking.ENVIRONMENT)
			);
			ACTIVE.merge(pack.id(), new Active(generation, active), (old, fresh) -> old.generation() >= fresh.generation() ? old : fresh);
			return active;
		} finally {
			computing.remove(pack.id());
		}
	}

	public static boolean applies(DeclaredPack pack, Setting setting) {
		return active(pack).containsKey(setting.id());
	}

	public static Map<String, String> values(String packId) {
		final DeclaredPack pack = SubPackSettings.declared(packId);
		if (pack == null || !SubPackLookup.selected(packId)) return Map.of();

		return active(pack);
	}

	public static List<Setting> shown(DeclaredPack pack) {
		final Map<String, String> active = active(pack);
		final List<Setting> settings = new ArrayList<>();
		for (Setting setting : pack.settings()) {
			if (pack.external(setting) && !active.containsKey(setting.id())) continue;

			settings.add(setting);
		}
		return settings;
	}

	public static boolean set(DeclaredPack pack, Setting setting, String value) {
		if (!stage(pack, setting, value)) return false;

		commit(pack);
		return true;
	}

	public static boolean stage(DeclaredPack pack, Setting setting, String value) {
		if (!setting.accepts(value) || value.equals(SubPackStore.value(pack, setting))) return false;

		SubPackStore.put(pack, Map.of(setting.id(), value));
		invalidate();
		return true;
	}

	public static String written(Setting setting, String value) {
		return setting.body() instanceof SubPackDeclaration.Slider ? ConfigText.normalize(value) : value;
	}

	public static void commit(DeclaredPack pack) {
		resetUnmet(pack);
		SubPackStore.save(pack);
		changed();
		if (SubPackTracking.stale()) SubPackReload.request();
	}

	static void resetAll() {
		invalidate();
		for (DeclaredPack pack : SubPackSettings.all()) {
			if (resetUnmet(pack)) SubPackStore.save(pack);
		}
		changed();
	}

	private static boolean resetUnmet(DeclaredPack pack) {
		final Map<String, String> active = active(pack);
		final Map<String, String> stored = SubPackStore.stored(pack);
		final Map<String, String> reset = new HashMap<>();
		for (Setting setting : pack.settings()) {
			// External settings keep their value until they apply again.
			if (active.containsKey(setting.id()) || pack.external(setting)) continue;

			final String current = stored.get(setting.id());
			if (current == null || current.equals(setting.defaultValue())) continue;

			reset.put(setting.id(), setting.defaultValue());
		}
		if (reset.isEmpty()) return false;

		SubPackStore.put(pack, reset);
		invalidate();
		return true;
	}

	public static void invalidate() {
		GENERATION.incrementAndGet();
		ACTIVE.clear();
	}

	private static void changed() {
		invalidate();
		SubPackWidgets.refresh();
	}

	private record Active(long generation, Map<String, String> values) {}

	private SubPackState() {}
}
