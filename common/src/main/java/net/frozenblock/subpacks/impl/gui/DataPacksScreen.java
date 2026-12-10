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

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.frozenblock.subpacks.impl.data.DataPackPayloads;
import net.frozenblock.subpacks.mixin.ui.PackSelectionScreenAccessor;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.HasGamemasterPermissionReaction;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.FolderRepositorySource;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

@ClientOnly
public final class DataPacksScreen extends PackSelectionScreen implements HasGamemasterPermissionReaction {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final Component REOPEN = Component.translatable("subpacks.dataPacks.reopen").withStyle(ChatFormatting.GRAY);
	private static final Component RESTART = Component.translatable("subpacks.dataPacks.restart").withStyle(ChatFormatting.GRAY);
	private static final Component REMOVE_TITLE = Component.translatable("subpacks.dataPacks.remove.title");
	private static final Component REMOVE = Component.translatable("subpacks.dataPacks.remove.confirm");
	private static final int NOTICE_SPACING = 4;
	private static final int NOTICE_MARGIN = 10;
	// An empty folder for the pack screen to watch when the packs are on a server.
	private static @Nullable Path empty;
	private final Screen parent;
	private final DataPackDraft draft;
	private final boolean local;
	private final Set<String> enabled;
	private final List<String> initial;
	private @Nullable StringWidget notice;

	private DataPacksScreen(Screen parent, DataPackPayloads.State state, DataPackDraft draft, PackRepository repository, @Nullable Path folder) {
		super(
			repository,
			chosen -> DataPackClient.apply(parent, state, draft, chosen, folder),
			folder != null ? folder : emptyFolder(),
			Component.translatable("dataPack.title")
		);
		this.parent = parent;
		this.draft = draft;
		this.local = folder != null;
		this.enabled = Set.copyOf(state.selected());
		this.initial = this.selection();
	}

	public static DataPacksScreen create(Screen parent, DataPackPayloads.State state) {
		final Path folder = localFolder();
		return new DataPacksScreen(parent, state, new DataPackDraft(state), mirror(state, folder), folder);
	}

	private static Path emptyFolder() {
		if (empty == null) {
			try {
				empty = Files.createTempDirectory("subpacks-data-packs");
				empty.toFile().deleteOnExit();
			} catch (IOException failure) {
				LOGGER.warn("Could not make an empty folder for the Data Packs screen", failure);
				return Minecraft.getInstance().gameDirectory.toPath();
			}
		}
		return empty;
	}

	public PackSettingsModel model() {
		return this.draft;
	}

	public void remove(PackSelectionModel.Entry entry, Runnable remove) {
		if (!this.enabled.contains(entry.getId())) {
			remove.run();
			return;
		}

		this.minecraft.gui.setScreen(new ConfirmScreen(
			confirmed -> {
				this.minecraft.gui.setScreen(this);
				if (this.minecraft.player == null || !this.minecraft.player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
					this.onGamemasterPermissionChanged(false);
				} else if (confirmed) {
					remove.run();
				}
			},
			REMOVE_TITLE,
			Component.translatable("subpacks.dataPacks.remove.message", entry.getTitle()),
			REMOVE,
			CommonComponents.GUI_CANCEL
		));
	}

	public LayoutElement footer(HeaderAndFooterLayout layout, LayoutElement buttons) {
		this.notice = new StringWidget(this.local ? REOPEN : RESTART, this.font);
		final LinearLayout footer = LinearLayout.vertical().spacing(NOTICE_SPACING);
		footer.defaultCellSetting().alignHorizontallyCenter();
		footer.addChild(this.notice);
		footer.addChild(buttons);
		layout.setFooterHeight(HeaderAndFooterLayout.DEFAULT_HEADER_AND_FOOTER_HEIGHT + this.font.lineHeight + NOTICE_SPACING);
		return footer;
	}

	@Override
	protected void repositionElements() {
		if (this.notice != null) {
			this.notice.setMaxWidth(this.width - NOTICE_MARGIN * 2, StringWidget.TextOverflow.SCROLLING);
			// Its width is cached until its text is set again.
			this.notice.setMessage(this.notice.getMessage());
		}
		this.listsChanged();
		super.repositionElements();
	}

	public void listsChanged() {
		if (this.notice != null) this.notice.setVisible(!this.selection().equals(this.initial) || !this.draft.changes().isEmpty());
	}

	private List<String> selection() {
		return ((PackSelectionScreenAccessor) (Object) this).subpacks$getModel().getSelected().map(PackSelectionModel.Entry::getId).toList();
	}

	@Override
	protected void init() {
		super.init();
		if (this.local) return;

		// A server's packs have no folder here to open or drop packs into.
		for (var child : this.children()) {
			if (child instanceof AbstractWidget widget && widget.getMessage().getContents() instanceof TranslatableContents text
				&& (text.getKey().equals("pack.openFolder") || text.getKey().equals("pack.dropInfo"))) {
				widget.setVisible(false);
			}
		}
	}

	@Override
	public void onFilesDrop(List<Path> files) {
		if (this.local) super.onFilesDrop(files);
	}

	@Override
	public void onGamemasterPermissionChanged(boolean hasGamemasterPermission) {
		if (hasGamemasterPermission) return;

		((PackSelectionScreenAccessor) (Object) this).subpacks$closeWatcher();
		this.minecraft.gui.setScreen(this.parent);
		if (this.parent instanceof HasGamemasterPermissionReaction reaction) reaction.onGamemasterPermissionChanged(false);
	}

	private static @Nullable Path localFolder() {
		final IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
		return server == null ? null : server.getWorldPath(LevelResource.DATAPACK_DIR);
	}

	// World packs go last to replace the mirrored ones; with a DEFAULT source Fabric adds no mod packs.
	@SuppressWarnings("deprecation")
	private static PackRepository mirror(DataPackPayloads.State state, @Nullable Path folder) {
		final Map<String, Pack> packs = new LinkedHashMap<>();
		for (DataPackPayloads.Entry entry : state.packs()) {
			final PackLocationInfo location = new PackLocationInfo(entry.id(), entry.title(), PackSource.DEFAULT, Optional.empty());
			final Pack.Metadata metadata = new Pack.Metadata(
				entry.description(), PackCompatibility.values()[entry.compatibility()], FeatureFlagSet.of(), List.of()
			);
			final PackSelectionConfig selection = new PackSelectionConfig(entry.required(), Pack.Position.values()[entry.position()], entry.fixed());
			packs.put(entry.id(), new Pack(location, MirrorPackResources.SUPPLIER, metadata, selection));
		}

		final List<RepositorySource> sources = new ArrayList<>();
		sources.add(consumer -> packs.values().forEach(consumer));
		if (folder != null) {
			final FeatureFlagSet features = Minecraft.getInstance().level != null ? Minecraft.getInstance().level.enabledFeatures() : FeatureFlagSet.of();
			final List<RepositorySource> local = List.of(
				InstancePacks.source(folder),
				new FolderRepositorySource(folder, PackType.SERVER_DATA, PackSource.DEFAULT, Minecraft.getInstance().directoryValidator())
			);
			for (RepositorySource source : local) {
				sources.add(consumer -> source.loadPacks(pack -> {
					if (pack.getRequestedFeatures().isSubsetOf(features)) consumer.accept(pack);
				}));
			}
		}
		final PackRepository repository = new PackRepository(sources.toArray(RepositorySource[]::new));
		repository.reload();
		repository.setSelected(state.selected());
		return repository;
	}
}
