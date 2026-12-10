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

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapLike;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.frozenblock.subpacks.SubPacksConstants;
import net.frozenblock.subpacks.impl.ConfigText;
import net.frozenblock.subpacks.impl.SubPackTests;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.Nullable;

/**
 * A pack's condition: a list of tests that must all hold, one test, or a group.
 * A test of something missing, such as an unregistered type, fails even with {@code !=}.
 */
public sealed interface SubPackCondition {
	Codec<SubPackCondition> CODEC = Codec.lazyInitialized(Parser::new);
	SubPackCondition ALWAYS = new Group(Group.Kind.ALL_OF, List.of());

	enum Operator implements StringRepresentable {
		EQUALS("=="),
		NOT_EQUALS("!="),
		GREATER(">"),
		AT_LEAST(">="),
		LESS("<"),
		AT_MOST("<=");

		private final String name;

		Operator(String name) {
			this.name = name;
		}

		static Optional<Operator> of(String name) {
			for (Operator operator : values()) {
				if (operator.name.equals(name)) return Optional.of(operator);
			}
			return Optional.empty();
		}

		public boolean numeric() {
			return this != EQUALS && this != NOT_EQUALS;
		}

		public boolean holds(boolean matched) {
			return this == EQUALS ? matched : !matched;
		}

		/**
		 * Whether {@code current} matches {@code values} under this operator; number operators use only the first value.
		 * A missing {@code current} never holds.
		 */
		public boolean holds(@Nullable String current, List<String> values) {
			if (current == null) return false;
			if (!this.numeric()) return this.holds(matches(current, values));

			final double number = number(current);
			final double bound = number(values.getFirst());
			if (Double.isNaN(number) || Double.isNaN(bound)) return false;

			return switch (this) {
				case GREATER -> number > bound;
				case AT_LEAST -> number >= bound;
				case LESS -> number < bound;
				default -> number <= bound;
			};
		}

		static boolean matches(String current, List<String> values) {
			if (values.contains(current)) return true;

			final String normal = ConfigText.normalize(current);
			for (String value : values) {
				if (ConfigText.normalize(value).equals(normal)) return true;
			}
			return false;
		}

		static double number(String text) {
			try {
				return Double.parseDouble(text);
			} catch (NumberFormatException notANumber) {
				return Double.NaN;
			}
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}

	/**
	 * {@code namespace} names another pack or a mod; see {@link SubPacksApi#read}.
	 */
	record SettingTest(Optional<String> namespace, String setting, Operator operator, List<String> values) implements SubPackCondition {}

	/**
	 * A test of a {@link SubPackTestType}. {@code values} is empty when the test leaves {@code value} out.
	 */
	record Test(Identifier type, String target, Operator operator, List<String> values) implements SubPackCondition {
		/**
		 * Checks this test's operator, value and target against {@code type}.
		 */
		public DataResult<Test> check(SubPackTestType type) {
			final String name = Parser.name(this.type);
			final DataResult<Test> shape = switch (type.kind()) {
				case STATE -> {
					if (this.operator.numeric()) {
						yield DataResult.error(() -> "a " + name + " test compares with == or !=, not " + this.operator.getSerializedName());
					}
					if (this.values.size() > 1 || (!this.values.isEmpty() && !Parser.STATES.contains(this.values.getFirst()))) {
						yield DataResult.error(() -> "a " + name + " test's value is true or false, not " + this.values);
					}
					yield DataResult.success(this);
				}
				case VALUE -> Parser.numericShape(this.operator, this.values).map(values -> this);
				case CONTAINS -> {
					if (this.operator.numeric()) {
						yield DataResult.error(() -> "a " + name + " test compares with == or !=, not " + this.operator.getSerializedName());
					}
					if (this.values.isEmpty()) yield DataResult.error(() -> "a " + name + " test names what it looks for in 'value'");
					yield DataResult.success(this);
				}
			};
			if (shape.isError()) return shape;

			// A broken type can throw from its messages too.
			try {
				final String target = problem(type.check(this.target));
				if (target != null) return DataResult.error(() -> "'" + this.target + "' is not a " + name + " target: " + target);

				if (type.kind() == SubPackTestType.Kind.CONTAINS) {
					for (String value : this.values) {
						final String entry = problem(type.checkEntry(value));
						if (entry != null) return DataResult.error(() -> "'" + value + "' is not something a " + name + " test looks for: " + entry);
					}
				}
				return DataResult.success(this);
			} catch (RuntimeException | LinkageError failure) {
				return DataResult.error(() -> "the " + name + " test could not check '" + this.target + "': " + failure);
			}
		}

