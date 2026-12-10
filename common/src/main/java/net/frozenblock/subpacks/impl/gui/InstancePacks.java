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

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.frozenblock.subpacks.impl.data.FolderPacks;
import net.frozenblock.subpacks.mixin.PackRepositoryAccessor;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.RepositorySource;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

@ClientOnly
public final class InstancePacks {
	private static final Logger LOGGER = LogUtils.getLogger();

	public static Path folder() {
		return Minecraft.getInstance().gameDirectory.toPath().resolve("datapacks");
	}

	public static RepositorySource source(@Nullable Path world) {
		final Path folder = folder();
		try {
			Files.createDirectories(folder);
		} catch (IOException failure) {
			LOGGER.warn("Could not make the data pack folder {}", folder, failure);
		}
		return FolderPacks.source(folder, world, Minecraft.getInstance().directoryValidator());
	}

	public static void addTo(PackRepository repository, @Nullable Path world) {
		final PackRepositoryAccessor access = (PackRepositoryAccessor) repository;
		final Set<RepositorySource> sources = new LinkedHashSet<>(access.subpacks$getSources());
		sources.add(source(world));
		access.subpacks$setSources(sources);
	}

	public static Set<String> copyInto(Collection<Pack> chosen, Path world, boolean whole) {
		final Set<String> failed = new LinkedHashSet<>();
		final List<Path> copied = new ArrayList<>();
		for (Pack pack : chosen) {
			if (pack.getPackSource() != FolderPacks.SOURCE) continue;
			final Path target = world.resolve(FolderPacks.name(pack));
			if (Files.exists(target)) continue;

			if (FolderPacks.copy(folder(), FolderPacks.name(pack), world)) {
				copied.add(target);
			} else {
				failed.add(pack.getId());
			}
		}
		if (!failed.isEmpty()) {
			if (whole) copied.forEach(FolderPacks::delete);
			Minecraft.getInstance().execute(() -> SystemToast.onPackCopyFailure(Minecraft.getInstance(), String.join(", ", failed)));
		}
		return failed;
	}

	private InstancePacks() {}
}
