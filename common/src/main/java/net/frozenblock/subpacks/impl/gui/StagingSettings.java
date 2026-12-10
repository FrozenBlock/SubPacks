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

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.frozenblock.subpacks.impl.DeclaredPack;
import net.frozenblock.subpacks.impl.data.DataContext;
import net.frozenblock.subpacks.impl.data.DataPackLabels;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.Pack;
import org.jetbrains.annotations.Nullable;

@ClientOnly
public final class StagingSettings extends DataSettings {
	private final DataContext context;
	private final Map<String, Map<String, String>> labels = new ConcurrentHashMap<>();

	public StagingSettings(DataContext context) {
		this.context = context;
	}

	@Override
	public @Nullable DeclaredPack declared(String packId) {
		return this.context.declared(packId);
	}

	@Override
	public @Nullable String failure(String packId) {
		return this.context.failure(packId);
	}

	@Override
	public Component title(String packId) {
		final Pack pack = this.context.repository().getPack(packId);
		return pack != null ? pack.getTitle() : Component.literal(packId);
	}

	@Override
	Map<String, String> stored(DeclaredPack pack) {
		return this.context.stored(pack);
	}

	@Override
	void store(DeclaredPack pack, Map<String, String> changes) {
		this.context.set(pack, changes);
	}

	@Override
	Map<String, String> active(DeclaredPack pack) {
		return this.context.active(pack);
	}

	@Override
	Map<String, String> labels(String packId) {
		return this.labels.computeIfAbsent(packId, id -> {
			final Pack pack = this.context.repository().getPack(id);
			final DeclaredPack declared = this.context.declared(id);
			return pack == null || declared == null ? Map.of() : DataPackLabels.read(pack, declared, Minecraft.getInstance().options.languageCode);
		});
	}
}
