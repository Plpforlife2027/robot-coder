package robotcoder;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

/** The robot as an item. Using it on a block puts the robot down there. */
public class RobotItem extends Item {
	public RobotItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Player player = context.getPlayer();
		if (player == null) {
			return InteractionResult.FAIL;
		}
		BlockPos cell = new BlockPlaceContext(context).getClickedPos();
		Vec3 spot = Vec3.atBottomCenterOf(cell);
		var box = ModContent.ROBOT.getDimensions().makeBoundingBox(spot);
		if (!context.getLevel().noCollision(null, box) || !context.getLevel().mayInteract(player, cell)) {
			return InteractionResult.FAIL;
		}

		if (context.getLevel() instanceof ServerLevel level) {
			Robot robot = new Robot(ModContent.ROBOT, level);
			// It looks the same way as the player, so "forward" means forward for both of them.
			robot.snapTo(spot, player.getDirection().toYRot(), 0);
			robot.setOwner(player);
			robot.remember(context.getItemInHand());
			level.addFreshEntity(robot);
			robot.playSound(SoundEvents.ARMOR_STAND_PLACE, 1, 1.2F);
		}
		context.getItemInHand().consume(1, player);
		return InteractionResult.SUCCESS;
	}
}
