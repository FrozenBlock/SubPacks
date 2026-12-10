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

import java.nio.file.Path;
import java.util.List;
import java.util.ServiceLoader;
import java.util.function.Supplier;
import net.frozenblock.subpacks.api.SubPackTestProvider;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.repository.Pack;

public interface SubPacksPlatform {
	String TEST_TYPES = "subpacks:test_types";
	SubPacksPlatform INSTANCE = ServiceLoader.load(SubPacksPlatform.class, SubPacksPlatform.class.getClassLoader())
		.findFirst()
		.orElseThrow(() -> new IllegalStateException("SubPacks is missing its loader half"));

	Path configDir();

	boolean isModLoaded(String modId);

	boolean isClient();

	List<TestProvider> testProviders();

	// NeoForge deprecates this constructor and overrides the method.
	@SuppressWarnings("deprecation")
	default Pack.Metadata withOverlays(Pack.Metadata metadata, List<String> overlays) {
		return new Pack.Metadata(metadata.description(), metadata.compatibility(), metadata.requestedFeatures(), overlays);
	}

	default boolean isHidden(Pack pack) {
		return false;
	}

	default boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
		return false;
	}

	default void send(ServerPlayer player, CustomPacketPayload payload) {
		throw new UnsupportedOperationException("No networking here");
	}

	@ClientOnly
	default boolean canSendToServer(CustomPacketPayload.Type<?> type) {
		return false;
	}

	@ClientOnly
	default void sendToServer(CustomPacketPayload payload) {
		throw new UnsupportedOperationException("No networking here");
	}

	record TestProvider(String modId, Supplier<SubPackTestProvider> create) {}
}
