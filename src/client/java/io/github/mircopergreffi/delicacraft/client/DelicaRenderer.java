package io.github.mircopergreffi.delicacraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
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

	public DelicaRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.body = new DelicaModel(context.bakeLayer(DelicaCraftClient.BODY_LAYER));
		this.glass = new DelicaModel(context.bakeLayer(DelicaCraftClient.GLASS_LAYER));
		this.shadowRadius = 1.6F;
	}

	@Override
	public void submit(DelicaRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		poseStack.rotateDegrees(Axis.YP, -state.yRot);
		if (state.hurtTime > 0.0F) {
			poseStack.rotateDegrees(Axis.ZP, Mth.sin(state.hurtTime) * state.hurtTime * state.damage / 40.0F * state.hurtDir);
		}
		poseStack.scale(-1.0F, -1.0F, 1.0F);
		collector.submitModel(this.body, state, poseStack, RenderTypes.entityCutout(TEXTURE),
				state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		collector.submitModel(this.glass, state, poseStack, RenderTypes.entityTranslucent(TEXTURE),
				state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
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
	}

	/** The body sticks out of the hitbox, so cull against a larger box. */
	@Override
	protected AABB getBoundingBoxForCulling(DelicaEntity entity, float partialTicks) {
		return super.getBoundingBoxForCulling(entity, partialTicks).inflate(1.75, 0.25, 1.75);
	}
}
