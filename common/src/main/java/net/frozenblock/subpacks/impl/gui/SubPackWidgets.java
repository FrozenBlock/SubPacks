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

package net.frozenblock.subpacks.impl.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.frozenblock.subpacks.api.SubPackImpact;
import net.frozenblock.subpacks.impl.DeclaredPack;
import net.frozenblock.subpacks.impl.SubPackLookup;
import net.frozenblock.subpacks.impl.SubPackSettings;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.packs.repository.Pack;
import org.jetbrains.annotations.Nullable;

@ClientOnly
public final class SubPackWidgets {
	private static final List<Runnable> REFRESH = new ArrayList<>();

	public static boolean addPack(OptionsList list, PackSettingsModel model, String packId) {
		REFRESH.clear();
		final DeclaredPack pack = model.declared(packId);
		if (pack == null || pack.settings().isEmpty()) return false;

		addGroups(list, model, pack);
		return true;
	}

	public static boolean addSelected(OptionsList list, boolean videoSettingsOnly) {
		REFRESH.clear();
		boolean added = false;
		for (Pack selected : SubPackLookup.selectedDeclaring()) {
			final DeclaredPack pack = SubPackSettings.declared(selected.getId());
			if (pack == null || pack.settings().isEmpty() || (videoSettingsOnly && !pack.declaration().videoSettings())) continue;

			list.addHeader(selected.getTitle());
			addGroups(list, ResourceSettings.INSTANCE, pack);
			added = true;
		}
		return added;
	}

	public static void refresh() {
		for (Runnable refresh : REFRESH) refresh.run();
	}

	public static void clear() {
		REFRESH.clear();
	}

	private static void addGroups(OptionsList list, PackSettingsModel model, DeclaredPack pack) {
		final List<SubPackDeclaration.Setting> shown = model.shown(pack);
		boolean first = true;
		for (SubPackDeclaration.Group group : pack.declaration().groups()) {
			final List<AbstractWidget> widgets = widgets(model, pack, group.settings(), shown);
			if (widgets.isEmpty()) continue;

			final Optional<Component> name = model.groupName(pack.id(), group);
			if (name.isPresent()) {
				list.addHeader(name.get());
			} else if (!first) {
				list.addHeader(CommonComponents.EMPTY);
			}

			first = false;
			list.addSmall(widgets);
		}
	}

	private static List<AbstractWidget> widgets(
		PackSettingsModel model, DeclaredPack pack, List<SubPackDeclaration.Setting> settings, List<SubPackDeclaration.Setting> shown
	) {
		final List<AbstractWidget> widgets = new ArrayList<>(settings.size());
		for (SubPackDeclaration.Setting setting : settings) {
			if (!shown.contains(setting)) continue;

			final AbstractWidget widget = widget(model, pack, setting);
			widget.active = model.applies(pack, setting);
			widgets.add(widget);
		}
		return widgets;
	}

	private static AbstractWidget widget(PackSettingsModel model, DeclaredPack pack, SubPackDeclaration.Setting setting) {
		final String packId = pack.id();
		final Component name = model.name(packId, setting);
		if (setting.body() instanceof SubPackDeclaration.Slider slider) {
			final SubPackSlider widget = new SubPackSlider(model, pack, setting, slider);
			REFRESH.add(() -> {
				widget.active = model.applies(pack, setting);
				widget.sync();
			});
			return widget;
		}

		if (setting.isToggle()) {
			final CycleButton<Boolean> widget = CycleButton.onOffBuilder(Boolean.parseBoolean(model.value(pack, setting)))
				.withTooltip(value -> tooltip(model, packId, setting, String.valueOf(value)))
				.create(0, 0, 150, 20, name, (button, value) -> model.set(pack, setting, String.valueOf(value)));
			REFRESH.add(() -> {
				widget.active = model.applies(pack, setting);
				widget.setValue(Boolean.parseBoolean(model.value(pack, setting)));
			});
			return widget;
		}

		final CycleButton<String> widget = CycleButton.builder(value -> model.valueName(packId, setting, value), model.value(pack, setting))
			.withValues(setting.valueIds())
			.withTooltip(value -> tooltip(model, packId, setting, value))
			.create(0, 0, 150, 20, name, (button, value) -> model.set(pack, setting, value));
		REFRESH.add(() -> {
			widget.active = model.applies(pack, setting);
			widget.setValue(model.value(pack, setting));
		});
		return widget;
	}

	static @Nullable Tooltip tooltip(PackSettingsModel model, String packId, SubPackDeclaration.Setting setting, String value) {
		final Optional<Component> described = model.describe(packId, setting, value);
		final Optional<SubPackImpact> impact = setting.impact();
		if (described.isEmpty() && impact.isEmpty()) return null;

		final MutableComponent lines = Component.empty();
		described.ifPresent(lines::append);
		impact.ifPresent(level -> {
			if (described.isPresent()) lines.append(CommonComponents.NEW_LINE);
			lines.append(level.describe().withStyle(ChatFormatting.GRAY));
		});
		return Tooltip.create(lines);
	}

	private SubPackWidgets() {}
}
