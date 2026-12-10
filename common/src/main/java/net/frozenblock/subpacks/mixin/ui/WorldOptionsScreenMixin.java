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

import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.subpacks.impl.SubPacksConfig;
import net.frozenblock.subpacks.impl.gui.DataPackClient;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.WorldOptionsScreen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(WorldOptionsScreen.class)
public abstract class WorldOptionsScreenMixin extends Screen {

	@Unique
	private @Nullable Button subpacks$dataPacks;

	private WorldOptionsScreenMixin(Component title) {
		super(title);
	}

	@Inject(
		method = "generalOptions",
		at = @At(
			value = "FIELD",
			target = "Lnet/minecraft/client/gui/screens/WorldOptionsScreen;gameRulesButton:Lnet/minecraft/client/gui/components/Button;",
			opcode = Opcodes.PUTFIELD,
			shift = At.Shift.AFTER
		)
	)
	private void subpacks$addDataPacks(CallbackInfo info, @Local GridLayout.RowHelper grid) {
		if (SubPacksConfig.dataPacks()) this.subpacks$dataPacks = grid.addChild(DataPackClient.button(this));
	}

	@Inject(method = "onGamemasterPermissionChanged", at = @At("TAIL"))
	private void subpacks$updateDataPacks(boolean hasGamemasterPermission, CallbackInfo info) {
		if (this.subpacks$dataPacks != null) DataPackClient.update(this.subpacks$dataPacks);
	}
}
