package robotcoder;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.stream.Collectors;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import robotcoder.language.CodeProblem;
import robotcoder.language.Parser;
import robotcoder.language.Program;
import robotcoder.language.Runner;
import robotcoder.language.Senses;
import robotcoder.language.Step;
import robotcoder.lesson.Journey;
import robotcoder.lesson.Lesson;
import robotcoder.Messages.Report;

/**
 * A robot that lives on the block grid. It does one step at a time: first the steps on its to-do list (from chat
 * commands), then those of the program it is running. If something is in the way it stops, forgets the rest and
 * tells its owner why.
 */
public class Robot extends Entity implements Senses {
	public static final int MAX_TO_DO = 1000;
	/** Enough for every lesson, and "repeat forever" can't fill up the memory. */
	private static final int MOST_LESSON_STEPS = 1000;
	private static final int BACKPACK_SLOTS = 9;

	/** Sent to every player's game, so the arms can swing while the robot works. */
	private static final EntityDataAccessor<Boolean> WORKING =
			SynchedEntityData.defineId(Robot.class, EntityDataSerializers.BOOLEAN);

	/** Also sent, so the code screen can show which line the robot is on and what it carries. */
	private static final EntityDataAccessor<Integer> RUNNING_LINE =
			SynchedEntityData.defineId(Robot.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<String> BACKPACK_TEXT =
			SynchedEntityData.defineId(Robot.class, EntityDataSerializers.STRING);

	private final Queue<Step> toDo = new ArrayDeque<>();
	private @Nullable Runner program;
	private @Nullable Program understood; // the same program as a tree, for the lessons
	private final List<Step> programSteps = new ArrayList<>();
	private final SimpleContainer backpack = new SimpleContainer(BACKPACK_SLOTS) {
		@Override
		public void setChanged() {
			super.setChanged();
			entityData.set(BACKPACK_TEXT, describeBackpack());
		}
	};
	private String code = "";
	private @Nullable Lesson lesson;
	private @Nullable UUID owner;

	// The step happening right now, and where it started.
	private @Nullable Step current;
	private int ticksDone;
	private BlockPos startCell = BlockPos.ZERO;
	private BlockPos endCell = BlockPos.ZERO;
	private Direction startFacing = Direction.NORTH;

	public Robot(EntityType<? extends Robot> type, Level level) {
		super(type, level);
	}

	// ---- What other code can ask of a robot ----

	/** Adds an action to the end of the to-do list. Returns false if the list is full. */
	public boolean addAction(RobotAction action) {
		return toDo.size() < MAX_TO_DO && toDo.add(new Step(action, null, 0));
	}

	/** Reads a program and starts it, instead of whatever the robot was doing. Returns false if it has a mistake. */
	public boolean run(String code) {
		try {
			Program newProgram = Parser.parse(code, BlockNames.all());
			stop();
			understood = newProgram;
			program = new Runner(newProgram);
			programSteps.clear();
			return true;
		} catch (CodeProblem problem) {
			giveUp(problem.line(), problem.explanation());
			return false;
		}
	}

	/** Forgets what it has to do. The step happening right now still finishes, so it never stops between blocks. */
	public void stop() {
		toDo.clear();
		program = null;
		entityData.set(RUNNING_LINE, 0);
	}

	public boolean isBusy() {
		return current != null || !toDo.isEmpty() || program != null;
	}

	public boolean isRunningProgram() {
		return program != null;
	}

	/** The code shown when the owner opens the code screen. */
	public void setCode(String code) {
		this.code = code;
	}

	/** The lesson to check when a program ends, or null for none. */
	public void setLesson(@Nullable Lesson lesson) {
		this.lesson = lesson;
	}

	private int lessonNumber() {
		return lesson == null ? 0 : lesson.number();
	}

	/** The line of the program it is working on, or 0. */
	public int runningLine() {
		return entityData.get(RUNNING_LINE);
	}

	/** What it carries, such as "24 bricks, 5 torch". */
	public String backpackText() {
		return entityData.get(BACKPACK_TEXT);
	}

	public void setOwner(Player player) {
		owner = player.getUUID();
	}

	public boolean isOwnedBy(Player player) {
		return player.getUUID().equals(owner);
	}

	public SimpleContainer backpack() {
		return backpack;
	}

	public boolean isWorking() {
		return entityData.get(WORKING);
	}

	// ---- Doing actions ----

	@Override
	public void tick() {
		super.tick(); // on the player's screen, this also smooths the movement

		if (level() instanceof ServerLevel level) {
			if (current == null) {
				Step next = chooseStep();
				if (next != null) {
					start(level, next);
				}
			}
			if (current != null) {
				continueAction(level);
			}
		}
	}

	private @Nullable Step chooseStep() {
		if (!toDo.isEmpty() || program == null) {
			return toDo.poll(); // null when the list is empty
		}
		try {
			Step step = program.next(this);
			if (step == null) {
				stop();
				finishProgram();
			} else if (programSteps.size() < MOST_LESSON_STEPS) {
				programSteps.add(step);
			}
			return step;
		} catch (CodeProblem problem) {
			giveUp(problem.line(), problem.explanation());
			return null;
		}
	}

	/** The program ended without a problem. If the player is doing a lesson, this looks at whether that was it. */
	private void finishProgram() {
		if (lesson == null || !(level() instanceof ServerLevel level) || !(ownerPlayer(level) instanceof ServerPlayer player)) {
			tell(0, "Done!", Report.Kind.GOOD);
			return;
		}
		String missing = lesson.whatIsMissing(understood, new Journey(programSteps));
		if (missing != null) {
			tell(0, missing, Report.Kind.HINT);
			return;
		}
		LessonProgress.setDone(player, lesson);
		playSound(SoundEvents.PLAYER_LEVELUP, 0.7F, 1.2F);
		tell(0, "You finished lesson " + lesson.number() + "! " + (LessonProgress.allDone(player)
				? "That was the last one. Now build anything you like!"
				: "Press Lessons for another one."), Report.Kind.GOOD);
	}

	private void start(ServerLevel level, Step step) {
		RobotAction action = step.action();
		startCell = blockPosition();
		startFacing = getDirection();
		endCell = switch (action) {
			case FORWARD -> startCell.relative(startFacing);
			case BACK -> startCell.relative(startFacing.getOpposite());
			case UP -> startCell.above();
			case DOWN -> startCell.below();
			default -> startCell;
		};

		String problem = switch (action) {
			case FORWARD, BACK, UP, DOWN -> whyCannotMoveTo(level, endCell, action);
			case DIG -> whyCannotDig(level, startCell.relative(startFacing));
			case PLACE -> whyCannotPlace(step.block());
			case LEFT, RIGHT -> null;
		};
		if (problem != null) {
			giveUp(step, problem);
			return;
		}

		current = step;
		entityData.set(RUNNING_LINE, step.line());
		ticksDone = 0;
		entityData.set(WORKING, action == RobotAction.DIG || action == RobotAction.PLACE);
	}

	private void continueAction(ServerLevel level) {
		ticksDone++;
		float progress = (float) ticksDone / current.action().ticks;

		switch (current.action()) {
			case FORWARD, BACK, UP, DOWN ->
					setPos(Vec3.atBottomCenterOf(startCell).lerp(Vec3.atBottomCenterOf(endCell), progress));
			case LEFT -> setYRot(Mth.wrapDegrees(startFacing.toYRot() - 90 * progress));
			case RIGHT -> setYRot(Mth.wrapDegrees(startFacing.toYRot() + 90 * progress));
			case DIG -> level.destroyBlockProgress(getId(), startCell.relative(startFacing), (int) (progress * 9));
			case PLACE -> { }
		}

		if (ticksDone < current.action().ticks) {
			return;
		}

		Step finished = current;
		current = null;
		entityData.set(WORKING, false);
		if (finished.action() == RobotAction.DIG) {
			finishDigging(level, startCell.relative(startFacing), finished);
		} else if (finished.action() == RobotAction.PLACE) {
			finishPlacing(level, startCell.relative(startFacing), finished);
		}
	}

	private void giveUp(Step step, String problem) {
		giveUp(step.line(), problem);
	}

	private void giveUp(int line, String problem) {
		stop();
		tell(line, problem, Report.Kind.PROBLEM);
		playSound(SoundEvents.VILLAGER_NO, 0.6F, 1.6F);
	}

	private @Nullable String whyCannotMoveTo(ServerLevel level, BlockPos cell, RobotAction action) {
		if (!level.isInWorldBounds(cell) || !level.getWorldBorder().isWithinBounds(cell)) {
			return "I can't go " + action.word() + ". That's the edge of the world!";
		}
		if (!level.isLoaded(cell)) {
			return "I can't go " + action.word() + ". That part of the world is asleep. Come closer!";
		}
		Vec3 distance = Vec3.atBottomCenterOf(cell).subtract(position());
		if (level.noCollision(this, getBoundingBox().move(distance).deflate(0.01))) {
			return null;
		}
		BlockState block = level.getBlockState(cell);
		String obstacle = block.isAir() ? "Something" : nameOf(block);
		return "I can't go " + action.word() + ". " + obstacle + " is in the way.";
	}

	private @Nullable String whyCannotDig(ServerLevel level, BlockPos cell) {
		BlockState block = level.getBlockState(cell);
		if (block.isAir() || block.getBlock().asItem() == Items.AIR && !block.getFluidState().isEmpty()) {
			return "There's nothing to dig in front of me.";
		}
		if (block.getDestroySpeed(level, cell) < 0) {
			return nameOf(block) + " is too hard for me to dig.";
		}
		if (block.hasBlockEntity()) {
			return "That's a " + nameOf(block) + ". I won't dig it, there might be something inside.";
		}
		return ownerMayChange(level, cell) ? null : "I'm not allowed to dig here.";
	}

	private @Nullable String whyCannotPlace(@Nullable String block) {
		return blocksInBackpack(block).isEmpty()
				? "I have no " + (block == null ? "blocks" : block) + " to place. Right-click me with some" + (block == null ? " blocks." : ".")
				: null;
	}

	private void finishDigging(ServerLevel level, BlockPos cell, Step step) {
		level.destroyBlockProgress(getId(), cell, -1); // removes the cracks
		String problem = whyCannotDig(level, cell); // the world may have changed while we were digging
		if (problem != null) {
			giveUp(step, problem);
			return;
		}

		BlockState block = level.getBlockState(cell);
		List<ItemStack> drops = Block.getDrops(block, level, cell, null, this, new ItemStack(Items.DIAMOND_PICKAXE));
		if (level.destroyBlock(cell, false, this)) {
			for (ItemStack drop : drops) {
				ItemStack leftOver = backpack.addItem(drop);
				if (!leftOver.isEmpty()) {
					spawnAtLocation(level, leftOver);
				}
			}
		}
	}

	private void finishPlacing(ServerLevel level, BlockPos cell, Step step) {
		ItemStack blocks = blocksInBackpack(step.block());
		if (blocks.isEmpty()) {
			giveUp(step, whyCannotPlace(step.block()));
			return;
		}
		if (!ownerMayChange(level, cell)) {
			giveUp(step, "I'm not allowed to build here.");
			return;
		}
		String name = blocks.getHoverName().getString();
		var place = new DirectionalPlaceContext(level, cell, startFacing, blocks, Direction.UP);
		if (!((BlockItem) blocks.getItem()).place(place).consumesAction()) {
			giveUp(step, "I can't place " + name + " there.");
		}
		backpack.setChanged();
	}

	/** The first pile of this block in the backpack (of any block, if the name is null), or an empty stack. */
	private ItemStack blocksInBackpack(@Nullable String name) {
		for (ItemStack stack : backpack.getItems()) {
			if (name == null ? stack.getItem() instanceof BlockItem : BlockNames.matches(stack, name)) {
				return stack;
			}
		}
		return ItemStack.EMPTY;
	}

	/** A robot may only change blocks that its owner could change, and only while the owner is playing. */
	private boolean ownerMayChange(ServerLevel level, BlockPos cell) {
		Player player = ownerPlayer(level);
		return player != null && player.mayBuild() && level.mayInteract(player, cell);
	}

	private @Nullable Player ownerPlayer(ServerLevel level) {
		return owner == null ? null : level.getPlayerInAnyDimension(owner);
	}

	private void say(String message) {
		if (level() instanceof ServerLevel level && ownerPlayer(level) instanceof ServerPlayer player) {
			player.sendSystemMessage(Component.literal("Robot: " + message));
		}
	}

	/** Says it in chat, and also on the code screen, which can mark the line. */
	private void tell(int line, String message, Report.Kind kind) {
		say(line == 0 ? message : "Line " + line + ": " + message);
		if (level() instanceof ServerLevel level && ownerPlayer(level) instanceof ServerPlayer player
				&& ServerPlayNetworking.canSend(player, Report.TYPE)) {
			ServerPlayNetworking.send(player, new Report(getId(), line, message, kind));
		}
	}

	private static String nameOf(BlockState block) {
		return block.getBlock().getName().getString();
	}

	// ---- What a program can ask ----

	@Override
	public boolean blocked() {
		return level() instanceof ServerLevel level
				&& whyCannotMoveTo(level, blockPosition().relative(getDirection()), RobotAction.FORWARD) != null;
	}

	@Override
	public boolean carrying(@Nullable String block) {
		return !blocksInBackpack(block).isEmpty();
	}

	@Override
	public boolean frontIs(String block) {
		return BlockNames.matches(level().getBlockState(blockPosition().relative(getDirection())), block);
	}

	// ---- Players touching the robot ----

	/** Right-click with blocks to hand them over, with a book to run its program, or with anything else to open its code screen. */
	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		if (level().isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (!isOwnedBy(player)) {
			return InteractionResult.PASS;
		}
		ItemStack held = player.getItemInHand(hand);
		String code = codeInBook(held);
		if (code != null) {
			setCode(code.substring(0, Math.min(code.length(), Messages.LONGEST_CODE)));
			if (run(code)) {
				say("Running your program!");
			}
		} else if (held.getItem() instanceof BlockItem) {
			int before = held.getCount();
			ItemStack leftOver = backpack.addItem(held.copy());
			held.setCount(leftOver.getCount());
			int taken = before - leftOver.getCount();
			say(taken > 0 ? "Thanks! I got " + taken + " blocks." : "My backpack is full.");
		} else if (player instanceof ServerPlayer owner && ServerPlayNetworking.canSend(owner, Messages.OpenScreen.TYPE)) {
			ServerPlayNetworking.send(owner, new Messages.OpenScreen(getId(), this.code, lessonNumber()));
		}
		return InteractionResult.SUCCESS;
	}

	/** The text in a Book and Quill or a signed book, or null if this isn't a book. */
	private static @Nullable String codeInBook(ItemStack stack) {
		var draft = stack.get(DataComponents.WRITABLE_BOOK_CONTENT);
		if (draft != null) {
			return draft.getPages(false).collect(Collectors.joining("\n"));
		}
		var signed = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
		if (signed != null) {
			return signed.getPages(false).stream().map(Component::getString).collect(Collectors.joining("\n"));
		}
		return null;
	}

	private String describeBackpack() {
		Map<String, Integer> counts = new LinkedHashMap<>();
		for (ItemStack stack : backpack.getItems()) {
			if (!stack.isEmpty()) {
				counts.merge(BlockNames.of(stack.getItem()), stack.getCount(), Integer::sum);
			}
		}
		return counts.entrySet().stream().map(entry -> entry.getValue() + " " + entry.getKey()).collect(Collectors.joining(", "));
	}

	/** One hit from the owner packs the robot up again, along with everything it carries. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (isRemoved() || !(source.getEntity() instanceof Player player) || !isOwnedBy(player)) {
			return false;
		}
		if (current != null && current.action() == RobotAction.DIG) {
			level.destroyBlockProgress(getId(), startCell.relative(startFacing), -1);
		}
		backpack.removeAllItems().forEach(stack -> spawnAtLocation(level, stack));
		spawnAtLocation(level, packedUp());
		discard();
		return true;
	}

	/** The robot as an item. It keeps its program and lesson, so picking it up doesn't lose any work. */
	private ItemStack packedUp() {
		ItemStack item = new ItemStack(ModContent.ROBOT_ITEM);
		if (!code.isEmpty() || lesson != null) {
			CustomData.update(DataComponents.CUSTOM_DATA, item, data -> {
				data.putString("code", code);
				data.putInt("lesson", lessonNumber());
			});
		}
		return item;
	}

	/** Takes back the program and lesson from the item it was packed up in. */
	void remember(ItemStack item) {
		CompoundTag data = item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
		code = data.getStringOr("code", "");
		lesson = Lesson.byNumber(data.getIntOr("lesson", 0));
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	/** Makes the robot solid, so players can stand on it. */
	@Override
	public boolean canBeCollidedWith(@Nullable Entity other) {
		return true;
	}

	/** Only its own actions move a robot. Pistons don't, or it would end up between two blocks. */
	@Override
	public void move(MoverType type, Vec3 delta) {
	}

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 3);
	}

	// ---- Saving and loading ----

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(WORKING, false);
		data.define(RUNNING_LINE, 0);
		data.define(BACKPACK_TEXT, "");
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.storeNullable("owner", UUIDUtil.CODEC, owner);
		output.putString("code", code);
		output.putInt("lesson", lessonNumber());
		backpack.storeAsItemList(output.list("backpack", ItemStack.CODEC));
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
		code = input.getStringOr("code", "");
		lesson = Lesson.byNumber(input.getIntOr("lesson", 0));
		backpack.fromItemList(input.listOrEmpty("backpack", ItemStack.CODEC));
		backpack.setChanged();

		// The world may have been saved in the middle of a step, so line up with the grid again.
		setPos(Vec3.atBottomCenterOf(blockPosition()));
		setYRot(getDirection().toYRot());
	}
}
