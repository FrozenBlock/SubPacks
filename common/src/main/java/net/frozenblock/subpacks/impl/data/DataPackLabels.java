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

import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.frozenblock.subpacks.impl.DeclaredPack;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.util.GsonHelper;
import org.slf4j.Logger;

public final class DataPackLabels {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String DEFAULT = "en_us";

	public static Map<String, String> read(Pack pack, DeclaredPack declared, String language) {
		final Set<String> keys = keys(declared);
		final Map<String, String> labels = new HashMap<>();
		if (keys.isEmpty()) return labels;

		try {
			final List<PackResources> opened = pack.open().toList();
			try {
				for (PackResources resources : opened) {
					for (String namespace : resources.getNamespaces(PackType.CLIENT_RESOURCES)) {
						read(resources, namespace, DEFAULT, keys, labels);
						if (!DEFAULT.equals(language)) read(resources, namespace, language, keys, labels);
					}
				}
			} finally {
				opened.forEach(PackResources::close);
			}
		} catch (RuntimeException failure) {
			LOGGER.warn("Could not read the translations of data pack {}", pack.getId(), failure);
		}
		return labels;
	}

	private static Set<String> keys(DeclaredPack declared) {
		final Set<String> keys = new HashSet<>();
		for (SubPackDeclaration.Setting setting : declared.settings()) {
			setting.name().ifPresent(keys::add);
			setting.tooltip().ifPresent(keys::add);
			setting.category().ifPresent(keys::add);
			for (SubPackDeclaration.Value value : setting.body().values().values()) {
				value.name().ifPresent(keys::add);
				value.tooltip().ifPresent(keys::add);
			}
		}
		return keys;
	}

	private static void read(PackResources resources, String namespace, String language, Set<String> keys, Map<String, String> into) {
		final IoSupplier<InputStream> supplier = resources.getResource(
			PackType.CLIENT_RESOURCES,
			Identifier.fromNamespaceAndPath(namespace, "lang/" + language + ".json")
		);
		if (supplier == null) return;

		try (Reader reader = new InputStreamReader(supplier.get(), StandardCharsets.UTF_8)) {
			for (Map.Entry<String, JsonElement> entry : GsonHelper.parse(reader).entrySet()) {
				if (keys.contains(entry.getKey()) && entry.getValue().isJsonPrimitive()) into.put(entry.getKey(), entry.getValue().getAsString());
			}
		} catch (IOException | RuntimeException failure) {
			LOGGER.warn("Could not read {} translations from {}", language, namespace, failure);
		}
	}

	private DataPackLabels() {}
}
