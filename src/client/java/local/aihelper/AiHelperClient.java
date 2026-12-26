package local.aihelper;

import local.aihelper.evo.ClanBase;
import local.aihelper.evo.ClanCheck;
import local.aihelper.evo.ClanChecker;
import local.aihelper.evo.ClanHighlight;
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
   public static final Logger LOG = LoggerFactory.getLogger("aihelper");

   public void onInitializeClient() {
      WinCapture.prepareHeadlessIfWindows();
      Config.load();
      EvoConfig.load();
      ClanBase.load();
      Stats.load();
      ClientLifecycleEvents.CLIENT_STOPPING.register((ClientStopping)client -> {
         DiscordGuard.stop();
         StealthOverlay.shutdown();
         Tg.goodbye();
         Updater.onStopping();
         ClanBase.save();
         EvoConfig.save();
      });
      Gaps.load();
      Tg.start();
      Keys.register();
      ClanHighlight.register();
      Knowledge.load();
      Updater.start();
      DiscordGuard.start();
      AuthManager.init();
      ClientReceiveMessageEvents.GAME.register((Game)(message, overlay) -> {
         if (!overlay) {
            ChatListener.onLine(message);
            ClanTracker.onLine(message);
         }
      });
      ClientReceiveMessageEvents.CHAT.register((Chat)(message, signed, sender, bound, timestamp) -> {
         ChatListener.onLine(message);
         ClanTracker.onLine(message);
      });
      ClientSendMessageEvents.COMMAND.register(Learner::onCommand);
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)client -> {
         Learner.tick();
         Updater.tick();
         AutoSender.tick();
         ClanBase.tick();
         ClanCheck.tick();
         ClanChecker.tick();
         ClanTimers.tick();
      });
      HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("aihelper", "toasts"), (graphics, delta) -> {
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
      LOG.info("AI Helper v{} загружен. Конфиг: {}", Updater.currentVersion(), Config.dir());
   }
}
