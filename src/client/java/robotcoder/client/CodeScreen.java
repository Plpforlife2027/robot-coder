package robotcoder.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import robotcoder.BlockNames;
import robotcoder.Messages;
import robotcoder.Robot;
import robotcoder.language.CodeProblem;
import robotcoder.language.Parser;
import robotcoder.lesson.Lesson;

/** Where a player writes a program for a robot. It covers only the left side, so you can watch the robot work. */
public class CodeScreen extends Screen {
	static final int EDGE = 6;
	private static final int BUTTON_COLUMN = 76;
	private static final int WIDEST = 290;

	static final int PANEL = 0xFF0B2229;
	static final int TITLE = 0xFFFFA640;
	static final int QUIET = 0xFFBFD3D4;
	private static final int GOAL = 0xFFF4EFE4;
	private static final int PROBLEM = 0xFFFFA79A;
	private static final int GOOD = 0xFF8DF0B0;

	private static final int GOAL_TOP = 30; // or the editor, if there is no lesson

	/** What each button says, and the code it adds. The "|" is where the cursor goes. */
	private static final String[][] SNIPPETS = {
			{"forward", "forward|"},
			{"turn left", "turn left|"},
			{"turn right", "turn right|"},
			{"up", "up|"},
			{"dig", "dig|"},
			{"place", "place|"},
			{"repeat ...", "repeat 3\n|\nend"},
			{"if ...", "if blocked\n|\nend"},
	};

	private final int robotId;
	private final @Nullable Lesson lesson;
	private String savedCode;
	private String code;
	private CodeEditor editor;
	private int panelWidth;
	private String message = "Write a program, then press Run.";
	private int messageColor = QUIET;

	/** Lesson 0 means no lesson. */
	public CodeScreen(int robotId, String code, int lessonNumber) {
		super(Component.literal(Lesson.byNumber(lessonNumber) instanceof Lesson lesson
				? lesson.number() + ". " + lesson.title : "Robot code"));
		lesson = Lesson.byNumber(lessonNumber);
		this.robotId = robotId;
		this.code = code;
		savedCode = code;
	}

	static int panelWidth(int screenWidth) {
		return Math.min(WIDEST, screenWidth * 2 / 3);
	}

