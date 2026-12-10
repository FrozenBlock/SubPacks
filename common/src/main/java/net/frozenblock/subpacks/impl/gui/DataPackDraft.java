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

package net.frozenblock.subpacks.impl.gui;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.frozenblock.subpacks.api.SubPackCondition;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.frozenblock.subpacks.impl.Conditions;
import net.frozenblock.subpacks.impl.DeclaredPack;
import net.frozenblock.subpacks.impl.PackNames;
import net.frozenblock.subpacks.impl.SubPackTests;
import net.frozenblock.subpacks.impl.data.DataPackPayloads;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

@ClientOnly
public final class DataPackDraft extends DataSettings {
	private final Map<String, Module> modules = new LinkedHashMap<>();
	private final List<String> selected;
	private final Map<String, Component> titles = new HashMap<>();
	private final Map<String, String> failures = new HashMap<>();
	private final ThreadLocal<Set<String>> computing = ThreadLocal.withInitial(HashSet::new);

	public DataPackDraft(DataPackPayloads.State state) {
		this.selected = state.selected();
		for (DataPackPayloads.Entry entry : state.packs()) this.titles.put(entry.id(), entry.title());
		for (DataPackPayloads.Module module : state.modules()) {
			if (!module.failure().isEmpty()) {
				this.failures.put(module.packId(), module.failure());
				continue;
			}

			final SubPackTests.Side side = SubPackTests.parsing(SubPackTests.Side.DATA);
			try {
				final SubPackDeclaration declaration = SubPackDeclaration.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(module.section()))
					.getOrThrow(IllegalArgumentException::new);
				this.modules.put(module.packId(), new Module(DeclaredPack.of(module.packId(), declaration, null), module, new HashMap<>(module.values())));
			} catch (RuntimeException failure) {
				this.failures.put(module.packId(), String.valueOf(failure.getMessage()));
			} finally {
				SubPackTests.parsing(side);
			}
		}
	}

	public Map<String, Map<String, String>> changes() {
		final Map<String, Map<String, String>> changes = new HashMap<>();
		for (Module module : this.modules.values()) {
			final Map<String, String> changed = new HashMap<>();
			for (SubPackDeclaration.Setting setting : module.pack().settings()) {
				final String value = this.value(module.pack(), setting);
				if (!value.equals(setting.valueOr(module.sent().values().get(setting.id())))) changed.put(setting.id(), value);
			}
			if (!changed.isEmpty()) changes.put(module.pack().id(), changed);
		}
		return changes;
	}

	@Override
	public @Nullable DeclaredPack declared(String packId) {
		final Module module = this.modules.get(packId);
		return module == null ? null : module.pack();
	}

	@Override
	public @Nullable String failure(String packId) {
		return this.failures.get(packId);
	}

	@Override
	public Component title(String packId) {
		return this.titles.getOrDefault(packId, Component.literal(packId));
	}

	@Override
	Map<String, String> stored(DeclaredPack pack) {
		return this.modules.get(pack.id()).values();
	}

	@Override
	void store(DeclaredPack pack, Map<String, String> changes) {
		this.modules.get(pack.id()).values().putAll(changes);
	}

	@Override
	Map<String, String> active(DeclaredPack pack) {
		final Set<String> computing = this.computing.get();
		if (!computing.add(pack.id())) return Map.of();
		try {
			return Conditions.active(pack, setting -> this.value(pack, setting), new Environment(this.modules.get(pack.id()).sent()));
		} finally {
			computing.remove(pack.id());
		}
	}

	@Override
	Map<String, String> labels(String packId) {
		final Module module = this.modules.get(packId);
		return module == null ? Map.of() : module.sent().labels();
	}

	// Reads packs on the screen from the draft, the rest from the server.
	private final class Environment implements Conditions.Environment {
		private final DataPackPayloads.Module sent;

		private Environment(DataPackPayloads.Module sent) {
			this.sent = sent;
		}

		@Override
		public @Nullable String setting(String namespace, String settingId) {
			for (String packId : DataPackDraft.this.selected.reversed()) {
				final Module module = DataPackDraft.this.modules.get(packId);
				if (module == null || module.pack().setting(settingId) == null) continue;

				if (PackNames.names(namespace, packId, module.pack().declaration())) return DataPackDraft.this.active(module.pack()).get(settingId);
			}
			return this.sent.settings().get(namespace + ":" + settingId);
		}

		@Override
		public boolean test(SubPackCondition.Test test) {
			return this.sent.tests().getOrDefault(DataPackPayloads.key(test), false);
		}
	}

	private record Module(DeclaredPack pack, DataPackPayloads.Module sent, Map<String, String> values) {}
}
