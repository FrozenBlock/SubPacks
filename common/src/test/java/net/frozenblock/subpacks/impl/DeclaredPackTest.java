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

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.frozenblock.subpacks.api.SubPackDeclaration.Setting;
import net.frozenblock.subpacks.impl.Conditions.Reference;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

final class DeclaredPackTest {
	private static final DeclaredPack LEAFY = DeclaredPack.of("file/Leafy.zip", parse("""
		{
		  "min_format": 1, "max_format": 1,
		  "settings": [
		    { "setting": "fancy", "type": "button" },
		    { "setting": "dense", "type": "button", "condition": [{ "type": "setting", "target": "fancy" }] },
		    { "setting": "wild", "type": "button", "condition": [
		      { "type": "setting", "target": "dense" },
		      { "type": "setting", "target": "wilderwild:falling_leaves" }
		    ] },
		    { "setting": "modded", "type": "button", "condition": { "type": "mod", "target": "conformance" } },
		    { "setting": "late", "type": "button", "condition": { "any_of": [{ "type": "setting", "target": "wild" }] } },
		    { "setting": "level", "type": "slider", "steps": 5, "range": { "min": 1, "max": 5 }, "default": 3 }
		  ]
		}"""), null);

	@Test
	void aSettingDependsOnWhatItsConditionReadsAndWhatThoseRead() {
		assertEquals(List.of(), LEAFY.dependencies(setting("fancy")));
		assertEquals(List.of("fancy"), LEAFY.dependencies(setting("dense")));
		assertEquals(List.of("dense", "fancy"), LEAFY.dependencies(setting("wild")));
		assertEquals(List.of("wild", "dense", "fancy"), LEAFY.dependencies(setting("late")));
	}

	@Test
	void aSettingIsExternalWhenItOrWhatItDependsOnReadsOutsideThePack() {
		assertFalse(LEAFY.external(setting("fancy")));
		assertFalse(LEAFY.external(setting("dense")));
		assertTrue(LEAFY.external(setting("wild")), "reads another mod's setting");
		assertTrue(LEAFY.external(setting("modded")), "tests a mod");
		assertTrue(LEAFY.external(setting("late")), "depends on a setting that reads another mod's");
	}

	@Test
	void foreignSettingsAreCollectedThroughDependencies() {
		final List<Reference> fallingLeaves = List.of(new Reference(Optional.of("wilderwild"), "falling_leaves"));
		assertEquals(List.of(), LEAFY.foreign(setting("dense")));
		assertEquals(fallingLeaves, LEAFY.foreign(setting("wild")));
		assertEquals(fallingLeaves, LEAFY.foreign(setting("late")));
	}

	@Test
	void aModMayWriteASlidersNumberAnyWayThoughSavedValuesAreExact() {
		final Setting level = setting("level");
		assertFalse(level.accepts("3.0"), "saved values are read only as the slider writes them");
		assertEquals("3", SubPackState.written(level, "3.0"));
		assertEquals("3", SubPackState.written(level, "03"));
		assertFalse(level.accepts(SubPackState.written(level, "3.5")), "between steps");
		assertEquals("3.0", SubPackState.written(setting("fancy"), "3.0"), "only sliders take numbers");
	}

	@Test
	void changingASettingIsSeenAtOnce() {
		final DeclaredPack pack = DeclaredPack.of("state", parse("""
			{
			  "min_format": 1, "max_format": 1,
			  "settings": [
			    { "setting": "fancy", "type": "button" },
			    { "setting": "dense", "type": "button", "condition": [{ "type": "setting", "target": "fancy" }] }
			  ]
			}"""), null);
		final Setting fancy = pack.setting("fancy");

		assertEquals(Map.of("fancy", "true", "dense", "true"), SubPackState.active(pack));
		assertTrue(SubPackState.stage(pack, fancy, "false"));
		assertEquals(Map.of("fancy", "false"), SubPackState.active(pack), "dense no longer applies");
		assertFalse(SubPackState.stage(pack, fancy, "false"), "it already has that value");
	}

	private static Setting setting(String id) {
		final Setting setting = LEAFY.setting(id);
		if (setting == null) throw new AssertionError("no setting " + id);
		return setting;
	}

	private static SubPackDeclaration parse(String json) {
		return SubPackDeclaration.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json))
			.getOrThrow(message -> new AssertionError("refused: " + message));
	}
}
