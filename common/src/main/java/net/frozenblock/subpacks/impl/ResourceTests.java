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

import java.util.Optional;
import net.frozenblock.subpacks.api.SubPackTestType;
import net.frozenblock.subpacks.api.SubPackWorld;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.flag.FeatureFlags;
import org.jetbrains.annotations.Nullable;

@ClientOnly
final class ResourceTests {

	static void register() {
		SubPackTests.builtIn(SubPackTests.Side.RESOURCE, "pack", SubPackTestType.state(SubPackLookup::packEnabled));
		SubPackTests.builtIn(
			SubPackTests.Side.RESOURCE,
			"registry",
			SubPackTestType.contains(ResourceTests::registryContains).validate(Identifier::read).validateEntry(Identifier::read)
		);
		SubPackTests.builtIn(
			SubPackTests.Side.RESOURCE,
			"feature",
			SubPackTestType.state(
				target -> SubPackTests.featureEnabled(target, SubPackWorlds.current().map(SubPackWorld::features).orElse(FeatureFlags.DEFAULT_FLAGS))
			).validate(Identifier::read)
		);
	}

	private static @Nullable Boolean registryContains(String target, String member) {
		final Optional<SubPackWorld> world = SubPackWorlds.current();
		if (world.isEmpty()) return SubPackTests.builtInRegistryContains(target, member);

		final Identifier registryId = Identifier.tryParse(target);
		final Identifier entry = Identifier.tryParse(member);
		if (registryId == null || entry == null) return null;
		return world.get().registries().lookup(ResourceKey.createRegistryKey(registryId)).map(registry -> registry.containsKey(entry)).orElse(null);
	}

	private ResourceTests() {}
}
