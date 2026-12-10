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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class SettingsStorageTest {
	private static final String UUID = "6f1d2b9e-3c4a-4e5f-8a7b-0c1d2e3f4a5b";

	@Test
	void aServersPackKeepsOneNameFromJoinToJoin() {
		assertEquals("server/" + UUID, SubPackStore.storageKey("server/00000000/" + UUID));
		assertEquals(SubPackStore.storageKey("server/00000003/" + UUID), SubPackStore.storageKey("server/0000001F/" + UUID));
	}

	@Test
	void otherPacksAreKeptByTheirIds() {
		for (String id : List.of(
			"file/Leafy.zip", "file/Leafy", "mod/glowtone", "glowtone:glowtone", "vanilla", "server/" + UUID,
			"server/0000000G/" + UUID, "server/000000001/" + UUID
		)) {
			assertEquals(id, SubPackStore.storageKey(id), id);
		}
	}

	@Test
	void savingReplacesTheFileWholeAndLeavesNothingBehind(@TempDir Path folder) throws IOException {
		final Path file = folder.resolve("config").resolve("Leafy.settings");
		SubPackStore.write(file, "{\"density\":\"3\"}");
		SubPackStore.write(file, "{\"density\":\"5\"}");

		assertEquals("{\"density\":\"5\"}", Files.readString(file));
		try (Stream<Path> files = Files.list(file.getParent())) {
			assertEquals(List.of(file), files.toList());
		}
	}

	@Test
	void settingsFilesAreToldApartFromPacks() {
		assertTrue(SubPackStore.isSettingsFile(Path.of("Leafy.settings")));
		assertTrue(SubPackStore.isSettingsFile(Path.of("Leafy.settings.tmp")));
		assertFalse(SubPackStore.isSettingsFile(Path.of("Leafy.zip")));
		assertFalse(SubPackStore.isSettingsFile(Path.of("Leafy")));
		assertFalse(SubPackStore.isSettingsFile(Path.of("Leafy.tmp")));
		assertFalse(SubPackStore.isSettingsFile(null));
	}
}
