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

package net.frozenblock.subpacks.api;

import com.mojang.serialization.DataResult;
import java.util.Map;
import net.frozenblock.subpacks.api.SubPackDeclaration.Setting;

final class Validation {

	static DataResult<SubPackCondition> condition(SubPackCondition condition, Map<String, Setting> declared, String owner) {
		if (condition instanceof SubPackCondition.SettingTest test) return setting(test, declared, owner);
		if (condition instanceof SubPackCondition.Group group) {
			for (SubPackCondition member : group.conditions()) {
				final DataResult<SubPackCondition> result = condition(member, declared, owner);
				if (result.isError()) return result;
			}
		}
		return DataResult.success(condition);
	}

	private static DataResult<SubPackCondition> setting(SubPackCondition.SettingTest test, Map<String, Setting> declared, String owner) {
		if (test.namespace().isPresent()) return DataResult.success(test);

		final Setting referenced = declared.get(test.setting());
		if (referenced == null) return DataResult.error(() -> owner + " reads '" + test.setting() + "', which is not a setting declared before it");
		if (test.operator().numeric()) {
			for (String value : referenced.valueIds()) {
				if (!Double.isNaN(SubPackCondition.Operator.number(value))) return DataResult.success(test);
			}
			return DataResult.error(() -> owner + " compares '" + test.setting() + "' as a number, but its values " + referenced.valueIds()
				+ " are not numbers");
		}

		for (String value : test.values()) {
			if (!referenced.accepts(value) && !SubPackCondition.Operator.matches(value, referenced.valueIds())) {
				return DataResult.error(() -> owner + " compares '" + test.setting() + "' with '" + value
					+ "', which is not one of its values");
			}
		}
		return DataResult.success(test);
	}

	private Validation() {}
}
