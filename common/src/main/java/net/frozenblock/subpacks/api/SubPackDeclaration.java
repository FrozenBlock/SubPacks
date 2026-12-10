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
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.frozenblock.subpacks.impl.ModSettings;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import org.jetbrains.annotations.Nullable;

/**
 * A pack's {@code subpacks} section: its settings in the order they apply, and the subpacks they mount.
 */
public record SubPackDeclaration(Optional<String> id, List<Setting> settings, List<SubpackRule> subpacks, boolean videoSettings) {
	public static final int MAX_BUTTON_VALUES = 8;
	public static final int MAX_SLIDER_STEPS = 128;
	static final Pattern ID = Pattern.compile("[a-z0-9_]+");
	private static final Pattern LITERAL = Pattern.compile("[-_a-zA-Z0-9.]*");
	/**
	 * A folder a subpack can mount: one name inside the pack, of letters, digits, '-', '_' and '.', and not only dots.
	 */
	public static final Pattern FOLDER = Pattern.compile("[-_a-zA-Z0-9.]*[-_a-zA-Z0-9][-_a-zA-Z0-9.]*");
	/**
	 * {@code %setting%} for one of the pack's settings, {@code %namespace:setting%} for another pack's or a mod's.
	 */
	public static final Pattern REFERENCE = Pattern.compile("%(?:([^%:\\s/]+|[^%:]*/[^%:]*):([^%\\s]+)|([a-z0-9_]+))%");
	private static final Codec<Integer> WHOLE = Codec.DOUBLE.comapFlatMap(
		number -> number == Math.rint(number) && Math.abs(number) <= Integer.MAX_VALUE
			? DataResult.success((int) number.doubleValue())
			: DataResult.error(() -> number + " is not a whole number"),
		Integer::doubleValue
	);
	private static final Codec<String> ID_CODEC = Codec.STRING.validate(id -> ID.matcher(id).matches()
		? DataResult.success(id)
		: DataResult.error(() -> "'" + id + "' is not a valid id, use lowercase letters, digits and underscores"));
	private static final Codec<String> NAMESPACE_CODEC = Codec.STRING.validate(id -> ModSettings.MOD_ID.matcher(id).matches()
		? DataResult.success(id)
		: DataResult.error(() -> "'" + id + "' is not a valid pack id, use lowercase letters, digits, '_', '.' and '-'"));
	private static final Map<String, MapCodec<? extends Body>> TYPES = Map.of(
		"button", Button.CODEC,
		"slider", Slider.CODEC
	);
	private static final Codec<String> TYPE_CODEC = Codec.STRING.validate(type -> TYPES.containsKey(type)
		? DataResult.success(type)
		: DataResult.error(() -> "unknown setting type '" + type + "', expected one of " + TYPES.keySet()));
	private static final MapCodec<Body> BODY = TYPE_CODEC.dispatchMap("type", Body::type, TYPES::get);
	/**
	 * SubPacks' pack format, raised whenever the {@code subpacks} section changes.
	 */
	public static final int FORMAT = 1;
	// PackFormats reads the formats; they are listed so strict keys let them through.
	private static final List<String> KEYS = List.of("min_format", "max_format", "id", "video_settings", "settings", "subpacks");
	public static final Codec<SubPackDeclaration> CODEC = StrictKeys.codec(RecordCodecBuilder.<SubPackDeclaration>mapCodec(instance -> instance.group(
		NAMESPACE_CODEC.optionalFieldOf("id").forGetter(SubPackDeclaration::id),
		Setting.CODEC.listOf().optionalFieldOf("settings", List.of()).forGetter(SubPackDeclaration::settings),
		SubpackRule.CODEC.listOf().optionalFieldOf("subpacks", List.of()).forGetter(SubPackDeclaration::subpacks),
		Codec.BOOL.optionalFieldOf("video_settings", false).forGetter(SubPackDeclaration::videoSettings)
	).apply(instance, SubPackDeclaration::new)).validate(SubPackDeclaration::validate), KEYS, "the subpacks section");
	public static final MetadataSectionType<SubPackDeclaration> TYPE = new MetadataSectionType<>("subpacks", CODEC);

