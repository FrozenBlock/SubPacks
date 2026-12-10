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

package net.frozenblock.subpacks.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.frozenblock.subpacks.impl.data.DataPackPayloads;
import net.frozenblock.subpacks.impl.data.DataPackServer;

public final class SubPacksFabric implements ModInitializer {

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.serverboundPlay().register(DataPackPayloads.Request.PACKET_TYPE, DataPackPayloads.Request.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(DataPackPayloads.Apply.PACKET_TYPE, DataPackPayloads.Apply.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(DataPackPayloads.State.PACKET_TYPE, DataPackPayloads.State.STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(DataPackPayloads.Request.PACKET_TYPE, (payload, context) -> DataPackServer.request(context.player()));
		ServerPlayNetworking.registerGlobalReceiver(DataPackPayloads.Apply.PACKET_TYPE, (payload, context) -> DataPackServer.apply(context.player(), payload));
	}
}
