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

import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import net.frozenblock.subpacks.SubPacksConstants;
import net.frozenblock.subpacks.api.SubPackCondition;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.frozenblock.subpacks.api.SubPackDeclaration.Setting;
import net.frozenblock.subpacks.api.SubPackTestType;
import net.frozenblock.subpacks.impl.Conditions;
import net.frozenblock.subpacks.impl.DeclaredPack;
import net.frozenblock.subpacks.impl.ModSettings;
import net.frozenblock.subpacks.impl.PackNames;
import net.frozenblock.subpacks.impl.SubPackStore;
import net.frozenblock.subpacks.impl.SubPackTests;
import net.frozenblock.subpacks.platform.SubPacksPlatform;
import net.frozenblock.subpacks.mixin.PackRepositoryAccessor;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.validation.DirectoryValidator;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

public final class DataContext {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String FOLDER = SubPacksConstants.MOD_ID;
	private static final String EXTENSION = ".settings";
	private static final MetadataSectionType<Dynamic<?>> SECTION = new MetadataSectionType<>("subpacks", Codec.PASSTHROUGH);
	private static final ThreadLocal<@Nullable DataContext> READING = new ThreadLocal<>();
	private static final ThreadLocal<@Nullable DataContext> TESTING = new ThreadLocal<>();
	private static final ThreadLocal<Set<String>> COMPUTING = ThreadLocal.withInitial(HashSet::new);
	private static final Map<Path, DataContext> STAGING = new ConcurrentHashMap<>();
	// Re-Create copies a world's datapacks folder; its settings are seeded from the original world.
	private static final Map<Path, Path> SEEDS = new ConcurrentHashMap<>();
	private static volatile @Nullable DataContext loadingStaged;

	private final PackRepository repository;
	private final @Nullable Path world;
	private final @Nullable Path seed;
	private final @Nullable DirectoryValidator validator;
	private final Map<String, Declared> declared = new ConcurrentHashMap<>();
	private final Map<String, String> failures = new ConcurrentHashMap<>();
	private final Map<String, Map<String, String>> values = new ConcurrentHashMap<>();
	private final Map<String, List<String>> mounted = new ConcurrentHashMap<>();
	private final AtomicLong revision = new AtomicLong();
	private final Environment environment = new Environment();
	private volatile @Nullable Collection<String> loading;
	private volatile boolean staged;
	private volatile boolean safe;
	private @Nullable Found found;

	private DataContext(PackRepository repository, @Nullable Path world, @Nullable Path seed, @Nullable DirectoryValidator validator) {
		this.repository = repository;
		this.world = world;
		this.seed = seed;
		this.validator = validator;
	}

	public static void attach(PackRepository repository, Path datapacks, DirectoryValidator validator) {
		final Path absolute = datapacks.toAbsolutePath().normalize();
		final Path name = absolute.getFileName();
		final Path world = name != null && name.toString().equals(LevelResource.DATAPACK_DIR.id()) ? absolute.getParent() : null;
		final DataContext context = new DataContext(repository, world, world == null ? SEEDS.remove(absolute) : null, validator);
		((Repository) repository).subpacks$setContext(context);
		if (world == null) STAGING.put(absolute, context);
	}

	public static void attachDefaults(PackRepository repository) {
		((Repository) repository).subpacks$setContext(new DataContext(repository, null, null, null));
	}

	public static void seed(Path datapacks, Path world) {
		SEEDS.put(datapacks.toAbsolutePath().normalize(), world.toAbsolutePath().normalize());
	}

	public static @Nullable DataContext of(PackRepository repository) {
		return ((Repository) repository).subpacks$context();
	}

	public static @Nullable DataContext of(Pack pack) {
		return ((Stamped) pack).subpacks$context();
	}

	public static @Nullable DataContext staging(Path datapacks) {
		return STAGING.get(datapacks.toAbsolutePath().normalize());
	}

	public static void forgetStaging(Path datapacks) {
		STAGING.remove(datapacks.toAbsolutePath().normalize());
	}

