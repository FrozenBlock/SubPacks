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

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.FolderRepositorySource;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.util.Util;
import net.minecraft.world.level.validation.DirectoryValidator;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

public final class FolderPacks {
	private static final Logger LOGGER = LogUtils.getLogger();
	// Never enabled on their own: a pack here is only offered until a world copies it.
	public static final PackSource SOURCE = PackSource.create(PackSource.NO_DECORATION, false);
	private static final String FOLDER_PACK = "file/";

	public static RepositorySource source(Path folder, @Nullable Path world, DirectoryValidator validator) {
		final RepositorySource packs = new FolderRepositorySource(folder, PackType.SERVER_DATA, SOURCE, validator);
		return consumer -> packs.loadPacks(pack -> {
			if (world == null || !Files.exists(world.resolve(name(pack)))) consumer.accept(pack);
		});
	}

	public static String name(Pack pack) {
		return pack.getId().substring(FOLDER_PACK.length());
	}

	public static boolean copy(Path folder, String name, Path world) {
		final Path target = world.resolve(name);
		if (Files.exists(target)) return true;

		try (Stream<Path> files = Files.walk(folder.resolve(name), FileVisitOption.FOLLOW_LINKS)) {
			Files.createDirectories(world);
			for (Path file : (Iterable<Path>) files::iterator) Util.copyBetweenDirs(folder, world, file);
			return true;
		} catch (IOException | UncheckedIOException failure) {
			LOGGER.warn("Could not copy data pack {} into {}", name, world, failure);
			delete(target);
			return false;
		}
	}

	public static void delete(Path target) {
		if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS)) return;

		try (Stream<Path> files = Files.walk(target)) {
			for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
		} catch (IOException | UncheckedIOException failure) {
			LOGGER.warn("Could not remove the partial copy {}", target, failure);
		}
	}

	private FolderPacks() {}
}
