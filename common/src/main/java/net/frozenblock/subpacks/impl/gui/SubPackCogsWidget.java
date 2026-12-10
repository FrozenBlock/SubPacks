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

import net.frozenblock.subpacks.SubPacksConstants;
import net.frozenblock.subpacks.impl.DeclaredPack;
import net.frozenblock.subpacks.mixin.ui.TransferableSelectionListAccessor;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.gui.screens.packs.TransferableSelectionList;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

@ClientOnly
public final class SubPackCogsWidget extends AbstractWidget {
	private static final Identifier SPRITE = SubPacksConstants.id("pack/settings");
	private static final Identifier SPRITE_SELECTED = SubPacksConstants.id("pack/settings_selected");
	private static final Identifier SPRITE_WARNING = SubPacksConstants.id("pack/settings_warning");
	private static final Identifier SPRITE_WARNING_SELECTED = SubPacksConstants.id("pack/settings_warning_selected");
	private static final Identifier MENU_BACKGROUND = Identifier.withDefaultNamespace("textures/gui/menu_list_background.png");
	private static final Identifier INWORLD_BACKGROUND = Identifier.withDefaultNamespace("textures/gui/inworld_menu_list_background.png");
	private static final int SPRITE_SIZE = 18;
	private static final int PADDING = 2;
	private static final int CELL_WIDTH = SPRITE_SIZE + PADDING * 2;
	private static final int BACKGROUND_TILE = 32;
	private static final int INTERIOR = 0xFF000000;
	private static final int BORDER_FOCUSED = 0xFFFFFFFF;
	private static final int BORDER = 0xFF808080;
	private final TransferableSelectionList list;
	private final PackSettingsModel model;

	public SubPackCogsWidget(TransferableSelectionList list, PackSettingsModel model) {
		super(0, 0, CELL_WIDTH, 0, Component.translatable(SubPackSettingsScreen.TITLE));
		this.list = list;
		this.model = model;
		this.follow();
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
		this.follow();

		graphics.enableScissor(this.borderLeft(), this.list.getY(), this.getRight(), this.list.getBottom());
		for (TransferableSelectionList.Entry entry : this.list.children()) {
			if (this.declaring(entry)) this.extractCell(graphics, entry, graphics.mouseX(), graphics.mouseY());
		}
		graphics.disableScissor();
	}

	private void extractCell(GuiGraphicsExtractor graphics, TransferableSelectionList.Entry entry, int mouseX, int mouseY) {
		final int left = this.getX();
		final int right = left + CELL_WIDTH;
		final int top = entry.getY();
		final int bottom = top + entry.getHeight();

		final boolean beside = !this.insideRows();
		final int backgroundLeft = Math.max(left, this.list.getRight());
		if (beside && backgroundLeft < right) {
			graphics.blit(
				GuiPipeline.TEXTURED,
				Minecraft.getInstance().level == null ? MENU_BACKGROUND : INWORLD_BACKGROUND,
				backgroundLeft, top,
				this.list.getRight() + (backgroundLeft - this.list.getX()),
				this.list.getBottom() + (int) this.list.scrollAmount() + (top - this.list.getY()),
				right - backgroundLeft, bottom - top,
				BACKGROUND_TILE, BACKGROUND_TILE
			);
		}

		if (beside && this.list.getSelected() == entry) {
			final int borderLeft = this.borderLeft();
			graphics.fill(borderLeft, top, right, bottom, this.list.isFocused() ? BORDER_FOCUSED : BORDER);
			graphics.fill(borderLeft, top + 1, right - 1, bottom - 1, INTERIOR);
		}

		final boolean over = mouseX >= left && mouseX < right && mouseY >= top && mouseY < bottom;
		final boolean broken = this.model.failure(((TransferableSelectionList.PackEntry) entry).getPackId()) != null;
		graphics.blitSprite(
			GuiPipeline.TEXTURED,
			broken ? (over ? SPRITE_WARNING_SELECTED : SPRITE_WARNING) : (over ? SPRITE_SELECTED : SPRITE),
			left + PADDING, top + (bottom - top - SPRITE_SIZE) / 2,
			SPRITE_SIZE, SPRITE_SIZE
		);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		final String packId = this.packAt(event.y());
		if (packId == null) return;

		final Minecraft minecraft = Minecraft.getInstance();
		minecraft.gui.setScreen(new SubPackSettingsScreen(minecraft.gui.screen(), this.model, packId));
	}

	@Override
	public boolean isMouseOver(double mouseX, double mouseY) {
		return this.active && this.visible
			&& mouseX >= this.getX() && mouseX < this.getRight()
			&& this.packAt(mouseY) != null;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		return this.list.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public @Nullable ComponentPath nextFocusPath(FocusNavigationEvent event) {
		return null;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {}

	private void follow() {
		final int rowRight = this.list.getRowLeft() + this.list.getRowWidth();
		final boolean scrolls = this.list.maxScrollAmount() > 0;
		// Where vanilla puts the scroll bar, should the accessor not have applied.
		final int scrollBarX = this.list instanceof TransferableSelectionListAccessor accessor
			? accessor.subpacks$scrollBarX()
			: this.list.getRight() - this.list.scrollbarWidth();
		final int beside = scrolls ? Math.max(rowRight, scrollBarX + this.list.scrollbarWidth()) : rowRight;
		final int screenWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
		// On a narrow screen the cogs move into the rows.
		this.setX(beside + CELL_WIDTH <= screenWidth ? beside : Math.min(screenWidth, scrolls ? scrollBarX : rowRight) - CELL_WIDTH);
		this.setY(this.list.getY());
		this.setHeight(this.list.getHeight());
	}

	private boolean insideRows() {
		return this.getX() < this.list.getRowLeft() + this.list.getRowWidth();
	}

	private int borderLeft() {
		final int rowRight = this.list.getRowLeft() + this.list.getRowWidth();
		return this.getX() > rowRight ? this.getX() : this.getX() - 1;
	}

	private @Nullable String packAt(double mouseY) {
		if (mouseY < this.list.getY() || mouseY >= this.list.getBottom()) return null;

		for (TransferableSelectionList.Entry entry : this.list.children()) {
			if (this.declaring(entry) && mouseY >= entry.getY() && mouseY < entry.getY() + entry.getHeight()) {
				return ((TransferableSelectionList.PackEntry) entry).getPackId();
			}
		}
		return null;
	}

	private boolean declaring(TransferableSelectionList.Entry entry) {
		if (!(entry instanceof TransferableSelectionList.PackEntry pack)) return false;

		final DeclaredPack declared = this.model.declared(pack.getPackId());
		return declared != null && !declared.settings().isEmpty() || this.model.failure(pack.getPackId()) != null;
	}
}
