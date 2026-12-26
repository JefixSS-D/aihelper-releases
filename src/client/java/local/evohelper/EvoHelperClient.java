package local.evohelper;

import local.evohelper.chat.ChatListener;
import local.evohelper.check.OnlineChecker;
import local.evohelper.check.StatisticsReader;
import local.evohelper.data.DataManager;
import local.evohelper.highlight.Highlight;
import local.evohelper.hud.Hud;
import local.evohelper.timer.Timers;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Точка входа клиентского мода EvoHelper. */
public final class EvoHelperClient implements ClientModInitializer {
	public static final Logger LOG = LoggerFactory.getLogger("evohelper");

	@Override
	public void onInitializeClient() {
		Config.load();
		DataManager.load();
		Keys.register();
		Highlight.register();

		// Сообщения плагинов приходят как «game», обычный чат — как «chat».
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay) ChatListener.onGame(message);
		});
		ClientReceiveMessageEvents.CHAT.register((message, signed, sender, bound, timestamp) ->
			ChatListener.onChat(message));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			DataManager.tick();
			StatisticsReader.tick();
			OnlineChecker.tick();
			Timers.tick();
		});

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("evohelper", "hud"), (graphics, delta) -> {
			if (Minecraft.getInstance().gui.screen() == null) {
				Hud.render(graphics);
				Toasts.render(graphics);
			}
		});

		// Кнопка «✦ Evo» рядом с полем чата открывает меню — как «✦ AI» в AiHelper.
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, delta) -> {
				graphics.nextStratum();
				Toasts.render(graphics);
			});
			if (screen instanceof ChatScreen) {
				Screens.getWidgets(screen).add(
					Button.builder(Component.literal("✦ Evo"), b -> client.gui.setScreen(new EvoScreen()))
						.pos(scaledWidth - 82, 4)
						.size(38, 16)
						.build());
			}
		});

		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
			DataManager.save();
			Config.save();
		});

		if (Config.get().auto_update) Updater.checkAsync();

		LOG.info("EvoHelper загружен. Игроков в базе: {}, конфиг: config/evohelper/", DataManager.size());
	}
}
