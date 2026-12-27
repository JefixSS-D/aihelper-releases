package local.evohelper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

/**
 * Диагностика запуска: работает ещё до загрузки Minecraft (preLaunch), поэтому
 * отметка в config/evohelper/boot.log появляется, даже если дальше всё падает.
 * Нужна, чтобы отличать «мод не загрузился» от «мод загрузился, но код не выполнился».
 */
public final class EvoBoot {
   private EvoBoot() {
   }

   public static String version() {
      try {
         return (String)FabricLoader.getInstance()
            .getModContainer(EvoPaths.MOD_ID)
            .map(c -> c.getMetadata().getVersion().getFriendlyString())
            .orElse("неизвестно");
      } catch (Throwable t) {
         return "неизвестно";
      }
   }

   /** Стадия preLaunch: до Minecraft, до остальных модов. */
   public static void preLaunch() {
      try {
         String where = EvoBoot.class.getProtectionDomain().getCodeSource().getLocation().toString();
         write("preLaunch: EvoHelper " + version() + " загружен из " + where);
         LoggerFactory.getLogger(EvoPaths.MOD_ID).info("EvoHelper {} preLaunch OK, jar: {}", version(), where);
      } catch (Throwable t) {
         LoggerFactory.getLogger(EvoPaths.MOD_ID).error("EvoHelper preLaunch: сбой диагностики", t);
      }
   }

   /** Дописать строку в boot.log (последние 40 записей). */
   public static void note(String text) {
      try {
         write(text);
      } catch (Throwable t) {
         // диагностика не должна ломать игру
      }
   }

   private static void write(String text) throws java.io.IOException {
      Path dir = EvoPaths.root();
      Files.createDirectories(dir);
      Path log = dir.resolve("boot.log");
      String line = LocalDateTime.now() + "  " + text + System.lineSeparator();
      Files.writeString(
         log,
         line,
         StandardOpenOption.CREATE,
         StandardOpenOption.APPEND
      );
      Files.writeString(dir.resolve("boot.stamp"), text, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
   }
}
