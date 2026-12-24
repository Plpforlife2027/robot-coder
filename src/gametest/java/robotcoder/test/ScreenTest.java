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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import robotcoder.ModContent;
import robotcoder.Robot;
import robotcoder.client.CodeEditor;
import robotcoder.client.CodeScreen;

/** Uses the code screen like a player does: with a real keyboard and mouse. */
public class ScreenTest implements FabricClientGameTest {
	private ClientGameTestContext context;
	private TestSingleplayerContext world;
	private Robot robot;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			this.world = world;
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("time set noon");
			world.getServer().runCommand("gamerule spawn_mobs false");
			BlockPos player = onServer(() -> world.getConnection().getServerPlayer().blockPosition());
			BlockPos home = player.north(3);
			onServer(() -> {
				robot = new Robot(ModContent.ROBOT, world.getConnection().getServerLevel());
				robot.snapTo(Vec3.atBottomCenterOf(home), 180, 0);
				robot.setOwner(world.getConnection().getServerPlayer());
				robot.backpack().addItem(new ItemStack(Items.BRICKS, 24));
				return world.getConnection().getServerLevel().addFreshEntity(robot);
			});
			world.getServer().runCommand("tp @p %d.5 %d %d.5 180 28".formatted(player.getX(), player.getY(), player.getZ()));
			context.waitTicks(10);

			// Typing. Enter indents the next line, and "end" moves back when its line is finished.
			openScreen();
			context.takeScreenshot("screen-empty");
			type("# build a tower");
			enter();
			type("repeat 3");
			enter();
			type("place");
			enter();
			type("up");
			enter();
			type("end");
			enter();
			String tower = "# build a tower\nrepeat 3\n  place\n  up\nend\n";
			check("Typing a program", tower, code());

			// Running it, with the line it is on marked.
			click("Run");
			context.waitFor(client -> robot().runningLine() == 3, 60);
			context.waitTicks(25); // the player's view turns to the robot
			context.takeScreenshot("screen-running");
			waitForMessage("Done!");
			for (int i = 0; i < 3; i++) {
				int height = i;
				check("Tower block " + (i + 1), Blocks.BRICKS, onServer(() -> world.getConnection().getServerLevel()
						.getBlockState(home.north().above(height)).getBlock()));
			}
			context.waitFor(client -> robot().backpackText().equals("21 bricks"), 40);
			check("No line is marked at the end", 0, context.computeOnClient(client -> robot().runningLine()));

			// The code is still there after closing and opening the screen.
			onServer(() -> {
				robot.snapTo(Vec3.atBottomCenterOf(home), 180, 0);
				return null;
			});
			context.waitTicks(10);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null, 40);
			openScreen();
			check("The program was kept", tower, code());

			// A spelling mistake doesn't run, and its line is marked. Typing the fix clears the mark.
			selectAll();
			type("forward");
			enter();
			type("trun left");
			click("Run");
			context.waitTicks(3);
			check("Mistake", "Line 2: I don't know 'trun left'. Did you mean 'turn'?", message());
			check("Marked line", 2, mistakeLine());
			check("It didn't move", home, onServer(robot::blockPosition));
			context.takeScreenshot("screen-mistake");
			for (int i = 0; i < "trun left".length(); i++) {
				context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
			}
			type("turn left");
			check("The mark is gone", 0, mistakeLine());

			// A problem while running: there is a tower in front of the robot.
			click("Run");
			waitForMessage("Line 1: I can't go forward. Bricks is in the way.");
			check("Marked line", 1, mistakeLine());

			// Writing a program with only the mouse.
			selectAll();
			context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
			click("repeat ...");
			click("if ...");
			click("dig");
			check("Snippets go where the cursor is", "repeat 3\n  if blocked\n    dig\n  end\nend", code());
			click("forward");
			check("The next one goes on a new line", "repeat 3\n  if blocked\n    dig\n    forward\n  end\nend", code());
			context.takeScreenshot("screen-snippets");

			// Stop.
			selectAll();
			type("repeat forever");
			enter();
			type("turn left");
			enter();
			type("end");
			pressWithControl(InputConstants.KEY_RETURN, '\r');
			context.waitTicks(10);
			check("Ctrl + Enter runs it", true, onServer(robot::isRunningProgram));
			click("Stop");
			context.waitTicks(15);
			check("Stop button", false, onServer(robot::isBusy));

			// More lines than fit: the box scrolls to the cursor.
			selectAll();
			for (int i = 1; i <= 40; i++) {
				type("up 1 # " + i);
				enter();
			}
			type("down 1 # a very long line that goes on and on, much further than the box is wide");
			context.takeScreenshot("screen-scrolled");

			// Changes are kept even if you never pressed Run, and a smaller window still fits everything.
			String longCode = code();
			// (Only the screen gets smaller. Resizing the real window here made the graphics driver crash.)
			context.runOnClient(client -> client.gui.screen().resize(320, 240));
			context.waitTicks(5);
			check("Resizing keeps the code", longCode, code());
			context.takeScreenshot("screen-small");
			click("Close");
			context.waitTicks(5);
			// The test mouse jumps to the middle when the screen closes, and that turns the player. Look back.
			world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 180 28");
			context.waitTicks(5);
			openScreen();
			check("Kept without pressing Run", longCode, code());

			// If the robot disappears, so does the screen.
			onServer(() -> {
				robot.discard();
				return null;
			});
			context.waitFor(client -> client.gui.screen() == null, 40);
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

	private String message() {
		return context.computeOnClient(client -> ((CodeScreen) client.gui.screen()).message());
	}

	private String code() {
		return context.computeOnClient(client -> editor(client).code());
	}

	private int mistakeLine() {
		return context.computeOnClient(client -> editor(client).mistakeLine());
	}

	private static CodeEditor editor(Minecraft client) {
		return client.gui.screen().children().stream().filter(child -> child instanceof CodeEditor)
				.map(child -> (CodeEditor) child).findFirst().orElseThrow();
	}

	/** The robot as the player's game knows it. */
	private Robot robot() {
		return (Robot) Minecraft.getInstance().level.getEntity(robot.getId());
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
