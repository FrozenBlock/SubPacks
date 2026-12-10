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
import com.mojang.serialization.DataResult;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import net.frozenblock.subpacks.SubPacksConstants;
import net.frozenblock.subpacks.api.SubPackCondition;
import net.frozenblock.subpacks.api.SubPackTestType;
import net.frozenblock.subpacks.impl.data.DataContext;
import net.frozenblock.subpacks.platform.SubPacksPlatform;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

// Plain maps, as registries freeze before packs are read.
public final class SubPackTests {
	private static final Logger LOGGER = LogUtils.getLogger();
	public static final Identifier SETTING = SubPacksConstants.id("setting");
	private static final Map<Side, Types> SIDES = new EnumMap<>(Side.class);
	private static final Set<Object> REPORTED = ConcurrentHashMap.newKeySet();
	private static final AtomicBoolean CHANGED = new AtomicBoolean();
	private static final ThreadLocal<Side> PARSING = ThreadLocal.withInitial(() -> Side.RESOURCE);

	static {
		for (Side side : Side.values()) SIDES.put(side, new Types(side));

		final SubPackTestType mod = SubPackTestType.state(SubPacksPlatform::isModLoaded)
			.validate(target -> ModSettings.MOD_ID.matcher(target).matches() ? DataResult.success(target) : DataResult.error(() -> "not a mod id"));
		final SubPackTestType config = SubPackTestType.value(SubPackTests::config).validate(SubPackTests::configTarget);
		for (Side side : Side.values()) {
			builtIn(side, "mod", mod);
			builtIn(side, "config", config);
		}
		builtIn(Side.DATA, "pack", SubPackTestType.state(DataContext::packEnabled));
		builtIn(
			Side.DATA,
			"registry",
			SubPackTestType.contains(SubPackTests::builtInRegistryContains).validate(Identifier::read).validateEntry(Identifier::read)
		);
		builtIn(Side.DATA, "feature", SubPackTestType.state(target -> featureEnabled(target, DataContext.features())).validate(Identifier::read));
		if (SubPacksPlatform.isClient()) ResourceTests.register();
	}

	static void builtIn(Side side, String name, SubPackTestType type) {
		SIDES.get(side).types.put(SubPacksConstants.id(name), type);
	}

	public static void register(Side side, Identifier id, SubPackTestType type) {
		final String namespace = id.getNamespace();
		if (namespace.equals(SubPacksConstants.MOD_ID) || namespace.equals(Identifier.DEFAULT_NAMESPACE)) {
			throw new IllegalArgumentException("Register condition test type " + id + " under your mod's namespace, not " + namespace);
		}
		final Types types = SIDES.get(side);
		if (types.types.putIfAbsent(id, type) != null) {
			throw new IllegalArgumentException("Condition test type " + id + " is already registered for " + side.name().toLowerCase() + " packs");
		}

		if (!SubPacksPlatform.isModLoaded(namespace)) {
			LOGGER.warn("Condition test type {} is not named after a loaded mod", id);
		}

		types.problems.clear();
		if (types.provided && side == Side.RESOURCE) {
			LOGGER.info("Condition test type {} was registered after packs were first read; they are tested again", id);
			CHANGED.set(true);
		}
	}

	public static Side parsing(Side side) {
		final Side previous = PARSING.get();
		PARSING.set(side);
		return previous;
	}

	public static @Nullable SubPackTestType get(Identifier id) {
		return SIDES.get(PARSING.get()).get(id);
	}

	public static @Nullable SubPackTestType usable(Side side, SubPackCondition.Test test) {
		final Types types = SIDES.get(side);
		final SubPackTestType type = types.get(test.type());
		if (type == null) {
			missing(side, test.type());
			return null;
		}

		final Optional<String> problem = types.problems.computeIfAbsent(test, unchecked -> unchecked.check(type).error().map(error -> error.message()));
		if (problem.isEmpty()) return type;

		if (REPORTED.add(List.of(side, test))) LOGGER.warn("A pack's {} test of '{}' always fails: {}", test.type(), test.target(), problem.get());
		return null;
	}

