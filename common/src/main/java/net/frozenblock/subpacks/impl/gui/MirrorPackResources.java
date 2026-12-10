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

package net.frozenblock.subpacks.impl.gui;

import java.io.InputStream;
import java.util.Set;
import java.util.stream.Stream;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.IoSupplier;
import org.jetbrains.annotations.Nullable;

@ClientOnly
record MirrorPackResources(PackLocationInfo location) implements PackResources {
	static final Pack.ResourcesSupplier SUPPLIER = new Pack.ResourcesSupplier() {
		@Override
		public PackMetadataResources openMetadata(PackLocationInfo location) {
			return new MirrorPackResources(location);
		}

		@Override
		public Stream<PackResources> openResources(PackLocationInfo location, Pack.Metadata metadata) {
			return Stream.of(new MirrorPackResources(location));
		}
	};

	@Override
	public @Nullable IoSupplier<InputStream> getRootResource(String... path) {
		return null;
	}

	@Override
	public @Nullable IoSupplier<InputStream> getResource(PackType type, Identifier location) {
		return null;
	}

	@Override
	public void listResources(PackType type, String namespace, String directory, ResourceOutput output) {}

	@Override
	public Set<String> getNamespaces(PackType type) {
		return Set.of();
	}

	@Override
	public <T> @Nullable T getMetadataSection(MetadataSectionType<T> metadataSerializer) {
		return null;
	}

	@Override
	public void close() {}
}