		private static @Nullable String problem(DataResult<?> result) {
			return result.error().map(error -> error.message()).orElse(null);
		}
	}

	/**
	 * {@code all_of}, {@code any_of} or {@code none_of} its conditions.
	 */
	record Group(Kind kind, List<SubPackCondition> conditions) implements SubPackCondition {
		public enum Kind implements StringRepresentable {
			ALL_OF,
			ANY_OF,
			NONE_OF;

			@Override
			public String getSerializedName() {
				return this.name().toLowerCase(Locale.ROOT);
			}
		}
	}

	final class Parser implements Codec<SubPackCondition> {
		static final Codec<String> VALUE = Codec.either(Codec.STRING, Codec.either(Codec.BOOL, Codec.DOUBLE)).xmap(
			either -> either.map(text -> text, scalar -> scalar.map(String::valueOf, ConfigText::number)),
			Either::left
		);
		private static final Codec<List<String>> VALUES = Codec.either(VALUE, VALUE.listOf()).xmap(
			either -> either.map(List::of, list -> list),
			list -> list.size() == 1 ? Either.left(list.getFirst()) : Either.right(list)
		);
		static final List<String> STATES = List.of("true", "false");
		private static final List<String> GROUPS = List.of(Group.Kind.values()).stream().map(Group.Kind::getSerializedName).toList();
		private static final List<String> KEYS = List.of("type", "target", "operator", "value");

		static String name(Identifier type) {
			return type.getNamespace().equals(SubPacksConstants.MOD_ID) ? type.getPath() : type.toString();
		}

		static DataResult<List<String>> numericShape(Operator operator, List<String> values) {
			if (!operator.numeric()) return DataResult.success(values);
			if (values.size() != 1 || Double.isNaN(Operator.number(values.getFirst()))) {
				return DataResult.error(() -> "'" + operator.getSerializedName() + "' compares with one number, not " + values);
			}
			return DataResult.success(values);
		}

		@Override
		public <T> DataResult<Pair<SubPackCondition, T>> decode(DynamicOps<T> ops, T input) {
			if (ops.getList(input).result().isPresent()) {
				return this.conditions(ops, input).map(list -> Pair.of(new Group(Group.Kind.ALL_OF, list), ops.empty()));
			}
			return ops.getMap(input)
				.flatMap(map -> this.decodeMap(ops, map))
				.map(condition -> Pair.of(condition, ops.empty()));
		}

		private <T> DataResult<SubPackCondition> decodeMap(DynamicOps<T> ops, MapLike<T> map) {
			for (Group.Kind kind : Group.Kind.values()) {
				final String group = kind.getSerializedName();
				final T members = map.get(group);
				if (members == null) continue;

				final List<String> unknown = StrictKeys.unknown(ops, map, List.of(group));
				if (!unknown.isEmpty()) return StrictKeys.refuse("an '" + group + "' group", unknown, List.of(group));

				return this.conditions(ops, members).map(conditions -> new Group(kind, conditions));
			}

			final DataResult<Operator> operator = this.operator(ops, map);
			if (operator.isError()) return DataResult.error(operator.error().orElseThrow()::message);

			final List<String> unknown = StrictKeys.unknown(ops, map, KEYS);
			if (!unknown.isEmpty()) return StrictKeys.refuse("a condition", unknown, KEYS);

			final T typeValue = map.get("type");
			final T targetValue = map.get("target");
			if (typeValue == null) {
				return DataResult.error(() -> "a condition needs a 'type', one of " + SubPackTests.builtIns() + " or a mod's own, or to be one of " + GROUPS);
			}
			if (targetValue == null) return DataResult.error(() -> "a condition needs the 'target' it tests");

			final DataResult<String> type = ops.getStringValue(typeValue);
			final DataResult<String> target = ops.getStringValue(targetValue);
			if (type.isError() || target.isError()) return DataResult.error(() -> "a condition's 'type' and 'target' are text");

			final T value = map.get("value");
			final DataResult<List<String>> values = value == null ? DataResult.success(List.of()) : VALUES.parse(ops, value);
			if (values.isError()) return DataResult.error(values.error().orElseThrow()::message);
			if (value != null && values.getOrThrow().isEmpty()) return DataResult.error(() -> "a condition's 'value' names at least one value");

			return this.test(type.getOrThrow(), target.getOrThrow(), operator.getOrThrow(), values.getOrThrow());
		}

