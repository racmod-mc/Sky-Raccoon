package com.raccoonmod.client.mixin;

import com.raccoonmod.client.RaccoonModClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Reports server block updates, to link Mining Spread breaks to the local player's own break. */
@Mixin(ClientPacketListener.class)
public abstract class ServerBlockUpdateMixin {
	@Inject(method = "handleBlockUpdate", at = @At("HEAD"))
	private void raccoonmod$onBlockUpdate(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
		RaccoonModClient.onServerBlockUpdate(packet.getPos(), packet.getBlockState());
	}

	@Inject(method = "handleChunkBlocksUpdate", at = @At("HEAD"))
	private void raccoonmod$onSectionBlocksUpdate(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
		packet.runUpdates((pos, state) -> RaccoonModClient.onServerBlockUpdate(pos, state));
	}
}
