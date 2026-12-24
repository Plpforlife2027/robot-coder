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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import robotcoder.ModContent;
import robotcoder.Robot;
import robotcoder.client.CodeScreen;
import robotcoder.lesson.Lesson;

/**
 * Not a test: it films the clip in the README. It only runs when asked for:
 * gradlew runClientGameTest -Ponly=ClipMaker, and then python tools/make_clip.py
 */
public class ClipMaker implements FabricClientGameTest {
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
			context.runOnClient(client -> client.options.chatVisibility().set(ChatVisiblity.HIDDEN));
			BlockPos player = onServer(() -> world.getConnection().getServerPlayer().blockPosition());
			onServer(() -> {
				robot = new Robot(ModContent.ROBOT, world.getConnection().getServerLevel());
				robot.snapTo(Vec3.atBottomCenterOf(player.north(5).west()), 90, 0);
				robot.setOwner(world.getConnection().getServerPlayer());
				robot.setLesson(Lesson.AGAIN_AND_AGAIN);
				robot.backpack().addItem(new ItemStack(Items.BRICKS, 4));
				world.getConnection().getServerLevel().addFreshEntity(robot);
				return robot.interact(world.getConnection().getServerPlayer(), InteractionHand.MAIN_HAND, Vec3.ZERO);
			});
			context.waitForScreen(CodeScreen.class);
			context.waitTicks(30);

			film(10);
			String[] lines = {"repeat 4", "place", "up", "end"};
			for (int i = 0; i < lines.length; i++) {
				if (i > 0) {
					enter();
					film(2);
				}
				for (char letter : lines[i].toCharArray()) {
					type(String.valueOf(letter));
					film(2);
				}
			}
			click("Run");
			for (int i = 0; i < 200 && onServer(robot::isBusy); i++) {
				film(2);
			}
			film(50);
			context.restoreDefaultGameOptions();
		}
	}

	/** Takes ten pictures for each second of the game. */
	private void film(int ticks) {
		for (int i = 0; i < ticks; i += 2) {
			context.waitTicks(2);
			context.takeScreenshot("clip");
		}
	}

	private void type(String text) {
		context.getInput().typeChars(text);
	}

	private void enter() {
		context.getInput().pressKey(InputConstants.KEY_RETURN);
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
		film(4);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		film(4);
	}

	private <T> T onServer(Supplier<T> question) {
		return world.getServer().computeOnServer(server -> question.get());
	}
}
