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

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.frozenblock.subpacks.api.SubPackDeclaration.Setting;
import net.frozenblock.subpacks.impl.Conditions.Reference;
import org.jetbrains.annotations.Nullable;

public record DeclaredPack(String id, SubPackDeclaration declaration, @Nullable Path file, Map<String, Reads> reads) {
	public static DeclaredPack of(String id, SubPackDeclaration declaration, @Nullable Path file) {
		final Map<String, Setting> byId = new HashMap<>();
		for (Setting setting : declaration.settings()) byId.put(setting.id(), setting);

		final Map<String, Reads> reads = new HashMap<>();
		for (Setting setting : declaration.settings()) reads.put(setting.id(), Reads.of(setting, byId));
		return new DeclaredPack(id, declaration, file, Map.copyOf(reads));
	}

	public static String message(Throwable failure) {
		final String message = failure.getMessage();
		return message == null || message.isBlank() ? failure.getClass().getSimpleName() : message;
	}

	public List<Setting> settings() {
		return this.declaration.settings();
	}

	public @Nullable Setting setting(String settingId) {
		final Reads reads = this.reads.get(settingId);
		return reads == null ? null : reads.setting();
	}

	public List<String> dependencies(Setting setting) {
		return this.reads(setting).dependencies();
	}

	public boolean external(Setting setting) {
		return this.reads(setting).external();
	}

	public List<Reference> foreign(Setting setting) {
		return this.reads(setting).foreign();
	}

	private Reads reads(Setting setting) {
		final Reads reads = this.reads.get(setting.id());
		if (reads == null) throw new IllegalArgumentException("Pack " + this.id + " does not declare the setting " + setting.id());
		return reads;
	}

	public record Reads(Setting setting, List<String> dependencies, boolean external, List<Reference> foreign) {
		static Reads of(Setting setting, Map<String, Setting> byId) {
			final List<String> dependencies = new ArrayList<>();
			final Deque<String> pending = new ArrayDeque<>();
			own(setting, pending);
			while (!pending.isEmpty()) {
				final String id = pending.poll();
				if (dependencies.contains(id)) continue;

				dependencies.add(id);
				final Setting referenced = byId.get(id);
				if (referenced != null) own(referenced, pending);
			}

			boolean external = Conditions.external(setting.condition());
			final List<Reference> foreign = new ArrayList<>();
			final List<String> visited = new ArrayList<>(dependencies);
			visited.add(setting.id());
			for (String id : visited) {
				final Setting referenced = byId.get(id);
				if (referenced == null) continue;

				external |= Conditions.external(referenced.condition());
				Conditions.references(referenced.condition(), reference -> {
					if (reference.namespace().isPresent() && !foreign.contains(reference)) foreign.add(reference);
				});
			}
			return new Reads(setting, List.copyOf(dependencies), external, List.copyOf(foreign));
		}

		private static void own(Setting setting, Deque<String> pending) {
			Conditions.references(setting.condition(), reference -> {
				if (reference.namespace().isEmpty()) pending.add(reference.setting());
			});
		}
	}
}
