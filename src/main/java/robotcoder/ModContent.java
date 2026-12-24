package robotcoder;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

/** The new things this mod adds to Minecraft: the robot, and the item you place it with. */
public final class ModContent {
	private static final Identifier ROBOT_ID = Identifier.fromNamespaceAndPath(RobotCoder.MOD_ID, "robot");

	private static final ResourceKey<EntityType<?>> ROBOT_KEY = ResourceKey.create(Registries.ENTITY_TYPE, ROBOT_ID);
	public static final EntityType<Robot> ROBOT = Registry.register(BuiltInRegistries.ENTITY_TYPE, ROBOT_KEY,
			EntityType.Builder.<Robot>of(Robot::new, MobCategory.MISC)
					.sized(0.9F, 0.95F)
					.updateInterval(1) // tell players' games about every step, so it moves smoothly
					.noLootTable()
					.fireImmune()
					.build(ROBOT_KEY));

	private static final ResourceKey<Item> ROBOT_ITEM_KEY = ResourceKey.create(Registries.ITEM, ROBOT_ID);
	public static final Item ROBOT_ITEM = Registry.register(BuiltInRegistries.ITEM, ROBOT_ITEM_KEY,
			new RobotItem(new Item.Properties().setId(ROBOT_ITEM_KEY).stacksTo(16)));

	private ModContent() {
	}

	/** Calling this makes Java load this class, which registers everything above. */
	static void register() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
				.register(tab -> tab.accept(ROBOT_ITEM));
	}
}
