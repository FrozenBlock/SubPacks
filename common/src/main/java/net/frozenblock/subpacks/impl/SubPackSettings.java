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

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.repository.Pack;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

@ClientOnly
public final class SubPackSettings {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final Map<String, DeclaredPack> DECLARED = new ConcurrentHashMap<>();
	private static final Map<String, String> FAILURES = new ConcurrentHashMap<>();

	public static void declare(String packId, Pack.ResourcesSupplier supplier, PackMetadataResources resources) {
		SubPackState.invalidate();
		try {
			final SubPackDeclaration declaration = resources.getMetadataSection(SubPackDeclaration.TYPE);
			if (declaration == null || declaration.settings().isEmpty() && declaration.subpacks().isEmpty()) {
				DECLARED.remove(packId);
				FAILURES.remove(packId);
				return;
			}

			final Path file = declaration.settings().isEmpty() ? null : SubPackStore.file(supplier, packId);
			final DeclaredPack previous = DECLARED.put(packId, DeclaredPack.of(packId, declaration, file));
			FAILURES.remove(packId);
			SubPackLabels.forget(packId);
			SubPackStore.forget(packId);
			if (previous == null || !previous.declaration().equals(declaration) || !Objects.equals(previous.file(), file)) {
				LOGGER.info(
					"Pack {} declares {} settings and {} subpacks{}",
					packId, declaration.settings().size(), declaration.subpacks().size(), file == null ? "" : ", stored in " + file
				);
			}
		} catch (IOException | RuntimeException | LinkageError failure) {
			DECLARED.remove(packId);
			final String message = DeclaredPack.message(failure);
			if (!message.equals(FAILURES.put(packId, message))) LOGGER.error("Could not read the settings declared by pack {}: {}", packId, message);
		}
	}

	public static @Nullable DeclaredPack declared(String packId) {
		return DECLARED.get(packId);
	}

	public static @Nullable SubPackDeclaration declaration(String packId) {
		final DeclaredPack pack = DECLARED.get(packId);
		return pack == null ? null : pack.declaration();
	}

	static Collection<DeclaredPack> all() {
		return DECLARED.values();
	}

	// NeoForge names mods' packs "mod/<id>"; accept either form.
	public static String canonical(String packId) {
		if (DECLARED.containsKey(packId) || SubPackLookup.exists(packId)) return packId;

		final String other = packId.startsWith("mod/") ? packId.substring(4) : "mod/" + packId;
		return DECLARED.containsKey(other) || SubPackLookup.exists(other) ? other : packId;
	}

	public static @Nullable String failure(@Nullable String packId) {
		return packId == null ? null : FAILURES.get(packId);
	}

	static void retain(Set<String> available) {
		DECLARED.keySet().retainAll(available);
		FAILURES.keySet().retainAll(available);
	}

	private SubPackSettings() {}
}
