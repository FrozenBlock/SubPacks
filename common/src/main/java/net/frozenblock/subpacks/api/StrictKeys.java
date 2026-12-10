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

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

final class StrictKeys {

	static <T> List<String> unknown(DynamicOps<T> ops, MapLike<T> map, Collection<String> keys) {
		final List<String> unknown = new ArrayList<>();
		map.entries().forEach(entry -> ops.getStringValue(entry.getFirst()).ifSuccess(key -> {
			if (!keys.contains(key)) unknown.add(key);
		}));
		return unknown;
	}

	static <A> DataResult<A> refuse(String what, List<String> unknown, Collection<String> keys) {
		return DataResult.error(() -> what + " has unknown keys " + unknown + ", it takes " + String.join(", ", keys));
	}

	static <A> Codec<A> codec(MapCodec<A> codec, List<String> keys, String what) {
		return new Codec<>() {
			@Override
			public <T> DataResult<Pair<A, T>> decode(DynamicOps<T> ops, T input) {
				return ops.getMap(input).flatMap(map -> {
					final List<String> unknown = unknown(ops, map, keys);
					return unknown.isEmpty() ? codec.decode(ops, map) : StrictKeys.<A>refuse(what, unknown, keys);
				}).map(value -> Pair.of(value, ops.empty()));
			}

			@Override
			public <T> DataResult<T> encode(A input, DynamicOps<T> ops, T prefix) {
				return codec.codec().encode(input, ops, prefix);
			}
		};
	}

	private StrictKeys() {}
}
