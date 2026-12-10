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

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Optional;
import net.frozenblock.subpacks.impl.PackFormats;
import net.frozenblock.subpacks.impl.gui.DataPacksScreen;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.packs.TransferableSelectionList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.PackCompatibility;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@ClientOnly
@Mixin(TransferableSelectionList.PackEntry.class)
public class PackEntryMixin {

	@Shadow
	@Final
	private PackSelectionModel.Entry pack;
	@Shadow
	@Final
	private TransferableSelectionList parent;

	// Formats are checked by resource pack id, which data packs can share.
	@Unique
	private Optional<PackFormats.Mismatch> subpacks$mismatch() {
		final PackSelectionScreen screen = ((TransferableSelectionListAccessor) this.parent).subpacks$getScreen();
		if (screen instanceof DataPacksScreen || !((PackSelectionScreenAccessor) screen).subpacks$getPackDir().equals(Minecraft.getInstance().getResourcePackDirectory())) {
			return Optional.empty();
		}
		return PackFormats.mismatch(this.pack.getId());
	}

	@WrapOperation(
		method = {"extractContent", "handlePackSelection"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/packs/repository/PackCompatibility;isCompatible()Z"
		)
	)
	private boolean subpacks$compatibleWithMods(PackCompatibility compatibility, Operation<Boolean> original) {
		return original.call(compatibility) && this.subpacks$mismatch().isEmpty();
	}

	@WrapOperation(
		method = "extractContent",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/packs/repository/PackCompatibility;getDescription()Lnet/minecraft/network/chat/Component;"
		)
	)
	private Component subpacks$modDescription(PackCompatibility compatibility, Operation<Component> original) {
		if (!compatibility.isCompatible()) return original.call(compatibility);
		return this.subpacks$mismatch().map(PackFormats.Mismatch::description).orElseGet(() -> original.call(compatibility));
	}

	@WrapOperation(
		method = "handlePackSelection",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/packs/repository/PackCompatibility;getConfirmation()Lnet/minecraft/network/chat/Component;"
		)
	)
	private Component subpacks$modConfirmation(PackCompatibility compatibility, Operation<Component> original) {
		if (!compatibility.isCompatible()) return original.call(compatibility);
		return this.subpacks$mismatch().map(PackFormats.Mismatch::confirmation).orElseGet(() -> original.call(compatibility));
	}

	@WrapOperation(
		method = {"mouseClicked", "keyboardSelection"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/screens/packs/PackSelectionModel$Entry;unselect()V"
		)
	)
	private void subpacks$confirmRemoval(PackSelectionModel.Entry entry, Operation<Void> original) {
		if (((TransferableSelectionListAccessor) this.parent).subpacks$getScreen() instanceof DataPacksScreen screen) {
			screen.remove(entry, () -> original.call(entry));
		} else {
			original.call(entry);
		}
	}
}
