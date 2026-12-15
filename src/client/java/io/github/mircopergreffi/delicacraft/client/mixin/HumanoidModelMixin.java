package io.github.mircopergreffi.delicacraft.client.mixin;

import io.github.mircopergreffi.delicacraft.client.DriverHands;
import io.github.mircopergreffi.delicacraft.client.RiderTilt;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Puts a driver's hands on the steering wheel; armour and sleeves follow the arms. */
@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {
	@Shadow
	@Final
	public ModelPart rightArm;

	@Shadow
	@Final
	public ModelPart leftArm;

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
	private void delicacraft$holdTheWheel(HumanoidRenderState state, CallbackInfo info) {
		RiderTilt tilt = state.getData(RiderTilt.KEY);
		if (tilt == null || !tilt.driving() || state.isUsingItem) {
			return;
		}
		delicacraft$point(this.leftArm, DriverHands.armRotation(true, tilt.steering(), 0.0F).getEulerAnglesZYX(new Vector3f()));
		delicacraft$point(this.rightArm, DriverHands.armRotation(false, tilt.steering(), 0.0F).getEulerAnglesZYX(new Vector3f()));
	}

	@org.spongepowered.asm.mixin.Unique
	private static void delicacraft$point(ModelPart arm, Vector3f angles) {
		arm.xRot = angles.x;
		arm.yRot = angles.y;
		arm.zRot = angles.z;
	}
}
