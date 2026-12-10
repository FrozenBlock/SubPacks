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

package net.frozenblock.subpacks.mixin.ui;

import net.frozenblock.subpacks.impl.SubPacksConfig;
import net.frozenblock.subpacks.impl.gui.SubPackWidgets;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(VideoSettingsScreen.class)
public abstract class VideoSettingsScreenMixin extends OptionsSubScreen {

	private VideoSettingsScreenMixin(Screen parent, Options options, Component title) {
		super(parent, options, title);
	}

	@Inject(method = "addOptions", at = @At("TAIL"))
	private void subpacks$addPackSettings(CallbackInfo info) {
		if (SubPacksConfig.videoSettings()) SubPackWidgets.addSelected(this.list, true);
	}

	@Inject(method = "removed", at = @At("HEAD"))
	private void subpacks$forgetPackSettings(CallbackInfo info) {
		SubPackWidgets.clear();
	}
}
