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

package net.frozenblock.subpacks.impl.data;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.frozenblock.subpacks.SubPacksConstants;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.frozenblock.subpacks.impl.DeclaredPack;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.repository.Pack;

public final class DataPackStorage {

	public static void write(MinecraftServer server) {
		final DataContext context = DataContext.of(server.getPackRepository());
		if (context == null) return;

		final Set<Identifier> written = new HashSet<>();
		for (Pack pack : context.selection()) {
			final DeclaredPack declared = context.declared(pack.getId());
			if (declared == null || declared.settings().isEmpty()) continue;

			final CompoundTag values = new CompoundTag();
			for (Map.Entry<String, String> value : context.active(declared).entrySet()) {
				final SubPackDeclaration.Setting setting = declared.setting(value.getKey());
				if (setting != null) values.put(value.getKey(), tag(setting, value.getValue()));
			}
			final Identifier id = id(pack.getId(), declared.declaration());
			server.getCommandStorage().set(id, values);
			written.add(id);
		}

		// Clear the storage of packs no longer enabled.
		for (Identifier id : server.getCommandStorage().keys().toList()) {
			if (id.getNamespace().equals(SubPacksConstants.MOD_ID) && !written.contains(id)) server.getCommandStorage().set(id, new CompoundTag());
		}
	}

	public static Identifier id(String packId, SubPackDeclaration declaration) {
		if (declaration.id().isPresent()) return SubPacksConstants.id(declaration.id().get());

		final StringBuilder path = new StringBuilder(packId.length());
		for (char character : packId.toLowerCase(Locale.ROOT).toCharArray()) path.append(Identifier.validPathChar(character) ? character : '_');
		return SubPacksConstants.id(path.toString());
	}

	private static Tag tag(SubPackDeclaration.Setting setting, String value) {
		if (setting.isToggle()) return ByteTag.valueOf(Boolean.parseBoolean(value));
		if (!(setting.body() instanceof SubPackDeclaration.Slider)) return StringTag.valueOf(value);

		final double number = Double.parseDouble(value);
		return number == Math.rint(number) && Math.abs(number) <= Integer.MAX_VALUE ? IntTag.valueOf((int) number) : DoubleTag.valueOf(number);
	}

	private DataPackStorage() {}
}
