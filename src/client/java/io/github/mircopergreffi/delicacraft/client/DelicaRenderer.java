package io.github.mircopergreffi.delicacraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.mircopergreffi.delicacraft.DelicaAttitude;
import io.github.mircopergreffi.delicacraft.DelicaCraft;
import io.github.mircopergreffi.delicacraft.DelicaEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.joml.Vector3f;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

public class DelicaRenderer extends EntityRenderer<DelicaEntity, DelicaRenderState> {
	private static final Identifier TEXTURE = DelicaCraft.id("textures/entity/delica.png");
	/** The lamps and tail lights alone, drawn at full brightness while the headlights are on. */
	/** The painted parts alone, in white, to be tinted with the colour of the dye. */
	private static final Identifier PAINT = DelicaCraft.id("textures/entity/delica_paint.png");
	/** What the dyes look like on bodywork: the colours of sheep's wool. */
	private static final int[] DYES = {
			0xF9FFFE, 0xF9801D, 0xC74EBD, 0x3AB3DA, 0xFED83D, 0x80C71F, 0xF38BAA, 0x474F52,
			0x9D9D97, 0x169C9C, 0x8932B8, 0x3C44AA, 0x835432, 0x5E7C16, 0xB02E26, 0x1D1D21};
	private static final Identifier LIGHTS = DelicaCraft.id("textures/entity/delica_lights.png");

	/** The plate in model pixels: the middle of its face, how far back it is, and the width to write in. */
	private static final float PLATE_CENTRE_Y = 10.0F;
	private static final float PLATE_Z = -40.05F;
	private static final float PLATE_INNER_WIDTH = 17.0F;
	/** Blocks per pixel of the game's font at most, which is as big as the lettering gets. */
	private static final float PLATE_TEXT_SCALE = 0.034F;

	private final DelicaModel body;
	private final DelicaModel glass;
	private final DelicaWheelModel wheels;

