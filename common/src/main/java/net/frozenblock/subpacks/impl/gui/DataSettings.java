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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.frozenblock.subpacks.api.SubPackDeclaration.Setting;
import net.frozenblock.subpacks.impl.DeclaredPack;
import net.frozenblock.subpacks.impl.SubPackLabels;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.network.chat.Component;

@ClientOnly
abstract class DataSettings implements PackSettingsModel {

	abstract Map<String, String> stored(DeclaredPack pack);

	abstract void store(DeclaredPack pack, Map<String, String> changes);

	abstract Map<String, String> active(DeclaredPack pack);

	abstract Map<String, String> labels(String packId);

	@Override
	public String value(DeclaredPack pack, Setting setting) {
		return setting.valueOr(this.stored(pack).get(setting.id()));
	}

	@Override
	public boolean applies(DeclaredPack pack, Setting setting) {
		return this.active(pack).containsKey(setting.id());
	}

	@Override
	public List<Setting> shown(DeclaredPack pack) {
		final Map<String, String> active = this.active(pack);
		final List<Setting> settings = new ArrayList<>();
		for (Setting setting : pack.settings()) {
			if (!pack.external(setting) || active.containsKey(setting.id())) settings.add(setting);
		}
		return settings;
	}

	@Override
	public boolean stage(DeclaredPack pack, Setting setting, String value) {
		if (!setting.accepts(value) || value.equals(this.value(pack, setting))) return false;

		this.store(pack, Map.of(setting.id(), value));
		return true;
	}

	@Override
	public void commit(DeclaredPack pack) {
		final Map<String, String> active = this.active(pack);
		final Map<String, String> reset = new HashMap<>();
		for (Setting setting : pack.settings()) {
			if (active.containsKey(setting.id()) || pack.external(setting)) continue;
			if (!setting.defaultValue().equals(this.value(pack, setting))) reset.put(setting.id(), setting.defaultValue());
		}
		if (!reset.isEmpty()) this.store(pack, reset);
		SubPackWidgets.refresh();
	}

	@Override
	public Component name(String packId, Setting setting) {
		return SubPackLabels.label(setting.name(), setting.id(), this.labels(packId)::get);
	}

	@Override
	public Component valueName(String packId, Setting setting, String value) {
		return SubPackLabels.label(setting.valueKey(value), value, this.labels(packId)::get);
	}

	@Override
	public Optional<Component> describe(String packId, Setting setting, String value) {
		return setting.tooltipKey(value).map(key -> SubPackLabels.label(Optional.of(key), key, this.labels(packId)::get));
	}

	@Override
	public Optional<Component> groupName(String packId, SubPackDeclaration.Group group) {
		return group.category().map(key -> SubPackLabels.label(Optional.of(key), key, this.labels(packId)::get));
	}
}
