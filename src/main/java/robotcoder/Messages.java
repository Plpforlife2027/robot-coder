package robotcoder;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;
import robotcoder.lesson.Lesson;

/**
 * What the player's game (the client) and the world (the server) tell each other about robots.
 * Even when you play alone these are two separate parts of the program, and the screen only exists in the first.
 */
public final class Messages {
	public static final int LONGEST_CODE = 5000;
	private static final double REACH = 64;
	private static final StreamCodec<io.netty.buffer.ByteBuf, String> CODE = ByteBufCodecs.stringUtf8(LONGEST_CODE);

	/** World to player: show the code screen for this robot. Lesson 0 means that no lesson was chosen. */
	public record OpenScreen(int robotId, String code, int lesson) implements CustomPacketPayload {
		public static final Type<OpenScreen> TYPE = typeOf("open_screen");
		static final StreamCodec<RegistryFriendlyByteBuf, OpenScreen> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, OpenScreen::robotId, CODE, OpenScreen::code,
				ByteBufCodecs.VAR_INT, OpenScreen::lesson, OpenScreen::new);

		@Override
		public Type<OpenScreen> type() {
			return TYPE;
		}
	}

	/** World to player: the program ended. The line is 0 if the message isn't about a line. */
	public record Report(int robotId, int line, String text, Kind kind) implements CustomPacketPayload {
		public enum Kind { GOOD, HINT, PROBLEM }

		public static final Type<Report> TYPE = typeOf("report");
		static final StreamCodec<RegistryFriendlyByteBuf, Report> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, Report::robotId, ByteBufCodecs.VAR_INT, Report::line,
				ByteBufCodecs.STRING_UTF8, Report::text, ByteBufCodecs.VAR_INT.map(number -> Kind.values()[number], Kind::ordinal), Report::kind,
				Report::new);

		@Override
		public Type<Report> type() {
			return TYPE;
		}
	}

	/** Player to world: keep this code and the chosen lesson, and maybe run the code too. */
	public record SendCode(int robotId, String code, int lesson, boolean run) implements CustomPacketPayload {
		public static final Type<SendCode> TYPE = typeOf("send_code");
		static final StreamCodec<RegistryFriendlyByteBuf, SendCode> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, SendCode::robotId, CODE, SendCode::code,
				ByteBufCodecs.VAR_INT, SendCode::lesson, ByteBufCodecs.BOOL, SendCode::run, SendCode::new);

		@Override
		public Type<SendCode> type() {
			return TYPE;
		}
	}

	/** Player to world: the Stop button. */
	public record StopRobot(int robotId) implements CustomPacketPayload {
		public static final Type<StopRobot> TYPE = typeOf("stop_robot");
		static final StreamCodec<RegistryFriendlyByteBuf, StopRobot> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, StopRobot::robotId, StopRobot::new);

		@Override
		public Type<StopRobot> type() {
			return TYPE;
		}
	}

	private Messages() {
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(OpenScreen.TYPE, OpenScreen.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Report.TYPE, Report.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SendCode.TYPE, SendCode.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(StopRobot.TYPE, StopRobot.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(SendCode.TYPE, (message, context) -> {
			Robot robot = robotOf(context.player(), message.robotId());
			if (robot != null) {
				robot.setCode(message.code());
				robot.setLesson(Lesson.byNumber(message.lesson()));
				if (message.run()) {
					robot.run(message.code());
				}
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(StopRobot.TYPE, (message, context) -> {
			Robot robot = robotOf(context.player(), message.robotId());
			if (robot != null) {
				robot.stop();
			}
		});
	}

	/** Never trust a message from a player's game: it may only control a robot that is nearby and really theirs. */
	private static @Nullable Robot robotOf(ServerPlayer player, int robotId) {
		return player.level().getEntity(robotId) instanceof Robot robot && robot.isOwnedBy(player)
				&& robot.distanceToSqr(player) < REACH * REACH ? robot : null;
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(RobotCoder.MOD_ID, name));
	}
}
