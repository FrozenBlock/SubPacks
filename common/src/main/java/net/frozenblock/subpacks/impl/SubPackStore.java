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

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.frozenblock.subpacks.SubPacksConstants;
import net.frozenblock.subpacks.api.SubPackDeclaration.Setting;
import net.frozenblock.subpacks.mixin.FileResourcesSupplierAccessor;
import net.frozenblock.subpacks.mixin.PathResourcesSupplierAccessor;
import net.frozenblock.subpacks.platform.SubPacksPlatform;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

public final class SubPackStore {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String EXTENSION = ".settings";
	// Atomic save: write beside the settings file, then move over it.
	private static final String TEMPORARY = ".tmp";
	// Server packs are named "server/<serial>/<uuid>"; only the uuid is stable.
	private static final Pattern SERVER_PACK = Pattern.compile("server/\\p{XDigit}{8}/(.+)");
	private static final Map<String, Map<String, String>> VALUES = new ConcurrentHashMap<>();

	public static String value(DeclaredPack pack, Setting setting) {
		return setting.valueOr(stored(pack).get(setting.id()));
	}

	static Map<String, String> stored(DeclaredPack pack) {
		return VALUES.computeIfAbsent(pack.id(), id -> read(pack.file()));
	}

	// Replaces the map whole, so a reader on another thread never sees half a change.
	static void put(DeclaredPack pack, Map<String, String> changes) {
		VALUES.compute(pack.id(), (id, old) -> {
			final Map<String, String> values = new HashMap<>(old != null ? old : read(pack.file()));
			values.putAll(changes);
			return Map.copyOf(values);
		});
	}

	static void forget(String packId) {
		VALUES.remove(packId);
	}

	static void retain(Set<String> available) {
		VALUES.keySet().retainAll(available);
	}

	static void save(DeclaredPack pack) {
		final Path path = pack.file();
		if (path == null) return;

		final JsonObject json = new JsonObject();
		for (Setting setting : pack.settings()) json.addProperty(setting.id(), value(pack, setting));
		try {
			write(path, json.toString());
		} catch (IOException failure) {
			LOGGER.error("Failed to write {}", path, failure);
		}
	}

	public static void write(Path path, String content) throws IOException {
		final Path parent = path.getParent();
		if (parent != null) Files.createDirectories(parent);

		final Path temporary = path.resolveSibling(path.getFileName() + TEMPORARY);
		try {
			Files.writeString(temporary, content);
			try {
				Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException unsupported) {
				Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException failure) {
			try {
				Files.deleteIfExists(temporary);
			} catch (IOException cleanup) {
				failure.addSuppressed(cleanup);
			}
			throw failure;
		}
	}

	// Only packs in the resourcepacks folder keep their settings beside them.
	static Path file(Pack.ResourcesSupplier supplier, String packId) {
		if (packId.startsWith("file/") && supplier instanceof FilePackResources.FileResourcesSupplier file) {
			return sibling(((FileResourcesSupplierAccessor) file).subpacks$getContent().toPath(), true);
		}

		if (packId.startsWith("file/") && supplier instanceof PathPackResources.PathResourcesSupplier path) {
			return sibling(((PathResourcesSupplierAccessor) path).subpacks$getContent(), false);
		}

		return SubPacksPlatform.configDir().resolve(SubPacksConstants.MOD_ID).resolve(sanitize(storageKey(packId)) + EXTENSION);
	}

	static String storageKey(String packId) {
		final Matcher server = SERVER_PACK.matcher(packId);
		return server.matches() ? "server/" + server.group(1) : packId;
	}

	public static boolean isSettingsFile(@Nullable Path file) {
		final Path name = file == null ? null : file.getFileName();
		if (name == null) return false;

		final String text = name.toString();
		return text.endsWith(EXTENSION) || text.endsWith(EXTENSION + TEMPORARY);
	}

	public static String sanitize(String packId) {
		final StringBuilder builder = new StringBuilder(packId.length());
		for (char character : packId.toLowerCase(Locale.ROOT).toCharArray()) {
			final boolean allowed = (character >= 'a' && character <= 'z') || (character >= '0' && character <= '9')
				|| character == '_' || character == '-' || character == '.';
			builder.append(allowed ? character : '_');
		}
		return builder.toString();
	}

	private static Path sibling(Path content, boolean archive) {
		final String name = content.getFileName().toString();
		final int dot = archive ? name.lastIndexOf('.') : -1;
		final String stem = dot > 0 ? name.substring(0, dot) : name;
		final Path parent = content.toAbsolutePath().getParent();
		return (parent != null ? parent : content.toAbsolutePath()).resolve(stem + EXTENSION);
	}

	public static Map<String, String> read(@Nullable Path path) {
		if (path == null || !Files.exists(path)) return Map.of();

		final Map<String, String> loaded = new LinkedHashMap<>();
		try (Reader reader = Files.newBufferedReader(path)) {
			for (Map.Entry<String, JsonElement> entry : GsonHelper.parse(reader).entrySet()) {
				if (entry.getValue().isJsonPrimitive()) loaded.put(entry.getKey(), entry.getValue().getAsString());
			}
		} catch (IOException | RuntimeException failure) {
			LOGGER.error("Failed to read {}", path, failure);
		}
		return Map.copyOf(loaded);
	}

	private SubPackStore() {}
}
