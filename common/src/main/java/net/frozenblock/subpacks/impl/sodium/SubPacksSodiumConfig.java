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

package net.frozenblock.subpacks.impl.sodium;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPoint;
import net.caffeinemc.mods.sodium.api.config.ConfigState;
import net.caffeinemc.mods.sodium.api.config.option.OptionImpact;
import net.caffeinemc.mods.sodium.api.config.structure.ConfigBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.OptionBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.OptionGroupBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.OptionPageBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.StatefulOptionBuilder;
import net.caffeinemc.mods.sodium.client.config.ConfigManager;
import net.frozenblock.subpacks.api.SubPackCondition;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.frozenblock.subpacks.impl.Conditions;
import net.frozenblock.subpacks.impl.DeclaredPack;
import net.frozenblock.subpacks.impl.SubPackLabels;
import net.frozenblock.subpacks.impl.SubPackLookup;
import net.frozenblock.subpacks.impl.SubPackSettings;
import net.frozenblock.subpacks.impl.SubPackState;
import net.frozenblock.subpacks.impl.SubPackStore;
import net.frozenblock.subpacks.impl.SubPackTracking;
import net.frozenblock.subpacks.impl.SubPacksConfig;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.Pack;
import org.jetbrains.annotations.Nullable;

@ClientOnly
public final class SubPacksSodiumConfig implements ConfigEntryPoint {
	private static final String VERSION = "options.subpacks.sodium.version";
	private static final String TOOLTIP = "options.subpacks.sodium.tooltip";
	private static final String PAGE = "options.subpacks.sodium.page";
	private static @Nullable String registered;

	@Override
	public void registerConfigLate(ConfigBuilder builder) {
		if (!SubPacksConfig.sodiumPages()) return;

		registered = signature();

		final List<Pack> packs = shownPacks();
		final Map<String, List<SubPackDeclaration.Setting>> shownByPack = new HashMap<>();
		for (Pack pack : packs) {
			final DeclaredPack declared = SubPackSettings.declared(pack.getId());
			final List<SubPackDeclaration.Setting> shown = declared == null ? List.of() : SubPackState.shown(declared);
			if (!shown.isEmpty()) shownByPack.put(pack.getId(), shown);
		}
		final Set<String> siblings = shownByPack.keySet();

		for (Pack pack : packs) {
			final String packId = pack.getId();
			final List<SubPackDeclaration.Setting> shown = shownByPack.get(packId);
			final DeclaredPack declared = SubPackSettings.declared(packId);
			if (shown == null || declared == null) continue;

			final String slug = SubPackLabels.slug(packId);
			final OptionPageBuilder page = builder.createOptionPage().setName(Component.translatable(PAGE));
			for (SubPackDeclaration.Group group : declared.declaration().groups()) {
				final OptionGroupBuilder options = builder.createOptionGroup();
				boolean any = false;
				for (SubPackDeclaration.Setting setting : group.settings()) {
					if (!shown.contains(setting)) continue;

					options.addOption(option(builder, declared, slug, setting, pack.getTitle(), siblings));
					any = true;
				}
				if (!any) continue;

				SubPackLabels.groupName(packId, group).ifPresent(options::setName);
				page.addOptionGroup(options);
			}

			final String name = pack.getTitle().getString();
			builder.registerModOptions(slug, name.isBlank() ? packId : name, Component.translatable(VERSION).getString())
				.setNonTintedIcon(SubPackLabels.icon(pack))
				.addPage(page);
		}
	}

	public static void packsChanged() {
		if (!SubPacksConfig.sodiumPages() || signature().equals(registered)) return;

		ConfigManager.registerConfigsLate();
	}

	private static List<Pack> shownPacks() {
		final List<Pack> packs = new ArrayList<>();
		for (Pack pack : SubPackLookup.selectedDeclaring()) {
			final SubPackDeclaration declaration = SubPackSettings.declaration(pack.getId());
			if (declaration != null && declaration.videoSettings()) packs.add(pack);
		}
		return packs;
	}

	private static String signature() {
		final StringBuilder builder = new StringBuilder();
		for (Pack pack : shownPacks()) {
			builder.append(pack.getId()).append('\n');
			for (SubPackDeclaration.Setting setting : shown(pack.getId())) builder.append('\t').append(setting.id()).append('\n');
		}
		return builder.toString();
	}

	private static List<SubPackDeclaration.Setting> shown(String packId) {
		final DeclaredPack pack = SubPackSettings.declared(packId);
		return pack == null ? List.of() : SubPackState.shown(pack);
	}

