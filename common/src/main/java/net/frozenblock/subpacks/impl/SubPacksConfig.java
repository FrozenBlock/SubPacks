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

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import net.frozenblock.subpacks.SubPacksConstants;
import net.frozenblock.subpacks.platform.SubPacksPlatform;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.util.GsonHelper;
import org.slf4j.Logger;

// Read once at startup; the switches only hide buttons and screens.
@ClientOnly
public final class SubPacksConfig {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String COGS = "resource_pack_screen_cogs";
	private static final String VIDEO_SETTINGS = "video_settings";
	private static final String SODIUM_PAGES = "sodium_pages";
	private static final String MOD_LIST = "mod_list_screen";
	private static final String DATA_PACKS = "world_options_data_packs";
	private static final Values DEFAULTS = new Values(true, true, true, true, true);
	private static final Values VALUES = load(SubPacksPlatform.configDir().resolve(SubPacksConstants.MOD_ID + ".json"));

	public static boolean cogs() {
		return VALUES.cogs();
	}

	public static boolean videoSettings() {
		return VALUES.videoSettings();
	}

	public static boolean sodiumPages() {
		return VALUES.sodiumPages();
	}

	public static boolean modList() {
		return VALUES.modList();
	}

	public static boolean dataPacks() {
		return VALUES.dataPacks();
	}

	private static Values load(Path path) {
		if (!Files.exists(path)) {
			save(path, DEFAULTS);
			return DEFAULTS;
		}

		final JsonObject json;
		final Values loaded;
		try (Reader reader = Files.newBufferedReader(path)) {
			json = GsonHelper.parse(reader);
			loaded = new Values(
				GsonHelper.getAsBoolean(json, COGS, true),
				GsonHelper.getAsBoolean(json, VIDEO_SETTINGS, true),
				GsonHelper.getAsBoolean(json, SODIUM_PAGES, true),
				GsonHelper.getAsBoolean(json, MOD_LIST, true),
				GsonHelper.getAsBoolean(json, DATA_PACKS, true)
			);
		} catch (IOException | RuntimeException failure) {
			LOGGER.error("Could not read {}, using the defaults", path, failure);
			return DEFAULTS;
		}

		if (!json.has(COGS) || !json.has(VIDEO_SETTINGS) || !json.has(SODIUM_PAGES) || !json.has(MOD_LIST) || !json.has(DATA_PACKS)) save(path, loaded);
		return loaded;
	}

	// Written out in full, so a modpack sees every switch there is.
	private static void save(Path path, Values values) {
		final JsonObject json = new JsonObject();
		json.addProperty(COGS, values.cogs());
		json.addProperty(VIDEO_SETTINGS, values.videoSettings());
		json.addProperty(SODIUM_PAGES, values.sodiumPages());
		json.addProperty(MOD_LIST, values.modList());
		json.addProperty(DATA_PACKS, values.dataPacks());
		try {
			Files.createDirectories(path.getParent());
			Files.writeString(path, new GsonBuilder().setPrettyPrinting().create().toJson((JsonElement) json));
		} catch (IOException failure) {
			LOGGER.error("Could not write {}", path, failure);
		}
	}

	private record Values(boolean cogs, boolean videoSettings, boolean sodiumPages, boolean modList, boolean dataPacks) {}

	private SubPacksConfig() {}
}