	public void scan(Runnable scan) {
		final DataContext previous = READING.get();
		READING.set(this);
		try {
			scan.run();
		} finally {
			if (previous == null) {
				READING.remove();
			} else {
				READING.set(previous);
			}
		}

		final Set<String> available = new HashSet<>();
		for (Pack pack : this.repository.getAvailablePacks()) {
			((Stamped) pack).subpacks$setContext(this);
			available.add(pack.getId());
		}
		this.declared.keySet().retainAll(available);
		this.failures.keySet().retainAll(available);
		this.mounted.keySet().retainAll(available);
		// A world's files are read again, so values edited by hand apply on the next reload.
		if (this.world != null) this.values.clear();

		// Only new findings make an open Data Packs screen stale.
		final Found found = new Found(available, Map.copyOf(this.declared), Map.copyOf(this.failures));
		if (!found.equals(this.found)) {
			this.found = found;
			this.revision.incrementAndGet();
		}
	}

	public static void read(String packId, PackMetadataResources resources) {
		final DataContext context = READING.get();
		if (context != null) context.declare(packId, resources);
	}

	private void declare(String packId, PackMetadataResources resources) {
		final SubPackTests.Side side = SubPackTests.parsing(SubPackTests.Side.DATA);
		try {
			final SubPackDeclaration declaration = resources.getMetadataSection(SubPackDeclaration.TYPE);
			if (declaration == null || declaration.settings().isEmpty() && declaration.subpacks().isEmpty()) {
				this.declared.remove(packId);
				this.failures.remove(packId);
				return;
			}

			final Dynamic<?> raw = resources.getMetadataSection(SECTION);
			final String section = raw == null ? "{}" : raw.convert(JsonOps.INSTANCE).getValue().toString();
			final Declared previous = this.declared.put(packId, new Declared(DeclaredPack.of(packId, declaration, this.file(packId)), section));
			this.failures.remove(packId);
			if (previous == null || !previous.pack().declaration().equals(declaration)) {
				LOGGER.info("Data pack {} declares {} settings and {} subpacks", packId, declaration.settings().size(), declaration.subpacks().size());
			}
		} catch (IOException | RuntimeException | LinkageError failure) {
			this.declared.remove(packId);
			final String message = DeclaredPack.message(failure);
			if (!message.equals(this.failures.put(packId, message))) LOGGER.error("Could not read the settings declared by data pack {}: {}", packId, message);
		} finally {
			SubPackTests.parsing(side);
		}
	}

	private @Nullable Path file(String packId) {
		return this.world == null ? null : settingsFile(this.world, packId);
	}

	private static Path settingsFile(Path world, String packId) {
		return world.resolve(FOLDER).resolve(SubPackStore.sanitize(packId) + EXTENSION);
	}

	public PackRepository repository() {
		return this.repository;
	}

	public @Nullable Path world() {
		return this.world;
	}

	public @Nullable Path datapacks() {
		return this.world == null ? null : this.world.resolve(LevelResource.DATAPACK_DIR.id());
	}

	public @Nullable DirectoryValidator validator() {
		return this.validator;
	}

	public @Nullable DeclaredPack declared(String packId) {
		final Declared declared = this.declared.get(packId);
		return declared == null ? null : declared.pack();
	}

	public @Nullable String section(String packId) {
		final Declared declared = this.declared.get(packId);
		return declared == null ? null : declared.section();
	}

	public @Nullable String failure(String packId) {
		return this.failures.get(packId);
	}

	public long revision() {
		return this.revision.get();
	}

	public Map<String, String> stored(DeclaredPack pack) {
		if (this.world != null) return this.values.computeIfAbsent(pack.id(), id -> SubPackStore.read(pack.file()));
		if (this.seed == null) return this.values.getOrDefault(pack.id(), Map.of());
		return this.values.computeIfAbsent(pack.id(), id -> SubPackStore.read(settingsFile(this.seed, id)));
	}

	public String value(DeclaredPack pack, Setting setting) {
		return setting.valueOr(this.stored(pack).get(setting.id()));
	}

