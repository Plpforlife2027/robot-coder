package robotcoder.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import robotcoder.Robot;
import robotcoder.RobotCoder;

/** Draws a robot: turns the model the right way and paints it with its picture. */
public class RobotRenderer extends EntityRenderer<Robot, RobotRenderState> {
	private static final Identifier TEXTURE =
			Identifier.fromNamespaceAndPath(RobotCoder.MOD_ID, "textures/entity/robot.png");

	private final RobotModel model;

	public RobotRenderer(EntityRendererProvider.Context context) {
		super(context);
		model = new RobotModel(context.bakeLayer(RobotModel.LAYER));
		shadowRadius = 0.45F;
	}

	@Override
	public RobotRenderState createRenderState() {
		return new RobotRenderState();
	}

	@Override
	public void extractRenderState(Robot robot, RobotRenderState state, float partialTicks) {
		super.extractRenderState(robot, state, partialTicks);
		state.yRot = robot.getYRot(partialTicks);
		state.working = robot.isWorking();
	}

	@Override
	public void submit(RobotRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		pose.pushPose();
		pose.rotateDegrees(Axis.YP, 180 - state.yRot);
		pose.scale(-1, -1, 1); // models are drawn upside down in Minecraft
		pose.translate(0, -1.501F, 0);
		collector.submitModel(model, state, pose, TEXTURE, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
