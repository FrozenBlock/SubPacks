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
import java.util.Collection;
import java.util.concurrent.CompletableFuture;
import net.frozenblock.subpacks.impl.data.DataContext;
import net.frozenblock.subpacks.impl.data.DataPackStorage;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.WorldDataConfiguration;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftServer.class)
public class MinecraftServerMixin {

	@Shadow
	@Final
	private PackRepository packRepository;

	// Pack tests must see the new selection before the reload applies it.
	@Inject(method = "reloadResources", at = @At("HEAD"))
	private void subpacks$loading(Collection<String> packsToEnable, CallbackInfoReturnable<CompletableFuture<Void>> info) {
		final DataContext context = DataContext.of(this.packRepository);
		if (context != null) context.loading(packsToEnable);
	}

	@ModifyReturnValue(method = "reloadResources", at = @At("RETURN"))
	private CompletableFuture<Void> subpacks$loaded(CompletableFuture<Void> reload) {
		final DataContext context = DataContext.of(this.packRepository);
		if (context == null) return reload;

		final MinecraftServer server = MinecraftServer.class.cast(this);
		reload.whenComplete((ignored, failure) -> {
			context.loaded();
			if (failure != null) return;

			// Before the next tick's load functions, even if the reload ran inside a task.
			if (server.isSameThread()) {
				DataPackStorage.write(server);
			} else {
				server.execute(() -> DataPackStorage.write(server));
			}
		});
		return reload;
	}

	@Inject(method = "configurePackRepository", at = @At("HEAD"))
	private static void subpacks$safeMode(
		PackRepository repository, WorldDataConfiguration config, boolean initMode, boolean safeMode,
		CallbackInfoReturnable<WorldDataConfiguration> info
	) {
		final DataContext context = DataContext.of(repository);
		if (safeMode && context != null) context.safeMode();
	}

	@Inject(method = "loadLevel", at = @At("TAIL"))
	private void subpacks$writeStorage(CallbackInfo info) {
		DataPackStorage.write(MinecraftServer.class.cast(this));
	}
}
