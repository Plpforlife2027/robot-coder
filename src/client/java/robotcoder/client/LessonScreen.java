package robotcoder.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import robotcoder.LessonProgress;
import robotcoder.Messages;
import robotcoder.lesson.Lesson;

/** The list of lessons. Choosing one goes back to the code screen, which then shows the goal. */
public class LessonScreen extends Screen {
	private static final int ROW = 58;

	private final int robotId;
	private final String code;
	private final int lesson;

	public LessonScreen(int robotId, String code, int lesson) {
		super(Component.literal("Lessons"));
		this.robotId = robotId;
		this.code = code;
		this.lesson = lesson;
	}

	@Override
	protected void init() {
		int buttonWidth = CodeScreen.panelWidth(width) - 2 * CodeScreen.EDGE;
		for (Lesson choice : Lesson.values()) {
			String done = LessonProgress.isDone(minecraft.player, choice) ? "  (done!)" : "";
			addRenderableWidget(Button.builder(Component.literal(choice.number() + ". " + choice.title + done), button -> choose(choice))
					.bounds(CodeScreen.EDGE, rowTop(choice), buttonWidth, 20).build());
		}
		addRenderableWidget(Button.builder(Component.literal("No lesson, just build"), button -> choose(null))
				.bounds(CodeScreen.EDGE, height - CodeScreen.EDGE - 20, buttonWidth, 20).build());
	}

	private static int rowTop(Lesson lesson) {
		return 24 + lesson.ordinal() * ROW;
	}

	private void choose(@Nullable Lesson choice) {
		int number = choice == null ? 0 : choice.number();
		ClientPlayNetworking.send(new Messages.SendCode(robotId, code, number, false));
		minecraft.gui.setScreen(new CodeScreen(robotId, code, number));
	}

	/** Escape goes back without changing the lesson. */
	@Override
	public void onClose() {
		minecraft.gui.setScreen(new CodeScreen(robotId, code, lesson));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		graphics.fill(0, 0, CodeScreen.panelWidth(width), height, CodeScreen.PANEL);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.text(font, title, CodeScreen.EDGE, 8, CodeScreen.TITLE, false);
		for (Lesson choice : Lesson.values()) {
			graphics.textWithWordWrap(font, Component.literal(choice.goal), CodeScreen.EDGE + 2, rowTop(choice) + 23,
					CodeScreen.panelWidth(width) - 2 * CodeScreen.EDGE - 4, CodeScreen.QUIET, false);
		}
	}
}
