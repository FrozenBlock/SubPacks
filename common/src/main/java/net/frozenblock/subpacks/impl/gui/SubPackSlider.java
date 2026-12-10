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

import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.frozenblock.subpacks.impl.DeclaredPack;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;

@ClientOnly
public final class SubPackSlider extends AbstractSliderButton {
	private final PackSettingsModel model;
	private final DeclaredPack pack;
	private final SubPackDeclaration.Setting setting;
	private final SubPackDeclaration.Slider slider;
	private boolean staged;

	SubPackSlider(PackSettingsModel model, DeclaredPack pack, SubPackDeclaration.Setting setting, SubPackDeclaration.Slider slider) {
		super(0, 0, 150, 20, CommonComponents.EMPTY, 0D);
		this.model = model;
		this.pack = pack;
		this.setting = setting;
		this.slider = slider;
		this.value = this.fraction(slider.step(model.value(pack, setting)));
		this.updateMessage();
	}

	@Override
	protected void updateMessage() {
		final String value = this.current();
		this.setMessage(CommonComponents.optionNameValue(
			this.model.name(this.pack.id(), this.setting),
			this.model.valueName(this.pack.id(), this.setting, value)
		));
		this.setTooltip(SubPackWidgets.tooltip(this.model, this.pack.id(), this.setting, value));
	}

	// Dragging only stages the value; it is saved and acted on once the slider is let go.
	@Override
	protected void applyValue() {
		this.staged |= this.model.stage(this.pack, this.setting, this.current());
	}

	@Override
	public void onRelease(MouseButtonEvent event) {
		super.onRelease(event);
		this.commit();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!super.keyPressed(event)) return false;

		this.commit();
		return true;
	}

	private void commit() {
		if (!this.staged) return;

		this.staged = false;
		this.model.commit(this.pack);
	}

	void sync() {
		this.value = this.fraction(this.slider.step(this.model.value(this.pack, this.setting)));
		this.updateMessage();
	}

	private String current() {
		return this.slider.value(Math.round((float) this.value * (this.slider.steps() - 1)));
	}

	private double fraction(int step) {
		return (double) step / (this.slider.steps() - 1);
	}
}
