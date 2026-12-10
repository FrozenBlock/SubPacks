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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.frozenblock.subpacks.impl.data.DataContext;
import net.frozenblock.subpacks.impl.data.FolderPacks;
import net.frozenblock.subpacks.impl.gui.InstancePacks;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(CreateWorldScreen.class)
public class CreateWorldScreenMixin {

	@Shadow
	private @Nullable Path tempDataPackDir;
	@Shadow
	private @Nullable PackRepository tempDataPackRepository;
	@Shadow
	@Final
	private WorldCreationUiState uiState;

	// Vanilla only reloads when the enabled packs change, not when settings do.
	@WrapOperation(
		method = "tryApplyNewDataPacks",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/screens/worldselection/WorldCreationUiState;tryUpdateDataConfiguration(Lnet/minecraft/world/level/WorldDataConfiguration;)Z"
		)
	)
	private boolean subpacks$reloadForSettings(
		WorldCreationUiState state, WorldDataConfiguration config, Operation<Boolean> original,
		@Local(argsOnly = true) PackRepository repository
	) {
		final DataContext context = DataContext.of(repository);
		final boolean staged = context != null && context.loadStaged();
		return original.call(state, config) && !staged;
	}

	@ModifyExpressionValue(
		method = "openCreateWorldScreen",
		at = @At(
			value = "NEW",
			target = "net/minecraft/server/packs/repository/PackRepository"
		)
	)
	private static PackRepository subpacks$defaults(PackRepository repository) {
		DataContext.attachDefaults(repository);
		return repository;
	}

	@ModifyExpressionValue(
		method = "getDataPackSelectionSettings",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/packs/repository/ServerPacksSource;createPackRepository(Ljava/nio/file/Path;Lnet/minecraft/world/level/validation/DirectoryValidator;)Lnet/minecraft/server/packs/repository/PackRepository;"
		)
	)
	private PackRepository subpacks$offerInstancePacks(PackRepository repository) {
		InstancePacks.addTo(repository, this.tempDataPackDir);
		return repository;
	}

	// Realms uploads never call createNewWorld, so copy into Create World's own folder.
	@Inject(method = "createWorldAndCleanup", at = @At("HEAD"), cancellable = true)
	private void subpacks$copyInstancePacks(CallbackInfo info) {
		if (this.tempDataPackDir == null || this.tempDataPackRepository == null) return;

		final List<Pack> chosen = new ArrayList<>();
		for (String id : this.uiState.getSettings().dataConfiguration().dataPacks().getEnabled()) {
			final Pack pack = this.tempDataPackRepository.getPack(id);
			if (pack != null) chosen.add(pack);
		}
		if (!InstancePacks.copyInto(chosen, this.tempDataPackDir, true).isEmpty()) {
			Minecraft.getInstance().gui.setScreen(Screen.class.cast(this));
			info.cancel();
		}
	}

	@ModifyExpressionValue(
		method = "createLevelSettings",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/screens/worldselection/WorldCreationContext;dataConfiguration()Lnet/minecraft/world/level/WorldDataConfiguration;"
		)
	)
	private WorldDataConfiguration subpacks$leaveOutOffered(WorldDataConfiguration config) {
		if (this.tempDataPackRepository == null) return config;

		final List<String> disabled = new ArrayList<>();
		for (String id : config.dataPacks().getDisabled()) {
			final Pack pack = this.tempDataPackRepository.getPack(id);
			if (pack == null || pack.getPackSource() != FolderPacks.SOURCE) disabled.add(id);
		}
		return new WorldDataConfiguration(new DataPackConfig(config.dataPacks().getEnabled(), disabled), config.enabledFeatures());
	}

	@ModifyReturnValue(method = "createTempDataPackDirFromExistingWorld", at = @At("RETURN"))
	private static Path subpacks$keepSettings(Path datapacks, @Local(argsOnly = true) Path source) {
		final Path world = source.toAbsolutePath().normalize().getParent();
		if (datapacks != null && world != null) DataContext.seed(datapacks, world);
		return datapacks;
	}

	@ModifyReturnValue(method = "createNewWorldDirectory", at = @At("RETURN"))
	private static Optional<LevelStorageSource.LevelStorageAccess> subpacks$saveSettings(
		Optional<LevelStorageSource.LevelStorageAccess> access,
		@Local(argsOnly = true) @Nullable Path tempDataPackDir
	) {
		final DataContext context = tempDataPackDir == null ? null : DataContext.staging(tempDataPackDir);
		if (context != null && access.isPresent()) context.saveTo(access.get().getLevelPath(LevelResource.ROOT).normalize());
		return access;
	}

	@Inject(method = "removeTempDataPackDir", at = @At("HEAD"))
	private void subpacks$forgetSettings(CallbackInfo info) {
		if (this.tempDataPackDir != null) DataContext.forgetStaging(this.tempDataPackDir);
	}
}
