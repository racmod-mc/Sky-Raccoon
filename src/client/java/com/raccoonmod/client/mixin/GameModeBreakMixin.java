package com.raccoonmod.client.mixin;

import com.raccoonmod.client.RaccoonModClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Reports the blocks the local player breaks, so powder splashes ignore other players' blocks. */
@Mixin(MultiPlayerGameMode.class)
public abstract class GameModeBreakMixin {
	@Inject(method = "destroyBlock", at = @At("HEAD"))
	private void raccoonmod$recordLocalBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level != null && pos != null) {
			BlockState state = minecraft.level.getBlockState(pos);
			RaccoonModClient.onLocalBlockBreak(pos, state);
		}
	}
}
