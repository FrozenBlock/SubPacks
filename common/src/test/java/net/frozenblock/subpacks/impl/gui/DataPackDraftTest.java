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

import java.util.List;
import java.util.Map;
import net.frozenblock.subpacks.api.SubPackCondition;
import net.frozenblock.subpacks.impl.DeclaredPack;
import net.frozenblock.subpacks.impl.data.DataPackPayloads;
import net.frozenblock.subpacks.impl.data.DataPackStorage;
import net.minecraft.resources.Identifier;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

final class DataPackDraftTest {
	private static final String PACK = "file/leafy";
	private static final String SECTION = """
		{"min_format": 1, "max_format": 1, "id": "leafy",
		 "settings": [
		   {"setting": "mode", "type": "button", "values": {"easy": {}, "fancy": {}}, "default": "fancy"},
		   {"setting": "extra", "type": "button", "condition": [{"type": "setting", "target": "mode", "value": "fancy"}]},
		   {"setting": "with_mod", "type": "button", "condition": {"type": "mod", "target": "othermod"}},
		   {"setting": "with_other", "type": "button", "condition": {"type": "setting", "target": "other:shade"}}
		 ]}
		""";

	@Test
	void changesAreWhatDiffersFromWhatTheServerSent() {
		final DataPackDraft draft = draft(Map.of(), Map.of());
		final DeclaredPack pack = draft.declared(PACK);
		assertNotNull(pack);
		assertTrue(draft.changes().isEmpty());

		draft.set(pack, pack.setting("extra"), "false");
		assertEquals(Map.of(PACK, Map.of("extra", "false")), draft.changes());

		draft.set(pack, pack.setting("mode"), "easy");
		assertEquals(Map.of(PACK, Map.of("mode", "easy")), draft.changes(), "a setting that stops applying goes back to its default");

		draft.set(pack, pack.setting("mode"), "fancy");
		assertTrue(draft.changes().isEmpty(), "changing a value back is no change");
	}

	@Test
	void testsAndOtherPacksAreAnsweredByTheServer() {
		final DataPackDraft answered = draft(Map.of(test("mod", "othermod"), true), Map.of("other:shade", "true"));
		final DeclaredPack pack = answered.declared(PACK);
		assertTrue(answered.applies(pack, pack.setting("with_mod")));
		assertTrue(answered.applies(pack, pack.setting("with_other")));

		final DataPackDraft unanswered = draft(Map.of(), Map.of());
		final DeclaredPack same = unanswered.declared(PACK);
		assertFalse(unanswered.applies(same, same.setting("with_mod")), "a test the server did not answer fails");
		assertFalse(unanswered.shown(same).contains(same.setting("with_mod")), "and waits hidden, as on the resource side");
	}

	@Test
	void aBrokenSectionIsShownAsBroken() {
		final DataPackPayloads.Module broken = new DataPackPayloads.Module("file/broken", "", "{}", Map.of(), Map.of(), Map.of(), Map.of(), "bad key");
		final DataPackDraft draft = new DataPackDraft(new DataPackPayloads.State(1, List.of(), List.of(), List.of(broken)));
		assertEquals("bad key", draft.failure("file/broken"));
	}

	@Test
	void storageIsNamedAfterThePack() {
		final DataPackDraft draft = draft(Map.of(), Map.of());
		assertEquals(Identifier.fromNamespaceAndPath("subpacks", "leafy"), DataPackStorage.id(PACK, draft.declared(PACK).declaration()));

		final DataPackPayloads.Module unnamed = new DataPackPayloads.Module(
			"file/My Pack.zip", "",
			"{\"min_format\": 1, \"max_format\": 1, \"settings\": [{\"setting\": \"a\", \"type\": \"button\"}]}",
			Map.of(), Map.of(), Map.of(), Map.of(), ""
		);
		final DataPackDraft plain = new DataPackDraft(new DataPackPayloads.State(1, List.of(), List.of(), List.of(unnamed)));
		assertEquals(
			Identifier.fromNamespaceAndPath("subpacks", "file/my_pack.zip"),
			DataPackStorage.id("file/My Pack.zip", plain.declared("file/My Pack.zip").declaration())
		);
	}

	private static DataPackDraft draft(Map<String, Boolean> tests, Map<String, String> settings) {
		final DataPackPayloads.Module module = new DataPackPayloads.Module(PACK, "leafy", SECTION, Map.of(), Map.of(), settings, tests, "");
		return new DataPackDraft(new DataPackPayloads.State(1, List.of(), List.of(), List.of(module)));
	}

	private static String test(String type, String target) {
		return DataPackPayloads.key(
			new SubPackCondition.Test(Identifier.fromNamespaceAndPath("subpacks", type), target, SubPackCondition.Operator.EQUALS, List.of())
		);
	}
}
