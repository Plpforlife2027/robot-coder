package robotcoder.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractTextAreaWidget;
import net.minecraft.client.gui.components.MultilineTextField;
import net.minecraft.client.gui.components.TextCursorUtils;
import net.minecraft.client.gui.components.Whence;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import robotcoder.Messages;
import robotcoder.language.Indentation;

/**
 * A text box made for code. Minecraft's own text field does the typing, copying and pasting; this adds line numbers,
 * tidy indentation, and colors for the line that is running or has a mistake.
 */
public class CodeEditor extends AbstractTextAreaWidget {
	private static final int LINE_HEIGHT = 9;
	private static final int GUTTER = 20;
	private static final int NO_WRAPPING = 100_000; // so that one line of code is always one line on the screen
	private static final int KEY_ENTER = 13;
	private static final int KEY_ENTER_ON_NUMBER_PAD = 1073741912;

	private static final int BACKGROUND = 0xFF07181D;
	private static final int GUTTER_COLOR = 0xFF0F2A32;
	private static final int BORDER = 0xFF2B4A51;
	private static final int BORDER_FOCUSED = 0xFFFFA640;
	private static final int TEXT = 0xFFF4EFE4;
	private static final int NOTE = 0xFF7FA3A8;
	private static final int NUMBER = 0xFF6F9298;
	private static final int MISTAKE = 0xFF8C2F26;
	private static final int RUNNING = 0xFF1F6B45;

	private final Font font;
	private final MultilineTextField text;
	private int mistakeLine; // 0 means none
	private int runningLine;
	private int scrolledRight;
	private long focusedSince = Util.getMillis();

	public CodeEditor(Font font, int x, int y, int width, int height) {
		super(x, y, width, height, Component.literal("Your program"), AbstractScrollArea.defaultSettings(LINE_HEIGHT));
		this.font = font;
		text = new MultilineTextField(font, NO_WRAPPING);
		text.setCharacterLimit(Messages.LONGEST_CODE);
		text.setCursorListener(this::showCursor);
	}

	// ---- The code ----

	public String code() {
		return text.value();
	}

	public void setCode(String code, int cursor) {
		text.setSelecting(false);
		text.setValue(code);
		text.seekCursor(Whence.ABSOLUTE, cursor);
	}

	public void onEdit(Runnable listener) {
		text.setValueListener(code -> listener.run());
	}

	/** Indents the program and keeps the cursor at the same letter. */
	public void tidy() {
		String before = code();
		String after = Indentation.tidy(before);
		if (after.equals(before)) {
			return;
		}
		int line = lineAt(before, text.cursor());
		int fromEnd = lineEnd(before, text.cursor()) - text.cursor();
		int start = lineStart(after, line);
		int end = lineEnd(after, start);
		setCode(after, Math.max(start, end - fromEnd));
	}

	/** Puts code on a line of its own at the cursor. The "|" in it is where the cursor goes. */
	public void insertSnippet(String snippet) {
		String code = code();
		int start = code.lastIndexOf('\n', text.cursor() - 1) + 1;
		int end = lineEnd(code, text.cursor());
		if (!code.substring(start, end).isBlank()) {
			snippet = "\n" + snippet;
			start = end;
		}
		String result = code.substring(0, start) + snippet.replace("|", "") + code.substring(end);
		if (result.length() <= Messages.LONGEST_CODE) {
			setCode(result, start + snippet.indexOf('|'));
			tidy();
		}
	}

	private static int lineAt(String code, int position) {
		return (int) code.substring(0, position).chars().filter(letter -> letter == '\n').count();
	}

	private static int lineStart(String code, int line) {
		int start = 0;
		for (int i = 0; i < line; i++) {
			start = code.indexOf('\n', start) + 1;
		}
		return start;
	}

	private static int lineEnd(String code, int position) {
		int end = code.indexOf('\n', position);
		return end == -1 ? code.length() : end;
	}

	// ---- Marked lines. Lines are counted from 1, and 0 means none. ----

	public void markMistake(int line) {
		mistakeLine = line;
		if (line > 0 && line <= text.getLineCount()) {
			text.setSelecting(false);
			text.seekCursor(Whence.ABSOLUTE, lineEnd(code(), lineStart(code(), line - 1)));
		}
	}

	public int mistakeLine() {
		return mistakeLine;
	}

	public void markRunning(int line) {
		if (line != runningLine) {
			runningLine = line;
			if (line > 0) {
				show(line - 1);
			}
		}
	}

	// ---- Keyboard and mouse ----

	@Override
	public boolean keyPressed(KeyEvent event) {
		boolean handled = text.keyPressed(event);
		if (event.shortcutKey() == KEY_ENTER || event.shortcutKey() == KEY_ENTER_ON_NUMBER_PAD) {
			tidy();
		}
		return handled;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (!isFocused() || !event.isAllowedChatCharacter()) {
			return false;
		}
		text.insertText(event.codepointAsString());
		return true;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (doubleClick) {
			text.selectWordAtCursor();
		} else {
			text.setSelecting(event.hasShiftDown());
			moveCursorTo(event);
		}
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dx, double dy) {
		text.setSelecting(true);
		moveCursorTo(event);
		text.setSelecting(event.hasShiftDown());
	}

