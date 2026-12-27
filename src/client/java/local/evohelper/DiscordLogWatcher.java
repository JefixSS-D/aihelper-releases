package local.evohelper;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class DiscordLogWatcher {
   private static final long INITIAL_TAIL_BYTES = 524288L;
   private static final long MAX_READ_BYTES = 262144L;
   private static final List<DiscordLogWatcher.TailState> STATES = new ArrayList();
   private static boolean discovered = false;
   private static long lastDiscoverMs = 0L;

   private DiscordLogWatcher() {
   }

   public static synchronized String detectActive() {
      refreshDiscoveryIfNeeded();
      String activeResult = null;

      for (DiscordLogWatcher.TailState st : STATES) {
         pollFile(st);
         if (st.active) {
            activeResult = st.handle.isEmpty() ? "Discord log" : "Discord log (" + st.handle + ")";
         }
      }

      return activeResult;
   }

   public static synchronized String diagnostics() {
      discovered = false;
      refreshDiscoveryIfNeeded();
      if (STATES.isEmpty()) {
         return "logs=none";
      }

      long now = System.currentTimeMillis();
      StringBuilder sb = new StringBuilder();

      for (DiscordLogWatcher.TailState st : STATES) {
         pollFile(st);
         if (sb.length() > 0) {
            sb.append(", ");
         }

         String folder = st.file.getParent() != null && st.file.getParent().getParent() != null
            ? st.file.getParent().getParent().getFileName().toString()
            : "discord";
         long sizeKb = 0L;
         long ageSec = -1L;

         try {
            sizeKb = Files.size(st.file) / 1024L;
            ageSec = Math.max(0L, (now - Files.getLastModifiedTime(st.file, new LinkOption[0]).toMillis()) / 1000L);
         } catch (IOException var11) {
         }

         sb.append(folder)
            .append('/')
            .append(st.file.getFileName())
            .append('(')
            .append(sizeKb)
            .append("KB,age=")
            .append(ageSec)
            .append("s")
            .append(",hits=")
            .append(st.streamLines)
            .append(",last=")
            .append(st.lastEvent)
            .append(st.active ? ",ACTIVE" : "")
            .append(')');
      }

      return sb.toString();
   }

   private static void refreshDiscoveryIfNeeded() {
      long now = System.currentTimeMillis();
      if (!discovered || now - lastDiscoverMs >= 10000L) {
         discovered = true;
         lastDiscoverMs = now;
         String appData = System.getenv("APPDATA");
         if (appData != null && !appData.isBlank()) {
            Path root = Path.of(appData, new String[0]);
            String[] clients = new String[]{"discord", "discordptb", "discordcanary"};
            String[] names = new String[]{"renderer_js.log", "discord-webrtc_0"};
            List<Path> found = new ArrayList();

            for (String client : clients) {
               Path logsDir = root.resolve(client).resolve("logs");
               if (Files.isDirectory(logsDir, new LinkOption[0])) {
                  for (String n : names) {
                     Path p = logsDir.resolve(n);
                     if (Files.isRegularFile(p, new LinkOption[0])) {
                        found.add(p);
                     }
                  }
               }
            }

            STATES.removeIf(stx -> !found.contains(stx.file));

            for (Path p : found) {
               boolean exists = false;

               for (DiscordLogWatcher.TailState st : STATES) {
                  if (st.file.equals(p)) {
                     exists = true;
                     break;
                  }
               }

               if (!exists) {
                  STATES.add(new DiscordLogWatcher.TailState(p));
               }
            }
         }
      }
   }

   private static void pollFile(DiscordLogWatcher.TailState st) {
      try {
         long size = Files.size(st.file);
         boolean initialRead = st.offset < 0L;
         long start;
         if (initialRead) {
            start = Math.max(0L, size - 524288L);
            st.active = false;
            st.handle = "";
            st.streamLines = 0;
            st.lastEvent = "none";
         } else if (size < st.offset) {
            start = 0L;
            st.active = false;
            st.handle = "";
         } else {
            if (size == st.offset) {
               return;
            }

            start = Math.max(st.offset, size - 262144L);
         }

         int toRead = (int)Math.min(524288L, Math.max(0L, size - start));
         if (toRead <= 0) {
            st.offset = size;
            return;
         }

         byte[] data = new byte[toRead];
         ByteBuffer buf = ByteBuffer.wrap(data);
         FileChannel ch = FileChannel.open(st.file, new OpenOption[]{StandardOpenOption.READ});

         int read;
         try {
            ch.position(start);
            read = ch.read(buf);
         } catch (Throwable var18) {
            if (ch != null) {
               try {
                  ch.close();
               } catch (Throwable var17) {
                  var18.addSuppressed(var17);
               }
            }

            throw var18;
         }

         if (ch != null) {
            ch.close();
         }

         if (read <= 0) {
            return;
         }

         int begin = 0;
         if (start > 0L && initialRead) {
            int firstNl = -1;

            for (int i = 0; i < read; i++) {
               if (data[i] == 10) {
                  firstNl = i;
                  break;
               }
            }

            if (firstNl < 0) {
               return;
            }

            begin = firstNl + 1;
         }

         int lastNl = -1;

         for (int i = read - 1; i >= begin; i--) {
            if (data[i] == 10) {
               lastNl = i;
               break;
            }
         }

         if (lastNl < begin) {
            return;
         }

         st.offset = start + lastNl + 1L;
         if (st.offset > size) {
            st.offset = size;
         }

         String complete = new String(data, begin, lastNl - begin + 1, StandardCharsets.UTF_8);

         for (String raw : complete.split("\n")) {
            processLine(st, raw);
         }
      } catch (IOException var19) {
      }
   }

   private static void processLine(DiscordLogWatcher.TailState st, String line) {
      if (!line.isEmpty()) {
         String lower = line.toLowerCase(Locale.ROOT);
         if (!lower.contains("[splash]") && !lower.contains("starting updater") && !lower.contains("app ready")) {
            if ((!lower.contains("[connection(stream)]") || !lower.contains("capturing desktop"))
               && (!lower.contains("capturing desktop") || !lower.contains("prepicked"))
               && !lower.contains("native screen share started")
               && !lower.contains("stream_create")) {
               boolean isStreamCtx = lower.contains("stream)]") || lower.contains("(stream)") || lower.contains("stream_delete");
               if (isStreamCtx
                  && (
                     lower.contains("destroy rtcconnection")
                        || lower.contains("disconnected from rtc server")
                        || lower.contains("[ws closed]")
                        || lower.contains("stream_delete")
                        || lower.contains("reason: force close")
                  )) {
                  st.active = false;
                  st.handle = "";
                  st.streamLines++;
                  st.lastEventMs = System.currentTimeMillis();
                  st.lastEvent = "stop";
               }
            } else {
               st.active = true;
               st.streamLines++;
               if (lower.contains("handle: screen")) {
                  st.handle = "screen";
               } else if (lower.contains("handle: window")) {
                  st.handle = "window";
               } else {
                  st.handle = "";
               }

               st.lastEventMs = System.currentTimeMillis();
               st.lastEvent = st.handle.isEmpty() ? "start" : "start(" + st.handle + ")";
            }
         } else {
            st.active = false;
            st.handle = "";
         }
      }
   }

   private static final class TailState {
      final Path file;
      long offset = -1L;
      boolean active = false;
      String handle = "";
      long lastEventMs = 0L;
      String lastEvent = "none";
      int streamLines = 0;

      TailState(Path file) {
         this.file = file;
      }
   }
}
