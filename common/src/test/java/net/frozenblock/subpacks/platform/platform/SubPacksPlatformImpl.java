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

package net.frozenblock.subpacks.platform.platform;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import lombok.experimental.UtilityClass;
import net.frozenblock.subpacks.SubPacksConstants;
import net.frozenblock.subpacks.platform.SubPacksPlatform;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.mehvahdjukaar.candlelight.api.PlatformImpl;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.repository.Pack;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class SubPacksPlatformImpl {
	static final String NAMESPACE = "conformance";
	private static final Set<String> LOADED = Set.of("minecraft", SubPacksConstants.MOD_ID, NAMESPACE);
	private static final Path CONFIG;

	static {
		try {
			CONFIG = Files.createTempDirectory("subpacks-conformance");
		} catch (IOException failure) {
			throw new UncheckedIOException(failure);
		}
	}

	public static Path configDir() {
		return CONFIG;
	}

	public static boolean isModLoaded(String modId) {
		return LOADED.contains(modId);
	}

	public static boolean isClient() {
		return true;
	}

	public static List<SubPacksPlatform.TestProvider> testProviders() {
		return List.of();
	}

	public static Pack.Metadata withOverlays(Pack.Metadata metadata, List<String> overlays) {
		return new Pack.Metadata(metadata.description(), metadata.compatibility(), metadata.requestedFeatures(), overlays);
	}

	public static boolean isHidden(Pack pack) {
		return false;
	}

	public static boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
		return false;
	}

	public static void send(ServerPlayer player, CustomPacketPayload payload) {
		throw new UnsupportedOperationException("Networking is not supported in common!");
	}

	@ClientOnly
	public static boolean canSendToServer(CustomPacketPayload.Type<?> type) {
		return false;
	}

	@ClientOnly
	public static void sendToServer(CustomPacketPayload payload) {
		throw new UnsupportedOperationException("Networking is not supported in common!");
	}
}
