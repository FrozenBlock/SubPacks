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

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class PackAssetsTest {
	private static final List<String> FOLDERS = List.of("visuals", "rules", "empty", "nested", "missing");

	@Test
	void aZippedPacksFoldersAreSortedInOnePass(@TempDir Path root) throws IOException {
		final Path zip = root.resolve("pack.zip");
		try (OutputStream out = Files.newOutputStream(zip); ZipOutputStream entries = new ZipOutputStream(out)) {
			// No directory entries, as many zip tools write them.
			for (String name : List.of(
				"pack.mcmeta",
				"assets/minecraft/lang/en_us.json",
				"visuals/assets/minecraft/textures/block/stone.png",
				"rules/data/minecraft/recipe/stone.json",
				"empty/",
				"nested/visuals/assets/minecraft/lang/en_us.json"
			)) {
				entries.putNextEntry(new ZipEntry(name));
				entries.closeEntry();
			}
		}

		assertEquals(
			Map.of("visuals", true, "rules", false, "empty", false, "nested", false, "missing", false),
			PackAssets.inZip(zip.toFile(), FOLDERS)
		);
	}

	@Test
	void aFolderPacksFoldersAreLookedAtDirectly(@TempDir Path root) throws IOException {
		Files.createDirectories(root.resolve("visuals/assets/minecraft"));
		Files.createDirectories(root.resolve("rules/data/minecraft"));
		Files.createDirectories(root.resolve("empty"));
		Files.createDirectories(root.resolve("nested/visuals/assets"));

		assertEquals(
			Map.of("visuals", true, "rules", false, "empty", false, "nested", false, "missing", false),
			PackAssets.inFolder(root, FOLDERS)
		);
	}
}
