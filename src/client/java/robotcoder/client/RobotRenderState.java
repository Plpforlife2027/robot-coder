package robotcoder.client;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

/** What the drawing code needs to know about one robot in one frame. */
public class RobotRenderState extends EntityRenderState {
	public float yRot;
	public boolean working;
}
