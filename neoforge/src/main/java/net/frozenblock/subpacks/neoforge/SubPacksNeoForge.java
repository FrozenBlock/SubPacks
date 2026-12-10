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

import net.frozenblock.subpacks.SubPacksConstants;
import net.frozenblock.subpacks.impl.data.DataPackPayloads;
import net.frozenblock.subpacks.impl.data.DataPackServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// Optional, so clients and servers without SubPacks can still connect.
@Mod(SubPacksConstants.MOD_ID)
public final class SubPacksNeoForge {

	public SubPacksNeoForge(IEventBus bus) {
		bus.addListener(SubPacksNeoForge::registerPayloads);
	}

	private static void registerPayloads(RegisterPayloadHandlersEvent event) {
		event.registrar("1").optional()
			.playToServer(DataPackPayloads.Request.PACKET_TYPE, DataPackPayloads.Request.STREAM_CODEC, (payload, context) -> DataPackServer.request((ServerPlayer) context.player()))
			.playToServer(DataPackPayloads.Apply.PACKET_TYPE, DataPackPayloads.Apply.STREAM_CODEC, (payload, context) -> DataPackServer.apply((ServerPlayer) context.player(), payload))
			.playToClient(DataPackPayloads.State.PACKET_TYPE, DataPackPayloads.State.STREAM_CODEC);
	}
}
