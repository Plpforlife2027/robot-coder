package robotcoder.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import robotcoder.Messages;
import robotcoder.ModContent;

/** The part of the mod that only runs in a player's game: how things look. */
public class RobotCoderClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ModelLayerRegistry.registerModelLayer(RobotModel.LAYER, RobotModel::createLayer);
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModContent.ROBOT, RobotRenderer::new);

		ClientPlayNetworking.registerGlobalReceiver(Messages.OpenScreen.TYPE, (message, context) ->
				context.client().gui.setScreen(new CodeScreen(message.robotId(), message.code(), message.lesson())));
		ClientPlayNetworking.registerGlobalReceiver(Messages.Report.TYPE, (message, context) -> {
			if (context.client().gui.screen() instanceof CodeScreen screen) {
				screen.receive(message);
			}
		});
	}
}
