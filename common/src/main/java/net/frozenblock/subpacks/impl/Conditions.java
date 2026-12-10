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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Matcher;
import net.frozenblock.subpacks.api.SubPackCondition;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.frozenblock.subpacks.api.SubPackDeclaration.Setting;
import net.frozenblock.subpacks.api.SubPackTestType;
import org.jetbrains.annotations.Nullable;

public final class Conditions {
	private static final List<String> TRUE = List.of("true");

	public static Map<String, String> active(DeclaredPack pack, Function<Setting, String> value, Environment environment) {
		final Map<String, String> active = new LinkedHashMap<>();
		final Values values = new Values(active, environment);
		for (Setting setting : pack.declaration().settings()) {
			if (test(setting.condition(), values)) active.put(setting.id(), value.apply(setting));
		}
		return active;
	}

	public static boolean satisfied(DeclaredPack pack, Setting setting, Function<Setting, String> value, Environment environment) {
		final List<String> relevant = pack.dependencies(setting);
		final Map<String, String> active = new LinkedHashMap<>();
		final Values values = new Values(active, environment);
		for (Setting other : pack.declaration().settings()) {
			if (other.id().equals(setting.id())) break;
			if (!relevant.contains(other.id())) continue;

			if (test(other.condition(), values)) active.put(other.id(), value.apply(other));
		}
		return test(setting.condition(), values);
	}

	public static List<String> mounted(SubPackDeclaration declaration, Map<String, String> active, Environment environment) {
		final List<String> folders = new ArrayList<>();
		final Values values = new Values(active, environment);
		for (SubPackDeclaration.SubpackRule rule : declaration.subpacks()) {
			folder(rule, values).ifPresent(folder -> {
				if (!folders.contains(folder)) folders.add(folder);
			});
		}
		return folders;
	}

	private static Optional<String> folder(SubPackDeclaration.SubpackRule rule, Values values) {
		for (SubPackDeclaration.Subpack option : rule.options()) {
			if (!test(option.condition(), values)) continue;

			final Optional<String> folder = resolve(option, values);
			if (folder.isPresent()) return folder;
		}
		return Optional.empty();
	}

	private static Optional<String> resolve(SubPackDeclaration.Subpack subpack, Values values) {
		final String folder = subpack.folder();
		if (folder.indexOf('%') < 0) return Optional.of(folder);

		final Matcher matcher = SubPackDeclaration.REFERENCE.matcher(folder);
		final StringBuilder resolved = new StringBuilder();
		while (matcher.find()) {
			final String value = matcher.group(3) != null
				? values.own().get(matcher.group(3))
				: values.environment().setting(matcher.group(1), matcher.group(2));
			if (value == null) return Optional.empty();

			matcher.appendReplacement(resolved, Matcher.quoteReplacement(value));
		}
		matcher.appendTail(resolved);
		return SubPackDeclaration.FOLDER.matcher(resolved).matches() ? Optional.of(resolved.toString()) : Optional.empty();
	}

	public static boolean test(SubPackCondition condition, Values values) {
		return switch (condition) {
			case SubPackCondition.SettingTest setting -> setting.operator().holds(setting.namespace().isPresent()
				? values.environment().setting(setting.namespace().get(), setting.setting())
				: values.own().get(setting.setting()), setting.values());
			case SubPackCondition.Test test -> values.environment().test(test);
			case SubPackCondition.Group group -> group(group, values);
		};
	}

	public static boolean answer(SubPackCondition.Test test, SubPackTestType type, Function<String, @Nullable String> read) {
		if (type.kind() != SubPackTestType.Kind.CONTAINS) {
			return test.operator().holds(read.apply(""), test.values().isEmpty() ? TRUE : test.values());
		}

		boolean any = false;
		for (String member : test.values()) {
			final String has = read.apply(member);
			if (has == null) return false;
			any |= Boolean.parseBoolean(has);
		}
		return test.operator().holds(any);
	}

	public static void tests(SubPackCondition condition, Consumer<SubPackCondition.Test> tests) {
		if (condition instanceof SubPackCondition.Test test) {
			tests.accept(test);
		} else if (condition instanceof SubPackCondition.Group group) {
			for (SubPackCondition member : group.conditions()) tests(member, tests);
		}
	}

	private static boolean group(SubPackCondition.Group group, Values values) {
		for (SubPackCondition condition : group.conditions()) {
			final boolean holds = test(condition, values);
			switch (group.kind()) {
				case ALL_OF -> {
					if (!holds) return false;
				}
				case ANY_OF -> {
					if (holds) return true;
				}
				case NONE_OF -> {
					if (holds) return false;
				}
			}
		}
		return group.kind() != SubPackCondition.Group.Kind.ANY_OF;
	}

	public static void references(SubPackCondition condition, Consumer<Reference> references) {
		if (condition instanceof SubPackCondition.SettingTest setting) {
			references.accept(new Reference(setting.namespace(), setting.setting()));
		} else if (condition instanceof SubPackCondition.Group group) {
			for (SubPackCondition member : group.conditions()) references(member, references);
		}
	}

	public static boolean external(SubPackCondition condition) {
		return switch (condition) {
			case SubPackCondition.SettingTest setting -> setting.namespace().isPresent();
			case SubPackCondition.Test test -> true;
			case SubPackCondition.Group group -> group.conditions().stream().anyMatch(Conditions::external);
		};
	}

	public interface Environment {
		@Nullable String setting(String namespace, String settingId);

		boolean test(SubPackCondition.Test test);
	}

	public record Values(Map<String, String> own, Environment environment) {}

	public record Reference(Optional<String> namespace, String setting) {}

	private Conditions() {}
}
