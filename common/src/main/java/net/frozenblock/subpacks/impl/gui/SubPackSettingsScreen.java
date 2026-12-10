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

import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.HasGamemasterPermissionReaction;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

@ClientOnly
public final class SubPackSettingsScreen extends OptionsSubScreen implements HasGamemasterPermissionReaction {
	public static final String TITLE = "options.subpacks";
	private final PackSettingsModel model;
	private final @Nullable String packId;

	public SubPackSettingsScreen(@Nullable Screen parent, PackSettingsModel model, @Nullable String packId) {
		super(
			parent,
			Minecraft.getInstance().options,
			packId != null ? model.title(packId) : Component.translatable(TITLE)
		);
		this.model = model;
		this.packId = packId;
	}

	public static Screen create(@Nullable Screen parent, @Nullable String packId) {
		return new SubPackSettingsScreen(parent, ResourceSettings.INSTANCE, packId);
	}

	@Override
	protected void addOptions() {
		final boolean added = this.packId != null
			? SubPackWidgets.addPack(this.list, this.model, this.packId)
			: SubPackWidgets.addSelected(this.list, false);
		if (added) return;

		final String failure = this.packId == null ? null : this.model.failure(this.packId);
		this.list.addHeader(
			failure == null
				? Component.translatable(TITLE + ".none")
				: Component.translatable(TITLE + ".broken", failure).withStyle(ChatFormatting.RED)
		);
	}

	@Override
	public void removed() {
		super.removed();
		SubPackWidgets.clear();
	}

	// Only the open screen is told, so pass it on to the Data Packs screen below.
	@Override
	public void onGamemasterPermissionChanged(boolean hasGamemasterPermission) {
		if (!hasGamemasterPermission && this.lastScreen instanceof HasGamemasterPermissionReaction reaction) {
			this.minecraft.gui.setScreen(this.lastScreen);
			reaction.onGamemasterPermissionChanged(false);
		}
	}
}
