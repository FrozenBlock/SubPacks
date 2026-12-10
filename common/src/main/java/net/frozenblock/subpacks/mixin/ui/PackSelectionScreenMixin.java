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

package net.frozenblock.subpacks.mixin.ui;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.nio.file.Path;
import java.util.List;
import net.frozenblock.subpacks.impl.SubPacksConfig;
import net.frozenblock.subpacks.impl.data.DataContext;
import net.frozenblock.subpacks.impl.gui.DataPacksScreen;
import net.frozenblock.subpacks.impl.gui.PackSettingsModel;
import net.frozenblock.subpacks.impl.gui.ResourceSettings;
import net.frozenblock.subpacks.impl.gui.StagingSettings;
import net.frozenblock.subpacks.impl.gui.SubPackCogsWidget;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.packs.TransferableSelectionList;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@ClientOnly
@Mixin(PackSelectionScreen.class)
public abstract class PackSelectionScreenMixin extends Screen {

	@Shadow
	private TransferableSelectionList availablePackList;
	@Shadow
	private TransferableSelectionList selectedPackList;
	@Shadow
	@Final
	private Path packDir;

	private PackSelectionScreenMixin(Component title) {
		super(title);
	}

	@WrapOperation(
		method = "init",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/layouts/HeaderAndFooterLayout;addToFooter(Lnet/minecraft/client/gui/layouts/LayoutElement;)Lnet/minecraft/client/gui/layouts/LayoutElement;"
		)
	)
	private LayoutElement subpacks$dataPacksFooter(HeaderAndFooterLayout layout, LayoutElement buttons, Operation<LayoutElement> original) {
		if (!((Object) this instanceof DataPacksScreen screen)) return original.call(layout, buttons);

		original.call(layout, screen.footer(layout, buttons));
		return buttons;
	}

	@Inject(method = "populateLists", at = @At("TAIL"))
	private void subpacks$dataPacksChanged(CallbackInfo info) {
		if ((Object) this instanceof DataPacksScreen screen) screen.listsChanged();
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void subpacks$addSettingsCogs(CallbackInfo info) {
		if (!SubPacksConfig.cogs()) return;

		final PackSettingsModel model = this.subpacks$model();
		if (model == null) return;

		this.subpacks$addCogs(this.availablePackList, model);
		this.subpacks$addCogs(this.selectedPackList, model);
	}

	// Before the list, so cogs over its rows get the click.
	@Unique
	@SuppressWarnings("unchecked")
	private void subpacks$addCogs(TransferableSelectionList list, PackSettingsModel model) {
		final SubPackCogsWidget cogs = this.addRenderableWidget(new SubPackCogsWidget(list, model));
		final List<GuiEventListener> children = (List<GuiEventListener>) this.children();
		final int index = children.indexOf(list);
		if (index >= 0 && children.remove(cogs)) children.add(index, cogs);
	}

	// The same screen lists resource and data packs, whose ids can clash.
	@Unique
	private @Nullable PackSettingsModel subpacks$model() {
		if ((Object) this instanceof DataPacksScreen screen) return screen.model();
		if (this.packDir.equals(Minecraft.getInstance().getResourcePackDirectory())) return ResourceSettings.INSTANCE;

		final DataContext staging = DataContext.staging(this.packDir);
		return staging == null ? null : new StagingSettings(staging);
	}
}
