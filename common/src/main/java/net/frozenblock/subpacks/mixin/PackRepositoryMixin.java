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

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.frozenblock.subpacks.impl.data.DataContext;
import net.minecraft.server.packs.repository.PackRepository;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(PackRepository.class)
public class PackRepositoryMixin implements DataContext.Repository {

	@Unique
	private @Nullable DataContext subpacks$context;

	@Override
	public @Nullable DataContext subpacks$context() {
		return this.subpacks$context;
	}

	@Override
	public void subpacks$setContext(DataContext context) {
		this.subpacks$context = context;
	}

	@WrapMethod(method = "reload")
	private void subpacks$scan(Operation<Void> original) {
		final DataContext context = this.subpacks$context;
		if (context == null) {
			original.call();
		} else {
			context.scan(original::call);
		}
	}
}