	public static List<String> builtIns() {
		final List<String> names = new ArrayList<>();
		names.add(SETTING.getPath());
		for (Identifier id : SIDES.get(PARSING.get()).types.keySet()) {
			if (id.getNamespace().equals(SubPacksConstants.MOD_ID)) names.add(id.getPath());
		}
		names.subList(1, names.size()).sort(null);
		return names;
	}

	static boolean takeChanged() {
		return CHANGED.getAndSet(false);
	}

	public static void report(Object key, String message, Object... arguments) {
		if (REPORTED.add(key)) LOGGER.warn(message, arguments);
	}

	private static void missing(Side side, Identifier type) {
		if (!REPORTED.add(List.of(side, type))) return;

		final String packs = side == Side.DATA ? "data pack" : "resource pack";
		if (SubPacksPlatform.isModLoaded(type.getNamespace())) {
			LOGGER.warn(
				"A {} tests '{}', which {} does not provide for {}s. The test fails.",
				packs, type, type.getNamespace(), packs
			);
		} else {
			LOGGER.info("A {} tests '{}', which needs {} installed. The test fails.", packs, type, type.getNamespace());
		}
	}

	private static @Nullable String config(String target) {
		final int colon = target.indexOf(':');
		return ModSettings.config(target.substring(0, colon), target.substring(colon + 1));
	}

	private static DataResult<String> configTarget(String target) {
		final int colon = target.indexOf(':');
		if (colon <= 0 || colon == target.length() - 1) {
			return DataResult.error(() -> "it is a file and a key, such as sodium-options.json:quality.weather_quality");
		}
		if (ModSettings.configPath(target.substring(0, colon)) == null) {
			return DataResult.error(() -> "it is not a .json, .json5, .jsonc, .toml or .properties file in the config folder");
		}
		return DataResult.success(target);
	}

	static @Nullable Boolean builtInRegistryContains(String target, String member) {
		final Identifier registryId = Identifier.tryParse(target);
		final Identifier entry = Identifier.tryParse(member);
		if (registryId == null || entry == null) return null;

		final Registry<?> registry = BuiltInRegistries.REGISTRY.getValue(registryId);
		return registry == null ? null : registry.containsKey(entry);
	}

	// FeatureFlags.REGISTRY is read each time: FrozenLib replaces it to add its own flags.
	static @Nullable Boolean featureEnabled(String target, FeatureFlagSet enabled) {
		final Identifier id = Identifier.tryParse(target);
		if (id == null) return null;

		final FeatureFlagSet flag = FeatureFlags.REGISTRY.fromNames(List.of(id), unknown -> {});
		if (flag.isEmpty()) {
			report(id, "A pack tests the feature flag {}, which the game does not have. The test fails.", id);
			return null;
		}
		return flag.isSubsetOf(enabled);
	}

	public enum Side {
		RESOURCE,
		DATA
	}

	// Mods' types are added on first lookup, after every mod's constructor and entrypoint.
	private static final class Types {
		private final Side side;
		private final Map<Identifier, SubPackTestType> types = new ConcurrentHashMap<>();
		private final Map<SubPackCondition.Test, Optional<String>> problems = new ConcurrentHashMap<>();
		private volatile boolean provided;
		private boolean providing;

		private Types(Side side) {
			this.side = side;
		}

		@Nullable SubPackTestType get(Identifier id) {
			this.provide();
			return this.types.get(id);
		}

		private void provide() {
			if (this.provided) return;

			synchronized (this) {
				if (this.provided || this.providing) return;

				this.providing = true;
				try {
					for (SubPacksPlatform.TestProvider provider : SubPacksPlatform.testProviders()) {
						try {
							if (this.side == Side.RESOURCE) {
								provider.create().get().registerTestTypes((id, type) -> register(this.side, id, type));
							} else {
								provider.create().get().registerDataTestTypes((id, type) -> register(this.side, id, type));
							}
						} catch (RuntimeException | LinkageError failure) {
							LOGGER.error("Mod {} could not register its condition test types", provider.modId(), failure);
						}
					}
				} finally {
					this.provided = true;
				}
			}
		}
	}

	private SubPackTests() {}
}
