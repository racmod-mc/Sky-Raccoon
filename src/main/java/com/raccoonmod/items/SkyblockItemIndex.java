package com.raccoonmod.items;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Immutable, name-searchable snapshot of the Hypixel SkyBlock item list.
 *
 * <p>Pure data (no Minecraft classes) so it can be unit tested and refreshed off the render thread.</p>
 */
public final class SkyblockItemIndex {
	public static final SkyblockItemIndex EMPTY = new SkyblockItemIndex(List.of(), 0L, 0L, Map.of());

	private static final Pattern SECTION_CODE = Pattern.compile("\u00a7.");
	private static final Pattern LEGACY_COLOR_TOKEN = Pattern.compile("%%[A-Za-z0-9_]+%%");
	private static final Pattern WHITESPACE = Pattern.compile("\\s+");

	private final List<SkyblockItem> items;
	private final long updatedAt;
	private final long fetchedAt;
	private final Map<String, SkyblockItem> byName;

	private SkyblockItemIndex(List<SkyblockItem> items, long updatedAt, long fetchedAt, Map<String, SkyblockItem> byName) {
		this.items = items;
		this.updatedAt = updatedAt;
		this.fetchedAt = fetchedAt;
		this.byName = byName;
	}

	public static SkyblockItemIndex of(Collection<SkyblockItem> items, long updatedAt) {
		return of(items, updatedAt, 0L);
	}

	/**
	 * @param updatedAt {@code lastUpdated} reported by the Hypixel API (0 when unknown)
	 * @param fetchedAt local epoch milliseconds of the download/build (0 when unknown)
	 */
	public static SkyblockItemIndex of(Collection<SkyblockItem> items, long updatedAt, long fetchedAt) {
		if (items == null || items.isEmpty()) {
			return updatedAt == 0L && fetchedAt == 0L ? EMPTY : new SkyblockItemIndex(List.of(), updatedAt, fetchedAt, Map.of());
		}
		List<SkyblockItem> copy = List.copyOf(items);
		Map<String, SkyblockItem> names = new HashMap<>(copy.size() * 4 / 3 + 1);
		for (SkyblockItem item : copy) {
			String key = normalizeName(item.name());
			if (!key.isEmpty()) {
				names.putIfAbsent(key, item);
			}
		}
		return new SkyblockItemIndex(copy, updatedAt, fetchedAt, Map.copyOf(names));
	}

	/** All entries, in snapshot order. */
	public List<SkyblockItem> items() {
		return this.items;
	}

	/** {@code lastUpdated} epoch milliseconds reported by the Hypixel API, or 0 when unknown. */
	public long updatedAt() {
		return this.updatedAt;
	}

	/**
	 * Local epoch milliseconds of when this list was downloaded or when the bundled snapshot was
	 * generated, or 0 when unknown. Used to decide when a refresh is due (the API's own
	 * {@code lastUpdated} can lag behind by days even though the list was just fetched).
	 */
	public long fetchedAt() {
		return this.fetchedAt;
	}

	public boolean isEmpty() {
		return this.items.isEmpty();
	}

	public int size() {
		return this.items.size();
	}

	/** Exact name lookup (case-insensitive, chat formatting ignored), without parenthetical fallback. */
	public Optional<SkyblockItem> findExact(String rawName) {
		String key = normalizeName(rawName);
		if (key.isEmpty()) {
			return Optional.empty();
		}
		return Optional.ofNullable(this.byName.get(key));
	}

	/**
	 * Finds the SkyBlock item matching a drop name (case-insensitive, chat formatting ignored).
	 * Falls back to the name without a trailing parenthetical, e.g. {@code Enchanted Book (Sharpness VI)}.
	 */
	public Optional<SkyblockItem> find(String rawName) {
		Optional<SkyblockItem> exact = findExact(rawName);
		if (exact.isPresent()) {
			return exact;
		}
		String key = normalizeName(rawName);
		int paren = key.indexOf('(');
		if (paren > 0) {
			String withoutSuffix = key.substring(0, paren).trim();
			SkyblockItem base = this.byName.get(withoutSuffix);
			if (base != null) {
				return Optional.of(base);
			}
		}
		return Optional.empty();
	}

	/** Strips chat colour codes / legacy {@code %%color%%} tokens and collapses whitespace. */
	public static String sanitizeName(String raw) {
		if (raw == null) {
			return "";
		}
		String text = SECTION_CODE.matcher(raw).replaceAll("");
		text = LEGACY_COLOR_TOKEN.matcher(text).replaceAll("");
		text = WHITESPACE.matcher(text).replaceAll(" ");
		return text.trim();
	}

	/** Lower-cased, sanitized lookup key. */
	public static String normalizeName(String raw) {
		return sanitizeName(raw).toLowerCase(Locale.ROOT);
	}
}
