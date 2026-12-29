package com.raccoonmod.client;

import com.raccoonmod.config.RaccoonConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.joml.Vector3f;

/**
 * Decides which particles are hidden when the "Divan Particles" option is on. A full Armor of
 * Divan with Divan's Powder Coating applied to all four pieces emits white, yellow and orange
 * dust around the wearer; those dust packets are dropped before the client spawns them.
 */
public final class DivanCoatingParticleFilter {
	/** Armour slots 36 to 39: boots, leggings, chestplate, helmet. */
	private static final String[] DIVAN_ARMOR_IDS = {
			"DIVAN_BOOTS",
			"DIVAN_LEGGINGS",
			"DIVAN_CHESTPLATE",
			"DIVAN_HELMET"
	};
	private static final int ARMOR_SLOT_START = 36;
	/** Largest distance in blocks between the player and a coating particle for it to be hidden. */
	private static final double MAX_DISTANCE = 4.0;
	/** Allowed dust scale range; the coating uses the default dust scale of 1.0. */
	private static final float MIN_SCALE = 0.5F;
	private static final float MAX_SCALE = 2.0F;
	private static final float COLOR_EPSILON = 0.01F;

	private DivanCoatingParticleFilter() {
	}

	/**
	 * Returns true when the particle packet, spawned at the given world position, is a coating
	 * dust particle that must not be shown.
	 */
	public static boolean shouldHide(ClientboundLevelParticlesPacket packet, double x, double y, double z) {
		RaccoonConfig config = RaccoonModClient.currentConfig();
		if (config == null || !config.hideDivanCoatingParticles || packet == null) {
			return false;
		}
		if (!(packet.particle() instanceof DustParticleOptions dust) || !isCoatingDust(dust)) {
			return false;
		}
		Player player = Minecraft.getInstance().player;
		if (player == null || !isWearingFullDivan(player)) {
			return false;
		}
		return player.position().distanceToSqr(x, y, z) <= MAX_DISTANCE * MAX_DISTANCE;
	}

	/** True for the white, yellow and orange dust colours used by the coating effect. */
	private static boolean isCoatingDust(DustParticleOptions dust) {
		float scale = dust.getScale();
		if (scale < MIN_SCALE || scale > MAX_SCALE) {
			return false;
		}
		Vector3f color = dust.getColor();
		if (color == null) {
			return false;
		}
		float red = color.x();
		float green = color.y();
		float blue = color.z();
		boolean white = red >= 1.0F - COLOR_EPSILON
				&& green >= 1.0F - COLOR_EPSILON
				&& blue >= 1.0F - COLOR_EPSILON;
		// Yellow to orange gold dust: full red, some green, almost no blue.
		boolean golden = red >= 1.0F - COLOR_EPSILON
				&& green >= 0.35F
				&& blue <= COLOR_EPSILON;
		return white || golden;
	}

	/** True when all four armour pieces are Armor of Divan, recognised by their SkyBlock item id. */
	private static boolean isWearingFullDivan(Player player) {
		for (int i = 0; i < DIVAN_ARMOR_IDS.length; i++) {
			ItemStack stack = player.getInventory().getItem(ARMOR_SLOT_START + i);
			CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
			String itemId = customData == null
					? ""
					: customData.copyTag().getString("id").orElse("");
			if (!DIVAN_ARMOR_IDS[i].equals(itemId)) {
				return false;
			}
		}
		return true;
	}
}
