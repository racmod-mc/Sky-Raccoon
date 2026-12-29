package com.raccoonmod.client;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;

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
		Minecraft.getInstance().gui.setScreen(new RaccoonConfigScreen(mod));
		return 1;
	}
}
