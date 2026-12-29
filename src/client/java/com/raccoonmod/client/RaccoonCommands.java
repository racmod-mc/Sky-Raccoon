package com.raccoonmod.client;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/**
 * Registers the client-side {@code /raccoonsmod} command, which opens the configuration GUI.
 * {@code /raccoonmod} (the mod id) and {@code /rm} are accepted as aliases.
 */
public final class RaccoonCommands {
	private RaccoonCommands() {
	}

	public static void register(RaccoonModClient mod) {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
			dispatcher.register(literal("raccoonsmod").executes(context -> openGui(context.getSource(), mod)));
			dispatcher.register(literal("raccoonmod").executes(context -> openGui(context.getSource(), mod)));
			dispatcher.register(literal("rm").executes(context -> openGui(context.getSource(), mod)));
		});
	}

	private static int openGui(FabricClientCommandSource source, RaccoonModClient mod) {
		// The chat screen closes itself (setScreen(null)) right after sending a command, which would
		// immediately dismiss a screen opened here. Defer the actual opening to the next client tick.
		mod.requestConfigScreen();
		return 1;
	}
}
