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

package net.frozenblock.subpacks.impl.gui;

import com.mojang.logging.LogUtils;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import net.frozenblock.subpacks.impl.SubPacksPlatform;
import net.frozenblock.subpacks.impl.data.DataPackPayloads;
import net.frozenblock.subpacks.impl.data.FolderPacks;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

@ClientOnly
public final class DataPackClient {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final Component TITLE = Component.translatable("selectWorld.dataPacks");
	private static final Tooltip MISSING = Tooltip.create(Component.translatable("subpacks.dataPacks.missing"));
	private static final Tooltip PERMISSION = Tooltip.create(Component.translatable("subpacks.dataPacks.permission"));
	private static final Tooltip HARDCORE = Tooltip.create(Component.translatable("subpacks.dataPacks.hardcore"));
	// A second press goes through only once the first went unanswered.
	private static final long ANSWER_WAIT = 3_000L;
	private static @Nullable Screen waiting;
	private static long asked;

	public static Button button(Screen screen) {
		final Button button = Button.builder(TITLE, pressed -> request(screen)).build();
		update(button);
		return button;
	}

	public static void update(Button button) {
		final Minecraft minecraft = Minecraft.getInstance();
		final IntegratedServer local = minecraft.getSingleplayerServer();
		final boolean installed = SubPacksPlatform.INSTANCE.canSendToServer(DataPackPayloads.Request.PACKET_TYPE);
		final boolean hardcore = local != null && local.isHardcore();
		final boolean gamemaster = minecraft.player != null && minecraft.player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
		button.active = installed && !hardcore && gamemaster;
		button.setTooltip(!installed ? MISSING : hardcore ? HARDCORE : gamemaster ? null : PERMISSION);
	}

	private static void request(Screen screen) {
		final long now = Util.getMillis();
		if (waiting == screen && now - asked < ANSWER_WAIT) return;

		waiting = screen;
		asked = now;
		SubPacksPlatform.INSTANCE.sendToServer(DataPackPayloads.Request.INSTANCE);
	}

	public static void receive(DataPackPayloads.State state) {
		final Minecraft minecraft = Minecraft.getInstance();
		final Screen parent = waiting;
		waiting = null;
		if (parent != null && minecraft.gui.screen() == parent) minecraft.gui.setScreen(DataPacksScreen.create(parent, state));
	}

	static void apply(Screen parent, DataPackPayloads.State state, DataPackDraft draft, PackRepository chosen, @Nullable Path folder) {
		final List<Pack> packs = List.copyOf(chosen.getSelectedPacks());
		final Map<String, Map<String, String>> changes = draft.changes();
		final Set<String> listed = new HashSet<>();
		for (DataPackPayloads.Entry entry : state.packs()) listed.add(entry.id());
		// A pack dropped on the screen and left off is still sent, so the server keeps it off.
		final boolean dropped = chosen.getAvailablePacks().stream()
			.anyMatch(pack -> !listed.contains(pack.getId()) && pack.getPackSource() != FolderPacks.SOURCE);
		Minecraft.getInstance().gui.setScreen(parent);
		if (folder == null || packs.stream().noneMatch(pack -> pack.getPackSource() == FolderPacks.SOURCE)) {
			send(state, packs, Set.of(), changes, dropped);
			return;
		}

		// The server looks for the copies when it applies the choice.
		CompletableFuture.supplyAsync(() -> InstancePacks.copyInto(packs, folder, false), Util.ioPool())
			.exceptionally(failure -> {
				LOGGER.warn("Could not copy the chosen data packs into the world", failure);
				return packs.stream().filter(pack -> pack.getPackSource() == FolderPacks.SOURCE).map(Pack::getId).collect(Collectors.toSet());
			})
			.thenAcceptAsync(uncopied -> send(state, packs, uncopied, changes, dropped), Minecraft.getInstance());
	}

	private static void send(
		DataPackPayloads.State state, List<Pack> packs, Set<String> uncopied, Map<String, Map<String, String>> changes, boolean dropped
	) {
		final List<String> selected = new ArrayList<>();
		for (Pack pack : packs) {
			if (!uncopied.contains(pack.getId())) selected.add(pack.getId());
		}
		if ((!selected.equals(state.selected()) || !changes.isEmpty() || dropped) && SubPacksPlatform.INSTANCE.canSendToServer(DataPackPayloads.Apply.PACKET_TYPE)) {
			SubPacksPlatform.INSTANCE.sendToServer(new DataPackPayloads.Apply(state.revision(), selected, changes));
		}
	}

	private DataPackClient() {}
}
