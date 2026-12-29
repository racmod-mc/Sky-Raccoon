package com.raccoonmod.client.mixin;

import com.raccoonmod.client.DivanCoatingParticleFilter;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Drops Divan's Powder Coating dust packets before the client spawns the particles. */
@Mixin(ClientPacketListener.class)
public abstract class DivanCoatingParticleMixin {
	@Inject(method = "tryAddParticle", at = @At("HEAD"), cancellable = true)
	private void raccoonmod$hideDivanCoatingParticles(ClientboundLevelParticlesPacket packet, double x, double y,
			double z, double xDist, double yDist, double zDist, CallbackInfoReturnable<Boolean> cir) {
		if (DivanCoatingParticleFilter.shouldHide(packet, x, y, z)) {
			cir.setReturnValue(false);
		}
	}
}
