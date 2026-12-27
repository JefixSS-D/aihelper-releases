package local.evohelper;

import local.evohelper.evo.ClanBase;
import local.evohelper.evo.ClanCheck;
import local.evohelper.evo.ClanChecker;
import local.evohelper.evo.ClanHighlight;
import local.evohelper.evo.ClanPresence;
import local.evohelper.evo.ClanTimers;
import local.evohelper.evo.ClanTracker;
import local.evohelper.evo.EvoConfig;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.ClientStarted;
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

public final class EvoHelperClient implements ClientModInitializer {
   public static final Logger LOG = LoggerFactory.getLogger(EvoPaths.MOD_ID);

   /** Любая подсистема может упасть — сам мод и меню должны подняться всё равно. */
   private static void safe(String what, Runnable action) {
      try {
         action.run();
      } catch (Throwable t) {
         LOG.error("EvoHelper: подсистема «" + what + "» не запустилась", t);
      }
   }

   public void onInitializeClient() {
      EvoBoot.note("client init: старт");
      try {
         init();
         EvoBoot.note("client init: OK, клавиша " + (Keys.openKeyLabel()));
      } catch (Throwable t) {
         EvoBoot.note("client init: ПАДЕНИЕ " + t);
         LOG.error("EvoHelper: инициализация упала целиком", t);
      }
   }

   private void init() {
      // Ничего оконного/AWT-шного до CLIENT_STARTED: любое касание AWT до glfwInit
      // роняет игру с "GLFW library is not initialized". Подготовка headless теперь
      // выполняется в момент реального открытия оверлея.
      safe("настройки", Config::load);
      safe("конфиг кланов", EvoConfig::load);
      safe("база игроков", ClanBase::load);
      safe("статистика", Stats::load);
      safe("база знаний", Knowledge::load);

      safe("выход", () -> ClientLifecycleEvents.CLIENT_STOPPING.register((ClientStopping)client -> {
         safe("скрытие-стоп", DiscordGuard::stop);
         safe("оверлей-стоп", StealthOverlay::shutdown);
         safe("обновления-стоп", Updater::onStopping);
         safe("база-сохранение", ClanBase::save);
         safe("конфиг-сохранение", EvoConfig::save);
      }));
      safe("клавиши", Keys::register);
      safe("подсветка", ClanHighlight::register);
      safe("обновления", Updater::start);
      // ВАЖНО: DiscordGuard и прогрев оверлея трогают AWT/Win32 и делают это в фоновом потоке.
      // Если запустить их до создания окна игры, glfwInit падает с "The GLFW library is not initialized",
      // поэтому стартуем строго после CLIENT_STARTED (окно и GLFW уже готовы).
      safe("скрытие-от-записи", () -> ClientLifecycleEvents.CLIENT_STARTED.register((ClientStarted)client -> {
         EvoBoot.note("client started: окно игры создано, GLFW готов");
         safe("скрытие-от-записи-старт", DiscordGuard::start);
      }));

      // Автоответов в чате, авточата, обучения, Telegram-бота и пароля устройства нет:
      // мод работает как инструмент — кланы, проверки, подсветка, таймеры и ИИ по запросу.
      safe("чат", () -> {
         ClientReceiveMessageEvents.GAME.register((Game)(message, overlay) -> {
            if (!overlay) {
               ClanTracker.onLine(message);
            }
         });
         ClientReceiveMessageEvents.CHAT.register((Chat)(message, signed, sender, bound, timestamp) -> ClanTracker.onLine(message));
      });
      safe("тики", () -> ClientTickEvents.END_CLIENT_TICK.register((EndTick)client -> {
         Updater.tick();
         ClanBase.tick();
         ClanCheck.tick();
         ClanChecker.tick();
         ClanTimers.tick();
         ClanPresence.tick();
      }));
      safe("уведомления-hud", () -> HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(EvoPaths.MOD_ID, "toasts"), (graphics, delta) -> {
         if (Minecraft.getInstance().gui.screen() == null) {
            Toasts.render(graphics);
         }
      }));
      safe("кнопка-в-чате", () -> ScreenEvents.AFTER_INIT.register((AfterInit)(client, screen, scaledWidth, scaledHeight) -> {
         ScreenEvents.afterExtract(screen).register((AfterExtract)(s, graphics, mouseX, mouseY, delta) -> {
            graphics.nextStratum();
            Toasts.render(graphics);
         });
         if (screen instanceof ChatScreen) {
            EvoChatButton.attach(client, screen, scaledWidth);
         }
      }));

      LOG.info("EvoHelper v{} загружен. Конфиг: {}", Updater.currentVersion(), EvoPaths.root());
      LOG.info(
         "EvoHelper: меню по клавише {}, игроков в базе {}, нейросетей с ключом {}",
         Keys.open == null ? "НЕ зарегистрировано" : Keys.openKeyLabel(),
         ClanBase.all().size(),
         Config.get().providers.size()
      );
   }
}