	public DelicaRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.body = new DelicaModel(context.bakeLayer(DelicaCraftClient.BODY_LAYER));
		this.glass = new DelicaModel(context.bakeLayer(DelicaCraftClient.GLASS_LAYER));
		this.wheels = new DelicaWheelModel(context.bakeLayer(DelicaCraftClient.WHEEL_LAYER));
		this.shadowRadius = 1.6F;
	}

	@Override
	public void submit(DelicaRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		poseStack.rotateDegrees(Axis.YP, -state.yRot);
		if (state.hurtTime > 0.0F) {
			poseStack.rotateDegrees(Axis.ZP, Mth.sin(state.hurtTime) * state.hurtTime * state.damage / 40.0F * state.hurtDir);
		}
		poseStack.pushPose();
		tip(poseStack, state.offset, state.chassisPitch, state.chassisRoll);
		collector.submitModel(this.wheels, state, poseStack, RenderTypes.entityCutout(TEXTURE),
				state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		poseStack.popPose();

		tip(poseStack, state.offset + state.heave, state.bodyPitch, state.bodyRoll);
		collector.submitModel(this.body, state, poseStack, RenderTypes.entityCutout(TEXTURE),
				state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		if (!state.plate.isEmpty()) {
			submitPlate(state, poseStack, collector, this.getFont());
		}
		if (state.paint != 0) {
			collector.submitModel(this.body, state, poseStack, RenderTypes.entityTranslucent(PAINT),
					state.lightCoords, OverlayTexture.NO_OVERLAY, state.paint, null, state.outlineColor);
		}
		if (state.headlights) {
			collector.submitModel(this.body, state, poseStack, RenderTypes.eyes(LIGHTS),
					LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor);
		}
		// Not the usual translucent type: that one hides the passengers, who are drawn after the
		// vehicle, behind the windows. This one blends without blocking what comes after it.
		collector.submitModel(this.glass, state, poseStack, RenderTypes.entityTranslucentEmissive(TEXTURE),
				state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		if (state.driverArms != null) {
			// The pose stack is in model space here; step back to vehicle coordinates for the arms.
			submitArm(state, poseStack, collector, true);
			submitArm(state, poseStack, collector, false);
		}
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}

	/** Writes on the number plate, which is a box at the back of the bumper (see generate_model.py). */
	private static void submitPlate(DelicaRenderState state, PoseStack poseStack, SubmitNodeCollector collector, Font font) {
		FormattedCharSequence text = Component.literal(state.plate).getVisualOrderText();
		int width = font.width(text);
		// Down to a size that fits between the plate's edges, and no bigger than is good looking.
		float scale = Math.min(PLATE_TEXT_SCALE, PLATE_INNER_WIDTH / 16.0F / Math.max(width, 1));

		poseStack.pushPose();
		poseStack.translate(0.0F, -PLATE_CENTRE_Y / 16.0F, PLATE_Z / 16.0F);
		poseStack.scale(scale, scale, scale);
		collector.submitText(poseStack, -width / 2.0F, -font.lineHeight / 2.0F + 0.5F, text, false,
				Font.DisplayMode.NORMAL, state.lightCoords, 0xFF1C1C20, 0, 0);
		poseStack.popPose();
	}

	private static void submitArm(DelicaRenderState state, PoseStack poseStack, SubmitNodeCollector collector, boolean left) {
		DelicaRenderState.DriverArms arms = state.driverArms;
		Vector3f shoulder = DriverHands.shoulderInVehicle(left);
		Vector3f pivot = DriverHands.shoulder(left);

		poseStack.pushPose();
		// Vehicle model space has x and y flipped; player model space also faces the other way.
		poseStack.translate(-shoulder.x / 16.0F, -shoulder.y / 16.0F, shoulder.z / 16.0F);
		poseStack.rotateDegrees(Axis.YP, 180.0F);
		poseStack.scale(DriverHands.PLAYER_SCALE, DriverHands.PLAYER_SCALE, DriverHands.PLAYER_SCALE);
		// Vanilla gives a first-person arm a slight roll of its own.
		poseStack.rotate(DriverHands.armRotation(left, state.steering, left ? -0.1F : 0.1F));
		poseStack.translate(-pivot.x / 16.0F, -pivot.y / 16.0F, -pivot.z / 16.0F);
		if (left) {
			arms.renderer().submitLeftHand(poseStack, collector, state.lightCoords, arms.skin(), arms.leftSleeve());
		} else {
			arms.renderer().submitRightHand(poseStack, collector, state.lightCoords, arms.skin(), arms.rightSleeve());
		}
		poseStack.popPose();
	}

	/**
	 * Whether the local player is looking through their own eyes while driving with nothing in
	 * their hands. An item is still shown the usual way.
	 */
	public static boolean drawsDriverArms() {
		Minecraft minecraft = Minecraft.getInstance();
		LocalPlayer player = minecraft.player;
		return player != null
				&& player.getControlledVehicle() instanceof DelicaEntity
				&& minecraft.options.getCameraType().isFirstPerson()
				&& minecraft.getCameraEntity() == player
				&& player.getMainHandItem().isEmpty()
				&& player.getOffhandItem().isEmpty()
				&& !player.isInvisible();
	}

	/** Pitches and rolls around the axles, then flips into model space as vanilla does. */
	private static void tip(PoseStack poseStack, double offset, float pitch, float roll) {
		poseStack.translate(0.0, DelicaAttitude.AXLE_HEIGHT + offset, 0.0);
		poseStack.rotateDegrees(Axis.XP, -pitch);
		poseStack.rotateDegrees(Axis.ZP, roll);
		poseStack.translate(0.0, -DelicaAttitude.AXLE_HEIGHT, 0.0);
		poseStack.scale(-1.0F, -1.0F, 1.0F);
	}

	@Override
	public DelicaRenderState createRenderState() {
		return new DelicaRenderState();
	}

	@Override
	public void extractRenderState(DelicaEntity entity, DelicaRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		state.yRot = entity.getYRot(partialTicks);
		state.hurtTime = entity.getHurtTime() - partialTicks;
		state.hurtDir = entity.getHurtDir();
		state.damage = Math.max(entity.getDamage() - partialTicks, 0.0F);

		DelicaAttitude attitude = entity.getAttitude();
		state.chassisPitch = attitude.chassisPitch(partialTicks);
		state.chassisRoll = attitude.chassisRoll(partialTicks);
		state.bodyPitch = attitude.bodyPitch(partialTicks);
		state.bodyRoll = attitude.bodyRoll(partialTicks);
		state.offset = attitude.offset(partialTicks);
		state.heave = attitude.heave(partialTicks);
		for (int wheel = 0; wheel < 4; wheel++) {
			state.travel[wheel] = attitude.travel(wheel, partialTicks);
		}
		for (int wheel = 0; wheel < 4; wheel++) {
			state.spin[wheel] = attitude.spin(wheel, partialTicks);
			state.chains[wheel] = entity.hasChain(wheel);
		}
		state.steering = attitude.steering(partialTicks);
		state.headlights = entity.isHeadlightsOn();
		state.plate = entity.getPlate();
		state.paint = entity.getColor() == null ? 0 : 0xFF000000 | DYES[entity.getColor().getId()];

		state.driverArms = null;
		LocalPlayer player = Minecraft.getInstance().player;
		if (drawsDriverArms() && player.getVehicle() == entity) {
			AvatarRenderer<AbstractClientPlayer> renderer =
					(AvatarRenderer<AbstractClientPlayer>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer((AbstractClientPlayer) player);
			state.driverArms = new DelicaRenderState.DriverArms(renderer, player.getSkin().body().texturePath(),
					player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE), player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
		}
	}

	/** The body sticks out of the hitbox, so cull against a larger box. */
	@Override
	protected AABB getBoundingBoxForCulling(DelicaEntity entity, float partialTicks) {
		return super.getBoundingBoxForCulling(entity, partialTicks).inflate(1.75, 1.5, 1.75);
	}
}
