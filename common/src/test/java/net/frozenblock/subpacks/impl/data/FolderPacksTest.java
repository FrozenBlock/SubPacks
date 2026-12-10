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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class FolderPacksTest {

	@Test
	void aZippedPackIsCopiedIntoTheWorld(@TempDir Path root) throws IOException {
		final Path game = Files.createDirectories(root.resolve("datapacks"));
		Files.writeString(game.resolve("Leafy.zip"), "zip");
		final Path world = root.resolve("world").resolve("datapacks");

		FolderPacks.copy(game, "Leafy.zip", world);

		assertEquals("zip", Files.readString(world.resolve("Leafy.zip")));
	}

	@Test
	void aFolderPackIsCopiedWithEverythingInIt(@TempDir Path root) throws IOException {
		final Path game = Files.createDirectories(root.resolve("datapacks"));
		final Path function = game.resolve("Leafy").resolve("data").resolve("leafy").resolve("function").resolve("grow.mcfunction");
		Files.createDirectories(function.getParent());
		Files.writeString(game.resolve("Leafy").resolve("pack.mcmeta"), "{}");
		Files.writeString(function, "say grow");
		final Path world = root.resolve("world").resolve("datapacks");

		FolderPacks.copy(game, "Leafy", world);

		assertEquals("{}", Files.readString(world.resolve("Leafy").resolve("pack.mcmeta")));
		assertEquals("say grow", Files.readString(world.resolve(game.relativize(function))));
	}

	@Test
	void aPackThatCannotBeCopiedLeavesNothingBehind(@TempDir Path root) throws IOException {
		final Path game = Files.createDirectories(root.resolve("datapacks"));
		final Path world = root.resolve("world").resolve("datapacks");

		assertFalse(FolderPacks.copy(game, "Gone.zip", world));
		assertFalse(Files.exists(world.resolve("Gone.zip")));
	}

	@Test
	void theWorldsOwnCopyIsKept(@TempDir Path root) throws IOException {
		final Path game = Files.createDirectories(root.resolve("datapacks"));
		Files.writeString(game.resolve("Leafy.zip"), "newer");
		final Path world = Files.createDirectories(root.resolve("world").resolve("datapacks"));
		Files.writeString(world.resolve("Leafy.zip"), "the world's");

		FolderPacks.copy(game, "Leafy.zip", world);

		assertEquals("the world's", Files.readString(world.resolve("Leafy.zip")));
	}
}
