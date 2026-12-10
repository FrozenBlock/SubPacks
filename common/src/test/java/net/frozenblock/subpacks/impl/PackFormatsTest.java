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
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

final class PackFormatsTest {
	private static final int FORMAT = 5;

	static {
		PackFormats.register("conformance", FORMAT, Component.literal("Conformance"));
	}

	@Test
	void aPackMadeForThisFormatIsFine() throws IOException {
		assertEquals("", kind("fits", "\"conformance\": {\"min_format\": 4, \"max_format\": 6}"));
	}

	@Test
	void aPackMadeForOtherFormatsIsMarked() throws IOException {
		assertEquals("new", kind("newer", "\"conformance\": {\"min_format\": 6, \"max_format\": 7}"));
		assertEquals("old", kind("older", "\"conformance\": {\"min_format\": 1, \"max_format\": 4}"));
	}

	@Test
	void aBrokenSectionIsUnknown() throws IOException {
		assertEquals("unknown", kind("reversed", "\"conformance\": {\"min_format\": 6, \"max_format\": 5}"));
		assertEquals("unknown", kind("half", "\"conformance\": {\"min_format\": 5}"));
		assertEquals("unknown", kind("fraction", "\"conformance\": {\"min_format\": 4.5, \"max_format\": 6}"));
		assertEquals("unknown", kind("text", "\"conformance\": {\"min_format\": \"5\", \"max_format\": 5}"));
		assertEquals("unknown", kind("not_a_section", "\"conformance\": 5"));
	}

	@Test
	void aPackThatNamesNoFormatsIsNotChecked() throws IOException {
		assertEquals("", kind("unstated", null));
	}

	@Test
	void subPacksChecksItsOwnSection() throws IOException {
		assertEquals("new", kind("subpacks_newer", "\"subpacks\": {\"min_format\": 1000, \"max_format\": 1000, \"later\": true}"));
		assertEquals("", kind("subpacks_fits", "\"subpacks\": {\"min_format\": 1, \"max_format\": 1}"));
		assertEquals("unknown", kind("subpacks_unstated", "\"subpacks\": {\"settings\": []}"));
	}

	private static String kind(String id, String section) throws IOException {
		final Path root = Files.createTempDirectory("subpacks-pack-format");
		final String pack = "\"pack\": {\"min_format\": 88, \"max_format\": 88, \"description\": \"test\"}";
		Files.writeString(root.resolve("pack.mcmeta"), "{" + pack + (section == null ? "" : ", " + section) + "}");

		final PackLocationInfo location = new PackLocationInfo(id, Component.literal(id), PackSource.DEFAULT, Optional.empty());
		try (PathPackResources resources = new PathPackResources(location, root)) {
			PackFormats.check(id, resources);
		}
		return PackFormats.mismatch(id)
			.map(mismatch -> ((TranslatableContents) mismatch.description().getContents()).getKey())
			.map(key -> key.substring(key.lastIndexOf('.') + 1))
			.orElse("");
	}
}
