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
import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import net.frozenblock.subpacks.impl.PackAssets;
import net.frozenblock.subpacks.impl.PackFolders;
import net.frozenblock.subpacks.impl.PackFormats;
import net.frozenblock.subpacks.impl.SubPackSettings;
import net.frozenblock.subpacks.impl.SubPackTracking;
import net.frozenblock.subpacks.impl.SubPacksPlatform;
import net.frozenblock.subpacks.impl.data.DataContext;
import net.frozenblock.subpacks.impl.data.KnownPackHiding;
import net.minecraft.server.packs.OverlayedPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.server.packs.repository.Pack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Pack.class)
public class PackMixin implements DataContext.Stamped, PackFolders {

	@Shadow
	@Final
	private PackLocationInfo location;
	@Shadow
	@Final
	private Pack.ResourcesSupplier resources;
	@Shadow
	@Final
	private Pack.Metadata metadata;
	@Unique
	private @Nullable DataContext subpacks$context;
	@Unique
	private @Nullable Map<String, Boolean> subpacks$assetFolders;

	@Override
	public @Nullable DataContext subpacks$context() {
		return this.subpacks$context;
	}

	@Override
	public void subpacks$setContext(DataContext context) {
		this.subpacks$context = context;
	}

	@Override
	public List<String> subpacks$withAssets(List<String> folders) {
		// NeoForge makes some packs without running this mixin's field initializers.
		Map<String, Boolean> known = this.subpacks$assetFolders;
		if (known == null) this.subpacks$assetFolders = known = new ConcurrentHashMap<>();

		final Map<String, Boolean> found = known;
		final List<String> unknown = folders.stream().filter(folder -> !found.containsKey(folder)).toList();
		if (!unknown.isEmpty()) found.putAll(PackAssets.find(this.location, this.resources, this.metadata, unknown));
		return folders.stream().filter(folder -> found.getOrDefault(folder, true)).toList();
	}

	@Inject(
		method = "readPackMetadata",
		at = @At(
			value = "NEW",
			target = "net/minecraft/server/packs/repository/Pack$Metadata"
		)
	)
	private static void subpacks$readDeclaredSettings(
		PackLocationInfo location, Pack.ResourcesSupplier resources, PackFormat format, PackType type,
		CallbackInfoReturnable<Pack.Metadata> info,
		@Local PackMetadataResources opened
	) {
		if (type == PackType.SERVER_DATA) {
			DataContext.read(location.id(), opened);
		} else if (SubPacksPlatform.INSTANCE.isClient()) {
			SubPackSettings.declare(location.id(), resources, opened);
			PackFormats.check(location.id(), opened);
		}
	}

	@ModifyArg(
		method = "open",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/packs/repository/Pack$ResourcesSupplier;openResources(Lnet/minecraft/server/packs/PackLocationInfo;Lnet/minecraft/server/packs/repository/Pack$Metadata;)Ljava/util/stream/Stream;"
		),
		index = 1
	)
	private Pack.Metadata subpacks$mountSubpacks(Pack.Metadata metadata) {
		final Pack pack = Pack.class.cast(this);
		if (this.subpacks$context != null) return this.subpacks$context.withSubpacks(pack, metadata);
		return SubPacksPlatform.INSTANCE.isClient() ? SubPackTracking.withSubpacks(pack, metadata) : metadata;
	}

	// Clients load known packs from their own copy, which lacks the server's subpacks.
	@ModifyReturnValue(method = "open", at = @At("RETURN"))
	private Stream<PackResources> subpacks$forgetKnownPack(Stream<PackResources> opened) {
		final DataContext context = this.subpacks$context;
		if (context == null || !context.mountedAny(Pack.class.cast(this).getId())) return opened;

		return opened.map(resources -> {
			if (resources instanceof OverlayedPackResources overlayed) ((KnownPackHiding) overlayed).subpacks$hideKnownPack();
			return resources;
		});
	}
}
