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

import java.lang.ref.WeakReference;
import java.util.Optional;
import net.frozenblock.subpacks.api.SubPackWorld;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.jetbrains.annotations.Nullable;

@ClientOnly
public final class SubPackWorlds {
	private static volatile WeakReference<@Nullable ClientPacketListener> left = new WeakReference<>(null);
	private static @Nullable ClientPacketListener seen;

	public static Optional<SubPackWorld> current() {
		final ClientPacketListener connection = connection();
		return connection == null ? Optional.empty() : Optional.of(new SubPackWorld(connection.registryAccess(), connection.enabledFeatures()));
	}

	// Vanilla unloads the server's packs before closing the connection, so the world ends here.
	public static void leaving() {
		left = new WeakReference<>(connection());
	}

	static boolean changed() {
		final ClientPacketListener connection = connection();
		if (connection == seen) return false;

		seen = connection;
		return true;
	}

	private static @Nullable ClientPacketListener connection() {
		final Minecraft minecraft = Minecraft.getInstance();
		final ClientPacketListener connection = minecraft == null ? null : minecraft.getConnection();
		return connection == null || connection == left.get() ? null : connection;
	}

	private SubPackWorlds() {}
}
