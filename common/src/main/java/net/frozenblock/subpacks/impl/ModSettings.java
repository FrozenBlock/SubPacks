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

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import net.frozenblock.subpacks.platform.SubPacksPlatform;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

public final class ModSettings {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String MINECRAFT = "minecraft";
	private static final List<String> EXTENSIONS = List.of(".json", ".json5", ".jsonc", ".toml", ".properties");
	private static final long MAX_FILE_SIZE = 1L << 20;
	public static final Pattern MOD_ID = Pattern.compile("[a-z0-9_][a-z0-9_.-]*");
	private static final Map<Key, Supplier<?>> REGISTERED = new ConcurrentHashMap<>();
	private static final Map<Path, Parsed> FILES = new ConcurrentHashMap<>();
	private static final Map<String, Candidates> CANDIDATES = new ConcurrentHashMap<>();
	private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();
	// Folder times are coarse, so folders changed this recently are checked again.
	private static final long SETTLE = 2_000L;
	private static volatile long configModified = Long.MIN_VALUE;
	private static volatile long configChecked;
	private static final @Nullable Options OPTIONS = SubPacksPlatform.isClient() ? new GameOptions() : null;

	public static void register(String modId, String setting, Supplier<?> value) {
		REGISTERED.put(new Key(modId, setting), value);
	}

	public static @Nullable String value(String modId, String setting) {
		if (modId.equals(MINECRAFT)) return OPTIONS == null ? null : OPTIONS.read(setting);
		if (!MOD_ID.matcher(modId).matches() || !SubPacksPlatform.isModLoaded(modId)) return null;

		final Supplier<?> registered = REGISTERED.get(new Key(modId, setting));
		if (registered != null) {
			try {
				return ConfigText.answer(registered.get());
			} catch (RuntimeException | LinkageError failure) {
				report(modId + ':' + setting + "@supplier", "{}'s value for its setting {} failed: {}", modId, setting, failure);
				return null;
			}
		}

		for (Path file : CANDIDATES.computeIfAbsent(modId, ModSettings::candidates).files()) {
			final String value = read(file).get(setting);
			if (value != null) return value;
		}
		report(modId + ':' + setting, "None of {}'s config files has the setting {}", modId, setting);
		return null;
	}

	public static @Nullable String config(String file, String setting) {
		final Path path = configPath(file);
		final String value = path == null ? null : read(path).get(setting);
		if (value != null) return value;

		if (path != null && !Files.exists(path)) {
			report(file, "config/{} does not exist", file);
		} else {
			report(file + ':' + setting, "config/{} has no setting {}", file, setting);
		}
		return null;
	}

	public static @Nullable Path configPath(String file) {
		final Path root = SubPacksPlatform.configDir().toAbsolutePath().normalize();
		final Path path;
		try {
			path = root.resolve(file).normalize();
		} catch (InvalidPathException invalid) {
			return null;
		}
		return path.startsWith(root) && !path.equals(root) && rank(path) < EXTENSIONS.size() ? path : null;
	}

	public static void refresh() {
		if (OPTIONS != null) OPTIONS.refresh();

		final long checked = System.currentTimeMillis();
		final long modified = modified(SubPacksPlatform.configDir());
		final boolean settled = modified == configModified && !settling(modified, configChecked);
		configModified = modified;
		configChecked = checked;
		if (!settled) {
			CANDIDATES.clear();
			return;
		}
		CANDIDATES.values().removeIf(Candidates::changed);
	}

	private static Candidates candidates(String modId) {
		final long checked = System.currentTimeMillis();
		final Path root = SubPacksPlatform.configDir();
		final List<Path> named = new ArrayList<>();
		final List<Path> prefixed = new ArrayList<>();
		final List<Path> nested = new ArrayList<>();
		try (Stream<Path> files = Files.list(root)) {
			files.filter(ModSettings::readable).sorted().forEach(file -> {
				final String name = file.getFileName().toString();
				final String stem = name.substring(0, name.lastIndexOf('.'));
				if (stem.equals(modId)) {
					named.add(file);
				} else if (stem.startsWith(modId + "-") || stem.startsWith(modId + "_")) {
					prefixed.add(file);
				}
			});
		} catch (IOException | UncheckedIOException missing) {
			return new Candidates(List.of(), Map.of(), checked);
		}

		final Map<Path, Long> folders = new HashMap<>();
		final Path folder = root.resolve(modId);
		if (Files.isDirectory(folder)) {
			try (Stream<Path> files = Files.walk(folder, 4)) {
				files.forEach(file -> {
					if (Files.isDirectory(file)) {
						folders.put(file, modified(file));
					} else if (readable(file)) {
						nested.add(file);
					}
				});
			} catch (IOException | UncheckedIOException unreadable) {
				LOGGER.warn("Could not look through config/{}", modId, unreadable);
			}
			nested.sort(null);
		}

		named.sort(Comparator.comparingInt(ModSettings::rank));
		final List<Path> all = new ArrayList<>(named);
		all.addAll(prefixed);
		all.addAll(nested);
		return new Candidates(List.copyOf(all), Map.copyOf(folders), checked);
	}

	private static long modified(Path path) {
		try {
			return Files.getLastModifiedTime(path).toMillis();
		} catch (IOException missing) {
			return -1L;
		}
	}

	private static boolean settling(long modified, long checked) {
		return modified > checked - SETTLE;
	}

	private static boolean readable(Path path) {
		return Files.isRegularFile(path) && rank(path) < EXTENSIONS.size();
	}

	private static int rank(Path path) {
		final String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
		for (int index = 0; index < EXTENSIONS.size(); index++) {
			if (name.endsWith(EXTENSIONS.get(index))) return index;
		}
		return EXTENSIONS.size();
	}

	static Map<String, String> read(Path file) {
		final long modified;
		final long size;
		try {
			modified = Files.getLastModifiedTime(file).toMillis();
			size = Files.size(file);
		} catch (IOException missing) {
			FILES.remove(file);
			return Map.of();
		}

		final Parsed cached = FILES.get(file);
		if (cached != null && cached.modified() == modified && cached.size() == size) return cached.values();

		final Map<String, String> values = new LinkedHashMap<>();
		if (size > MAX_FILE_SIZE) {
			report(file + "@size", "{} is too large to be a config file", file);
		} else {
			try {
				ConfigText.parse(file.getFileName().toString(), Files.readString(file, StandardCharsets.UTF_8), values);
			} catch (IOException | RuntimeException failure) {
				report(file + "@" + modified, "Could not read all of {}: {}", file, failure.getMessage());
			}
		}

		final Map<String, String> frozen = Map.copyOf(values);
		FILES.put(file, new Parsed(modified, size, frozen));
		return frozen;
	}

	private static void report(String key, String message, Object... arguments) {
		if (REPORTED.add(key)) LOGGER.warn(message, arguments);
	}

	interface Options {
		@Nullable String read(String setting);

		void refresh();
	}

	private record Key(String modId, String setting) {}

	private record Parsed(long modified, long size, Map<String, String> values) {}

	private record Candidates(List<Path> files, Map<Path, Long> folders, long checked) {
		boolean changed() {
			for (Map.Entry<Path, Long> folder : this.folders.entrySet()) {
				final long modified = modified(folder.getKey());
				if (modified != folder.getValue() || settling(modified, this.checked)) return true;
			}
			return false;
		}
	}

	private ModSettings() {}
}
