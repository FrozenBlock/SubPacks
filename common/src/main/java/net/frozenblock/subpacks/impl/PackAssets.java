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
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.frozenblock.subpacks.mixin.FileResourcesSupplierAccessor;
import net.frozenblock.subpacks.mixin.OverlayedPackResourcesAccessor;
import net.frozenblock.subpacks.mixin.PathResourcesSupplierAccessor;
import net.frozenblock.subpacks.platform.SubPacksPlatform;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import org.slf4j.Logger;

public final class PackAssets {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String ASSETS = PackType.CLIENT_RESOURCES.getDirectory();

	public static Map<String, Boolean> find(PackLocationInfo location, Pack.ResourcesSupplier resources, Pack.Metadata metadata, List<String> folders) {
		try {
			if (resources instanceof PathPackResources.PathResourcesSupplier path) return inFolder(((PathResourcesSupplierAccessor) path).subpacks$getContent(), folders);
			if (resources instanceof FilePackResources.FileResourcesSupplier file) return inZip(((FileResourcesSupplierAccessor) file).subpacks$getContent(), folders);
			return opened(location, resources, metadata, folders);
		} catch (IOException | RuntimeException failure) {
			LOGGER.warn("Could not look into the folders {} of pack {}", folders, location.id(), failure);
			return all(folders, true);
		}
	}

	static Map<String, Boolean> inFolder(Path root, List<String> folders) {
		final Map<String, Boolean> found = new HashMap<>();
		for (String folder : folders) found.put(folder, Files.isDirectory(root.resolve(folder).resolve(ASSETS)));
		return found;
	}

	static Map<String, Boolean> inZip(File zip, List<String> folders) throws IOException {
		final Map<String, Boolean> found = all(folders, false);
		try (ZipFile file = new ZipFile(zip)) {
			final Enumeration<? extends ZipEntry> entries = file.entries();
			while (entries.hasMoreElements()) {
				final String name = entries.nextElement().getName();
				final int slash = name.indexOf('/');
				if (slash <= 0 || !name.startsWith(ASSETS + "/", slash + 1)) continue;

				final String folder = name.substring(0, slash);
				if (found.containsKey(folder)) found.put(folder, true);
			}
		}
		return found;
	}

	private static Map<String, Boolean> opened(PackLocationInfo location, Pack.ResourcesSupplier resources, Pack.Metadata metadata, List<String> folders) {
		final List<PackResources> opened = resources.openResources(location, SubPacksPlatform.withOverlays(metadata, folders)).toList();
		try {
			if (opened.size() != 1 || !(opened.getFirst() instanceof OverlayedPackResourcesAccessor overlayed)) return all(folders, true);

			// The stack holds the folders last first, then the pack itself.
			final List<PackResources> stack = overlayed.subpacks$getPackResourcesStack();
			final Map<String, Boolean> found = new HashMap<>();
			for (int i = 0; i < folders.size(); i++) {
				found.put(folders.get(i), !stack.get(folders.size() - 1 - i).getNamespaces(PackType.CLIENT_RESOURCES).isEmpty());
			}
			return found;
		} finally {
			opened.forEach(PackResources::close);
		}
	}

	private static Map<String, Boolean> all(List<String> folders, boolean value) {
		final Map<String, Boolean> found = new HashMap<>();
		for (String folder : folders) found.put(folder, value);
		return found;
	}

	private PackAssets() {}
}
