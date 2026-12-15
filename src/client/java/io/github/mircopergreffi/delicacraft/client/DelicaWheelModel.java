package io.github.mircopergreffi.delicacraft.client;

import io.github.mircopergreffi.delicacraft.DelicaDynamics;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;

/** The four wheels and their springs, each moving on its own. */
public class DelicaWheelModel extends EntityModel<DelicaRenderState> {
	/** Front left, front right, rear left, rear right. */
	private static final String[] CORNERS = {"fl", "fr", "rl", "rr"};
	/** Length of a spring at rest, from its mounting down to the hub, in model pixels. */
	private static final float SPRING_LENGTH = 5.0F;
	private static final float MAX_STEER = (float) DelicaDynamics.MAX_STEER;

	private final ModelPart[] wheels = new ModelPart[4];
	private final ModelPart[] springs = new ModelPart[4];
	private final ModelPart[] chains = new ModelPart[4];

	public DelicaWheelModel(ModelPart root) {
		super(root);
		for (int i = 0; i < 4; i++) {
			this.wheels[i] = root.getChild("wheel_" + CORNERS[i]);
			this.springs[i] = root.getChild("strut_" + CORNERS[i]);
			this.chains[i] = this.wheels[i].getChild("chain_" + CORNERS[i]);
		}
	}

	@Override
	public void setupAnim(DelicaRenderState state) {
		super.setupAnim(state); // back to the resting pose
		for (int i = 0; i < 4; i++) {
			float travel = state.travel[i] * 16.0F;
			this.wheels[i].y -= travel; // model y points down
			// Rolls around its axle first, then the front ones turn with the steering.
			this.wheels[i].xRot = -state.spin[i];
			this.chains[i].visible = state.chains[i];
			this.wheels[i].yRot = i < 2 ? state.steering * MAX_STEER : 0.0F;
			this.springs[i].yScale = Math.max(0.2F, (SPRING_LENGTH - travel) / SPRING_LENGTH);
		}
	}
}
