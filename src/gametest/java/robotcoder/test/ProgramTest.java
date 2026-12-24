package robotcoder.test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import robotcoder.ModContent;
import robotcoder.Robot;

/** Runs real programs in the real game and looks at what they built. */
public class ProgramTest implements FabricClientGameTest {
	private static final String HOUSE = """
			# a little house with an open front
			repeat 3
			  repeat 3
			    build wall
			  end
			  up
			  back 4
			  turn right
			end

			to build wall
			  repeat 4
			    back
			    if not carrying bricks
			      place oak planks
			    else
			      place bricks
			    end
			  end
			  turn right
			end
			""";

	private final List<String> messages = new CopyOnWriteArrayList<>();
	private ClientGameTestContext context;
	private TestSingleplayerContext world;
	private Robot robot;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> messages.add(message.getString()));

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			this.world = world;
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("time set noon");
			world.getServer().runCommand("gamerule spawn_mobs false");
			BlockPos player = onServer(() -> world.getConnection().getServerPlayer().blockPosition());
			BlockPos home = player.north(8);
			onServer(() -> {
				var owner = world.getConnection().getServerPlayer();
				robot = new Robot(ModContent.ROBOT, level());
				robot.snapTo(Vec3.atBottomCenterOf(home), 180, 0);
				robot.setOwner(owner);
				return level().addFreshEntity(robot);
			});
			world.getServer().runCommand("tp @p %d %d %d 180 25".formatted(player.getX(), player.getY() + 2, player.getZ() + 1));

			// Loops and questions about the world: walk to the wall, dig through it and stand on the other side.
			setBlock(home.north(3), Blocks.STONE);
			setBlock(home.north(4), Blocks.DIRT);
			run("repeat until blocked; forward; end; repeat until not blocked; if front is stone; dig; forward; else; dig; end; end; forward");
			finish("Robot: Done!");
			check("It dug through the wall", home.north(4), cell());
			check("Stone gave cobblestone", true, onServer(() -> robot.carrying("cobblestone")));
			check("Dirt gave dirt", true, onServer(() -> robot.carrying("dirt")));

			// A mistake in the program, and a problem in the world, both name the line.
			run("forward; plase torch");
			finish("Robot: Line 2: I don't know 'plase torch'. Did you mean 'place'?");
			check("A program with a mistake doesn't start", home.north(4), cell());
			run("back; place glowstone");
			finish("Robot: Line 2: I have no glowstone to place. Right-click me with some.");
			run("repeat 3; down; end");
			finish("Robot: Line 2: I can't go down. Grass Block is in the way.");

			// Stopping a program that never ends.
			run("repeat forever; turn left; end");
			context.waitTicks(30);
			check("It is still running", true, onServer(robot::isRunningProgram));
			command("robot forward");
			context.waitFor(client -> messages.contains("Your robot is running a program. Use /robot stop first."), 40);
			command("robot stop");
			context.waitTicks(15);
			check("It stopped", false, onServer(robot::isBusy));

			// A program in a book, given with a right-click.
			onServer(() -> {
				robot.snapTo(Vec3.atBottomCenterOf(home.offset(-2, 0, 2)), 0, 0); // facing the player
				robot.backpack().removeAllItems();
				robot.backpack().addItem(new ItemStack(Items.BRICKS, 24));
				robot.backpack().addItem(new ItemStack(Items.OAK_PLANKS, 64));
				ItemStack book = new ItemStack(Items.WRITABLE_BOOK);
				book.set(DataComponents.WRITABLE_BOOK_CONTENT, new WritableBookContent(List.of(
						Filterable.passThrough(HOUSE.substring(0, HOUSE.indexOf("to build"))),
						Filterable.passThrough(HOUSE.substring(HOUSE.indexOf("to build"))))));
				var owner = world.getConnection().getServerPlayer();
				owner.setItemInHand(InteractionHand.MAIN_HAND, book);
				return robot.interact(owner, InteractionHand.MAIN_HAND, Vec3.ZERO);
			});
			context.waitFor(client -> messages.contains("Robot: Running your program!"), 40);
			context.waitTicks(200);
			context.takeScreenshot("program-running");
			// The rest would take most of a minute, so let the robot take its steps without waiting in between.
			onServer(() -> {
				for (int i = 0; i < 2000 && robot.isBusy(); i++) {
					robot.tick();
				}
				return null;
			});
			finish("Robot: Done!");
			context.waitTicks(20);
			context.takeScreenshot("program-house");
			int bricks = 0;
			int planks = 0;
			for (BlockPos pos : BlockPos.betweenClosed(home.offset(-8, 0, -8), home.offset(8, 3, 8))) {
				Block block = onServer(() -> level().getBlockState(pos).getBlock());
				bricks += block == Blocks.BRICKS ? 1 : 0;
				planks += block == Blocks.OAK_PLANKS ? 1 : 0;
			}
			check("Bricks in the house", 24, bricks);
			check("Planks in the house", 12, planks);
		}
	}

	private void run(String code) {
		messages.clear();
		command("robot run " + code);
	}

	private void command(String command) {
		context.runOnClient(client -> client.player.connection.sendCommand(command));
		context.waitTicks(3);
	}

	/** Waits for the robot to stop, which must be with this message. */
	private void finish(String message) {
		for (int i = 0; i < 1200 && onServer(robot::isBusy); i++) {
			context.waitTick();
		}
		context.waitTicks(3);
		if (!messages.contains(message)) {
			throw new AssertionError("Expected '" + message + "' but the messages were " + messages);
		}
	}

	private ServerLevel level() {
		return world.getConnection().getServerLevel();
	}

	private void setBlock(BlockPos pos, Block block) {
		onServer(() -> level().setBlockAndUpdate(pos, block.defaultBlockState()));
	}

	private BlockPos cell() {
		return onServer(robot::blockPosition);
	}

	private <T> T onServer(Supplier<T> question) {
		return world.getServer().computeOnServer(server -> question.get());
	}

	private static void check(String what, Object expected, Object actual) {
		if (!expected.equals(actual)) {
			throw new AssertionError(what + ": expected " + expected + " but was " + actual);
		}
	}
}