	private static DataResult<SubPackDeclaration> validate(SubPackDeclaration declaration) {
		final Map<String, Setting> declared = new LinkedHashMap<>();
		for (Setting setting : declaration.settings()) {
			final String owner = "setting '" + setting.id() + "'";
			final DataResult<?> condition = Validation.condition(setting.condition(), declared, owner);
			if (condition.isError()) return DataResult.error(condition.error().orElseThrow()::message);

			if (declared.putIfAbsent(setting.id(), setting) != null) {
				return DataResult.error(() -> "setting id '" + setting.id() + "' is declared twice");
			}
		}

		for (SubpackRule rule : declaration.subpacks) {
			final DataResult<?> condition = rule.validate(declared);
			if (condition.isError()) return DataResult.error(condition.error().orElseThrow()::message);
		}
		return DataResult.success(declaration);
	}

	/**
	 * The settings grouped by category, in the order each category first appears.
	 */
	public List<Group> groups() {
		final Map<Optional<String>, List<Setting>> byCategory = new LinkedHashMap<>();
		for (Setting setting : this.settings) byCategory.computeIfAbsent(setting.category(), category -> new ArrayList<>()).add(setting);

		final List<Group> groups = new ArrayList<>();
		byCategory.forEach((category, members) -> groups.add(new Group(category, List.copyOf(members))));
		return groups;
	}

	public @Nullable Setting setting(String id) {
		for (Setting setting : this.settings) {
			if (setting.id().equals(id)) return setting;
		}
		return null;
	}

	public record Group(Optional<String> category, List<Setting> settings) {}

	public record Range(double min, double max) {}

