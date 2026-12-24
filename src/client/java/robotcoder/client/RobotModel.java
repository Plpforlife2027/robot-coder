package robotcoder.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import robotcoder.RobotCoder;

/** The robot's shape, built from boxes. In models, 16 units are one block, y = 24 is the ground and up is minus. */
public class RobotModel extends EntityModel<RobotRenderState> {
	public static final ModelLayerLocation LAYER =
			new ModelLayerLocation(Identifier.fromNamespaceAndPath(RobotCoder.MOD_ID, "robot"), "main");

	private final ModelPart leftArm;
	private final ModelPart rightArm;

	public RobotModel(ModelPart root) {
		super(root);
		leftArm = root.getChild("left_arm");
		rightArm = root.getChild("right_arm");
	}

	public static LayerDefinition createLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("body",
				CubeListBuilder.create().texOffs(0, 0).addBox(-4, 14, -5, 8, 7, 10), PartPose.ZERO);
		root.addOrReplaceChild("head",
				CubeListBuilder.create().texOffs(0, 17).addBox(-4, 10, -4, 8, 4, 8), PartPose.ZERO);
		root.addOrReplaceChild("antenna",
				CubeListBuilder.create().texOffs(40, 0).addBox(1.5F, 8, 1.5F, 1, 2, 1), PartPose.ZERO);
		root.addOrReplaceChild("left_track",
				CubeListBuilder.create().texOffs(0, 29).addBox(4, 20, -6, 3, 4, 12), PartPose.ZERO);
		root.addOrReplaceChild("right_track",
				CubeListBuilder.create().texOffs(0, 29).addBox(-7, 20, -6, 3, 4, 12), PartPose.ZERO);
		root.addOrReplaceChild("left_arm",
				CubeListBuilder.create().texOffs(32, 17).addBox(-1, -1, -6, 2, 2, 7), PartPose.offset(5, 16, -1));
		root.addOrReplaceChild("right_arm",
				CubeListBuilder.create().texOffs(32, 17).addBox(-1, -1, -6, 2, 2, 7), PartPose.offset(-5, 16, -1));
		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(RobotRenderState state) {
		super.setupAnim(state); // puts every part back in its place first
		if (state.working) {
			leftArm.xRot = Mth.sin(state.ageInTicks * 1.2F) * 0.7F;
			rightArm.xRot = -leftArm.xRot;
		}
	}
}
