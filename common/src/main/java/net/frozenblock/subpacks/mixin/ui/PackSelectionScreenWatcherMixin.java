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
import java.nio.file.Path;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.util.ArrayList;
import java.util.List;
import net.frozenblock.subpacks.impl.SubPackStore;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

// Saving a settings file in the pack folder should not reread every pack.
@ClientOnly
@Mixin(targets = "net.minecraft.client.gui.screens.packs.PackSelectionScreen$Watcher")
public class PackSelectionScreenWatcherMixin {

	@Shadow
	@Final
	private Path packPath;

	@WrapOperation(
		method = "pollForChanges",
		at = @At(
			value = "INVOKE",
			target = "Ljava/nio/file/WatchKey;pollEvents()Ljava/util/List;"
		),
		require = 0
	)
	private List<WatchEvent<?>> subpacks$ignoreSettingsFiles(WatchKey key, Operation<List<WatchEvent<?>>> original) {
		final List<WatchEvent<?>> events = original.call(key);
		if (!this.packPath.equals(key.watchable())) return events;

		final List<WatchEvent<?>> changes = new ArrayList<>(events.size());
		for (WatchEvent<?> event : events) {
			if (!(event.context() instanceof Path file) || !SubPackStore.isSettingsFile(file)) changes.add(event);
		}
		return changes;
	}
}
