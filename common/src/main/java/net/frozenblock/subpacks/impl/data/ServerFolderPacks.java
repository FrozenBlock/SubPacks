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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.repository.Pack;
import org.jetbrains.annotations.Nullable;

public final class ServerFolderPacks {
	private static final String FOLDER = "datapacks";

	public static Map<String, Pack> offered(MinecraftServer server, DataContext context) {
		final Path folder = folder(server);
		final Path world = context.datapacks();
		if (folder == null || world == null || context.validator() == null || !Files.isDirectory(folder)) return Map.of();

		final Map<String, Pack> packs = new LinkedHashMap<>();
		FolderPacks.source(folder, world, context.validator()).loadPacks(pack -> packs.put(pack.getId(), pack));
		return packs;
	}

	public static boolean offers(MinecraftServer server) {
		final Path folder = folder(server);
		return folder != null && Files.isDirectory(folder);
	}

	// Nothing a player sends is written; the server only copies from its own folder.
	public static synchronized List<String> copyChosen(MinecraftServer server, DataContext context, List<String> chosen) {
		final Map<String, Pack> offered = offered(server, context);
		final Path folder = folder(server);
		final List<String> failed = new ArrayList<>();
		for (String id : chosen) {
			final Pack pack = offered.get(id);
			if (pack != null && !FolderPacks.copy(folder, FolderPacks.name(pack), context.datapacks())) failed.add(id);
		}
		return failed;
	}

	// In singleplayer the client offers the game folder instead.
	private static @Nullable Path folder(MinecraftServer server) {
		return server.isDedicatedServer() ? server.getServerDirectory().toAbsolutePath().normalize().resolve(FOLDER) : null;
	}

	private ServerFolderPacks() {}
}