	public void set(DeclaredPack pack, Map<String, String> changes) {
		final Map<String, String> values = new HashMap<>(this.stored(pack));
		values.putAll(changes);
		this.values.put(pack.id(), Map.copyOf(values));
		if (this.world == null) {
			this.staged = true;
		} else {
			this.save(pack, pack.file());
		}
		this.revision.incrementAndGet();
	}

	public void restore(DeclaredPack pack, Map<String, String> values) {
		this.values.put(pack.id(), Map.copyOf(values));
		if (this.world != null) this.save(pack, pack.file());
		this.revision.incrementAndGet();
	}

	// Only stagedLoaded clears the change, so it stays staged if the load fails or is canceled.
	public boolean loadStaged() {
		if (!this.staged) return false;

		loadingStaged = this;
		return true;
	}

	public static void stagedLoaded() {
		final DataContext context = loadingStaged;
		loadingStaged = null;
		if (context != null) context.staged = false;
	}

	public void saveTo(Path world) {
		for (Declared declared : this.declared.values()) {
			if (!declared.pack().settings().isEmpty() && !this.stored(declared.pack()).isEmpty()) {
				this.save(declared.pack(), settingsFile(world, declared.pack().id()));
			}
		}
	}

	public void safeMode() {
		this.safe = true;
	}

	private void save(DeclaredPack pack, @Nullable Path file) {
		if (file == null) return;

		final JsonObject json = new JsonObject();
		for (Setting setting : pack.settings()) json.addProperty(setting.id(), this.value(pack, setting));
		try {
			SubPackStore.write(file, json.toString());
		} catch (IOException failure) {
			LOGGER.error("Failed to write {}", file, failure);
		}
	}

	public Map<String, String> active(DeclaredPack pack) {
		return this.testing(() -> {
			final Set<String> computing = COMPUTING.get();
			if (!computing.add(pack.id())) return Map.of();
			try {
				return Conditions.active(pack, setting -> this.value(pack, setting), this.environment);
			} finally {
				computing.remove(pack.id());
			}
		});
	}

	public List<Setting> shown(DeclaredPack pack) {
		final Map<String, String> active = this.active(pack);
		final List<Setting> settings = new ArrayList<>();
		for (Setting setting : pack.settings()) {
			if (!pack.external(setting) || active.containsKey(setting.id())) settings.add(setting);
		}
		return settings;
	}

	public List<String> mounts(DeclaredPack pack) {
		return this.testing(() -> Conditions.mounted(pack.declaration(), this.active(pack), this.environment));
	}

	public Map<String, List<String>> allMounts() {
		final Map<String, List<String>> mounts = new HashMap<>();
		for (Pack pack : this.selection()) {
			final Declared declared = this.declared.get(pack.getId());
			if (declared != null) mounts.put(pack.getId(), this.mounts(declared.pack()));
		}
		return mounts;
	}

	public Conditions.Environment environment() {
		return this.environment;
	}

	public Map<String, Boolean> tests(DeclaredPack pack) {
		return this.testing(() -> {
			final Map<String, Boolean> answers = new HashMap<>();
			for (Setting setting : pack.settings()) {
				Conditions.tests(setting.condition(), test -> answers.computeIfAbsent(DataPackPayloads.key(test), key -> this.environment.test(test)));
			}
			return answers;
		});
	}

	public Map<String, String> foreign(DeclaredPack pack) {
		return this.testing(() -> {
			final Map<String, String> values = new HashMap<>();
			for (Setting setting : pack.settings()) {
				for (Conditions.Reference reference : pack.foreign(setting)) {
					final String namespace = reference.namespace().orElseThrow();
					final String value = this.environment.setting(namespace, reference.setting());
					if (value != null) values.put(namespace + ":" + reference.setting(), value);
				}
			}
			return values;
		});
	}

