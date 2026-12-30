package com.raccoonmod.chat;

import com.raccoonmod.config.RaccoonConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatPrefixesTest {
	@Test
	void matchesHypixelChatPrefixes() {
		assertEquals(ChatPrefixes.Kind.GUILD, ChatPrefixes.match("Guild > [VIP] Steve: hi").kind());
		assertEquals("Guild > ", ChatPrefixes.match("Guild > [VIP] Steve: hi").prefix());
		assertEquals(ChatPrefixes.Kind.PARTY, ChatPrefixes.match("Party > Steve: hi").kind());
		assertEquals(ChatPrefixes.Kind.OFFICER, ChatPrefixes.match("Officer > Steve: hi").kind());
		assertEquals(ChatPrefixes.Kind.FRIENDS, ChatPrefixes.match("Friends > Steve: hi").kind());
		assertEquals(ChatPrefixes.Kind.FRIENDS, ChatPrefixes.match("Friend > Steve: hi").kind());
		assertEquals("Friends", ChatPrefixes.match("Friend > Steve: hi").label());
		assertNull(ChatPrefixes.match("Steve: Guild > hello"));
		assertNull(ChatPrefixes.match(""));
	}

	@Test
	void matchesPrivateMessagePrefixes() {
		assertEquals(ChatPrefixes.Kind.PRIVATE_MESSAGE, ChatPrefixes.match("From Steve: hi").kind());
		assertEquals("From", ChatPrefixes.match("From Steve: hi").label());
		assertEquals("From ", ChatPrefixes.match("From Steve: hi").prefix());
		assertEquals(ChatPrefixes.Kind.PRIVATE_MESSAGE, ChatPrefixes.match("To Steve: hi").kind());
		assertEquals("To", ChatPrefixes.match("To Steve: hi").label());
		assertEquals("To ", ChatPrefixes.match("To Steve: hi").prefix());
		assertNull(ChatPrefixes.match("Steve: From here"));
	}

	@Test
	void followsConfigTogglesAndColors() {
		RaccoonConfig config = new RaccoonConfig();
		assertTrue(ChatPrefixes.isEnabled(config, ChatPrefixes.Kind.GUILD));
		config.chatPrefixGuild = false;
		assertFalse(ChatPrefixes.isEnabled(config, ChatPrefixes.Kind.GUILD));
		assertTrue(ChatPrefixes.isEnabled(config, ChatPrefixes.Kind.PARTY));

		config.chatPrefixPartyColor = 0xFF123456;
		assertEquals(0x123456, ChatPrefixes.color(config, ChatPrefixes.Kind.PARTY));

		assertTrue(ChatPrefixes.isEnabled(config, ChatPrefixes.Kind.PRIVATE_MESSAGE));
		config.chatPrefixPrivate = false;
		assertFalse(ChatPrefixes.isEnabled(config, ChatPrefixes.Kind.PRIVATE_MESSAGE));
		config.chatPrefixPrivateColor = 0xABCDEF;
		assertEquals(0xABCDEF, ChatPrefixes.color(config, ChatPrefixes.Kind.PRIVATE_MESSAGE));
		config.chatPrefixPrivateColor = 0x0080FF;
		assertEquals(0x00468C, ChatPrefixes.shadowColor(config, ChatPrefixes.Kind.PRIVATE_MESSAGE));
		assertEquals(0x8C2F8C, ChatPrefixes.shadowColor(config, ChatPrefixes.Kind.FRIENDS));
		config.chatPrefixGuildColor = 0x000000;
		assertEquals(0x000000, ChatPrefixes.shadowColor(config, ChatPrefixes.Kind.GUILD));
	}

	@Test
	void textColorFollowsConfig() {
		RaccoonConfig config = new RaccoonConfig();
		assertEquals(0xFFFFFF, ChatPrefixes.textColor(config, ChatPrefixes.Kind.GUILD));
		config.chatPrefixGuildTextColor = 0xFF000000;
		assertEquals(0x000000, ChatPrefixes.textColor(config, ChatPrefixes.Kind.GUILD));
		config.chatPrefixGuildTextColor = 0xFF123456;
		assertEquals(0x123456, ChatPrefixes.textColor(config, ChatPrefixes.Kind.GUILD));
	}
}
