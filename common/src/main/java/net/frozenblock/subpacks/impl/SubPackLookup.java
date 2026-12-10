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
import java.util.Collection;
import java.util.List;
import java.util.regex.Pattern;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import org.jetbrains.annotations.Nullable;

@ClientOnly
public final class SubPackLookup {

	// Null until Minecraft has made its pack repository; NeoForge runs mod constructors and config loading before that.
	static @Nullable PackRepository repository() {
		final Minecraft minecraft = Minecraft.getInstance();
		return minecraft == null ? null : minecraft.getResourcePackRepository();
	}

	static boolean exists(String packId) {
		final PackRepository repository = repository();
		return repository != null && repository.getPack(packId) != null;
	}

	private static Collection<Pack> selectedPacks() {
		final PackRepository repository = repository();
		return repository == null ? List.of() : repository.getSelectedPacks();
	}

	public static boolean selected(String packId) {
		for (Pack pack : selectedPacks()) {
			if (pack.getId().equals(packId)) return true;
		}
		return false;
	}

	public static List<Pack> selectedDeclaring() {
		final List<Pack> packs = new ArrayList<>();
		for (Pack pack : selectedPacks()) {
			if (SubPackSettings.declared(pack.getId()) != null) packs.add(pack);
		}
		return packs;
	}

	public static @Nullable String namespaced(String namespace, String settingId, boolean record) {
		final Pack pack = packFor(namespace, settingId);
		if (pack != null) return SubPackState.values(pack.getId()).get(settingId);
		if (namespace.indexOf('/') >= 0) return null;

		final String value = ModSettings.value(namespace, settingId);
		if (record) SubPackTracking.watchModSetting(namespace, settingId, value);
		return value;
	}

	public static @Nullable Pack packFor(String namespace, String settingId) {
		final List<Pack> selected = new ArrayList<>(selectedPacks());
		for (Pack pack : selected.reversed()) {
			final SubPackDeclaration declaration = SubPackSettings.declaration(pack.getId());
			if (declaration == null || declaration.setting(settingId) == null) continue;

			if (PackNames.names(namespace, pack.getId(), declaration)) return pack;
		}
		return null;
	}

	static @Nullable String anywhere(String settingId) {
		final List<Pack> selected = new ArrayList<>(selectedPacks());
		for (Pack pack : selected.reversed()) {
			final DeclaredPack declared = SubPackSettings.declared(pack.getId());
			final SubPackDeclaration.Setting setting = declared == null ? null : declared.setting(settingId);
			if (setting != null) return SubPackStore.value(declared, setting);
		}
		return null;
	}

	public static boolean packEnabled(String target) {
		final Pattern pattern = PackNames.pattern(target);
		for (Pack pack : selectedPacks()) {
			if (PackNames.matches(pattern, pack.getId(), SubPackSettings.declaration(pack.getId()))) return true;
		}
		return false;
	}

	private SubPackLookup() {}
}
