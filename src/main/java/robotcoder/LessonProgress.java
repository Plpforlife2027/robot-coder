package robotcoder;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import robotcoder.lesson.Lesson;

/** Which lessons a player has finished. It is saved with the player, and their own game knows it too. */
public final class LessonProgress {
	/** One bit for each lesson: 1 for the first, 2 for the second, 4 for the third. */
	private static final AttachmentType<Integer> DONE = AttachmentRegistry.create(
			Identifier.fromNamespaceAndPath(RobotCoder.MOD_ID, "lessons_done"),
			settings -> settings.persistent(Codec.INT).copyOnDeath()
					.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.targetOnly()));

	private LessonProgress() {
	}

	/** Calling this makes Java load this class, which registers the type above. */
	static void register() {
	}

	public static boolean isDone(Player player, Lesson lesson) {
		return (player.getAttachedOrElse(DONE, 0) & 1 << lesson.ordinal()) != 0;
	}

	static void setDone(Player player, Lesson lesson) {
		player.setAttached(DONE, player.getAttachedOrElse(DONE, 0) | 1 << lesson.ordinal());
	}

	static boolean allDone(Player player) {
		for (Lesson lesson : Lesson.values()) {
			if (!isDone(player, lesson)) {
				return false;
			}
		}
		return true;
	}
}
