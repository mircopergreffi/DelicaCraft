package io.github.mircopergreffi.delicacraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.mircopergreffi.delicacraft.DelicaAttitude;
import io.github.mircopergreffi.delicacraft.DelicaCraft;
import io.github.mircopergreffi.delicacraft.DelicaEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

public class DelicaRenderer extends EntityRenderer<DelicaEntity, DelicaRenderState> {
	private static final Identifier TEXTURE = DelicaCraft.id("textures/entity/delica.png");

	private final DelicaModel body;
	private final DelicaModel glass;
	private final DelicaModel wheels;

	public DelicaRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.body = new DelicaModel(context.bakeLayer(DelicaCraftClient.BODY_LAYER));
		this.glass = new DelicaModel(context.bakeLayer(DelicaCraftClient.GLASS_LAYER));
		this.wheels = new DelicaModel(context.bakeLayer(DelicaCraftClient.WHEEL_LAYER));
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

		tip(poseStack, state.offset, state.bodyPitch, state.bodyRoll);
		collector.submitModel(this.body, state, poseStack, RenderTypes.entityCutout(TEXTURE),
				state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		collector.submitModel(this.glass, state, poseStack, RenderTypes.entityTranslucent(TEXTURE),
				state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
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
	}

	/** The body sticks out of the hitbox, so cull against a larger box. */
	@Override
	protected AABB getBoundingBoxForCulling(DelicaEntity entity, float partialTicks) {
		return super.getBoundingBoxForCulling(entity, partialTicks).inflate(1.75, 1.5, 1.75);
	}
}
