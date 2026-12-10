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

import java.util.List;
import net.frozenblock.subpacks.impl.DeclaredPack;
import net.frozenblock.subpacks.impl.SubPacksPlatform;
import net.frozenblock.subpacks.impl.data.DataContext;
import net.frozenblock.subpacks.impl.data.FolderPacks;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(PackSelectionModel.class)
public class PackSelectionModelMixin {

	@Shadow
	@Final
	private PackRepository repository;
	@Shadow
	@Final
	private List<Pack> selected;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void subpacks$listModPacksWithSettings(CallbackInfo info) {
		final DataContext context = DataContext.of(this.repository);
		if (context == null) return;

		for (Pack pack : this.repository.getSelectedPacks()) {
			final DeclaredPack declared = context.declared(pack.getId());
			if (declared != null && !declared.settings().isEmpty() && SubPacksPlatform.INSTANCE.isHidden(pack) && !this.selected.contains(pack)) {
				this.selected.add(pack);
			}
		}
	}

	// Keeps a chosen game folder pack through retainAll once the world has a copy.
	@Inject(
		method = "findNewPacks",
		at = @At(
			value = "INVOKE",
			target = "Ljava/util/List;retainAll(Ljava/util/Collection;)Z"
		)
	)
	private void subpacks$keepChosenInstancePacks(CallbackInfo info) {
		this.selected.replaceAll(pack -> {
			final Pack now = pack.getPackSource() == FolderPacks.SOURCE ? this.repository.getPack(pack.getId()) : null;
			return now != null ? now : pack;
		});
	}
}
