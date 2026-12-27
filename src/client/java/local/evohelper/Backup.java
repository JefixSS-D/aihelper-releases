package local.evohelper;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public final class Backup {
   private static final Set<String> SECRETS = Set.of("providers", "api_key", "api_key2", "tg_token", "tg_chat");

   private Backup() {
   }

   private static Path dir() {
      return Config.dir().resolve("backups");
   }

   public static Path create() throws IOException {
      Files.createDirectories(dir(), new FileAttribute[0]);
      Config.save();
      Path zip = dir().resolve("backup-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".zip");
      ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip, new OpenOption[0]), StandardCharsets.UTF_8);

      try {
         put(out, "knowledge.txt", Config.dir().resolve("knowledge.txt"));
         put(out, "stats.json", Config.dir().resolve("stats.json"));
         put(out, "gaps.json", Config.dir().resolve("gaps.json"));
         Path cfg = Config.dir().resolve("config.json");
         if (Files.exists(cfg, new LinkOption[0])) {
            JsonObject json = JsonParser.parseString(Files.readString(cfg, StandardCharsets.UTF_8)).getAsJsonObject();

            for (String key : SECRETS) {
               json.remove(key);
            }

            out.putNextEntry(new ZipEntry("config.json"));
            out.write(json.toString().getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
         }
      } catch (Throwable var7) {
         try {
            out.close();
         } catch (Throwable var6) {
            var7.addSuppressed(var6);
         }

         throw var7;
      }

      out.close();
      return zip;
   }

   private static void put(ZipOutputStream out, String name, Path file) throws IOException {
      if (Files.exists(file, new LinkOption[0])) {
         out.putNextEntry(new ZipEntry(name));
         Files.copy(file, out);
         out.closeEntry();
      }
   }

   public static String restoreLatest() throws IOException {
      if (!Files.isDirectory(dir(), new LinkOption[0])) {
         return null;
      }

      Stream<Path> list = Files.list(dir());

      Path latest;
      try {
         latest = (Path)list.filter(p -> p.getFileName().toString().endsWith(".zip")).max(Comparator.comparing(Path::getFileName)).orElse(null);
      } catch (Throwable var12) {
         if (list != null) {
            try {
               list.close();
            } catch (Throwable var11) {
               var12.addSuppressed(var11);
            }
         }

         throw var12;
      }

      if (list != null) {
         list.close();
      }

      if (latest == null) {
         return null;
      }

      Path cfgFile = Config.dir().resolve("config.json");
      JsonObject current = Files.exists(cfgFile, new LinkOption[0])
         ? JsonParser.parseString(Files.readString(cfgFile, StandardCharsets.UTF_8)).getAsJsonObject()
         : new JsonObject();
      ZipInputStream in = new ZipInputStream(Files.newInputStream(latest, new OpenOption[0]), StandardCharsets.UTF_8);

      ZipEntry e;
      try {
         while ((e = in.getNextEntry()) != null) {
            String name = e.getName();
            byte[] data = readAll(in);
            if (!name.equals("config.json")) {
               if (name.equals("knowledge.txt") || name.equals("stats.json") || name.equals("gaps.json")) {
                  Files.write(Config.dir().resolve(name), data, new OpenOption[0]);
               }
            } else {
               JsonObject restored = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();

               for (String key : SECRETS) {
                  if (current.has(key)) {
                     restored.add(key, current.get(key));
                  }
               }

               Files.writeString(cfgFile, restored.toString(), StandardCharsets.UTF_8, new OpenOption[0]);
            }
         }
      } catch (Throwable var13) {
         try {
            in.close();
         } catch (Throwable var10) {
            var13.addSuppressed(var10);
         }

         throw var13;
      }

      in.close();
      Config.load();
      Knowledge.load();
      Stats.load();
      Gaps.load();
      return latest.getFileName().toString();
   }

   private static byte[] readAll(InputStream in) throws IOException {
      return in.readAllBytes();
   }
}
