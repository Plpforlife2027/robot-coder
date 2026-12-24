package robotcoder;

import java.util.Set;
import java.util.stream.Collectors;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/** The names blocks have in the robot language: "oak planks" instead of "minecraft:oak_planks". */
public final class BlockNames {
	private BlockNames() {
	}

	/** Every block a player can hold, including blocks from other mods. */
	public static Set<String> all() {
		return BuiltInRegistries.ITEM.stream()
				.filter(item -> item instanceof BlockItem)
				.map(BlockNames::of)
				.collect(Collectors.toUnmodifiableSet());
	}

	static String of(Item item) {
		return readable(BuiltInRegistries.ITEM.getKey(item));
	}

	static boolean matches(ItemStack stack, String name) {
		return stack.getItem() instanceof BlockItem && of(stack.getItem()).equals(name);
	}

	/** Uses the item's name, because a torch on a wall is secretly a different block from one on the ground. */
	static boolean matches(BlockState block, String name) {
		Item item = block.getBlock().asItem();
		return item != Items.AIR && of(item).equals(name);
	}

	private static String readable(Identifier id) {
		return id.getPath().replace('_', ' ');
	}
}