	private static OptionBuilder option(
		ConfigBuilder builder, DeclaredPack pack, String slug, SubPackDeclaration.Setting setting, Component packTitle, Set<String> siblings
	) {
		final String packId = pack.id();
		final Identifier id = Identifier.fromNamespaceAndPath(slug, setting.id());
		final List<String> values = setting.valueIds();
		final boolean hide = pack.external(setting);
		final OptionBuilder option;

		if (setting.body() instanceof SubPackDeclaration.Slider slider) {
			option = impact(
				builder.createIntegerOption(id)
					.setName(SubPackLabels.name(packId, setting))
					.setRange(0, slider.steps() - 1, 1)
					.setValueFormatter(step -> SubPackLabels.valueName(packId, setting, values.get(step)))
					.setDefaultValue(slider.step(setting.defaultValue()))
					.setBinding(
						step -> SubPackState.set(pack, setting, values.get(step)),
						() -> slider.step(SubPackStore.value(pack, setting))
					)
					.setStorageHandler(SubPacksSodiumConfig::saved)
					.setTooltip(step -> tooltip(packId, setting, values.get(step), packTitle))
					.setControlHiddenWhenDisabled(hide),
				setting
			);
		} else if (setting.isToggle()) {
			option = impact(
				builder.createBooleanOption(id)
					.setName(SubPackLabels.name(packId, setting))
					.setDefaultValue(Boolean.parseBoolean(setting.defaultValue()))
					.setBinding(
						value -> SubPackState.set(pack, setting, String.valueOf(value)),
						() -> Boolean.parseBoolean(SubPackStore.value(pack, setting))
					)
					.setStorageHandler(SubPacksSodiumConfig::saved)
					.setTooltip(value -> tooltip(packId, setting, String.valueOf(value), packTitle))
					.setControlHiddenWhenDisabled(hide),
				setting
			);
		} else {
			option = impact(
				builder.createEnumOption(id, SubPackChoice.class)
					.setName(SubPackLabels.name(packId, setting))
					.setAllowedValues(SubPackChoice.first(values.size()))
					.setElementNameProvider(slot -> SubPackLabels.valueName(packId, setting, values.get(slot.ordinal())))
					.setDefaultValue(SubPackChoice.of(values.indexOf(setting.defaultValue())))
					.setBinding(
						slot -> SubPackState.set(pack, setting, values.get(slot.ordinal())),
						() -> SubPackChoice.of(values.indexOf(SubPackStore.value(pack, setting)))
					)
					.setStorageHandler(SubPacksSodiumConfig::saved)
					.setTooltip(slot -> tooltip(packId, setting, values.get(slot.ordinal()), packTitle))
					.setControlHiddenWhenDisabled(hide),
				setting
			);
		}

		if (setting.condition().equals(SubPackCondition.ALWAYS)) return option;

		final List<Identifier> watched = new ArrayList<>();
		for (String dependency : pack.dependencies(setting)) {
			if (!visible(packId, dependency)) continue;

			watched.add(Identifier.fromNamespaceAndPath(slug, dependency));
		}
		for (Conditions.Reference reference : pack.foreign(setting)) {
			final Pack other = SubPackLookup.packFor(reference.namespace().orElseThrow(), reference.setting());
			if (other == null || !siblings.contains(other.getId()) || !visible(other.getId(), reference.setting())) continue;

			watched.add(Identifier.fromNamespaceAndPath(SubPackLabels.slug(other.getId()), reference.setting()));
		}
		return option.setEnabledProvider(
			state -> Conditions.satisfied(pack, setting, other -> read(state, slug, other), environment(state, siblings)),
			watched.toArray(Identifier[]::new)
		);
	}

	private static boolean visible(String packId, String settingId) {
		for (SubPackDeclaration.Setting setting : shown(packId)) {
			if (setting.id().equals(settingId)) return true;
		}
		return false;
	}

	// While the page is open, a setting reads its siblings' staged values rather than the saved ones.
	private static Conditions.Environment environment(ConfigState state, Set<String> siblings) {
		return new Conditions.Environment() {
			@Override
			public @Nullable String setting(String namespace, String settingId) {
				final Pack pack = SubPackLookup.packFor(namespace, settingId);
				final String staged = pack == null ? null : staged(pack.getId(), settingId);
				return staged != null ? staged : SubPackTracking.ENVIRONMENT.setting(namespace, settingId);
			}

			@Override
			public boolean test(SubPackCondition.Test test) {
				return SubPackTracking.ENVIRONMENT.test(test);
			}

			private @Nullable String staged(String packId, String settingId) {
				if (!siblings.contains(packId) || !visible(packId, settingId)) return null;

				final DeclaredPack other = SubPackSettings.declared(packId);
				final SubPackDeclaration.Setting setting = other == null ? null : other.setting(settingId);
				return setting == null ? null : SubPacksSodiumConfig.read(state, SubPackLabels.slug(packId), setting);
			}
		};
	}

	private static <V> StatefulOptionBuilder<V> impact(StatefulOptionBuilder<V> option, SubPackDeclaration.Setting setting) {
		return setting.impact()
			.map(impact -> option.setImpact(OptionImpact.valueOf(impact.name())))
			.orElse(option);
	}

	private static Component tooltip(String packId, SubPackDeclaration.Setting setting, String value, Component packTitle) {
		return SubPackLabels.describe(packId, setting, value).orElseGet(() -> Component.translatable(TOOLTIP, packTitle));
	}

	private static String read(ConfigState state, String slug, SubPackDeclaration.Setting setting) {
		final Identifier id = Identifier.fromNamespaceAndPath(slug, setting.id());
		if (setting.body() instanceof SubPackDeclaration.Slider slider) return slider.value(state.readIntOption(id));
		if (setting.isToggle()) return String.valueOf(state.readBooleanOption(id));

		return setting.valueIds().get(state.readEnumOption(id, SubPackChoice.class).ordinal());
	}

	private static void saved() {}
}
