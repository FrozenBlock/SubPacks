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

package net.frozenblock.subpacks.impl;

import java.util.HashMap;
import java.util.Map;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;

// options.txt first, since that is what pack authors look at; the live game fills in the rest.
@ClientOnly
final class GameOptions implements ModSettings.Options {
	private volatile @Nullable Map<String, String> saved;
	private volatile @Nullable Map<String, String> live;

	@Override
	public @Nullable String read(String setting) {
		final Minecraft minecraft = Minecraft.getInstance();
		if (minecraft == null || minecraft.options == null) return null;

		Map<String, String> saved = this.saved;
		if (saved == null) this.saved = saved = ModSettings.read(minecraft.gameDirectory.toPath().resolve(ConfigText.OPTIONS));
		final String value = saved.get(setting);
		if (value != null) return value;

		Map<String, String> live = this.live;
		if (live == null) {
			live = new HashMap<>();
			for (String line : minecraft.options.dumpOptionsForReport().split("\\R")) {
				final int colon = line.indexOf(": ");
				if (colon > 0) live.putIfAbsent(line.substring(0, colon).trim(), ConfigText.normalize(line.substring(colon + 2).trim()));
			}
			this.live = live;
		}
		return live.get(setting);
	}

	@Override
	public void refresh() {
		this.saved = null;
		this.live = null;
	}
}
