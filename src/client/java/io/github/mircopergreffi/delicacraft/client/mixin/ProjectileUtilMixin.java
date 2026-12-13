package io.github.mircopergreffi.delicacraft.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.mircopergreffi.delicacraft.DelicaEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets the crosshair hit the nose and tail of a Delica, which lie outside its hitbox. */
@Mixin(ProjectileUtil.class)
abstract class ProjectileUtilMixin {
	@WrapOperation(
			method = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
	private static AABB delicacraft$pickWholeVehicle(Entity entity, Operation<AABB> original,
			@Local(argsOnly = true, ordinal = 0) Vec3 from, @Local(argsOnly = true, ordinal = 1) Vec3 to) {
		AABB result = original.call(entity);
		if (!(entity instanceof DelicaEntity delica)) {
			return result;
		}

		// Of the three boxes, use the one the line of sight reaches first.
		double nearest = Double.MAX_VALUE;
		for (AABB box : delica.getFootprint()) {
			double distance = box.clip(from, to).map(from::distanceToSqr).orElse(Double.MAX_VALUE);
			if (distance < nearest) {
				nearest = distance;
				result = box;
			}
		}
		return result;
	}
}
