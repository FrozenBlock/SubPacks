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

package net.frozenblock.subpacks.api;

import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.frozenblock.subpacks.impl.DeclaredPack;
import net.frozenblock.subpacks.impl.ModSettings;
import net.frozenblock.subpacks.impl.PackFormats;
import net.frozenblock.subpacks.impl.SubPackLookup;
import net.frozenblock.subpacks.impl.SubPackReload;
import net.frozenblock.subpacks.impl.SubPackSettings;
import net.frozenblock.subpacks.impl.SubPackState;
import net.frozenblock.subpacks.impl.SubPackStore;
import net.frozenblock.subpacks.impl.SubPackTests;
import net.frozenblock.subpacks.impl.SubPackTracking;
import net.frozenblock.subpacks.impl.SubPackWorlds;
import net.frozenblock.subpacks.impl.gui.SubPackSettingsScreen;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Pack ids work with or without NeoForge's {@code mod/} prefix.
 * The methods that read or change resource packs exist only on the client; registering works on both sides.
 */
public final class SubPacksApi {

	@ClientOnly
	public static @Nullable SubPackDeclaration declaration(String packId) {
		return SubPackSettings.declaration(SubPackSettings.canonical(packId));
	}

	/**
	 * The settings of an enabled resource pack whose requirements hold, by id. Empty for a disabled pack.
	 */
	@ClientOnly
	public static Map<String, String> values(String packId) {
		return SubPackState.values(SubPackSettings.canonical(packId));
	}

	/**
	 * Replaces {@code %setting%}, from {@code packId} first, and {@code %mod:setting%}; changing a value read this way
	 * reloads resources.
	 */
	@ClientOnly
	public static String resolve(String packId, String text) {
		return SubPackTracking.resolve(SubPackSettings.canonical(packId), text);
	}

	@ClientOnly
	public static Map<String, String> resolve(String packId, Map<String, String> values) {
		return SubPackTracking.resolve(SubPackSettings.canonical(packId), values);
	}

	/**
	 * Changes a resource pack's setting as the player would. Call on the main thread.
	 *
	 * @return whether the setting now has this value
	 */
	@ClientOnly
	public static boolean set(String packId, String settingId, String value) {
		final DeclaredPack pack = SubPackSettings.declared(SubPackSettings.canonical(packId));
		final SubPackDeclaration.Setting setting = pack == null ? null : pack.setting(settingId);
		if (setting == null) return false;

		final String written = SubPackState.written(setting, value);
		if (!setting.accepts(written)) return false;
		if (written.equals(SubPackStore.value(pack, setting))) return true;
		if (!SubPackState.applies(pack, setting) && !pack.external(setting)) return false;

		return SubPackState.set(pack, setting, written);
	}

	/**
	 * Reads {@code namespace:setting} from the enabled pack with that namespace, else from the mod's registered value
	 * or config files. {@code minecraft} reads the game's options.
	 */
	@ClientOnly
	public static Optional<String> read(String target) {
		final int colon = target.indexOf(':');
		if (colon <= 0 || colon == target.length() - 1) throw new IllegalArgumentException("'" + target + "' is not namespace:setting");

		return Optional.ofNullable(SubPackLookup.namespaced(target.substring(0, colon), target.substring(colon + 1), false));
	}

	/**
	 * Gives packs a value for this mod's setting instead of its config file's. The supplier may be called from any thread.
	 */
	public static void registerSetting(String modId, String setting, Supplier<?> value) {
		ModSettings.register(modId, setting, value);
	}

	/**
	 * Lets resource packs test {@code {"type": "<id>", ...}}. Register from a Fabric client entrypoint or a NeoForge mod
	 * constructor, or use a {@link SubPackTestProvider} so SubPacks need not be installed.
	 *
	 * @throws IllegalArgumentException if the id is taken, or is in the {@code subpacks} or {@code minecraft} namespace
	 */
	public static void registerTestType(Identifier id, SubPackTestType type) {
		SubPackTests.register(SubPackTests.Side.RESOURCE, id, type);
	}

	/**
	 * Lets data packs test {@code {"type": "<id>", ...}}. Its readers run on the server and must not touch the client.
	 * Register from a Fabric main entrypoint or a NeoForge mod constructor, or use a {@link SubPackTestProvider}.
	 *
	 * @throws IllegalArgumentException if the id is taken, or is in the {@code subpacks} or {@code minecraft} namespace
	 */
	public static void registerDataTestType(Identifier id, SubPackTestType type) {
		SubPackTests.register(SubPackTests.Side.DATA, id, type);
	}

	/**
	 * Gives your mod a pack format, which packs target with {@code min_format} and {@code max_format} in {@code section}.
	 * Register from a Fabric client entrypoint or a NeoForge mod constructor.
	 *
	 * @param name what the screen calls your mod, as in "Made for a newer version of {@code name}"
	 */
	public static void registerPackFormat(String section, int format, Component name) {
		PackFormats.register(section, format, name);
	}

	/**
	 * Makes resource packs retest mod settings and tests on the next tick instead of within a second. Any thread may call it.
	 */
	@ClientOnly
	public static void valuesChanged() {
		SubPackTracking.retestSoon();
	}

	/**
	 * The world the client is in, as world tests see it.
	 */
	@ClientOnly
	public static Optional<SubPackWorld> world() {
		return SubPackWorlds.current();
	}

	/**
	 * @param packId the resource pack to show, or null for every enabled pack that declares settings
	 */
	@ClientOnly
	public static Screen settingsScreen(@Nullable Screen parent, @Nullable String packId) {
		return SubPackSettingsScreen.create(parent, packId == null ? null : SubPackSettings.canonical(packId));
	}

	/**
	 * Whether a change is waiting to reload resources, such as until the player leaves a settings screen.
	 */
	@ClientOnly
	public static boolean reloadPending() {
		return SubPackReload.pending();
	}

	private SubPacksApi() {}
}