		private DataResult<SubPackCondition> test(String typeName, String target, Operator operator, List<String> values) {
			final Identifier type = typeName.indexOf(':') < 0 ? Identifier.tryBuild(SubPacksConstants.MOD_ID, typeName) : Identifier.tryParse(typeName);
			if (type == null) return DataResult.error(() -> "'" + typeName + "' is not a condition type");

			if (type.equals(SubPackTests.SETTING)) {
				return numericShape(operator, values).flatMap(list -> setting(target, operator, list.isEmpty() ? List.of("true") : list));
			}

			final Test test = new Test(type, target, operator, values);
			final SubPackTestType registered = SubPackTests.get(type);
			if (registered != null) return test.check(registered).map(SubPackCondition.class::cast);
			if (type.getNamespace().equals(SubPacksConstants.MOD_ID) || type.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)) {
				return DataResult.error(() -> "unknown condition type '" + typeName + "', expected one of " + SubPackTests.builtIns()
					+ " or a mod's own, such as mymod:weather");
			}
			return numericShape(operator, values).<SubPackCondition>map(list -> test);
		}

		private static DataResult<SubPackCondition> setting(String target, Operator operator, List<String> values) {
			final int colon = target.indexOf(':');
			if (colon < 0) {
				return SubPackDeclaration.ID.matcher(target).matches()
					? DataResult.success(new SettingTest(Optional.empty(), target, operator, values))
					: DataResult.error(() -> "'" + target + "' is not a setting id, or a namespace and a setting such as mymod:quality");
			}

			final String namespace = target.substring(0, colon);
			final String setting = target.substring(colon + 1);
			final boolean spaced = namespace.indexOf('/') < 0 && namespace.chars().anyMatch(Character::isWhitespace);
			if (namespace.isBlank() || setting.isBlank() || spaced || setting.chars().anyMatch(Character::isWhitespace)) {
				return DataResult.error(() -> "'" + target + "' is not a namespace and a setting such as mymod:quality");
			}
			return DataResult.success(new SettingTest(Optional.of(namespace), setting, operator, values));
		}

		private <T> DataResult<Operator> operator(DynamicOps<T> ops, MapLike<T> map) {
			final T operator = map.get("operator");
			if (operator == null) return DataResult.success(Operator.EQUALS);

			return ops.getStringValue(operator).flatMap(name -> Operator.of(name)
				.map(DataResult::success)
				.orElseGet(() -> DataResult.error(() -> "unknown operator '" + name + "', expected ==, !=, >, >=, < or <=")));
		}

		private <T> DataResult<List<SubPackCondition>> conditions(DynamicOps<T> ops, T input) {
			return ops.getList(input).flatMap(entries -> {
				final List<SubPackCondition> conditions = new ArrayList<>();
				final List<String> errors = new ArrayList<>();
				entries.accept(entry -> this.decode(ops, entry)
					.ifSuccess(pair -> conditions.add(pair.getFirst()))
					.ifError(error -> errors.add(error.message())));
				return errors.isEmpty()
					? DataResult.success(List.copyOf(conditions))
					: DataResult.error(() -> String.join("; ", errors));
			});
		}

		@Override
		public <T> DataResult<T> encode(SubPackCondition input, DynamicOps<T> ops, T prefix) {
			return DataResult.error(() -> "conditions are read from packs, not written");
		}
	}
}
