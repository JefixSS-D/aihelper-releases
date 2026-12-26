package local.evohelper;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * Клавиши мода (меняются в «Управление» -> EvoHelper):
 * J — меню, F6 — паник-мод, K — проверка клана/онлайна, F7 — HUD.
 */
public final class Keys {
	public static KeyMapping open;
	public static KeyMapping panic;
	public static KeyMapping check;
	public static KeyMapping hud;

	private Keys() {}

	static void register() {
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("evohelper", "main"));
		open = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.evohelper.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, category));
		panic = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.evohelper.panic", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F6, category));
		check = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.evohelper.check", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, category));
		hud = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.evohelper.hud", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F7, category));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			// Меню открывается всегда — даже когда включён паник-мод.
			while (open.consumeClick()) {
				if (client.gui.screen() == null) client.gui.setScreen(new EvoScreen());
			}
			while (panic.consumeClick()) Panic.toggle();
			while (hud.consumeClick()) {
				Config.get().hud = !Config.get().hud;
				Config.save();
			}
			while (check.consumeClick()) OnlineChecker.startSelected();
		});
	}
}
