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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.stream.Collectors;
import net.frozenblock.subpacks.api.SubPackCondition;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.frozenblock.subpacks.api.SubPackTestType;
import net.frozenblock.subpacks.platform.SubPacksPlatform;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

@ClientOnly
public final class SubPackTracking {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final long SLOW_POLL = TimeUnit.MILLISECONDS.toNanos(10);
	private static final int SLOW_POLLS_TO_REPORT = 10;
	private static final Map<Watched, Optional<String>> WATCHED = new ConcurrentHashMap<>();
	// Values the loaded resources were built with; a change elsewhere needs no reload.
	private static final Map<Read, Optional<String>> READ = new ConcurrentHashMap<>();
	private static final Map<String, List<String>> MOUNTED = new ConcurrentHashMap<>();
	private static final Map<String, List<String>> LOGGED_MOUNTS = new ConcurrentHashMap<>();
	private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();
	private static final AtomicBoolean RETEST = new AtomicBoolean();
	private static int slowPolls;
	public static final Conditions.Environment ENVIRONMENT = new Conditions.Environment() {
		@Override
		public @Nullable String setting(String namespace, String settingId) {
			return SubPackLookup.namespaced(namespace, settingId, true);
		}

		@Override
		public boolean test(SubPackCondition.Test test) {
			final SubPackTestType type = SubPackTests.usable(SubPackTests.Side.RESOURCE, test);
			if (type == null) return false;

			return Conditions.answer(test, type, member -> {
				final TestRead read = new TestRead(test.type(), type, test.target(), member);
				final Optional<String> value = read.read();
				WATCHED.putIfAbsent(read, value);
				return value.orElse(null);
			});
		}
	};

	public static Pack.Metadata withSubpacks(Pack pack, Pack.Metadata metadata) {
		if (!clientPack(pack)) return metadata;

		final String packId = pack.getId();
		final List<String> overlays = new ArrayList<>(metadata.overlays());
		final List<String> mounted = new ArrayList<>();
		for (String directory : subpacks(pack)) {
			if (overlays.contains(directory)) continue;

			overlays.add(directory);
			mounted.add(directory);
		}
		if (!mounted.equals(LOGGED_MOUNTS.put(packId, mounted)) && !mounted.isEmpty()) {
			LOGGER.info("Mounting subpacks {} for pack {}", mounted, packId);
		}
		if (mounted.isEmpty()) return metadata;

		return SubPacksPlatform.withOverlays(metadata, List.copyOf(overlays));
	}

	// Mods' data packs share their resource pack's id; only the client's own packs mount.
	private static boolean clientPack(Pack pack) {
		final PackRepository repository = SubPackLookup.repository();
		return repository != null && repository.getPack(pack.getId()) == pack;
	}

	// Data-only folders are skipped, so they never reload client resources.
	private static List<String> subpacks(Pack pack) {
		final DeclaredPack declared = SubPackSettings.declared(pack.getId());
		if (declared == null) return List.of();

		final List<String> folders = Conditions.mounted(declared.declaration(), SubPackState.active(declared), ENVIRONMENT);
		return ((PackFolders) pack).subpacks$withAssets(folders);
	}

	public static String resolve(String packId, String value) {
		if (value.indexOf('%') < 0) return value;

		final Matcher matcher = SubPackDeclaration.REFERENCE.matcher(value);
		final StringBuilder resolved = new StringBuilder();
		while (matcher.find()) {
			final String settingId = matcher.group(3);
			final String current;
			if (settingId != null) {
				current = remember(new Substituted(packId, settingId)).orElseGet(() -> {
					if (REPORTED.add(packId + '%' + settingId)) {
						LOGGER.error("Pack '{}' refers to the undeclared setting '{}', using 0", packId, settingId);
					}
					return "0";
				});
			} else {
				current = remember(new Namespaced(matcher.group(1), matcher.group(2))).orElse("0");
			}
			matcher.appendReplacement(resolved, Matcher.quoteReplacement(current));
		}
		matcher.appendTail(resolved);
		return resolved.toString();
	}

	public static Map<String, String> resolve(String packId, Map<String, String> values) {
		Map<String, String> resolved = null;
		for (Map.Entry<String, String> entry : values.entrySet()) {
			final String value = resolve(packId, entry.getValue());
			if (value.equals(entry.getValue())) continue;

			if (resolved == null) resolved = new LinkedHashMap<>(values);
			resolved.put(entry.getKey(), value);
		}
		return resolved == null ? values : Map.copyOf(resolved);
	}

	private static Optional<String> remember(Read read) {
		final Optional<String> current = read.current(true);
		READ.put(read, current);
		return current;
	}

	static void watchModSetting(String mod, String setting, @Nullable String value) {
		WATCHED.putIfAbsent(new ModSetting(mod, setting), Optional.ofNullable(value));
	}

