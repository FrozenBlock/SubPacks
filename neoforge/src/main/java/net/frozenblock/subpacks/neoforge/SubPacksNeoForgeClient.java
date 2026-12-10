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
import net.frozenblock.subpacks.api.SubPacksApi;
import net.frozenblock.subpacks.impl.SubPacksConfig;
import net.frozenblock.subpacks.impl.data.DataPackPayloads;
import net.frozenblock.subpacks.impl.gui.DataPackClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

@Mod(value = SubPacksConstants.MOD_ID, dist = Dist.CLIENT)
public final class SubPacksNeoForgeClient {

	public SubPacksNeoForgeClient(ModContainer container, IEventBus bus) {
		if (SubPacksConfig.modList()) {
			container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> SubPacksApi.settingsScreen(parent, null));
		}
		bus.addListener(SubPacksNeoForgeClient::registerPayloads);
	}

	private static void registerPayloads(RegisterClientPayloadHandlersEvent event) {
		event.register(DataPackPayloads.State.PACKET_TYPE, (payload, context) -> DataPackClient.receive(payload));
	}
}
