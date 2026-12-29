package com.raccoonmod.items;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards against stale legacy material mappings: every item of the bundled SkyBlock snapshot must
 * resolve to an item that actually exists in this Minecraft version's registry.
 */
class BundledItemsRegistryTest {
	@BeforeAll
	static void bootstrapMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void everyBundledItemMapsToARegisteredItem() throws Exception {
		SkyblockItemIndex index;
		try (InputStream in = BundledItemsRegistryTest.class.getResourceAsStream(SkyblockItemsCodec.BUNDLED_RESOURCE)) {
			assertNotNull(in);
			index = SkyblockItemsCodec.readGzip(in);
		}

		Set<String> unresolved = new LinkedHashSet<>();
		int checked = 0;
		for (SkyblockItem item : index.items()) {
			String modernId = LegacyItemIds.resolve(item.material(), item.data());
			Identifier id = modernId == null ? null : Identifier.tryParse(modernId);
			checked++;
			if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
				unresolved.add(item.material() + "/" + item.data() + " -> " + modernId + " (ex: " + item.name() + ")");
			}
		}

		assertTrue(checked > 5000);
		assertTrue(unresolved.isEmpty(), "Unresolved legacy materials:\n" + String.join("\n", unresolved));
	}
}
