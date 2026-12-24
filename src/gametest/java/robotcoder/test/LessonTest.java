package robotcoder.test;

import java.util.function.Supplier;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import robotcoder.ModContent;
import robotcoder.Robot;
import robotcoder.client.CodeEditor;
import robotcoder.client.CodeScreen;

/** Does the three lessons with keyboard and mouse, as a kid would: first wrong, then right. */
public class LessonTest implements FabricClientGameTest {
	private ClientGameTestContext context;
	private TestSingleplayerContext world;
	private Robot robot;
	private BlockPos home;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			this.world = world;
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("time set noon");
			world.getServer().runCommand("gamerule spawn_mobs false");
			BlockPos player = onServer(() -> world.getConnection().getServerPlayer().blockPosition());
			home = player.north(3);
			onServer(() -> {
				robot = new Robot(ModContent.ROBOT, world.getConnection().getServerLevel());
				robot.snapTo(Vec3.atBottomCenterOf(home), 180, 0);
				robot.setOwner(world.getConnection().getServerPlayer());
				return world.getConnection().getServerLevel().addFreshEntity(robot);
			});
			world.getServer().runCommand("tp @p %d.5 %d %d.5 180 28".formatted(player.getX(), player.getY(), player.getZ()));
			context.waitTicks(10);
			openScreen();

			click("Lessons");
			context.takeScreenshot("lesson-list");
			click("1. First steps");
			check("The goal is shown", "1. First steps", context.computeOnClient(client -> client.gui.screen().getTitle().getString()));
			program("forward 3", "back 3");
			click("Run");
			waitForMessage("Your robot came back without turning around. Turning left twice does that.");
			context.takeScreenshot("lesson-hint");
			program("forward 3", "turn left", "turn left", "forward 3");
			click("Run");
			waitForMessage("You finished lesson 1! Press Lessons for another one.");
			context.takeScreenshot("lesson-finished");

			click("Lessons");
			click("2. Again and again");
			program("repeat 4", "place", "up", "end");
			click("Run");
			waitForMessage("Line 2: I have no blocks to place. Right-click me with some blocks.");
			onServer(() -> robot.backpack().addItem(new ItemStack(Items.BRICKS, 4)));
			click("Run");
			waitForMessage("You finished lesson 2! Press Lessons for another one.");

			// Picking the robot up and putting it down again keeps the program and the lesson.
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(3);
			String before = onServer(() -> {
				var owner = world.getConnection().getServerPlayer();
				var level = world.getConnection().getServerLevel();
				robot.hurtServer(level, level.damageSources().playerAttack(owner), 1);
				var item = level.getEntitiesOfClass(ItemEntity.class, robot.getBoundingBox().inflate(3),
						drop -> drop.getItem().is(ModContent.ROBOT_ITEM)).getFirst();
				owner.getInventory().clearContent();
				owner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, item.getItem().copy());
				item.discard();
				return "packed";
			});
			check("Packed up", "packed", before);
			world.getServer().runCommand("tp @p %d.5 %d %d.5 90 28".formatted(player.getX(), player.getY(), player.getZ()));
			context.waitTicks(10);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitTicks(10);
			robot = onServer(() -> world.getConnection().getServerLevel().getEntitiesOfClass(Robot.class,
					world.getConnection().getServerPlayer().getBoundingBox().inflate(16)).getFirst());
			world.getServer().runCommand("clear @p");
			context.waitTicks(5);
			openScreen();
			check("The program came along", "repeat 4\n  place\n  up\nend", code());
			check("The lesson came along", "2. Again and again", context.computeOnClient(client -> client.gui.screen().getTitle().getString()));

			click("Lessons");
			context.takeScreenshot("lesson-list-done");
			click("3. Look first");
			BlockPos stone = onServer(() -> robot.blockPosition().relative(robot.getDirection(), 3));
			world.getServer().runCommand("setblock %d %d %d stone".formatted(stone.getX(), stone.getY(), stone.getZ()));
			program("repeat 6", "if blocked", "dig", "end", "forward", "end");
			click("Run");
			context.waitTicks(30);
			context.takeScreenshot("lesson-three");
			waitForMessage("You finished lesson 3! That was the last one. Now build anything you like!");

			// Without a lesson, a program is just done.
			click("Lessons");
			click("No lesson, just build");
			check("No lesson", "Robot code", context.computeOnClient(client -> client.gui.screen().getTitle().getString()));
			program("turn left");
			click("Run");
			waitForMessage("Done!");

			// In the smallest window, nothing may overlap.
			click("Lessons");
			context.runOnClient(client -> client.gui.screen().resize(320, 240));
			context.takeScreenshot("lesson-list-small");
			click("3. Look first  (done!)");
			context.runOnClient(client -> client.gui.screen().resize(320, 240));
			context.takeScreenshot("lesson-small");
		}
	}

	/** Replaces the program. */
	private void program(String... lines) {
		selectAll();
		type(lines[0]);
		for (int i = 1; i < lines.length; i++) {
			enter();
			type(lines[i]);
		}
	}

	private void openScreen() {
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(CodeScreen.class);
		context.waitTicks(2);
	}

	private void type(String text) {
		context.getInput().typeChars(text);
	}

	private void enter() {
		context.getInput().pressKey(InputConstants.KEY_RETURN);
	}

	private void selectAll() {
		pressWithControl(InputConstants.KEY_A, 'a');
	}

	/** The test keyboard can hold Ctrl down, but doesn't tell the next key about it, so this goes to the screen directly. */
	private void pressWithControl(int key, int letter) {
		int leftControl = 64;
		context.runOnClient(client -> client.gui.screen().keyPressed(new KeyEvent(key, letter, leftControl, false)));
		context.waitTick();
	}

	/** Moves the mouse to a button and clicks. */
	private void click(String label) {
		double[] spot = context.computeOnClient(client -> {
			AbstractWidget button = client.gui.screen().children().stream()
					.filter(child -> child instanceof Button b && b.getMessage().getString().equals(label))
					.map(child -> (AbstractWidget) child).findFirst().orElseThrow();
			double scale = client.getWindow().getGuiScale();
			return new double[] {(button.getX() + button.getWidth() / 2.0) * scale, (button.getY() + button.getHeight() / 2.0) * scale};
		});
		context.getInput().setCursorPos(spot[0], spot[1]);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private void waitForMessage(String text) {
		context.waitFor(client -> ((CodeScreen) client.gui.screen()).message().equals(text), 400);
	}

	private String code() {
		return context.computeOnClient(client -> editor(client).code());
	}

	private static CodeEditor editor(Minecraft client) {
		return client.gui.screen().children().stream().filter(child -> child instanceof CodeEditor)
				.map(child -> (CodeEditor) child).findFirst().orElseThrow();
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
