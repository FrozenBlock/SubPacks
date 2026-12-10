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
import java.util.List;
import java.util.concurrent.TimeUnit;
import net.frozenblock.subpacks.impl.gui.SubPackSettingsScreen;
import net.frozenblock.subpacks.impl.sodium.SubPacksSodiumConfig;
import net.frozenblock.subpacks.platform.SubPacksPlatform;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.ServerReconfigScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

@ClientOnly
public final class SubPackReload {
	private static final Logger LOGGER = LogUtils.getLogger();
	public static final boolean SODIUM = SubPacksPlatform.isModLoaded("sodium");
	private static final String SODIUM_SCREEN = "net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen";
	private static final int POLL_TICKS = 20;
	private static final ReloadPacing PACING = new ReloadPacing();
	private static boolean requested;
	private static boolean followed;
	private static boolean packsChanged;
	private static int ticks;

	public static void request() {
		requested = true;
	}

	static void requestFor(List<String> causes) {
		followed = true;
		final long now = now();
		for (String cause : causes) {
			if (PACING.tooOften(cause, now)) {
				LOGGER.warn(
					"{} keeps changing and reloading resources; "
						+ "reloads are at least {} seconds apart",
					cause, TimeUnit.MILLISECONDS.toSeconds(ReloadPacing.MIN_GAP)
				);
			}
		}
	}

	public static boolean pending() {
		return requested || followed;
	}

	static void reloaded() {
		packsChanged = true;
		PACING.reloaded(now());
	}

	public static void tick() {
		final Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.gui == null || minecraft.gui.overlay() != null) return;

		if (SubPackWorlds.changed() | SubPackTests.takeChanged() | SubPackTracking.takeRetest()) {
			SubPackTracking.valuesChanged();
			// A retest requested during this one is already covered by it.
			SubPackTracking.takeRetest();
		} else if (++ticks % POLL_TICKS == 0) {
			SubPackTracking.poll();
		}
		if (settingsOpen(minecraft.gui.screen()) || connecting(minecraft.gui.screen())) return;

		if (requested || followed && PACING.ready(now())) {
			requested = false;
			followed = false;
			if (SubPackTracking.stale()) minecraft.reloadResourcePacks();
		}
		if (packsChanged && SODIUM) {
			packsChanged = false;
			SubPacksSodiumConfig.packsChanged();
		}
	}

	private static long now() {
		return TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
	}

	// No reload between servers; the next world usually mounts the same folders.
	private static boolean connecting(@Nullable Screen screen) {
		return screen instanceof ConnectScreen || screen instanceof ServerReconfigScreen;
	}

	// Reload once the screen closes; re-registering Sodium's options would replace its open screen's model.
	private static boolean settingsOpen(@Nullable Screen screen) {
		return screen instanceof SubPackSettingsScreen || screen instanceof VideoSettingsScreen || screen instanceof PackSelectionScreen
			|| screen != null && screen.getClass().getName().startsWith(SODIUM_SCREEN);
	}

	private SubPackReload() {}
}
