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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

final class ReloadPacingTest {

	@Test
	void theFirstReloadNeedNotWait() {
		assertTrue(new ReloadPacing().ready(0L));
	}

	@Test
	void aReloadWaitsUntilTheGapAfterTheLast() {
		final ReloadPacing pacing = new ReloadPacing();
		pacing.reloaded(10_000L);
		assertFalse(pacing.ready(10_000L + ReloadPacing.MIN_GAP - 1L));
		assertTrue(pacing.ready(10_000L + ReloadPacing.MIN_GAP));
	}

	@Test
	void aValueThatKeepsChangingIsReportedOnce() {
		final ReloadPacing pacing = new ReloadPacing();
		assertFalse(pacing.tooOften("weather", 0L));
		assertFalse(pacing.tooOften("weather", 1_000L));
		assertFalse(pacing.tooOften("weather", 2_000L));
		assertTrue(pacing.tooOften("weather", 3_000L));
		assertFalse(pacing.tooOften("weather", 4_000L), "said once already");
		assertFalse(pacing.tooOften("season", 4_000L), "another value counts on its own");
	}

	@Test
	void changesMoreThanAMinuteApartAreNotTooOften() {
		final ReloadPacing pacing = new ReloadPacing();
		for (int change = 0; change < 10; change++) assertFalse(pacing.tooOften("season", change * 61_000L));
	}
}
