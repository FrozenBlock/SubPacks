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
import java.util.LinkedHashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.frozenblock.subpacks.platform.SubPacksPlatform;
import org.junit.jupiter.api.Test;

final class ConfigReadingTest {

	@Test
	void jsonIsFlattenedToDottedKeys() {
		assertEquals(
			Map.of(
				"quality.weather", "fancy",
				"quality.distance", "12",
				"list.0", "1",
				"list.1", "two",
				"list.2.x", "true",
				"text", "1.0"
			),
			parse("mod.json", "{\"quality\": {\"weather\": \"fancy\", \"distance\": 12.0}, \"list\": [1, \"two\", {\"x\": true}], \"none\": null, \"text\": \"1.0\"}")
		);
	}

	@Test
	void json5AndJsoncTakeCommentsTrailingCommasAndBareKeys() {
		assertEquals(
			Map.of(
				"nested.level", "3",
				"shared", "folder",
				"hex", "16",
				"big", "1000"
			),
			parse("mod.json5", "// first\n{nested: {level: 3,}, shared: 'folder', /* between */ hex: 0x10, big: 1_000,}\n")
		);
	}

	@Test
	void tomlTablesArraysOfTablesAndComments() {
		assertEquals(
			Map.of(
				"top", "1",
				"section.enabled", "true",
				"section.name", "a # b",
				"section.deep.ratio", "0.5",
				"entries.0.id", "x",
				"entries.1.id", "y",
				"entries.1.list.0", "1",
				"entries.1.list.1", "2"
			),
			parse(
				"mod.toml",
				"top = 1\n[section]\nenabled = true # on\nname = \"a # b\"\n[section.deep]\nratio = 0.50\n"
					+ "[[entries]]\nid = 'x'\n[[entries]]\nid = 'y'\nlist = [1, 2]\n"
			)
		);
	}

	@Test
	void propertiesNormalizeNumbers() {
		assertEquals(Map.of("mode", "fancy", "scale", "1", "mask", "31"), parse("mod.properties", "mode=fancy\nscale=1.0\nmask=0x1F\n"));
	}

	@Test
	void optionsTxtUnquotesItsValues() {
		assertEquals(
			Map.of(
				"renderClouds", "fast",
				"gamma", "1",
				"lang", "en_us",
				"resourcePacks", "[\"vanilla\"]"
			),
			parse("options.txt", "renderClouds:\"fast\"\ngamma:1.0\nlang:en_us\nresourcePacks:[\"vanilla\"]\n")
		);
	}

	@Test
	void numbersHaveOneSpelling() {
		assertEquals("1", ConfigText.normalize("1.0"));
		assertEquals("-0.5", ConfigText.normalize("-0.50"));
		assertEquals("16", ConfigText.normalize("0x10"));
		assertEquals("1000", ConfigText.normalize("1_000"));
		assertEquals("10", ConfigText.normalize("1e1"));
		assertEquals("1d", ConfigText.normalize("1d"));
		assertEquals("NaN", ConfigText.normalize("NaN"));
		assertEquals("", ConfigText.normalize(""));
		assertEquals("0.7", ConfigText.answer(0.7F));
		assertEquals("1", ConfigText.answer(1.0D));
		assertEquals("true", ConfigText.answer(Boolean.TRUE));
		assertNull(ConfigText.answer(null));
	}

	@Test
	void modSettingsSearchTheModsFilesInOrder() throws IOException {
		final Path config = SubPacksPlatform.INSTANCE.configDir();
		Files.writeString(config.resolve("conformance.json"), "{\"shared\": \"named\"}");
		Files.writeString(config.resolve("conformance-extra.toml"), "shared = \"prefixed\"\nonly_prefixed = 1\n");
		Files.createDirectories(config.resolve("conformance"));
		Files.writeString(config.resolve("conformance/values.json5"), "{shared: 'folder', nested: {level: 3}}");
		ModSettings.refresh();

		assertEquals("named", ModSettings.value("conformance", "shared"));
		assertEquals("1", ModSettings.value("conformance", "only_prefixed"));
		assertEquals("3", ModSettings.value("conformance", "nested.level"));
		assertNull(ModSettings.value("conformance", "missing"));
		assertNull(ModSettings.value("not_installed", "shared"));
		assertEquals("1", ModSettings.config("conformance-extra.toml", "only_prefixed"));
		assertNull(ModSettings.config("../outside.json", "shared"));
	}

	@Test
	void filesAddedSinceTheLastCheckAreFound() throws IOException {
		final Path config = SubPacksPlatform.INSTANCE.configDir();
		Files.createDirectories(config.resolve("conformance/later"));
		ModSettings.refresh();
		assertNull(ModSettings.value("conformance", "added_beside"));
		assertNull(ModSettings.value("conformance", "added_inside"));

		Files.writeString(config.resolve("conformance_added.json"), "{\"added_beside\": 1}");
		Files.writeString(config.resolve("conformance/later/added.json"), "{\"added_inside\": 2}");
		ModSettings.refresh();
		assertEquals("1", ModSettings.value("conformance", "added_beside"));
		assertEquals("2", ModSettings.value("conformance", "added_inside"));
	}

	@Test
	void registeredSettingsWinAndAFailingOneReadsAsMissing() {
		ModSettings.register("conformance", "registered", () -> 0.7F);
		ModSettings.register("conformance", "broken", () -> {
			throw new IllegalStateException("no world");
		});
		assertEquals("0.7", ModSettings.value("conformance", "registered"));
		assertNull(ModSettings.value("conformance", "broken"));
	}

	@Test
	void packNamesMatchByIdOrFileNameIgnoringCase() {
		assertTrue(matches("Fresh Animations*", "file/Fresh Animations v1.9.zip"));
		assertTrue(matches("Fresh Animations*", "file/fresh animations.zip"));
		assertTrue(matches("pack?", "file/pack1"));
		assertFalse(matches("pack?", "file/pack12"));
		assertTrue(matches("a+b", "a+b"));
		assertFalse(matches("a+b", "aab"));
		assertTrue(matches("glowtone:glowtone", "mod/glowtone:glowtone"));
		assertTrue(matches("vanilla", "vanilla"));
		assertFalse(matches("vanilla", "file/vanilla_plus.zip"));
	}

	private static boolean matches(String pattern, String id) {
		return PackNames.matchesId(PackNames.pattern(pattern), id);
	}

	private static Map<String, String> parse(String fileName, String content) {
		final Map<String, String> values = new LinkedHashMap<>();
		ConfigText.parse(fileName, content, values);
		return values;
	}
}
