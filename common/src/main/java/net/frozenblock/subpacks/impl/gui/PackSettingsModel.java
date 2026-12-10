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
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

@ClientOnly
public interface PackSettingsModel {
	@Nullable DeclaredPack declared(String packId);

	@Nullable String failure(String packId);

	Component title(String packId);

	String value(DeclaredPack pack, Setting setting);

	boolean applies(DeclaredPack pack, Setting setting);

	List<Setting> shown(DeclaredPack pack);

	default boolean set(DeclaredPack pack, Setting setting, String value) {
		if (!this.stage(pack, setting, value)) return false;

		this.commit(pack);
		return true;
	}

	boolean stage(DeclaredPack pack, Setting setting, String value);

	void commit(DeclaredPack pack);

	Component name(String packId, Setting setting);

	Component valueName(String packId, Setting setting, String value);

	Optional<Component> describe(String packId, Setting setting, String value);

	Optional<Component> groupName(String packId, SubPackDeclaration.Group group);
}
