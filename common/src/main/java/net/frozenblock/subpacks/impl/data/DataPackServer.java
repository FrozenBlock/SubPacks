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

package net.frozenblock.subpacks.impl.data;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.frozenblock.subpacks.impl.DeclaredPack;
import net.frozenblock.subpacks.impl.PackNames;
import net.frozenblock.subpacks.impl.SubPacksPlatform;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.util.Util;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.WorldDataConfiguration;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

public final class DataPackServer {
	private static final Logger LOGGER = LogUtils.getLogger();
	// On Fabric every mod's data follows the vanilla pack.
	private static final String VANILLA = "vanilla";

	public static boolean allowed(ServerPlayer player) {
		return player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	public static void request(ServerPlayer player) {
		final DataContext context = context(player, "asked for");
		if (context == null) return;

		// Looks for packs added since, as /reload does, so the screen offers them.
		context.repository().reload();
		SubPacksPlatform.INSTANCE.send(player, state(player.level().getServer(), context, player.clientInformation().language()));
	}

	public static void apply(ServerPlayer player, DataPackPayloads.Apply apply) {
		final DataContext context = context(player, "tried to change");
		if (context == null) return;

		final MinecraftServer server = player.level().getServer();
		final CommandSourceStack source = player.createCommandSourceStack();
		final List<String> missing = apply.selected().stream().filter(id -> !context.repository().isAvailable(id)).toList();
		if (apply.revision() != context.revision() || missing.isEmpty() || !ServerFolderPacks.offers(server)) {
			applyNow(player, context, apply, server, source);
			return;
		}

		CompletableFuture.supplyAsync(() -> ServerFolderPacks.copyChosen(server, context, missing), Util.ioPool())
			.exceptionally(failure -> {
				LOGGER.warn("Could not copy the data packs {} into the world", missing, failure);
				return missing;
			})
			.thenAcceptAsync(uncopied -> {
				if (!uncopied.isEmpty()) source.sendFailure(Component.translatable("subpacks.dataPacks.copyFailed", String.join(", ", uncopied)));
				applyNow(player, context, apply, server, source);
			}, server);
	}

	private static void applyNow(
		ServerPlayer player, DataContext context, DataPackPayloads.Apply apply, MinecraftServer server, CommandSourceStack source
	) {
		final boolean stale = apply.revision() != context.revision();
		final Set<String> known = new HashSet<>(context.repository().getAvailableIds());
		context.repository().reload();
		// New packs are kept off on failure, or vanilla would enable them at the next load.
		final List<String> arrived = apply.selected().stream().filter(id -> !known.contains(id) && context.repository().isAvailable(id)).toList();
		if (stale) {
			keepOff(server, arrived);
			source.sendFailure(Component.translatable("subpacks.dataPacks.changed"));
			return;
		}

		final List<String> before = visibleSelection(context.repository());
		final List<String> selection = selection(server, context.repository(), apply.selected());
		final Map<DeclaredPack, Map<String, String>> previous = new LinkedHashMap<>();
		// Folders can follow another pack's settings, so compare every loaded pack's mounts.
		final Map<String, List<String>> mounts = context.allMounts();
		for (Map.Entry<String, Map<String, String>> changes : apply.changes().entrySet()) {
			final DeclaredPack pack = context.declared(changes.getKey());
			if (pack == null) continue;

			final Map<String, String> accepted = new HashMap<>();
			changes.getValue().forEach((settingId, value) -> {
				final SubPackDeclaration.Setting setting = pack.setting(settingId);
				if (setting != null && setting.accepts(value)) accepted.put(settingId, value);
			});
			if (accepted.isEmpty()) continue;

			previous.put(pack, context.stored(pack));
			context.set(pack, accepted);
			LOGGER.info("{} changed the settings of data pack {}: {}", player.getPlainTextName(), pack.id(), accepted);
		}

		if (selection.equals(before) && context.allMounts().equals(mounts)) {
			// Mark packs dropped into the world as disabled so the next load leaves them off.
			server.getWorldData().setDataConfiguration(new WorldDataConfiguration(disabledNew(context.repository()), server.getWorldData().enabledFeatures()));
			DataPackStorage.write(server);
			if (!previous.isEmpty()) source.sendSuccess(() -> Component.translatable("subpacks.dataPacks.saved"), true);
			return;
		}

		LOGGER.info("{} applied data packs {}", player.getPlainTextName(), selection);
		source.sendSuccess(() -> Component.translatable("commands.reload.success"), true);
		server.reloadResources(selection).exceptionally(failure -> {
			LOGGER.warn("Failed to apply the data packs {}", selection, failure);
			previous.forEach(context::restore);
			server.execute(() -> keepOff(server, arrived));
			source.sendFailure(Component.translatable("commands.reload.failure"));
			return null;
		});
	}

	private static void keepOff(MinecraftServer server, List<String> ids) {
		if (ids.isEmpty()) return;

		final WorldDataConfiguration config = server.getWorldData().getDataConfiguration();
		final List<String> disabled = new ArrayList<>(config.dataPacks().getDisabled());
		for (String id : ids) {
			if (!disabled.contains(id)) disabled.add(id);
		}
		server.getWorldData().setDataConfiguration(new WorldDataConfiguration(new DataPackConfig(config.dataPacks().getEnabled(), disabled), config.enabledFeatures()));
	}

	private static @Nullable DataContext context(ServerPlayer player, String action) {
		if (!allowed(player)) {
			LOGGER.warn("{} {} the data packs without permission", player.getPlainTextName(), action);
			return null;
		}
		return DataContext.of(player.level().getServer().getPackRepository());
	}

	private static DataPackPayloads.State state(MinecraftServer server, DataContext context, String language) {
		final FeatureFlagSet enabled = server.getWorldData().enabledFeatures();
		final List<DataPackPayloads.Entry> packs = new ArrayList<>();
		final List<DataPackPayloads.Module> modules = new ArrayList<>();
		for (Pack pack : context.repository().getAvailablePacks()) {
			if (!listed(context, pack, enabled)) continue;

			packs.add(new DataPackPayloads.Entry(
				pack.getId(),
				pack.getTitle(),
				pack.getPackSource().decorate(pack.getDescription()),
				pack.getCompatibility().ordinal(),
				locked(pack) && context.repository().getSelectedPacks().contains(pack) || SubPacksPlatform.INSTANCE.isHidden(pack),
				pack.isFixedPosition(),
				pack.getDefaultPosition().ordinal()
			));
			final DataPackPayloads.Module module = module(context, pack, language);
			if (module != null) modules.add(module);
		}
		final Set<String> listed = new HashSet<>();
		for (DataPackPayloads.Entry entry : packs) listed.add(entry.id());
		for (Pack pack : ServerFolderPacks.offered(server, context).values()) {
			if (!visible(pack, enabled) || !listed.add(pack.getId())) continue;

			packs.add(new DataPackPayloads.Entry(
				pack.getId(),
				pack.getTitle(),
				pack.getPackSource().decorate(pack.getDescription()),
				pack.getCompatibility().ordinal(),
				false,
				pack.isFixedPosition(),
				pack.getDefaultPosition().ordinal()
			));
		}
		final List<String> selected = new ArrayList<>();
		for (Pack pack : context.repository().getSelectedPacks()) {
			if (listed(context, pack, enabled)) selected.add(pack.getId());
		}
		return new DataPackPayloads.State(context.revision(), packs, selected, modules);
	}

	private static boolean listed(DataContext context, Pack pack, FeatureFlagSet enabled) {
		if (visible(pack, enabled)) return true;

		final DeclaredPack declared = context.declared(pack.getId());
		return declared != null && !declared.settings().isEmpty() && context.repository().getSelectedPacks().contains(pack);
	}

	private static DataPackPayloads.@Nullable Module module(DataContext context, Pack pack, String language) {
		final DeclaredPack declared = context.declared(pack.getId());
		if (declared == null) {
			final String failure = context.failure(pack.getId());
			return failure == null ? null : new DataPackPayloads.Module(pack.getId(), "", "{}", Map.of(), Map.of(), Map.of(), Map.of(), failure);
		}
		if (declared.settings().isEmpty()) return null;

		final String namespace = PackNames.namespace(pack.getId(), declared.declaration());
		return new DataPackPayloads.Module(
			pack.getId(),
			namespace == null ? "" : namespace,
			context.section(pack.getId()),
			context.stored(declared),
			DataPackLabels.read(pack, declared, language),
			context.foreign(declared),
			context.tests(declared),
			""
		);
	}

	private static boolean visible(Pack pack, FeatureFlagSet enabled) {
		return !SubPacksPlatform.INSTANCE.isHidden(pack) && pack.getRequestedFeatures().isSubsetOf(enabled);
	}

	private static boolean locked(Pack pack) {
		return pack.isRequired() || pack.getId().equals(VANILLA) || pack.getPackSource() == PackSource.FEATURE && !pack.getRequestedFeatures().isEmpty();
	}

	private static DataPackConfig disabledNew(PackRepository repository) {
		final List<String> enabled = new ArrayList<>();
		for (Pack pack : repository.getSelectedPacks()) enabled.add(pack.getId());
		final List<String> disabled = new ArrayList<>();
		for (String id : repository.getAvailableIds()) {
			if (!enabled.contains(id)) disabled.add(id);
		}
		return new DataPackConfig(enabled, disabled);
	}

	private static List<String> visibleSelection(PackRepository repository) {
		final List<String> ids = new ArrayList<>();
		for (Pack pack : repository.getSelectedPacks()) {
			if (!SubPacksPlatform.INSTANCE.isHidden(pack)) ids.add(pack.getId());
		}
		return ids;
	}

	// The chosen packs, lowest first; the loader adds back its hidden ones.
	private static List<String> selection(MinecraftServer server, PackRepository repository, List<String> chosen) {
		final FeatureFlagSet enabled = server.getWorldData().enabledFeatures();
		final List<String> selection = new ArrayList<>();
		for (String id : chosen) {
			final Pack pack = repository.getPack(id);
			if (pack != null && visible(pack, enabled) && !selection.contains(id)) selection.add(id);
		}

		int locked = 0;
		for (Pack pack : repository.getSelectedPacks()) {
			if (!SubPacksPlatform.INSTANCE.isHidden(pack) && locked(pack) && !selection.contains(pack.getId())) selection.add(locked++, pack.getId());
		}
		return selection;
	}

	private DataPackServer() {}
}