	/** Minecraft calls this when the screen opens, and again when the window changes size. */
	@Override
	protected void init() {
		panelWidth = panelWidth(width);
		int editorWidth = panelWidth - BUTTON_COLUMN - 3 * EDGE - 6; // 6 for the scroll bar
		int goalLines = lesson == null ? 0 : font.split(Component.literal(lesson.goal), panelWidth - 2 * EDGE).size();
		int editorTop = GOAL_TOP + (goalLines == 0 ? 0 : goalLines * 9 + 4);
		int editorHeight = height - editorTop - 58;

		editor = addRenderableWidget(new CodeEditor(font, EDGE, editorTop, editorWidth, editorHeight));
		editor.setCode(code, code.length());
		editor.onEdit(() -> {
			code = editor.code();
			editor.markMistake(0); // they are fixing it
		});

		int column = panelWidth - BUTTON_COLUMN - EDGE;
		int rowHeight = Math.min(22, editorHeight / SNIPPETS.length);
		for (int i = 0; i < SNIPPETS.length; i++) {
			String snippet = SNIPPETS[i][1];
			addRenderableWidget(Button.builder(Component.literal(SNIPPETS[i][0]), button -> editor.insertSnippet(snippet))
					.bounds(column, editorTop + i * rowHeight, BUTTON_COLUMN, rowHeight - 2).build());
		}

		addRenderableWidget(Button.builder(Component.literal("Lessons"), button ->
						minecraft.gui.setScreen(new LessonScreen(robotId, code, lessonNumber())))
				.bounds(column, 6, BUTTON_COLUMN, 18).build());

		int buttonWidth = (panelWidth - 4 * EDGE) / 3;
		int buttonTop = height - EDGE - 20;
		addRenderableWidget(Button.builder(Component.literal("Run"), button -> run())
				.bounds(EDGE, buttonTop, buttonWidth, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Stop"), button -> stop())
				.bounds(2 * EDGE + buttonWidth, buttonTop, buttonWidth, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Close"), button -> onClose())
				.bounds(3 * EDGE + 2 * buttonWidth, buttonTop, buttonWidth, 20).build());
	}

	@Override
	protected void setInitialFocus() {
		setInitialFocus(editor);
	}

	private int lessonNumber() {
		return lesson == null ? 0 : lesson.number();
	}

	private void run() {
		editor.tidy();
		try {
			// Checking here as well means that a mistake shows up at once. The world checks it again.
			Parser.parse(code, BlockNames.all());
		} catch (CodeProblem problem) {
			showReport(problem.line(), problem.explanation(), Messages.Report.Kind.PROBLEM);
			return;
		}
		editor.markMistake(0);
		show("Running! Watch your robot.", GOOD);
		savedCode = code;
		ClientPlayNetworking.send(new Messages.SendCode(robotId, code, lessonNumber(), true));
	}

	private void stop() {
		show("Stopped.", QUIET);
		ClientPlayNetworking.send(new Messages.StopRobot(robotId));
	}

	/** Called when the robot has news, such as "Done!" or a problem on some line. */
	public void receive(Messages.Report report) {
		if (report.robotId() == robotId) {
			showReport(report.line(), report.text(), report.kind());
		}
	}

	private void showReport(int line, String text, Messages.Report.Kind kind) {
		editor.markMistake(line);
		show(line == 0 ? text : "Line " + line + ": " + text, switch (kind) {
			case GOOD -> GOOD;
			case HINT -> TITLE;
			case PROBLEM -> PROBLEM;
		});
	}

	public String message() {
		return message;
	}

	private void show(String text, int color) {
		message = text;
		messageColor = color;
	}

	@Override
	public void tick() {
		Robot robot = robot();
		if (robot == null) {
			onClose(); // it was packed up, or we are too far away
			return;
		}
		editor.markRunning(robot.runningLine());
		lookAt(robot, (float) panelWidth / width, 0.3F);
	}

	/**
	 * Turns the player's head so that the robot is visible beside the panel.
	 *
	 * @param toTheRight where the robot should be: 0 is the middle of the screen, 1 is the right edge
	 * @param speed how much of the way to turn now, where 1 is all of it
	 */
	private void lookAt(Robot robot, float toTheRight, float speed) {
		LocalPlayer player = minecraft.player;
		Vec3 way = robot.getBoundingBox().getCenter().subtract(player.getEyePosition());
		double tallHalf = Math.tan(Math.toRadians(minecraft.options.fov().get() / 2.0));
		double wideHalf = tallHalf * width / height;
		double besides = Math.toDegrees(Math.atan(toTheRight * wideHalf));

		float yaw = (float) (Math.toDegrees(Math.atan2(-way.x, way.z)) - besides);
		float pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
		player.setYRot(player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()) * speed);
		player.setXRot(Mth.lerp(speed, player.getXRot(), pitch));
	}

	private @Nullable Robot robot() {
		return minecraft.level != null && minecraft.level.getEntity(robotId) instanceof Robot robot ? robot : null;
	}

	/** Clicking a button selects it, but the next thing they type should still go into the program. */
	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		boolean handled = super.mouseClicked(event, doubleClick);
		if (minecraft.gui.screen() == this) { // the button may have opened another screen
			setFocused(editor);
		}
		return handled;
	}

	/** Ctrl + Enter also runs the program. */
	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.hasControlDownWithQuirk() && event.isConfirmation()) {
			run();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void removed() {
		Robot robot = robot();
		if (robot != null) {
			lookAt(robot, 0, 1); // so that another right-click opens this screen again
		}
		if (!code.equals(savedCode) && minecraft.getConnection() != null) {
			ClientPlayNetworking.send(new Messages.SendCode(robotId, code, lessonNumber(), false));
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false; // or the robot would stand still
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		graphics.fill(0, 0, panelWidth, height, PANEL);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.text(font, title, EDGE, 6, TITLE, false);

		Robot robot = robot();
		String carrying = robot == null || robot.backpackText().isEmpty() ? "nothing" : robot.backpackText();
		String line = font.plainSubstrByWidth("Backpack: " + carrying, panelWidth - BUTTON_COLUMN - 3 * EDGE);
		graphics.text(font, line, EDGE, 17, QUIET, false);

		if (lesson != null) {
			graphics.textWithWordWrap(font, Component.literal(lesson.goal), EDGE, GOAL_TOP, panelWidth - 2 * EDGE, GOAL, false);
		}
		graphics.textWithWordWrap(font, Component.literal(message), EDGE, height - 54, panelWidth - 2 * EDGE, messageColor, false);
	}
}
