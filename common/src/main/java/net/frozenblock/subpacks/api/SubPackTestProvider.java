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

package net.frozenblock.subpacks.api;

import java.util.function.BiConsumer;
import net.minecraft.resources.Identifier;

/**
 * Registers test types for a mod that does not depend on SubPacks, from the {@code subpacks:test_types} entrypoint on
 * Fabric or the same property in {@code [modproperties.<modid>]} on NeoForge.
 * It is also created on dedicated servers, so it must not touch the client.
 */
public interface SubPackTestProvider {
	/**
	 * Types for resource packs, which run on the client.
	 */
	default void registerTestTypes(BiConsumer<Identifier, SubPackTestType> registry) {}

	/**
	 * Types for data packs, which run on the server.
	 */
	default void registerDataTestTypes(BiConsumer<Identifier, SubPackTestType> registry) {}
}
