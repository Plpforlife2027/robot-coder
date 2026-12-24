package robotcoder.test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;

/** Opens a new world, types /robot hello as the player and checks that the robot answers. */
public class HelloTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		List<String> messages = new CopyOnWriteArrayList<>();
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> messages.add(message.getString()));

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			context.runOnClient(client -> client.player.connection.sendCommand("robot hello"));

			// Fails the test by itself if the answer never comes.
			context.waitFor(client -> messages.contains("Beep boop! I'm ready to learn some code."));
			context.takeScreenshot("robot-hello");
		}
	}
}
