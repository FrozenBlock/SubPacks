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

package net.frozenblock.subpacks;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.frozenblock.subpacks.api.SubPackCondition;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.frozenblock.subpacks.api.SubPackTestType;
import net.frozenblock.subpacks.impl.Conditions;
import net.frozenblock.subpacks.impl.DeclaredPack;
import net.frozenblock.subpacks.impl.SubPackTests;
import net.frozenblock.subpacks.platform.platform.SubPacksPlatformImpl;
import net.minecraft.resources.Identifier;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

final class PackConformanceTest {
	static {
		SubPackTests.register(SubPackTests.Side.RESOURCE, type("state"), SubPackTestType.state(target -> null));
		SubPackTests.register(SubPackTests.Side.RESOURCE, type("value"), SubPackTestType.value(target -> null));
		SubPackTests.register(SubPackTests.Side.RESOURCE, type("contains"), SubPackTestType.contains((target, entry) -> null));
	}

	@TestFactory
	Stream<DynamicNode> packs() throws IOException, URISyntaxException {
		final List<Path> files;
		try (Stream<Path> listed = Files.list(Path.of(PackConformanceTest.class.getResource("/packs").toURI()))) {
			files = listed.filter(path -> path.toString().endsWith(".json")).sorted().toList();
		}

		final List<DynamicNode> nodes = new ArrayList<>();
		for (Path file : files) {
			final List<DynamicNode> cases = new ArrayList<>();
			for (JsonElement element : JsonParser.parseString(Files.readString(file)).getAsJsonArray()) {
				final JsonObject fixture = element.getAsJsonObject();
				cases.add(DynamicTest.dynamicTest(fixture.get("name").getAsString(), () -> run(fixture)));
			}
			nodes.add(DynamicContainer.dynamicContainer(file.getFileName().toString(), cases.stream()));
		}
		return nodes.stream();
	}

	private static void run(JsonObject fixture) {
		final DataResult<SubPackDeclaration> parsed = SubPackDeclaration.CODEC.parse(JsonOps.INSTANCE, fixture.get("section"));
		if (fixture.has("error")) {
			final String expected = fixture.get("error").getAsString();
			assertTrue(parsed.isError(), "accepted, though it should be refused for: " + expected);
			final String message = parsed.error().orElseThrow().message();
			assertTrue(message.contains(expected), "refused for \"" + message + "\", which should mention \"" + expected + "\"");
			return;
		}

		final SubPackDeclaration declaration = parsed.getOrThrow(message -> new AssertionError("refused: " + message));

		final JsonArray cases = fixture.has("cases") ? fixture.getAsJsonArray("cases") : new JsonArray();
		for (JsonElement element : cases) {
			final JsonObject scenario = element.getAsJsonObject();
			final Map<String, String> stored = strings(scenario, "settings");
			final Conditions.Environment environment = environment(strings(scenario, "answers"));
			final DeclaredPack pack = DeclaredPack.of("conformance", declaration, null);
			final Map<String, String> active = Conditions.active(pack, setting -> setting.valueOr(stored.get(setting.id())), environment);

			final String given = "given " + scenario;
			if (scenario.has("active")) assertEquals(strings(scenario, "active"), active, "settings that apply, " + given);
			if (scenario.has("mounted")) {
				final List<String> mounted = new ArrayList<>();
				for (JsonElement folder : scenario.getAsJsonArray("mounted")) mounted.add(folder.getAsString());
				assertEquals(mounted, Conditions.mounted(declaration, active, environment), "subpacks mounted, " + given);
			}
		}
	}

	// Answer keys: "mod sodium", "registry minecraft:block minecraft:stone", "setting ns:key".
	private static Conditions.Environment environment(Map<String, String> answers) {
		return new Conditions.Environment() {
			@Override
			public String setting(String namespace, String settingId) {
				return answers.get("setting " + namespace + ":" + settingId);
			}

			@Override
			public boolean test(SubPackCondition.Test test) {
				final SubPackTestType type = SubPackTests.usable(SubPackTests.Side.RESOURCE, test);
				if (type == null) return false;

				final Identifier id = test.type();
				final String name = id.getNamespace().equals(SubPacksConstants.MOD_ID) ? id.getPath() : id.toString();
				final String key = name + " " + test.target();
				return Conditions.answer(test, type, member -> answers.get(member.isEmpty() ? key : key + " " + member));
			}
		};
	}

	private static Map<String, String> strings(JsonObject object, String key) {
		final Map<String, String> strings = new LinkedHashMap<>();
		if (!object.has(key)) return strings;

		for (Map.Entry<String, JsonElement> entry : object.getAsJsonObject(key).entrySet()) {
			if (!entry.getValue().isJsonNull()) strings.put(entry.getKey(), entry.getValue().getAsString());
		}
		return strings;
	}

	private static Identifier type(String path) {
		return Identifier.fromNamespaceAndPath(SubPacksPlatformImpl.NAMESPACE, path);
	}
}
