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

import java.util.List;
import java.util.Optional;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.frozenblock.subpacks.api.SubPackDeclaration.Setting;
import net.frozenblock.subpacks.impl.DeclaredPack;
import net.frozenblock.subpacks.impl.SubPackLabels;
import net.frozenblock.subpacks.impl.SubPackSettings;
import net.frozenblock.subpacks.impl.SubPackState;
import net.frozenblock.subpacks.impl.SubPackStore;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

@ClientOnly
public final class ResourceSettings implements PackSettingsModel {
	public static final ResourceSettings INSTANCE = new ResourceSettings();

	private ResourceSettings() {}

	@Override
	public @Nullable DeclaredPack declared(String packId) {
		return SubPackSettings.declared(packId);
	}

	@Override
	public @Nullable String failure(String packId) {
		return SubPackSettings.failure(packId);
	}

	@Override
	public Component title(String packId) {
		return SubPackLabels.title(packId);
	}

	@Override
	public String value(DeclaredPack pack, Setting setting) {
		return SubPackStore.value(pack, setting);
	}

	@Override
	public boolean applies(DeclaredPack pack, Setting setting) {
		return SubPackState.applies(pack, setting);
	}

	@Override
	public List<Setting> shown(DeclaredPack pack) {
		return SubPackState.shown(pack);
	}

	@Override
	public boolean stage(DeclaredPack pack, Setting setting, String value) {
		return SubPackState.stage(pack, setting, value);
	}

	@Override
	public void commit(DeclaredPack pack) {
		SubPackState.commit(pack);
	}

	@Override
	public Component name(String packId, Setting setting) {
		return SubPackLabels.name(packId, setting);
	}

	@Override
	public Component valueName(String packId, Setting setting, String value) {
		return SubPackLabels.valueName(packId, setting, value);
	}

	@Override
	public Optional<Component> describe(String packId, Setting setting, String value) {
		return SubPackLabels.describe(packId, setting, value);
	}

	@Override
	public Optional<Component> groupName(String packId, SubPackDeclaration.Group group) {
		return SubPackLabels.groupName(packId, group);
	}
}