	public record Value(Optional<String> name, Optional<String> tooltip) {
		static final Value EMPTY = new Value(Optional.empty(), Optional.empty());
		static final Codec<Value> CODEC = StrictKeys.codec(RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.STRING.optionalFieldOf("name").forGetter(Value::name),
			Codec.STRING.optionalFieldOf("tooltip").forGetter(Value::tooltip)
		).apply(instance, Value::new)), List.of("name", "tooltip"), "a value's label");
	}

	/**
	 * A folder of the pack; a {@link #REFERENCE} in its name stands for that value, so one entry can pick a folder
	 * per value.
	 */
	public record Subpack(String folder, SubPackCondition condition) {
		static final Codec<Subpack> CODEC = codec();

		private static Codec<Subpack> codec() {
			return StrictKeys.codec(RecordCodecBuilder.mapCodec(instance -> instance.group(
				Codec.STRING.fieldOf("subpack").forGetter(Subpack::folder),
				SubPackCondition.CODEC.optionalFieldOf("condition", SubPackCondition.ALWAYS).forGetter(Subpack::condition)
			).apply(instance, Subpack::new)), List.of("subpack", "condition"), "a subpack");
		}

		DataResult<?> validate(Map<String, Setting> declared) {
			final String owner = "subpack '" + this.folder + "'";
			if (this.folder.indexOf('%') < 0 && !FOLDER.matcher(this.folder).matches()) {
				return DataResult.error(() -> owner + " is not a folder inside the pack");
			}

			if (!LITERAL.matcher(REFERENCE.matcher(this.folder).replaceAll("")).matches()) {
				return DataResult.error(() -> owner + " has characters a folder name cannot, outside its %setting% references");
			}

			final Matcher matcher = REFERENCE.matcher(this.folder);
			while (matcher.find()) {
				final String id = matcher.group(3);
				if (id != null && !declared.containsKey(id)) {
					return DataResult.error(() -> owner + " names the setting '" + id + "', which this pack does not declare");
				}
			}
			return Validation.condition(this.condition, declared, owner);
		}
	}

	/**
	 * One subpack, or {@code one_of} several, of which the first whose condition holds is mounted.
	 */
	public record SubpackRule(List<Subpack> options) {
		private static final List<String> ONE_OF = List.of("one_of");
		static final Codec<SubpackRule> CODEC = codec();

		private static Codec<SubpackRule> codec() {
			return new Codec<>() {
				@Override
				public <T> DataResult<Pair<SubpackRule, T>> decode(DynamicOps<T> ops, T input) {
					return ops.getMap(input).flatMap(map -> {
						final T choices = map.get("one_of");
						if (choices != null) {
							final List<String> unknown = StrictKeys.unknown(ops, map, ONE_OF);
							if (!unknown.isEmpty()) return StrictKeys.<SubpackRule>refuse("a one_of entry", unknown, ONE_OF);
							return Subpack.CODEC.listOf().parse(ops, choices).map(SubpackRule::new);
						}
						if (map.get("subpack") == null) {
							return DataResult.<SubpackRule>error(() -> "a subpacks entry needs 'subpack', the folder it mounts, or 'one_of'");
						}
						return Subpack.CODEC.parse(ops, input).map(single -> new SubpackRule(List.of(single)));
					}).map(rule -> Pair.of(rule, ops.empty()));
				}

				@Override
				public <T> DataResult<T> encode(SubpackRule input, DynamicOps<T> ops, T prefix) {
					return DataResult.error(() -> "subpacks sections are read from packs, not written");
				}
			};
		}

		DataResult<?> validate(Map<String, Setting> declared) {
			for (Subpack option : this.options) {
				final DataResult<?> result = option.validate(declared);
				if (result.isError()) return result;
			}
			return DataResult.success(this);
		}
	}

	public record Setting(String id, Optional<String> category, SubPackCondition condition, Body body) {
		private static final List<String> KEYS = List.of("setting", "type", "category", "name", "tooltip", "values", "default", "impact", "condition");
		private static final List<String> SLIDER_KEYS = List.of("setting", "type", "category", "name", "tooltip", "values", "steps", "range", "default",
			"impact", "condition");
		static final Codec<Setting> CODEC = codec();

		private static Codec<Setting> codec() {
			final MapCodec<Setting> fields = RecordCodecBuilder.mapCodec(instance -> instance.group(
				ID_CODEC.fieldOf("setting").forGetter(Setting::id),
				Codec.STRING.optionalFieldOf("category").forGetter(Setting::category),
				SubPackCondition.CODEC.optionalFieldOf("condition", SubPackCondition.ALWAYS).forGetter(Setting::condition),
				BODY.forGetter(Setting::body)
			).apply(instance, Setting::new));
			return new Codec<>() {
				@Override
				public <T> DataResult<Pair<Setting, T>> decode(DynamicOps<T> ops, T input) {
					return ops.getMap(input).flatMap(map -> {
						final T id = map.get("setting");
						if (id == null) return DataResult.<Setting>error(() -> "a setting needs its 'setting' id");

						final String name = ops.getStringValue(id).result().orElse("?");
						final T typeValue = map.get("type");
						if (typeValue == null) return DataResult.<Setting>error(() -> "setting '" + name + "' needs a 'type', one of " + TYPES.keySet());

						final DataResult<String> type = TYPE_CODEC.parse(ops, typeValue);
						if (type.isError()) return DataResult.<Setting>error(() -> "setting '" + name + "': " + type.error().orElseThrow().message());

						final List<String> keys = type.getOrThrow().equals("slider") ? SLIDER_KEYS : KEYS;
						final List<String> unknown = StrictKeys.unknown(ops, map, keys);
						if (!unknown.isEmpty()) return StrictKeys.<Setting>refuse("setting '" + name + "'", unknown, keys);

						return fields.decode(ops, map).mapError(message -> "setting '" + name + "': " + message);
					}).map(setting -> Pair.of(setting, ops.empty()));
				}

				@Override
				public <T> DataResult<T> encode(Setting input, DynamicOps<T> ops, T prefix) {
					return DataResult.error(() -> "subpacks sections are read from packs, not written");
				}
			};
		}

		public Optional<String> name() {
			return this.body.name();
		}

		public Optional<String> tooltip() {
			return this.body.tooltip();
		}

		public List<String> valueIds() {
			return this.body.valueIds();
		}

		public String defaultValue() {
			return this.body.defaultValue();
		}

		public Optional<SubPackImpact> impact() {
			return this.body.impact();
		}

		public boolean accepts(String value) {
			return this.body.accepts(value);
		}

		public String valueOr(@Nullable String stored) {
			return stored != null && this.accepts(stored) ? stored : this.defaultValue();
		}

		public boolean isToggle() {
			return this.body instanceof Button button && button.values().isEmpty();
		}

		public Optional<String> valueKey(String value) {
			return this.body.values().getOrDefault(value, Value.EMPTY).name();
		}

		public Optional<String> tooltipKey(String value) {
			return this.body.values().getOrDefault(value, Value.EMPTY).tooltip().or(this::tooltip);
		}
	}

	public sealed interface Body permits Button, Slider {
		Optional<String> name();

		Optional<String> tooltip();

		Map<String, Value> values();

		Optional<SubPackImpact> impact();

		String type();

		String defaultValue();

		List<String> valueIds();

		boolean accepts(String value);
	}

	public record Button(
		Optional<String> name,
		Optional<String> tooltip,
		Map<String, Value> values,
		String defaultValue,
		Optional<SubPackImpact> impact
	) implements Body {
		static final MapCodec<Button> CODEC = RecordCodecBuilder.<Button>mapCodec(instance -> instance.group(
			Codec.STRING.optionalFieldOf("name").forGetter(Button::name),
			Codec.STRING.optionalFieldOf("tooltip").forGetter(Button::tooltip),
			Codec.unboundedMap(ID_CODEC, Value.CODEC).optionalFieldOf("values", Map.of()).forGetter(Button::values),
			SubPackCondition.Parser.VALUE.optionalFieldOf("default").forGetter(button -> Optional.of(button.defaultValue())),
			SubPackImpact.CODEC.optionalFieldOf("impact").forGetter(Button::impact)
		).apply(instance, (name, tooltip, values, fallback, impact) -> new Button(name, tooltip, values,
			fallback.orElseGet(() -> values.isEmpty() ? "true" : values.keySet().iterator().next()), impact)
		)).validate(Button::validate);

		private static DataResult<Button> validate(Button button) {
			if (button.values.size() == 1) return DataResult.error(() -> "a button needs at least two values, or none at all to be an on/off switch");
			if (button.values.size() > MAX_BUTTON_VALUES) {
				return DataResult.error(() -> "a button cycles through at most " + MAX_BUTTON_VALUES
					+ " values, this one has " + button.values.size());
			}
			if (!button.valueIds().contains(button.defaultValue)) {
				return DataResult.error(() -> "the default '" + button.defaultValue + "' is not one of " + button.valueIds());
			}
			return DataResult.success(button);
		}

		@Override
		public String type() {
			return "button";
		}

		@Override
		public List<String> valueIds() {
			return this.values.isEmpty() ? SubPackCondition.Parser.STATES : List.copyOf(this.values.keySet());
		}

		@Override
		public boolean accepts(String value) {
			return this.values.isEmpty() ? SubPackCondition.Parser.STATES.contains(value) : this.values.containsKey(value);
		}
	}

	public record Slider(
		Optional<String> name,
		Optional<String> tooltip,
		Map<String, Value> values,
		int steps,
		double min,
		double max,
		double defaultNumber,
		Optional<SubPackImpact> impact
	) implements Body {
		private static final Codec<Range> RANGE = StrictKeys.codec(RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.DOUBLE.fieldOf("min").forGetter(Range::min),
			Codec.DOUBLE.fieldOf("max").forGetter(Range::max)
		).apply(instance, Range::new)), List.of("min", "max"), "a slider's range");

		static final MapCodec<Slider> CODEC = RecordCodecBuilder.<Slider>mapCodec(instance -> instance.group(
			Codec.STRING.optionalFieldOf("name").forGetter(Slider::name),
			Codec.STRING.optionalFieldOf("tooltip").forGetter(Slider::tooltip),
			Codec.unboundedMap(Codec.STRING, Value.CODEC).optionalFieldOf("values", Map.of()).forGetter(Slider::values),
			WHOLE.fieldOf("steps").forGetter(Slider::steps),
			RANGE.fieldOf("range").forGetter(slider -> new Range(slider.min(), slider.max())),
			Codec.DOUBLE.fieldOf("default").forGetter(Slider::defaultNumber),
			SubPackImpact.CODEC.optionalFieldOf("impact").forGetter(Slider::impact)
		).apply(instance, (name, tooltip, values, steps, range, fallback, impact) ->
			new Slider(name, tooltip, values, steps, range.min(), range.max(), fallback, impact)
		)).validate(Slider::validate);

		private static DataResult<Slider> validate(Slider slider) {
			if (slider.steps < 2 || slider.steps > MAX_SLIDER_STEPS) {
				return DataResult.error(() -> "a slider needs between 2 and " + MAX_SLIDER_STEPS
					+ " steps, this one has " + slider.steps);
			}
			if (slider.max <= slider.min) {
				return DataResult.error(() -> "a slider needs a range whose max is above its min, this one is "
					+ slider.min + " to " + slider.max);
			}
			if ((slider.max - slider.min) / (slider.steps - 1) < 0.001D) {
				return DataResult.error(() -> "a slider's steps must be at least 0.001 apart, this one's are "
					+ (slider.max - slider.min) / (slider.steps - 1));
			}
			final List<String> ids = slider.valueIds();
			for (String value : slider.values.keySet()) {
				if (!ids.contains(value)) {
					return DataResult.error(() -> "the slider describes '" + value + "', which is not one of its steps " + ids);
				}
			}
			if (Math.abs(slider.defaultNumber - slider.number(slider.nearest(slider.defaultNumber))) > 0.0005D) {
				return DataResult.error(() -> "the default " + slider.defaultNumber + " is not one of the steps " + ids);
			}
			return DataResult.success(slider);
		}

		public String value(int step) {
			return format(this.number(step));
		}

		private double number(int step) {
			return this.min + (this.max - this.min) * step / (this.steps - 1);
		}

		public int step(String value) {
			try {
				return this.nearest(Double.parseDouble(value));
			} catch (NumberFormatException notANumber) {
				return 0;
			}
		}

		private int nearest(double number) {
			final double offset = (number - this.min) * (this.steps - 1) / (this.max - this.min);
			return (int) Math.clamp(Math.rint(offset), 0D, this.steps - 1);
		}

		@Override
		public String type() {
			return "slider";
		}

		@Override
		public String defaultValue() {
			return this.value(this.nearest(this.defaultNumber));
		}

		@Override
		public List<String> valueIds() {
			final List<String> ids = new ArrayList<>(this.steps);
			for (int step = 0; step < this.steps; step++) ids.add(this.value(step));
			return ids;
		}

		/**
		 * Whether {@code value} is one of the steps as the slider writes it: {@code 3}, not {@code 3.0} or {@code 03}.
		 */
		@Override
		public boolean accepts(String value) {
			try {
				return this.value(this.nearest(Double.parseDouble(value))).equals(value);
			} catch (NumberFormatException notANumber) {
				return false;
			}
		}

		private static String format(double value) {
			final double rounded = Math.round(value * 1000D) / 1000D;
			return rounded == Math.rint(rounded) ? String.valueOf((long) rounded) : String.valueOf(rounded);
		}
	}
}
