package robotcoder.test;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import robotcoder.ModContent;
import robotcoder.Robot;
import robotcoder.RobotAction;

/** Plays the mod like a person would: places a robot, gives it commands and checks what it did in the world. */
public class RobotTest implements FabricClientGameTest {
	private final List<String> messages = new CopyOnWriteArrayList<>();
	private ClientGameTestContext context;
	private TestSingleplayerContext world;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> messages.add(message.getString()));

		TestWorldSave save;
		BlockPos home;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			this.world = world;
			world.getConnection().waitForChunksRender();
			server("time set noon");
			server("gamerule spawn_mobs false");

			// Stand still, face north and look down a little.
			BlockPos player = onServer(() -> world.getConnection().getServerPlayer().blockPosition());
			home = player.north(3);
			stand(player, 28);
			server("give @p robot_coder:robot");
			context.waitTicks(10);

			placeByRightClick();
			check("The robot stands three blocks in front of the player", home, cell());
			check("It looks the same way as the player", Direction.NORTH, facing());
			context.waitTicks(10);
			context.takeScreenshot("robot-placed");

			// Hand it blocks with a real right-click, and look at its face.
			server("item replace entity @p weapon.mainhand with bricks 16");
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyUse);
			expectMessage("Robot: Thanks! I got 16 blocks.");
			check("Blocks given by right-click", 16, carrying(Items.BRICKS));
			check("The player's hand is empty now", true,
					onServer(() -> world.getConnection().getServerPlayer().getMainHandItem().isEmpty()));
			onServer(() -> robot().backpack().removeAllItems());
			say("robot left 2");
			waitUntilDone();
			stand(home.south(2), 28);
			context.waitTicks(10);
			context.takeScreenshot("robot-face");
			stand(player, 28);
			say("robot right 2");
			waitUntilDone();
			check("Two lefts and two rights cancel out", Direction.NORTH, facing());

			check("The crafting recipe was loaded", true, onServer(() -> world.getConnection().getServerLevel()
					.recipeAccess().byKey(net.minecraft.resources.ResourceKey.create(
							net.minecraft.core.registries.Registries.RECIPE,
							net.minecraft.resources.Identifier.fromNamespaceAndPath("robot_coder", "robot"))).isPresent()));

			say("robot forward 2");
			waitUntilDone();
			check("forward 2", home.north(2), cell());

			say("robot right");
			say("robot forward");
			waitUntilDone();
			check("right, then forward: position", home.north(2).east(), cell());
			check("right, then forward: direction", Direction.EAST, facing());

			say("robot back");
			say("robot left");
			say("robot up");
			waitUntilDone();
			check("back, left, up: position", home.north(2).above(), cell());
			check("back, left, up: direction", Direction.NORTH, facing());
			say("robot down");
			waitUntilDone();
			check("down", home.north(2), cell());

			messages.clear();
			say("robot down");
			expectMessage("Robot: I can't go down. Grass Block is in the way.");

			say("robot place");
			expectMessage("Robot: I have no blocks to place. Right-click me with some blocks.");

			BlockPos front = home.north(3);
			onServer(() -> robot().backpack().addItem(new ItemStack(Items.TORCH, 5)));
			say("robot place");
			waitUntilDone();
			check("place", Blocks.TORCH, block(front));
			check("Placing used one torch", 4, carrying(Items.TORCH));

			// dig the torch, put a stone there, then dig that too
			say("robot dig");
			waitUntilDone();
			check("dig a torch", Blocks.AIR, block(front));
			check("The torch is back in the backpack", 5, carrying(Items.TORCH));
			server("setblock %d %d %d stone".formatted(front.getX(), front.getY(), front.getZ()));
			messages.clear();
			say("robot forward");
			expectMessage("Robot: I can't go forward. Stone is in the way.");
			say("robot dig");
			context.waitTicks(6);
			context.takeScreenshot("robot-digging");
			waitUntilDone();
			check("dig stone", Blocks.AIR, block(front));
			check("Digging stone gives cobblestone", 1, carrying(Items.COBBLESTONE));

			server("setblock %d %d %d bedrock".formatted(front.getX(), front.getY(), front.getZ()));
			say("robot dig");
			expectMessage("Robot: Bedrock is too hard for me to dig.");
			server("setblock %d %d %d chest".formatted(front.getX(), front.getY(), front.getZ()));
			say("robot dig");
			expectMessage("Robot: That's a Chest. I won't dig it, there might be something inside.");
			check("The chest is still there", Blocks.CHEST, block(front));
			server("setblock %d %d %d air".formatted(front.getX(), front.getY(), front.getZ()));

			// A problem clears the rest of the list: it can't go down, so it must not go up either.
			onServer(() -> robot().addAction(RobotAction.DOWN) && robot().addAction(RobotAction.UP));
			context.waitTicks(15);
			waitUntilDone();
			check("Nothing happens after a problem", home.north(2), cell());

			// Stopping finishes the step it is doing, so it never ends up between two blocks.
			say("robot up 5");
			say("robot stop");
			waitUntilDone();
			check("stop", home.north(2).above(), cell());
			say("robot down");
			waitUntilDone();

			// Build a wall: place a block, go up, and again.
			onServer(() -> robot().backpack().removeAllItems());
			onServer(() -> robot().backpack().addItem(new ItemStack(Items.BRICKS, 16)));
			for (int i = 0; i < 3; i++) {
				say("robot place");
				say("robot up");
			}
			waitUntilDone();
			for (int i = 0; i < 3; i++) {
				check("The wall is " + (i + 1) + " high", Blocks.BRICKS, block(front.above(i)));
			}
			context.takeScreenshot("robot-wall");

			save = world.getWorldSave();
			home = home.north(2).above(3);
		}

		// Close the world and open it again: the robot must still be ours, in place and carrying its bricks.
		try (TestSingleplayerContext world = save.open()) {
			this.world = world;
			world.getConnection().waitForChunksRender();
			check("After loading: position", home, cell());
			check("After loading: direction", Direction.NORTH, facing());
			check("After loading: bricks", 13, carrying(Items.BRICKS));
			say("robot up");
			waitUntilDone();
			check("After loading it still listens to its owner", home.above(), cell());

			// Stand next to it on a stone block, facing it, then hit it: that packs it up.
			BlockPos spot = cell().south(2);
			server("setblock %d %d %d stone".formatted(spot.getX(), spot.getY() - 1, spot.getZ()));
			stand(spot, 29);
			context.waitTicks(10);
			context.takeScreenshot("robot-on-wall");
			context.getInput().pressKey(options -> options.keyAttack);
			context.waitTicks(40);
			check("The player got the robot item back", 1, onServer(() ->
					world.getConnection().getServerPlayer().getInventory().countItem(ModContent.ROBOT_ITEM)
					+ world.getConnection().getServerLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
							world.getConnection().getServerPlayer().getBoundingBox().inflate(16),
							item -> item.getItem().is(ModContent.ROBOT_ITEM)).size()));
			messages.clear();
			context.runOnClient(client -> client.player.connection.sendCommand("robot up"));
			expectMessage("You have no robot nearby. Place one first.");
		}
	}

	private void placeByRightClick() {
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(5);
	}

	private void say(String command) {
		context.runOnClient(client -> client.player.connection.sendCommand(command));
		context.waitTicks(3);
	}

	/** Puts the player in the middle of a block, looking north and down by some degrees. */
	private void stand(BlockPos cell, int down) {
		Vec3 middle = Vec3.atBottomCenterOf(cell);
		server(String.format(Locale.ROOT, "tp @p %.1f %.1f %.1f 180 %d", middle.x, middle.y, middle.z, down));
	}

	private void server(String command) {
		world.getServer().runCommand(command);
	}

	private <T> T onServer(java.util.function.Supplier<T> question) {
		return world.getServer().computeOnServer(server -> question.get());
	}

	private Robot robot() {
		var player = world.getConnection().getServerPlayer();
		List<Robot> robots = player.level().getEntitiesOfClass(Robot.class, player.getBoundingBox().inflate(32));
		check("Number of robots", 1, robots.size());
		return robots.getFirst();
	}

	private void waitUntilDone() {
		for (int i = 0; i < 400 && onServer(() -> robot().isBusy()); i++) {
			context.waitTick();
		}
		check("The robot is still busy after 20 seconds", false, onServer(() -> robot().isBusy()));
	}

	private void expectMessage(String text) {
		context.waitFor(client -> messages.contains(text), 100);
	}

	private BlockPos cell() {
		return onServer(() -> robot().blockPosition());
	}

	private Direction facing() {
		return onServer(() -> robot().getDirection());
	}

	private Block block(BlockPos pos) {
		return onServer(() -> world.getConnection().getServerLevel().getBlockState(pos).getBlock());
	}

	private int carrying(net.minecraft.world.item.Item item) {
		return onServer(() -> robot().backpack().getItems().stream()
				.filter(stack -> stack.getItem() == item).mapToInt(ItemStack::getCount).sum());
	}

	private static void check(String what, Object expected, Object actual) {
		if (!expected.equals(actual)) {
			throw new AssertionError(what + ": expected " + expected + " but was " + actual);
		}
	}
}
