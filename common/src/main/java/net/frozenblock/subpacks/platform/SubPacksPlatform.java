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

package net.frozenblock.subpacks.platform;

import java.nio.file.Path;
import java.util.List;
import java.util.ServiceLoader;
import java.util.function.Supplier;
import lombok.experimental.UtilityClass;
import net.frozenblock.subpacks.SubPacksConstants;
import net.frozenblock.subpacks.api.SubPackTestProvider;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.mehvahdjukaar.candlelight.api.PlatformImpl;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.repository.Pack;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class SubPacksPlatform {
	public static final String TEST_TYPES = SubPacksConstants.string("test_types");

	@PlatformImpl
	public static Path configDir() {
		throw new AssertionError();
	}

	@PlatformImpl
	public static boolean isModLoaded(String modId) {
		throw new AssertionError();
	}

	@PlatformImpl
	public static boolean isClient() {
		throw new AssertionError();
	}

	@PlatformImpl
	public static List<TestProvider> testProviders() {
		throw new AssertionError();
	}

	@PlatformImpl
	public static Pack.Metadata withOverlays(Pack.Metadata metadata, List<String> overlays) {
		throw new AssertionError();
	}

	@PlatformImpl
	public static boolean isHidden(Pack pack) {
		throw new AssertionError();
	}

	@PlatformImpl
	public static boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
		throw new AssertionError();
	}

	@PlatformImpl
	public static void send(ServerPlayer player, CustomPacketPayload payload) {
		throw new AssertionError();
	}

	@ClientOnly
	@PlatformImpl
	public static boolean canSendToServer(CustomPacketPayload.Type<?> type) {
		throw new AssertionError();
	}

	@ClientOnly
	@PlatformImpl
	public static void sendToServer(CustomPacketPayload payload) {
		throw new AssertionError();
	}

	public record TestProvider(String modId, Supplier<SubPackTestProvider> create) {}
}