	public Pack.Metadata withSubpacks(Pack pack, Pack.Metadata metadata) {
		final Declared declared = this.declared.get(pack.getId());
		if (declared == null) {
			this.mounted.remove(pack.getId());
			return metadata;
		}

		final List<String> overlays = new ArrayList<>(metadata.overlays());
		final List<String> mounted = new ArrayList<>();
		final List<String> folders = this.safe
			? this.testing(() -> Conditions.mounted(declared.pack().declaration(),
				Conditions.active(declared.pack(), Setting::defaultValue, this.environment), this.environment))
			: this.mounts(declared.pack());
		for (String folder : folders) {
			if (overlays.contains(folder)) continue;

			overlays.add(folder);
			mounted.add(folder);
		}
		final List<String> before = this.mounted.put(pack.getId(), List.copyOf(mounted));
		if (!mounted.equals(before) && !mounted.isEmpty()) LOGGER.info("Mounting subpacks {} for data pack {}", mounted, pack.getId());
		return mounted.isEmpty() ? metadata : SubPacksPlatform.withOverlays(metadata, List.copyOf(overlays));
	}

	public boolean mountedAny(String packId) {
		return !this.mounted.getOrDefault(packId, List.of()).isEmpty();
	}

	public void loading(Collection<String> ids) {
		this.loading = List.copyOf(ids);
	}

	public void loaded() {
		this.loading = null;
		this.revision.incrementAndGet();
	}

	public List<Pack> selection() {
		final Collection<String> loading = this.loading;
		return loading != null ? ((PackRepositoryAccessor) this.repository).subpacks$rebuildSelected(loading) : List.copyOf(this.repository.getSelectedPacks());
	}

	private <T> T testing(Supplier<T> work) {
		final DataContext previous = TESTING.get();
		TESTING.set(this);
		try {
			return work.get();
		} finally {
			if (previous == null) {
				TESTING.remove();
			} else {
				TESTING.set(previous);
			}
		}
	}

	public static @Nullable Boolean packEnabled(String target) {
		final DataContext context = TESTING.get();
		if (context == null) return null;

		final Pattern pattern = PackNames.pattern(target);
		for (Pack pack : context.selection()) {
			final Declared declared = context.declared.get(pack.getId());
			if (PackNames.matches(pattern, pack.getId(), declared == null ? null : declared.pack().declaration())) return true;
		}
		return false;
	}

	public static FeatureFlagSet features() {
		final DataContext context = TESTING.get();
		if (context == null) return FeatureFlags.DEFAULT_FLAGS;

		FeatureFlagSet features = FeatureFlagSet.of();
		for (Pack pack : context.selection()) features = features.join(pack.getRequestedFeatures());
		return features;
	}

	private final class Environment implements Conditions.Environment {
		@Override
		public @Nullable String setting(String namespace, String settingId) {
			// Game options are client-only.
			if (namespace.equals(Identifier.DEFAULT_NAMESPACE)) return null;

			final List<Pack> selection = DataContext.this.selection();
			for (Pack pack : selection.reversed()) {
				final Declared declared = DataContext.this.declared.get(pack.getId());
				if (declared == null || declared.pack().setting(settingId) == null) continue;

				if (PackNames.names(namespace, pack.getId(), declared.pack().declaration())) return DataContext.this.active(declared.pack()).get(settingId);
			}
			return namespace.indexOf('/') >= 0 ? null : ModSettings.value(namespace, settingId);
		}

		@Override
		public boolean test(SubPackCondition.Test test) {
			final SubPackTestType type = SubPackTests.usable(SubPackTests.Side.DATA, test);
			if (type == null) return false;

			return Conditions.answer(test, type, member -> {
				try {
					return type.read(test.target(), member);
				} catch (RuntimeException | LinkageError failure) {
					SubPackTests.report(List.of(test, member), "Condition test type {} failed on '{}'", test.type(), test.target(), failure);
					return null;
				}
			});
		}
	}

	private record Declared(DeclaredPack pack, String section) {}

	private record Found(Set<String> available, Map<String, Declared> declared, Map<String, String> failures) {}

	public interface Repository {
		@Nullable DataContext subpacks$context();

		void subpacks$setContext(DataContext context);
	}

	public interface Stamped {
		@Nullable DataContext subpacks$context();

		void subpacks$setContext(DataContext context);
	}
}
