
package playerstate.modid.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;

import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import playerstate.modid.PlayerState;

public class PlayerStateClient implements ClientModInitializer {

	// Text displayed above the XP bar
	private static final int TEXT_COLOR = 0xFFFFFFFF;

	// Movement detection settings
	private static final double MOVEMENT_THRESHOLD = 0.00001;
	private static final int MOVEMENT_GRACE_TICKS = 8;
	private static final double VERTICAL_DISTANCE_THRESHOLD = 1.0;

	// Previous player position
	private static double previousX;
	private static double previousY;
	private static double previousZ;
	private static boolean hasPreviousPosition = false;

	// Vertical movement tracking
	private static double verticalStartY;
	private static boolean trackingVerticalMovement = false;

	// Movement stabilization
	private static int movementCooldown = 0;

	// Current HUD state
	private static String movement = "Idle";

	@Override
	public void onInitializeClient() {

		// Update movement once per client tick
		ClientTickEvents.END_CLIENT_TICK.register(
				PlayerStateClient::updateMovement
		);

		// Register the HUD element
		HudElementRegistry.attachElementBefore(
				VanillaHudElements.CHAT,
				PlayerState.id("movement_status"),
				PlayerStateClient::render
		);
	}

	private static void updateMovement(Minecraft client) {

		if (client.player == null) {
			hasPreviousPosition = false;
			movementCooldown = 0;
			trackingVerticalMovement = false;
			movement = "Idle";
			return;
		}

		var player = client.player;

		// Detect special movement status effects
		boolean slowFalling =
				player.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING);

		boolean levitation =
				player.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION);

		// Get player position
		double x = player.getX();
		double y = player.getY();
		double z = player.getZ();

		// Detect movement
		double dx = 0;
		double dy = 0;
		double dz = 0;

		if (hasPreviousPosition) {
			dx = x - previousX;
			dy = y - previousY;
			dz = z - previousZ;
		}

		boolean moving =
				dx * dx + dz * dz > MOVEMENT_THRESHOLD;

		previousX = x;
		previousY = y;
		previousZ = z;
		hasPreviousPosition = true;

		// Keep movement active briefly to prevent flickering
		if (moving) {
			movementCooldown = MOVEMENT_GRACE_TICKS;
		} else if (movementCooldown > 0) {
			movementCooldown--;
		}

		boolean isMoving = movementCooldown > 0;

		// Detect low hitbox poses
		double hitboxHeight =
				player.getBoundingBox().getYsize();

		boolean lowHitbox = hitboxHeight < 1.0;

		// Detect horizontal movement
		boolean isMovingHorizontally =
				dx * dx + dz * dz > MOVEMENT_THRESHOLD;

		// Detect actual vertical velocity
		double verticalVelocity = player.getDeltaMovement().y;

		boolean isMovingUp = verticalVelocity > 0.001;
		boolean isMovingDown = verticalVelocity < -0.001;

		// Detect actual downward velocity for Slow Falling
		boolean isActuallyMovingDown = isMovingDown;

		// Track vertical movement while airborne
		if (player.onGround()) {
			trackingVerticalMovement = false;
		} else if (!trackingVerticalMovement && (isMovingUp || isMovingDown)) {
			verticalStartY = y;
			trackingVerticalMovement = true;
		}

		double verticalDistance = trackingVerticalMovement
				? y - verticalStartY
				: 0.0;

		// Require at least 1 block of vertical displacement
		boolean risenAtLeastOneBlock =
				verticalDistance >= VERTICAL_DISTANCE_THRESHOLD;

		boolean fallenAtLeastOneBlock =
				verticalDistance <= -VERTICAL_DISTANCE_THRESHOLD;

		// Choose the movement state.
		// Special movement states take priority.

		if (player.getAbilities().flying && player.isCreative()) {
			movement = "Creative Flying";
			trackingVerticalMovement = false;

		} else if (player.isFallFlying()) {
			movement = "Flying/Gliding";
			trackingVerticalMovement = false;

		} else if (slowFalling && isActuallyMovingDown && !player.onGround()) {
			movement = "Slow Falling";

		} else if (isMovingUp && risenAtLeastOneBlock && !player.onGround()) {
			if (levitation) {
				movement = "Levitating";
			} else {
				movement = "Rising";
			}

		} else if (isMovingDown && fallenAtLeastOneBlock && !player.onGround()) {
			if (player.isInWater()) {
				movement = "Sinking";
			} else {
				movement = "Falling";
			}

		} else if (player.isSwimming()) {
			movement = "Swimming";

		} else if (lowHitbox && !player.isInWater()) {
			movement = "Crawling";

		} else if (player.isCrouching()) {
			movement = "Crouching";

		} else if (player.isSprinting() && isMoving) {
			movement = "Sprinting";

		} else if (isMoving) {
			movement = "Walking";

		} else {
			movement = "Idle";
		}
	}

	private static void render(
			GuiGraphicsExtractor graphics,
			DeltaTracker deltaTracker
	) {

		Minecraft client = Minecraft.getInstance();

		if (client.player == null) {
			return;
		}

		int screenWidth =
				client.getWindow().getGuiScaledWidth();

		int screenHeight =
				client.getWindow().getGuiScaledHeight();

		int textWidth = client.font.width(movement);

		int x = (screenWidth - textWidth) / 2;
		int y = screenHeight / 2 + 65;

		graphics.text(
				client.font,
				movement,
				x,
				y,
				TEXT_COLOR,
				true
		);
	}
}