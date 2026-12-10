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

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import lombok.experimental.UtilityClass;
import net.frozenblock.subpacks.api.SubPackTestProvider;
import net.frozenblock.subpacks.platform.SubPacksPlatform;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.repository.Pack;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforgespi.language.IModInfo;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class SubPacksPlatformImpl {

	public static Path configDir() {
		return FMLPaths.CONFIGDIR.get();
	}

	public static boolean isModLoaded(String modId) {
		return ModList.get().isLoaded(modId);
	}

	public static boolean isClient() {
		return FMLEnvironment.getDist().isClient();
	}

	public static boolean isHidden(Pack pack) {
		return pack.isHidden();
	}

	public static boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
		return player.connection.hasChannel(type);
	}

	public static void send(ServerPlayer player, CustomPacketPayload payload) {
		PacketDistributor.sendToPlayer(player, payload);
	}

	@ClientOnly
	public static boolean canSendToServer(CustomPacketPayload.Type<?> type) {
		final ClientPacketListener connection = Minecraft.getInstance().getConnection();
		return connection != null && connection.hasChannel(type);
	}

	@ClientOnly
	public static void sendToServer(CustomPacketPayload payload) {
		ClientPacketDistributor.sendToServer(payload);
	}

	public static Pack.Metadata withOverlays(Pack.Metadata metadata, List<String> overlays) {
		return new Pack.Metadata(metadata.description(), metadata.compatibility(), metadata.requestedFeatures(), overlays, metadata.isHidden());
	}

	// NeoForge has no entrypoints, so mods name their providers in [modproperties.<modid>].
	public static List<SubPacksPlatform.TestProvider> testProviders() {
		final List<SubPacksPlatform.TestProvider> providers = new ArrayList<>();
		for (IModInfo mod : ModList.get().getMods()) {
			final Object property = mod.getModProperties().get(SubPacksPlatform.TEST_TYPES);
			final List<?> classes = property instanceof List<?> list ? list : property == null ? List.of() : List.of(property);
			for (Object name : classes) providers.add(new SubPacksPlatform.TestProvider(mod.getModId(), () -> create(String.valueOf(name))));
		}
		return providers;
	}

	private static SubPackTestProvider create(String name) {
		try {
			return Class.forName(name).asSubclass(SubPackTestProvider.class).getDeclaredConstructor().newInstance();
		} catch (ReflectiveOperationException | ClassCastException failure) {
			final Throwable cause = failure instanceof InvocationTargetException invocation ? invocation.getCause() : failure;
			throw new IllegalStateException("Could not create " + name, cause);
		}
	}
}
