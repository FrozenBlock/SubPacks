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

package net.frozenblock.subpacks.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.frozenblock.subpacks.impl.SubPackTracking;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@ClientOnly
@Mixin(ReloadableResourceManager.class)
public class ReloadableResourceManagerMixin {

	@Shadow
	@Final
	private PackType type;

	@Inject(method = "createReload", at = @At("HEAD"))
	private void subpacks$beginReload(CallbackInfoReturnable<ReloadInstance> info) {
		if (this.type == PackType.CLIENT_RESOURCES) SubPackTracking.beginReload();
	}

	@ModifyReturnValue(method = "createReload", at = @At("RETURN"))
	private ReloadInstance subpacks$afterReload(ReloadInstance reload) {
		if (this.type == PackType.CLIENT_RESOURCES) {
			reload.done().whenCompleteAsync((ignored, failure) -> SubPackTracking.afterReload(), Minecraft.getInstance());
		}
		return reload;
	}
}
