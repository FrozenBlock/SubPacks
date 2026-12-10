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

package net.frozenblock.subpacks.neoforge;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.frozenblock.subpacks.api.SubPackTestProvider;
import net.frozenblock.subpacks.impl.SubPacksPlatform;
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

public final class SubPacksNeoForgePlatform implements SubPacksPlatform {

	@Override
	public Path configDir() {
		return FMLPaths.CONFIGDIR.get();
	}

	@Override
	public boolean isModLoaded(String modId) {
		return ModList.get().isLoaded(modId);
	}

	@Override
	public boolean isClient() {
		return FMLEnvironment.getDist().isClient();
	}

	@Override
	public boolean isHidden(Pack pack) {
		return pack.isHidden();
	}

	@Override
	public boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
		return player.connection.hasChannel(type);
	}

	@Override
	public void send(ServerPlayer player, CustomPacketPayload payload) {
		PacketDistributor.sendToPlayer(player, payload);
	}

	@ClientOnly
	@Override
	public boolean canSendToServer(CustomPacketPayload.Type<?> type) {
		final ClientPacketListener connection = Minecraft.getInstance().getConnection();
		return connection != null && connection.hasChannel(type);
	}

	@ClientOnly
	@Override
	public void sendToServer(CustomPacketPayload payload) {
		ClientPacketDistributor.sendToServer(payload);
	}

	// NeoForge keeps whether a pack is hidden in its metadata too.
	@Override
	public Pack.Metadata withOverlays(Pack.Metadata metadata, List<String> overlays) {
		return new Pack.Metadata(metadata.description(), metadata.compatibility(), metadata.requestedFeatures(), overlays, metadata.isHidden());
	}

	// NeoForge has no entrypoints, so mods name their providers in [modproperties.<modid>].
	@Override
	public List<TestProvider> testProviders() {
		final List<TestProvider> providers = new ArrayList<>();
		for (IModInfo mod : ModList.get().getMods()) {
			final Object property = mod.getModProperties().get(TEST_TYPES);
			final List<?> classes = property instanceof List<?> list ? list : property == null ? List.of() : List.of(property);
			for (Object name : classes) providers.add(new TestProvider(mod.getModId(), () -> create(String.valueOf(name))));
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
