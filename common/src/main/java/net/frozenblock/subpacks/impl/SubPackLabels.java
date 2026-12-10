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

import com.google.gson.JsonElement;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.frozenblock.subpacks.SubPacksConstants;
import net.frozenblock.subpacks.api.SubPackDeclaration;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

@ClientOnly
public final class SubPackLabels {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String SLUG_PREFIX = "subpacks_";
	private static final Icon DEFAULT_ICON = new Icon(Identifier.withDefaultNamespace("textures/misc/unknown_pack.png"), null);
	private static final Map<String, Icon> ICONS = new ConcurrentHashMap<>();
	private static final Map<String, Map<String, String>> TRANSLATIONS = new ConcurrentHashMap<>();

	static void forget(String packId) {
		TRANSLATIONS.remove(packId);
	}

	static void retain(Set<String> available) {
		TRANSLATIONS.keySet().retainAll(available);
		ICONS.entrySet().removeIf(icon -> {
			if (available.contains(icon.getKey())) return false;

			icon.getValue().close();
			return true;
		});
	}

	public static Component title(String packId) {
		final Pack pack = Minecraft.getInstance().getResourcePackRepository().getPack(packId);
		return pack != null ? pack.getTitle() : Component.literal(packId);
	}

	public static String slug(String packId) {
		return SLUG_PREFIX + SubPackStore.sanitize(packId) + "_" + Integer.toHexString(packId.hashCode());
	}

	public static Identifier icon(Pack pack) {
		return ICONS.computeIfAbsent(pack.getId(), id -> loadIcon(pack)).location();
	}

	private static Icon loadIcon(Pack pack) {
		try (PackMetadataResources resources = pack.openMetadata()) {
			final IoSupplier<InputStream> supplier = resources.getRootResource("pack.png");
			if (supplier == null) return DEFAULT_ICON;

			final Identifier location = SubPacksConstants.id("pack/" + SubPackStore.sanitize(pack.getId()));
			try (InputStream stream = supplier.get(); NativeImage image = NativeImage.read(stream)) {
				final TextureResources texture = TextureResources.from2dImage(location::toString, image);
				Minecraft.getInstance().getTextureManager().registerProvider(location, new ExternalTextureProvider(texture));
				return new Icon(location, texture);
			}
		} catch (IOException | RuntimeException failure) {
			LOGGER.warn("Could not read the icon of pack {}", pack.getId(), failure);
			return DEFAULT_ICON;
		}
	}

	public static Component name(String packId, SubPackDeclaration.Setting setting) {
		return translate(packId, setting.name(), setting.id());
	}

	public static Component valueName(String packId, SubPackDeclaration.Setting setting, String value) {
		return translate(packId, setting.valueKey(value), value);
	}

	public static Optional<Component> describe(String packId, SubPackDeclaration.Setting setting, String value) {
		return setting.tooltipKey(value).map(key -> translate(packId, Optional.of(key), key));
	}

	public static Optional<Component> groupName(String packId, SubPackDeclaration.Group group) {
		return group.category().map(key -> translate(packId, Optional.of(key), key));
	}

	// A disabled pack's language files are not loaded, but its settings can still be opened from the pack screen.
	private static Component translate(String packId, Optional<String> key, String fallback) {
		return label(key, fallback, id -> TRANSLATIONS.computeIfAbsent(packId, SubPackLabels::readTranslations).get(id));
	}

	public static Component label(Optional<String> key, String fallback, Function<String, @Nullable String> own) {
		if (key.isEmpty()) return Component.literal(pretty(fallback));

		final String id = key.get();
		if (Language.getInstance().has(id)) return Component.translatable(id);

		final String translated = own.apply(id);
		return translated != null ? Component.literal(translated) : Component.translatableWithFallback(id, pretty(fallback));
	}

	private static String pretty(String id) {
		final StringBuilder builder = new StringBuilder(id.length());
		boolean capitalize = true;
		for (char character : id.toCharArray()) {
			if (character == '_') {
				builder.append(' ');
				capitalize = true;
				continue;
			}
			builder.append(capitalize ? Character.toUpperCase(character) : character);
			capitalize = false;
		}
		return builder.toString();
	}

	private static Map<String, String> readTranslations(String packId) {
		final Map<String, String> loaded = new LinkedHashMap<>();
		final Pack pack = Minecraft.getInstance().getResourcePackRepository().getPack(packId);
		if (pack == null) return loaded;

		final String code = Minecraft.getInstance().options.languageCode;
		try {
			final List<PackResources> opened = pack.open().toList();
			try {
				for (PackResources resources : opened) {
					for (String namespace : resources.getNamespaces(PackType.CLIENT_RESOURCES)) {
						readLanguage(resources, namespace, "en_us", loaded);
						if (!"en_us".equals(code)) readLanguage(resources, namespace, code, loaded);
					}
				}
			} finally {
				opened.forEach(PackResources::close);
			}
		} catch (RuntimeException failure) {
			LOGGER.warn("Could not read the translations of pack {}", packId, failure);
		}
		return loaded;
	}

	private static void readLanguage(PackResources resources, String namespace, String code, Map<String, String> into) {
		final IoSupplier<InputStream> supplier = resources.getResource(
			PackType.CLIENT_RESOURCES,
			Identifier.fromNamespaceAndPath(namespace, "lang/" + code + ".json")
		);
		if (supplier == null) return;

		try (Reader reader = new InputStreamReader(supplier.get(), StandardCharsets.UTF_8)) {
			for (Map.Entry<String, JsonElement> entry : GsonHelper.parse(reader).entrySet()) {
				if (entry.getValue().isJsonPrimitive()) into.put(entry.getKey(), entry.getValue().getAsString());
			}
		} catch (IOException | RuntimeException failure) {
			LOGGER.warn("Could not read {} translations from {}", code, namespace, failure);
		}
	}

	private record Icon(Identifier location, @Nullable TextureResources texture) {
		void close() {
			if (this.texture == null) return;

			Minecraft.getInstance().getTextureManager().release(this.location);
			this.texture.close();
		}
	}

	private SubPackLabels() {}
}
