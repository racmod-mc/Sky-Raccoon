package com.raccoonmod.pack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkyblockPackTest {
	private static final String PACKS_JSON = """
			{"success":true,"packs":[
			  {"id":"Other","deployId":"x","versions":[{"packFormat":97,"hash":"h","url":"https://example.invalid/other.zip"}]},
			  {"id":"SkyBlock","deployId":"dep","versions":[
			    {"packFormat":88,"hash":"h88","url":"https://example.invalid/88.zip"},
			    {"packFormat":104,"hash":"h104","url":"https://example.invalid/104.zip"},
			    {"packFormat":97,"hash":"h97","url":"https://example.invalid/97.zip"}
			  ]}
			]}
			""";

	@Test
	void selectsTheVersionMatchingTheClientPackFormat() throws Exception {
		SkyblockPack.PackFile file = SkyblockPack.selectVersion(new StringReader(PACKS_JSON), 97);
		assertEquals("https://example.invalid/97.zip", file.url());
		assertEquals("h97", file.hash());
		assertEquals("dep", file.deployId());
	}

	@Test
	void fallsBackToTheClosestOlderOrSmallestVersion() throws Exception {
		assertEquals("https://example.invalid/97.zip",
				SkyblockPack.selectVersion(new StringReader(PACKS_JSON), 100).url());
		assertEquals("https://example.invalid/88.zip",
				SkyblockPack.selectVersion(new StringReader(PACKS_JSON), 80).url());
		assertThrows(java.io.IOException.class,
				() -> SkyblockPack.selectVersion(new StringReader("{\"success\":true,\"packs\":[]}"), 97));
	}

	@Test
	void extractsOnlyItemAssetsAndWritesPackMeta(@TempDir Path temp) throws Exception {
		Path zip = temp.resolve("pack.zip");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
			put(out, "assets/hypixel_skyblock/items/item/uncategorized/summoning_eye.json", "{}");
			put(out, "assets/hypixel_skyblock/models/item/uncategorized/summoning_eye.json", "{}");
			put(out, "assets/hypixel_skyblock/textures/item/uncategorized/summoning_eye.png", "png");
			put(out, "LICENSE", "license");
			put(out, "assets/hypixel_skyblock/textures/gui/foo.png", "gui");
			put(out, "assets/hypixel_skyblock/sounds/a.ogg", "sound");
			put(out, "assets/hypixel_skyblock/items/../../evil.txt", "evil");
		}
		Path target = temp.resolve("out");
		int count = SkyblockPack.extract(zip, target, 97);
		assertEquals(4, count);
		assertTrue(Files.isRegularFile(target.resolve("assets/hypixel_skyblock/items/item/uncategorized/summoning_eye.json")));
		assertTrue(Files.isRegularFile(target.resolve("assets/hypixel_skyblock/models/item/uncategorized/summoning_eye.json")));
		assertTrue(Files.isRegularFile(target.resolve("assets/hypixel_skyblock/textures/item/uncategorized/summoning_eye.png")));
		assertTrue(Files.isRegularFile(target.resolve("LICENSE")));
		assertFalse(Files.exists(target.resolve("assets/hypixel_skyblock/textures/gui/foo.png")));
		assertFalse(Files.exists(target.resolve("assets/hypixel_skyblock/sounds/a.ogg")));
		assertFalse(Files.exists(target.resolve("evil.txt")));
		assertTrue(Files.readString(target.resolve("pack.mcmeta"), StandardCharsets.UTF_8).contains("\"pack_format\":97"));
	}

	private static void put(ZipOutputStream out, String name, String content) throws Exception {
		out.putNextEntry(new ZipEntry(name));
		out.write(content.getBytes(StandardCharsets.UTF_8));
		out.closeEntry();
	}
}
