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

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import org.jetbrains.annotations.Nullable;

public final class PackNames {
	private static final Map<String, Pattern> PATTERNS = new ConcurrentHashMap<>();

	public static boolean matches(Pattern pattern, String packId, @Nullable SubPackDeclaration declaration) {
		if (matchesId(pattern, packId)) return true;
		return declaration != null && declaration.id().filter(own -> pattern.matcher(own).matches()).isPresent();
	}

	static boolean matchesId(Pattern pattern, String id) {
		if (pattern.matcher(id).matches()) return true;
		if (id.startsWith("file/") && pattern.matcher(id.substring(5)).matches()) return true;
		return id.startsWith("mod/") && pattern.matcher(id.substring(4)).matches();
	}

	public static Pattern pattern(String target) {
		return PATTERNS.computeIfAbsent(target, text -> {
			final StringBuilder regex = new StringBuilder();
			final StringBuilder literal = new StringBuilder();
			for (char character : text.toCharArray()) {
				if (character != '*' && character != '?') {
					literal.append(character);
					continue;
				}
				if (!literal.isEmpty()) regex.append(Pattern.quote(literal.toString()));
				literal.setLength(0);
				regex.append(character == '*' ? ".*" : ".");
			}
			if (!literal.isEmpty()) regex.append(Pattern.quote(literal.toString()));
			return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
		});
	}

	// A mod's built-in pack takes the mod's namespace.
	public static @Nullable String namespace(String packId, SubPackDeclaration declaration) {
		if (declaration.id().isPresent()) return declaration.id().get();

		final String id = packId.startsWith("mod/") ? packId.substring(4) : packId;
		if (id.indexOf('/') >= 0) return null;

		final int colon = id.indexOf(':');
		return colon < 0 ? id : id.substring(0, colon);
	}

	public static boolean names(String namespace, String packId, SubPackDeclaration declaration) {
		return namespace.indexOf('/') >= 0 ? matches(pattern(namespace), packId, declaration) : namespace.equals(namespace(packId, declaration));
	}

	private PackNames() {}
}