	public static void poll() {
		final long start = System.nanoTime();
		final List<Watched> changed = refreshWatched();
		final long took = System.nanoTime() - start;
		slowPolls = took > SLOW_POLL ? slowPolls + 1 : 0;
		if (slowPolls == SLOW_POLLS_TO_REPORT) {
			LOGGER.warn(
				"Checking {} watched values took over {} ms per poll, last {} ms",
				WATCHED.size(), TimeUnit.NANOSECONDS.toMillis(SLOW_POLL), TimeUnit.NANOSECONDS.toMillis(took)
			);
		}
		if (!changed.isEmpty()) retest(changed);
	}

	public static void valuesChanged() {
		retest(refreshWatched());
	}

	public static void retestSoon() {
		RETEST.set(true);
	}

	static boolean takeRetest() {
		return RETEST.getAndSet(false);
	}

	private static void retest(List<Watched> changed) {
		SubPackState.resetAll();
		if (!stale()) return;

		final List<String> causes = new ArrayList<>(changed.size());
		for (Watched watched : changed) causes.add(watched.describe());
		SubPackReload.requestFor(causes);
	}

	private static List<Watched> refreshWatched() {
		ModSettings.refresh();
		final List<Watched> changed = new ArrayList<>();
		for (Map.Entry<Watched, Optional<String>> entry : WATCHED.entrySet()) {
			final Optional<String> current = entry.getKey().read();
			if (current.equals(entry.getValue())) continue;

			entry.setValue(current);
			changed.add(entry.getKey());
		}
		return changed;
	}

	public static void beginReload() {
		final PackRepository repository = SubPackLookup.repository();
		// NeoForge leaves hidden packs, mods' own among them, out of getAvailableIds.
		if (repository != null) retain(repository.getAvailablePacks().stream().map(Pack::getId).collect(Collectors.toUnmodifiableSet()));

		// Watch only what this reload reads.
		WATCHED.clear();
		READ.clear();
		MOUNTED.clear();
		SubPackState.invalidate();
		for (Pack pack : SubPackLookup.selectedDeclaring()) MOUNTED.put(pack.getId(), subpacks(pack));
	}

	private static void retain(Set<String> available) {
		SubPackSettings.retain(available);
		SubPackStore.retain(available);
		SubPackLabels.retain(available);
		PackFormats.retain(available);
		LOGGED_MOUNTS.keySet().retainAll(available);
	}

	public static void afterReload() {
		SubPackState.resetAll();
		SubPackReload.reloaded();
	}

	public static boolean stale() {
		for (Map.Entry<Read, Optional<String>> read : READ.entrySet()) {
			if (!read.getKey().current(false).equals(read.getValue())) return true;
		}
		for (Pack pack : SubPackLookup.selectedDeclaring()) {
			if (!subpacks(pack).equals(MOUNTED.get(pack.getId()))) return true;
		}
		return false;
	}

	private sealed interface Read permits Substituted, Namespaced {
		Optional<String> current(boolean record);
	}

	private record Substituted(String packId, String setting) implements Read {
		@Override
		public Optional<String> current(boolean record) {
			final DeclaredPack pack = SubPackSettings.declared(this.packId);
			final SubPackDeclaration.Setting own = pack == null ? null : pack.setting(this.setting);
			return Optional.ofNullable(own != null ? SubPackStore.value(pack, own) : SubPackLookup.anywhere(this.setting));
		}
	}

	private record Namespaced(String namespace, String setting) implements Read {
		@Override
		public Optional<String> current(boolean record) {
			return Optional.ofNullable(SubPackLookup.namespaced(this.namespace, this.setting, record));
		}
	}

	private sealed interface Watched permits ModSetting, TestRead {
		Optional<String> read();

		String describe();
	}

	private record ModSetting(String mod, String setting) implements Watched {
		@Override
		public Optional<String> read() {
			return Optional.ofNullable(ModSettings.value(this.mod, this.setting));
		}

		@Override
		public String describe() {
			return "The setting " + this.mod + ":" + this.setting;
		}
	}

	private record TestRead(Identifier id, SubPackTestType type, String target, String member) implements Watched {
		@Override
		public Optional<String> read() {
			try {
				return Optional.ofNullable(this.type.read(this.target, this.member));
			} catch (RuntimeException | LinkageError failure) {
				SubPackTests.report(this, "Condition test type {} failed on '{}'", this.id, this.target, failure);
				return Optional.empty();
			}
		}

		@Override
		public String describe() {
			return "The " + this.id + " test of '" + this.target + "'" + (this.member.isEmpty() ? "" : " for " + this.member);
		}
	}

	private SubPackTracking() {}
}
