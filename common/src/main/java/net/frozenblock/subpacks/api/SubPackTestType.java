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

import com.mojang.serialization.DataResult;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.frozenblock.subpacks.impl.ConfigText;
import org.jetbrains.annotations.Nullable;

/**
 * A kind of condition test that packs name by id, registered with {@link SubPacksApi#registerTestType} or a
 * {@link SubPackTestProvider}.
 * <p>
 * Readers may run off the main thread, so they must be cheap, thread-safe and not assume a world.
 * Returning null or throwing fails the test.
 */
public final class SubPackTestType {
	private final Kind kind;
	private final BiFunction<String, String, ?> reader;
	private final Function<String, DataResult<?>> validator;
	private final Function<String, DataResult<?>> entryValidator;

	private SubPackTestType(
		Kind kind,
		BiFunction<String, String, ?> reader,
		Function<String, DataResult<?>> validator,
		Function<String, DataResult<?>> entryValidator
	) {
		this.kind = kind;
		this.reader = reader;
		this.validator = validator;
		this.entryValidator = entryValidator;
	}

	/**
	 * Holds or not, like a mod being installed. Tests take {@code "value": true} (the default) or {@code false}, and
	 * only {@code ==} or {@code !=}.
	 */
	public static SubPackTestType state(Function<String, @Nullable Boolean> holds) {
		return new SubPackTestType(Kind.STATE, (target, member) -> holds.apply(target), DataResult::success, DataResult::success);
	}

	/**
	 * Has a value, like a config entry. Tests compare it with any operator, and numbers compare as numbers.
	 */
	public static SubPackTestType value(Function<String, @Nullable Object> read) {
		return new SubPackTestType(Kind.VALUE, (target, member) -> read.apply(target), DataResult::success, DataResult::success);
	}

	/**
	 * Has entries, like a registry. A test's {@code value} names one or more: {@code ==} holds when the target has any of
	 * them, {@code !=} when it has none.
	 */
	public static SubPackTestType contains(BiFunction<String, String, @Nullable Boolean> contains) {
		return new SubPackTestType(Kind.CONTAINS, contains, DataResult::success, DataResult::success);
	}

	/**
	 * Checks each target when a pack is read, refusing the pack on an error.
	 */
	public SubPackTestType validate(Function<String, DataResult<?>> target) {
		return new SubPackTestType(this.kind, this.reader, target, this.entryValidator);
	}

	/**
	 * For a contains test, checks each entry a pack looks for, as {@link #validate} checks the target.
	 */
	public SubPackTestType validateEntry(Function<String, DataResult<?>> entry) {
		return new SubPackTestType(this.kind, this.reader, this.validator, entry);
	}

	public Kind kind() {
		return this.kind;
	}

	public DataResult<?> check(String target) {
		return this.validator.apply(target);
	}

	public DataResult<?> checkEntry(String entry) {
		return this.entryValidator.apply(entry);
	}

	/**
	 * The answer as packs compare it: true or false for a state or an entry, the value's text otherwise.
	 */
	public @Nullable String read(String target, String member) {
		return ConfigText.answer(this.reader.apply(target, member));
	}

	public enum Kind {
		STATE,
		VALUE,
		CONTAINS
	}
}
