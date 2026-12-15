package io.github.mircopergreffi.delicacraft.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.mircopergreffi.delicacraft.DelicaAttitude;
import io.github.mircopergreffi.delicacraft.DelicaEntity;
import io.github.mircopergreffi.delicacraft.client.RiderTilt;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leans riders together with the Delica they are sitting in. */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
	/** Height of a seated player's hips above their position. */
	private static final float HIP_HEIGHT = 0.7F;

	@Inject(
			method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
			at = @At("TAIL"))
	private void delicacraft$readTilt(LivingEntity entity, LivingEntityRenderState state, float partialTicks, CallbackInfo info) {
		RiderTilt tilt = null;
		if (entity.getVehicle() instanceof DelicaEntity delica) {
			DelicaAttitude attitude = delica.getAttitude();
			tilt = new RiderTilt(delica.getYRot(partialTicks), attitude.bodyPitch(partialTicks), attitude.bodyRoll(partialTicks),
					delica.getSeatOf(entity) == DelicaEntity.DRIVER_SEAT, attitude.steering(partialTicks));
		}
		state.setData(RiderTilt.KEY, tilt); // always, as render states are reused
	}

	@Inject(
			method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",
			at = @At("HEAD"))
	private void delicacraft$applyTilt(LivingEntityRenderState state, PoseStack poseStack, float bodyRot, float scale, CallbackInfo info) {
		RiderTilt tilt = state.getData(RiderTilt.KEY);
		if (tilt == null) {
			return;
		}
		poseStack.translate(0.0F, HIP_HEIGHT, 0.0F);
		poseStack.rotateDegrees(Axis.YP, -tilt.yRot());
		poseStack.rotateDegrees(Axis.XP, -tilt.pitch());
		poseStack.rotateDegrees(Axis.ZP, tilt.roll());
		poseStack.rotateDegrees(Axis.YP, tilt.yRot());
		poseStack.translate(0.0F, -HIP_HEIGHT, 0.0F);
	}
}
