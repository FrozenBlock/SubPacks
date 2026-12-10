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

package net.frozenblock.subpacks.neoforge.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.frozenblock.subpacks.impl.PackFormats;
import net.frozenblock.subpacks.impl.SubPackSettings;
import net.frozenblock.subpacks.platform.SubPacksPlatform;
import net.frozenblock.subpacks.impl.data.DataContext;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.neoforged.neoforge.resource.ResourcePackLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// NeoForge reads the packs in mod jars itself rather than through Pack.readPackMetadata.
@Mixin(ResourcePackLoader.class)
public class ResourcePackLoaderMixin {

	@Inject(
		method = "readMeta",
		at = @At(
			value = "NEW",
			target = "net/minecraft/server/packs/repository/Pack$Metadata"
		)
	)
	private static void subpacks$readDeclaredSettings(
		PackType type, PackLocationInfo location, Pack.ResourcesSupplier resources,
		CallbackInfoReturnable<Pack.Metadata> info,
		@Local(name = "primaryResources") PackMetadataResources primaryResources
	) {
		if (type == PackType.SERVER_DATA) {
			DataContext.read(location.id(), primaryResources);
		} else if (SubPacksPlatform.isClient()) {
			SubPackSettings.declare(location.id(), resources, primaryResources);
			PackFormats.check(location.id(), primaryResources);
		}
	}
}
