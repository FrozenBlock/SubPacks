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

package net.frozenblock.subpacks;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import net.frozenblock.subpacks.impl.SubPacksPlatform;

public final class ConformancePlatform implements SubPacksPlatform {
	static final String NAMESPACE = "conformance";
	private static final Set<String> LOADED = Set.of("minecraft", SubPacks.MOD_ID, NAMESPACE);
	private static final Path CONFIG;

	static {
		try {
			CONFIG = Files.createTempDirectory("subpacks-conformance");
		} catch (IOException failure) {
			throw new UncheckedIOException(failure);
		}
	}

	@Override
	public Path configDir() {
		return CONFIG;
	}

	@Override
	public boolean isModLoaded(String modId) {
		return LOADED.contains(modId);
	}

	@Override
	public boolean isClient() {
		return true;
	}

	@Override
	public List<TestProvider> testProviders() {
		return List.of();
	}
}
