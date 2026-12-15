package io.github.mircopergreffi.delicacraft.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;

/** The body or the glass; turns the steering wheel if it has one. */
public class DelicaModel extends EntityModel<DelicaRenderState> {
	private final ModelPart steeringWheel;

	public DelicaModel(ModelPart root) {
		super(root);
		this.steeringWheel = root.hasChild("steering_column")
				? root.getChild("steering_column").getChild("steering_wheel")
				: null;
	}

	@Override
	public void setupAnim(DelicaRenderState state) {
		super.setupAnim(state);
		if (this.steeringWheel != null) {
			this.steeringWheel.zRot = state.steering * DriverHands.MAX_WHEEL_TURN;
		}
	}
}
