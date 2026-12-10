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
import java.util.Optional;
import net.frozenblock.subpacks.impl.data.KnownPackHiding;
import net.minecraft.server.packs.OverlayedPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.repository.KnownPack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(OverlayedPackResources.class)
public class OverlayedPackResourcesMixin implements KnownPackHiding {

	@Unique
	private boolean subpacks$hidden;
	@Unique
	private @Nullable PackLocationInfo subpacks$location;

	@Override
	public void subpacks$hideKnownPack() {
		this.subpacks$hidden = true;
	}

	// Dropping the known pack info would make every world ask for a backup.
	@ModifyReturnValue(method = "location", at = @At("RETURN"))
	private PackLocationInfo subpacks$unmatchedKnownPack(PackLocationInfo location) {
		if (!this.subpacks$hidden || location.knownPackInfo().isEmpty()) return location;

		PackLocationInfo hidden = this.subpacks$location;
		if (hidden == null) {
			final KnownPack known = location.knownPackInfo().get();
			final KnownPack unmatched = new KnownPack(known.namespace(), known.id(), known.version() + "+subpacks");
			hidden = new PackLocationInfo(location.id(), location.title(), location.source(), Optional.of(unmatched));
			this.subpacks$location = hidden;
		}
		return hidden;
	}
}
