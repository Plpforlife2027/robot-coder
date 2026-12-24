package robotcoder;

import java.util.Comparator;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Controls your nearest robot from chat: /robot forward 3, /robot dig, /robot run and so on. */
final class RobotCommand {
	private static final double REACH = 64;
	private static final int MAX_TIMES = 64;

	private RobotCommand() {
	}

	static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		var robot = Commands.literal("robot")
				.then(Commands.literal("hello").executes(context -> {
					context.getSource().sendSuccess(() -> Component.literal(RobotCoder.greeting()), false);
					return 1; // 1 tells Minecraft that the command worked
				}))
				.then(Commands.literal("stop").executes(RobotCommand::stop))
				// Chat has only one line, so ";" starts a new one: /robot run repeat 3; forward; end
				.then(Commands.literal("run").then(Commands.argument("code", StringArgument.greedyString())
						.executes(RobotCommand::runProgram)));

		// One command for each action, so a new action gets its command for free.
		for (RobotAction action : RobotAction.values()) {
			robot.then(Commands.literal(action.word())
					.executes(context -> run(context, action, 1))
					.then(Commands.argument("times", IntegerArgument.integer(1, MAX_TIMES))
							.executes(context -> run(context, action, IntegerArgument.getInteger(context, "times")))));
		}
		dispatcher.register(robot);
	}

	private static int run(CommandContext<CommandSourceStack> context, RobotAction action, int times)
			throws CommandSyntaxException {
		Robot robot = nearestRobot(context);
		if (robot == null) {
			return 0;
		}
		if (robot.isRunningProgram()) {
			context.getSource().sendFailure(Component.literal("Your robot is running a program. Use /robot stop first."));
			return 0;
		}
		for (int i = 0; i < times; i++) {
			if (!robot.addAction(action)) {
				context.getSource().sendFailure(Component.literal("That's too many things for one robot to remember!"));
				return 0;
			}
		}
		return 1;
	}

	private static int runProgram(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Robot robot = nearestRobot(context);
		String code = StringArgument.getString(context, "code").replace(';', '\n');
		return robot != null && robot.run(code) ? 1 : 0;
	}

	private static int stop(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Robot robot = nearestRobot(context);
		if (robot == null) {
			return 0;
		}
		robot.stop();
		return 1;
	}

	private static Robot nearestRobot(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		Robot nearest = player.level()
				.getEntitiesOfClass(Robot.class, player.getBoundingBox().inflate(REACH), robot -> robot.isOwnedBy(player))
				.stream()
				.min(Comparator.comparingDouble(robot -> robot.distanceToSqr(player)))
				.orElse(null);
		if (nearest == null) {
			context.getSource().sendFailure(Component.literal("You have no robot nearby. Place one first."));
		}
		return nearest;
	}
}