	private void moveCursorTo(MouseButtonEvent event) {
		text.seekCursorToPoint(Math.max(0, event.x() - textLeft()), event.y() - getInnerTop() + scrollAmount());
	}

	@Override
	public boolean capturesInput() {
		return isVisible() && isFocused();
	}

	@Override
	public void setFocused(boolean focused) {
		super.setFocused(focused);
		focusedSince = Util.getMillis();
		Minecraft.getInstance().onTextInputFocusChange(this, focused); // lets the computer send us letters
	}

	// ---- Scrolling ----

	private void showCursor() {
		show(text.getLineAtCursor());

		String code = code();
		int start = code.lastIndexOf('\n', text.cursor() - 1) + 1;
		int cursorX = font.width(code.substring(start, text.cursor()));
		int visible = getWidth() - GUTTER - 2 * innerPadding();
		scrolledRight = Math.clamp(scrolledRight, Math.max(0, cursorX - visible), cursorX);
		if (cursorX <= visible) {
			scrolledRight = 0;
		}
	}

	private void show(int line) {
		double top = line * LINE_HEIGHT;
		double lowest = top + LINE_HEIGHT + totalInnerPadding() - getHeight();
		setScrollAmount(Math.clamp(scrollAmount(), Math.min(lowest, top), top));
	}

	private int textLeft() {
		return getX() + GUTTER + innerPadding() - scrolledRight;
	}

	@Override
	protected int getInnerHeight() {
		return text.getLineCount() * LINE_HEIGHT;
	}

	// ---- Drawing ----

	@Override
	protected void extractBackground(GuiGraphicsExtractor graphics) {
		graphics.fill(getX(), getY(), getRight(), getBottom(), BACKGROUND);
		graphics.fill(getX(), getY(), getX() + GUTTER, getBottom(), GUTTER_COLOR);
		graphics.outline(getX(), getY(), getWidth(), getHeight(), isFocused() ? BORDER_FOCUSED : BORDER);
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics) {
		String[] lines = code().split("\n", -1);
		int selectionLength = text.getSelectedText().length();
		int selectionStart = code().startsWith(text.getSelectedText(), text.cursor())
				? text.cursor() : text.cursor() - selectionLength;

		int lineStart = 0; // where this line starts in the code
		for (int i = 0; i < lines.length; i++) {
			int y = getInnerTop() + i * LINE_HEIGHT;
			if (withinContentAreaTopBottom(y, y + LINE_HEIGHT)) {
				drawLine(graphics, i + 1, lines[i], y);
				if (selectionLength > 0) {
					int from = Math.clamp(selectionStart - lineStart, 0, lines[i].length());
					int to = Math.clamp(selectionStart + selectionLength - lineStart, 0, lines[i].length());
					drawSelection(graphics, lines[i], from, to, y);
				}
			}
			lineStart += lines[i].length() + 1;
		}
		drawCursor(graphics);
	}

	private void drawLine(GuiGraphicsExtractor graphics, int number, String line, int y) {
		int color = number == mistakeLine ? MISTAKE : number == runningLine ? RUNNING : 0;
		if (color != 0) {
			graphics.fill(getX() + 1, y - 1, getRight() - 1, y + LINE_HEIGHT - 1, color);
		}

		clipToText(graphics);
		int note = line.indexOf('#');
		String instruction = note == -1 ? line : line.substring(0, note);
		graphics.text(font, instruction, textLeft(), y, TEXT, false);
		if (note != -1) {
			graphics.text(font, line.substring(note), textLeft() + font.width(instruction), y, NOTE, false);
		}
		graphics.disableScissor();

		String label = String.valueOf(number);
		graphics.text(font, label, getX() + GUTTER - 4 - font.width(label), y, color == 0 ? NUMBER : TEXT, false);
	}

	private void drawSelection(GuiGraphicsExtractor graphics, String line, int from, int to, int y) {
		if (from < to) {
			clipToText(graphics);
			int left = textLeft() + font.width(line.substring(0, from));
			int right = textLeft() + font.width(line.substring(0, to));
			graphics.textHighlight(left, y - 1, right, y + LINE_HEIGHT - 1, true);
			graphics.disableScissor();
		}
	}

	private void drawCursor(GuiGraphicsExtractor graphics) {
		if (!isFocused() || !TextCursorUtils.isCursorVisible(Util.getMillis() - focusedSince)) {
			return;
		}
		String code = code();
		int start = code.lastIndexOf('\n', text.cursor() - 1) + 1;
		int x = textLeft() + font.width(code.substring(start, text.cursor()));
		int y = getInnerTop() + lineAt(code, text.cursor()) * LINE_HEIGHT;
		graphics.fill(x, y - 1, x + 1, y + LINE_HEIGHT - 1, BORDER_FOCUSED);
	}

	/** Keeps long lines from being drawn over the line numbers. */
	private void clipToText(GuiGraphicsExtractor graphics) {
		int moved = (int) scrollAmount(); // everything here is drawn moved up by this much
		graphics.enableScissor(getX() + GUTTER + 1, getY() + 1 + moved, getRight() - 1, getBottom() - 1 + moved);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, Component.translatable("gui.narrate.editBox", getMessage(), code()));
	}
}
