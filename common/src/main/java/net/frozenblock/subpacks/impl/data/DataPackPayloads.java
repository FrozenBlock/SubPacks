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

package net.frozenblock.subpacks.impl.data;

import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.frozenblock.subpacks.SubPacksConstants;
import net.frozenblock.subpacks.api.SubPackCondition;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class DataPackPayloads {
	private static final StreamCodec<ByteBuf, String> TEXT = ByteBufCodecs.stringUtf8(1 << 20);
	private static final StreamCodec<ByteBuf, List<String>> IDS = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list());
	private static final StreamCodec<ByteBuf, Map<String, String>> STRINGS = ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, TEXT);

	public static String key(SubPackCondition.Test test) {
		return test.type() + "\n" + test.target() + "\n" + test.operator().getSerializedName() + "\n" + String.join("\n", test.values());
	}

	public record Request() implements CustomPacketPayload {
		public static final Request INSTANCE = new Request();
		public static final Type<Request> PACKET_TYPE = new Type<>(SubPacksConstants.id("data_packs_request"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Request> STREAM_CODEC = StreamCodec.unit(INSTANCE);

		@Override
		public Type<Request> type() {
			return PACKET_TYPE;
		}
	}

	public record State(long revision, List<Entry> packs, List<String> selected, List<Module> modules) implements CustomPacketPayload {
		public static final Type<State> PACKET_TYPE = new Type<>(SubPacksConstants.id("data_packs"));
		public static final StreamCodec<RegistryFriendlyByteBuf, State> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_LONG, State::revision,
			Entry.STREAM_CODEC.apply(ByteBufCodecs.list()), State::packs,
			IDS, State::selected,
			Module.STREAM_CODEC.apply(ByteBufCodecs.list()), State::modules,
			State::new
		);

		@Override
		public Type<State> type() {
			return PACKET_TYPE;
		}
	}

	public record Entry(String id, Component title, Component description, int compatibility, boolean required, boolean fixed, int position) {
		static final StreamCodec<RegistryFriendlyByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, Entry::id,
			ComponentSerialization.STREAM_CODEC, Entry::title,
			ComponentSerialization.STREAM_CODEC, Entry::description,
			ByteBufCodecs.VAR_INT, Entry::compatibility,
			ByteBufCodecs.BOOL, Entry::required,
			ByteBufCodecs.BOOL, Entry::fixed,
			ByteBufCodecs.VAR_INT, Entry::position,
			Entry::new
		);
	}

	public record Module(
		String packId,
		String namespace,
		String section,
		Map<String, String> values,
		Map<String, String> labels,
		Map<String, String> settings,
		Map<String, Boolean> tests,
		String failure
	) {
		static final StreamCodec<RegistryFriendlyByteBuf, Module> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, Module::packId,
			ByteBufCodecs.STRING_UTF8, Module::namespace,
			TEXT, Module::section,
			STRINGS, Module::values,
			STRINGS, Module::labels,
			STRINGS, Module::settings,
			ByteBufCodecs.map(HashMap::new, TEXT, ByteBufCodecs.BOOL), Module::tests,
			TEXT, Module::failure,
			Module::new
		);
	}

	public record Apply(long revision, List<String> selected, Map<String, Map<String, String>> changes) implements CustomPacketPayload {
		public static final Type<Apply> PACKET_TYPE = new Type<>(SubPacksConstants.id("data_packs_apply"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Apply> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_LONG, Apply::revision,
			IDS, Apply::selected,
			ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, STRINGS), Apply::changes,
			Apply::new
		);

		@Override
		public Type<Apply> type() {
			return PACKET_TYPE;
		}
	}

	private DataPackPayloads() {}
}
