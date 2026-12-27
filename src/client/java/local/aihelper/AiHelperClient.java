package local.aihelper;

import local.aihelper.evo.ClanBase;
import local.aihelper.evo.ClanCheck;
import local.aihelper.evo.ClanChecker;
import local.aihelper.evo.ClanHighlight;
import local.aihelper.evo.ClanPresence;
import local.aihelper.evo.ClanTimers;
import local.aihelper.evo.ClanTracker;
import local.aihelper.evo.EvoConfig;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.ClientStopping;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.Chat;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.Game;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterExtract;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterInit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AiHelperClient implements ClientModInitializer {
   public static final Logger LOG = LoggerFactory.getLogger(EvoPaths.MOD_ID);

   public void onInitializeClient() {
      WinCapture.prepareHeadlessIfWindows();
      Config.load();
      EvoConfig.load();
      ClanBase.load();
      Stats.load();
      ClientLifecycleEvents.CLIENT_STOPPING.register((ClientStopping)client -> {
         DiscordGuard.stop();
         StealthOverlay.shutdown();
         Updater.onStopping();
         ClanBase.save();
         EvoConfig.save();
      });
      Keys.register();
      ClanHighlight.register();
      Knowledge.load();
      Updater.start();
      DiscordGuard.start();
      // Автоответов в чате, авточата, обучения, Telegram-бота и пароля устройства больше нет:
      // мод работает как инструмент — кланы, проверки, подсветка, таймеры и ИИ по запросу.
      ClientReceiveMessageEvents.GAME.register((Game)(message, overlay) -> {
         if (!overlay) {
            ClanTracker.onLine(message);
         }
      });
      ClientReceiveMessageEvents.CHAT.register((Chat)(message, signed, sender, bound, timestamp) -> ClanTracker.onLine(message));
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)client -> {
         Updater.tick();
         ClanBase.tick();
         ClanCheck.tick();
         ClanChecker.tick();
         ClanTimers.tick();
         ClanPresence.tick();
      });
      HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(EvoPaths.MOD_ID, "toasts"), (graphics, delta) -> {
         if (Minecraft.getInstance().gui.screen() == null) {
            Toasts.render(graphics);
         }
      });
      ScreenEvents.AFTER_INIT.register((AfterInit)(client, screen, scaledWidth, scaledHeight) -> {
         ScreenEvents.afterExtract(screen).register((AfterExtract)(s, graphics, mouseX, mouseY, delta) -> {
            graphics.nextStratum();
            Toasts.render(graphics);
         });
         if (screen instanceof ChatScreen) {
            AiChatButton.attach(client, screen, scaledWidth);
         }
      });
      LOG.info("EvoHelper v{} загружен. Конфиг: {}", Updater.currentVersion(), EvoPaths.root());
      LOG.info("EvoHelper: клавиша меню {}, игроков в базе {}, ИИ-ключей {}",
         Keys.open == null ? "не зарегистрирована" : Keys.open.getTranslatedKeyMessage().getString(),
         ClanBase.all().size(), Config.get().providers.size());
   }
}
