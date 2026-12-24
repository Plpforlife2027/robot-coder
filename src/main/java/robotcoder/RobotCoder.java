package robotcoder;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Where the mod starts. Fabric calls onInitialize once, while Minecraft is loading. */
public class RobotCoder implements ModInitializer {
	public static final String MOD_ID = "robot_coder";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModContent.register();
		Messages.register();
		LessonProgress.register();
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
				RobotCommand.register(dispatcher));

		LOGGER.info("Robot Coder is ready");
	}

	static String greeting() {
		return "Beep boop! I'm ready to learn some code.";
	}
}
