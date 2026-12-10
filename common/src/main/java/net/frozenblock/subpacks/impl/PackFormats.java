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

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.frozenblock.subpacks.SubPacksConstants;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

public final class PackFormats {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final List<Check> CHECKS = new CopyOnWriteArrayList<>();
	private static final Map<String, Mismatch> MISMATCHES = new ConcurrentHashMap<>();

	static {
		register(SubPacksConstants.MOD_ID, SubPackDeclaration.FORMAT, Component.literal("SubPacks"));
	}

	public static void register(String section, int format, Component name) {
		if (section.equals("pack")) throw new IllegalArgumentException("The pack section is Minecraft's own");
		for (Check check : CHECKS) {
			if (check.section().equals(section)) throw new IllegalArgumentException("Pack format section " + section + " is already registered");
		}
		CHECKS.add(new Check(section, format, name, new MetadataSectionType<>(section, Codec.PASSTHROUGH)));
	}

	public static void check(String packId, PackMetadataResources pack) {
		Mismatch found = null;
		for (Check check : CHECKS) {
			found = check.mismatch(pack);
			if (found != null) break;
		}

		if (found == null) {
			MISMATCHES.remove(packId);
			return;
		}
		final Mismatch previous = MISMATCHES.put(packId, found);
		if (previous == null || !previous.log().equals(found.log())) LOGGER.warn("Pack {} {}", packId, found.log());
	}

	public static Optional<Mismatch> mismatch(String packId) {
		return Optional.ofNullable(MISMATCHES.get(packId));
	}

	static void retain(Set<String> available) {
		MISMATCHES.keySet().retainAll(available);
	}

	private static @Nullable Integer whole(Dynamic<?> section, String key) {
		final double number = section.get(key).asDouble(Double.NaN);
		return number == Math.rint(number) && Math.abs(number) <= Integer.MAX_VALUE ? (int) number : null;
	}

	public record Mismatch(Component description, Component confirmation, String log) {
		static Mismatch of(String kind, Component name, String log) {
			return new Mismatch(
				Component.translatable("pack.subpacks.incompatible." + kind, name).withStyle(ChatFormatting.GRAY),
				Component.translatable("pack.subpacks.incompatible.confirm." + kind, name),
				log
			);
		}
	}

	private record Check(String section, int format, Component name, MetadataSectionType<Dynamic<?>> type) {
		@Nullable Mismatch mismatch(PackMetadataResources pack) {
			final Dynamic<?> declared;
			try {
				declared = pack.getMetadataSection(this.type);
			} catch (IOException | RuntimeException broken) {
				return this.unknown("its pack.mcmeta could not be read, " + broken.getMessage());
			}
			if (declared == null) return null;

			final Integer min = whole(declared, "min_format");
			final Integer max = whole(declared, "max_format");
			if (min == null || max == null) return this.unknown("its " + this.section + " section needs min_format and max_format as whole numbers");
			if (min > max) return this.unknown("its " + this.section + " section's min_format " + min + " is above its max_format " + max);

			final String mod = this.name.getString();
			final String range = (min.equals(max) ? "format " + min : "formats " + min + " to " + max) + ", and this " + mod + " uses format " + this.format;
			if (max < this.format) return Mismatch.of("old", this.name, "was made for an older version of " + mod + " (" + range + ") and may no longer work correctly");
			if (min > this.format) return Mismatch.of("new", this.name, "was made for a newer version of " + mod + " (" + range + ") and may not work correctly");
			return null;
		}

		private Mismatch unknown(String why) {
			return Mismatch.of("unknown", this.name, "does not say which " + this.name.getString() + " formats it was made for: " + why);
		}
	}

	private PackFormats() {}
}
