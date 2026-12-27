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
import java.util.Optional;
import java.util.stream.Stream;

public final class ObsLogWatcher {
   private static final long INITIAL_TAIL_BYTES = 2097152L;
   private static final long MAX_READ_BYTES = 524288L;
   private static final long DISCOVER_INTERVAL_MS = 1000L;
   private static final long PROC_CACHE_MS = 6000L;
   private static Path currentFile = null;
   private static long offset = -1L;
   private static boolean recording = false;
   private static boolean streaming = false;
   private static boolean virtualCam = false;
   private static boolean replayBuffer = false;
   private static int eventHits = 0;
   private static String lastEvent = "none";
   private static long lastDiscoverMs = 0L;
   private static long lastProcCheckMs = 0L;
   private static boolean lastProcRunning = false;
   private static Path portableLogsDir = null;

   private ObsLogWatcher() {
   }

   public static synchronized String detectActive() {
      refreshNewestLog(false);
      if (currentFile == null) {
         return null;
      } else {
         pollFile();
         if (!anyFlag()) {
            return null;
         } else if (!isObsProcessRunning(false)) {
            clearFlags("proc_exit");
            return null;
         } else {
            return formatActiveLabel();
         }
      }
   }

   public static synchronized String diagnostics() {
      refreshNewestLog(true);
      boolean proc = isObsProcessRunning(true);
      if (currentFile == null) {
         return "logs=none,proc=" + proc;
      }

      pollFile();
      if (anyFlag() && !proc) {
         clearFlags("proc_exit");
      }

      long sizeKb = 0L;
      long ageSec = -1L;

      try {
         sizeKb = Files.size(currentFile) / 1024L;
         ageSec = Math.max(0L, (System.currentTimeMillis() - Files.getLastModifiedTime(currentFile, new LinkOption[0]).toMillis()) / 1000L);
      } catch (IOException var6) {
      }

      String fileName = currentFile.getFileName() != null ? currentFile.getFileName().toString().replace(' ', '_') : "obs.txt";
      return fileName
         + "("
         + sizeKb
         + "KB,age="
         + ageSec
         + "s,rec="
         + recording
         + ",str="
         + streaming
         + ",vc="
         + virtualCam
         + ",rb="
         + replayBuffer
         + ",hits="
         + eventHits
         + ",last="
         + lastEvent
         + ",proc="
         + proc
         + ")";
   }

   private static boolean anyFlag() {
      return recording || streaming || virtualCam || replayBuffer;
   }

   private static void clearFlags(String reason) {
      recording = false;
      streaming = false;
      virtualCam = false;
      replayBuffer = false;
      lastEvent = reason;
   }

   private static String formatActiveLabel() {
      List<String> parts = new ArrayList(4);
      if (recording) {
         parts.add("запись");
      }

      if (streaming) {
         parts.add("стрим");
      }

      if (virtualCam) {
         parts.add("камера");
      }

      if (replayBuffer) {
         parts.add("повтор");
      }

      return parts.isEmpty() ? "OBS" : "OBS (" + String.join("+", parts) + ")";
   }

   private static boolean isObsExeName(String lowerName) {
      return lowerName.equals("obs64.exe") || lowerName.equals("obs32.exe") || lowerName.equals("obs.exe");
   }

   private static boolean isObsProcessRunning(boolean force) {
      long now = System.currentTimeMillis();
      if (!force && now - lastProcCheckMs < 6000L) {
         return lastProcRunning;
      }

      lastProcCheckMs = now;
      boolean found = false;
      Path detectedPortable = null;

      try {
         Stream<ProcessHandle> procs = ProcessHandle.allProcesses();

         try {
            for (ProcessHandle ph : (Iterable<ProcessHandle>) procs::iterator) {
               Optional<String> cmdOpt = ph.info().command();
               if (!cmdOpt.isEmpty()) {
                  String cmd = (String)cmdOpt.get();
                  int sep = Math.max(cmd.lastIndexOf(92), cmd.lastIndexOf(47));
                  String base = (sep >= 0 ? cmd.substring(sep + 1) : cmd).toLowerCase(Locale.ROOT);
                  if (isObsExeName(base)) {
                     found = true;

                     try {
                        Path exeDir = Path.of(cmd, new String[0]).getParent();
                        if (exeDir != null && exeDir.getParent() != null && exeDir.getParent().getParent() != null) {
                           Path pLogs = exeDir.getParent().getParent().resolve("config").resolve("obs-studio").resolve("logs");
                           if (Files.isDirectory(pLogs, new LinkOption[0])) {
                              detectedPortable = pLogs;
                           }
                        }
                     } catch (Throwable var15) {
                     }
                     break;
                  }
               }
            }
         } catch (Throwable var16) {
            if (procs != null) {
               try {
                  procs.close();
               } catch (Throwable var14) {
                  var16.addSuppressed(var14);
               }
            }

            throw var16;
         }

         if (procs != null) {
            procs.close();
         }
      } catch (Throwable var17) {
      }

      lastProcRunning = found;
      if (detectedPortable != null) {
         portableLogsDir = detectedPortable;
      }

      return found;
   }

   private static void refreshNewestLog(boolean force) {
      long now = System.currentTimeMillis();
      if (force || now - lastDiscoverMs >= 1000L) {
         lastDiscoverMs = now;
         List<Path> dirs = new ArrayList(2);
         String appData = System.getenv("APPDATA");
         if (appData != null && !appData.isBlank()) {
            Path std = Path.of(appData, new String[]{"obs-studio", "logs"});
            if (Files.isDirectory(std, new LinkOption[0])) {
               dirs.add(std);
            }
         }

         if (dirs.isEmpty() && portableLogsDir == null) {
            isObsProcessRunning(false);
         }

         if (portableLogsDir != null && Files.isDirectory(portableLogsDir, new LinkOption[0]) && !dirs.contains(portableLogsDir)) {
            dirs.add(portableLogsDir);
         }

         Path newest = null;
         long newestTime = Long.MIN_VALUE;

         for (Path dir : dirs) {
            try {
               Stream<Path> files = Files.list(dir);

               try {
                  for (Path p : (Iterable<Path>) files::iterator) {
                     Path fn = p.getFileName();
                     if (fn != null) {
                        String lower = fn.toString().toLowerCase(Locale.ROOT);
                        if (lower.endsWith(".txt") && Files.isRegularFile(p, new LinkOption[0])) {
                           long mt = Files.getLastModifiedTime(p, new LinkOption[0]).toMillis();
                           if (mt > newestTime) {
                              newestTime = mt;
                              newest = p;
                           }
                        }
                     }
                  }
               } catch (Throwable var18) {
                  if (files != null) {
                     try {
                        files.close();
                     } catch (Throwable var17) {
                        var18.addSuppressed(var17);
                     }
                  }

                  throw var18;
               }

               if (files != null) {
                  files.close();
               }
            } catch (IOException var19) {
            }
         }

         if (newest == null) {
            currentFile = null;
            offset = -1L;
            clearFlags("none");
            eventHits = 0;
         } else if (!newest.equals(currentFile)) {
            currentFile = newest;
            offset = -1L;
            clearFlags("none");
            eventHits = 0;
         }
      }
   }

   private static void pollFile() {
      Path file = currentFile;
      if (file != null) {
         try {
            long size = Files.size(file);
            boolean initialRead = offset < 0L;
            long start;
            if (initialRead) {
               start = Math.max(0L, size - 2097152L);
               clearFlags("none");
               eventHits = 0;
            } else if (size < offset) {
               start = 0L;
               clearFlags("reset");
            } else {
               if (size == offset) {
                  return;
               }

               start = Math.max(offset, size - 524288L);
            }

            int toRead = (int)Math.min(2097152L, Math.max(0L, size - start));
            if (toRead <= 0) {
               offset = size;
               return;
            }

            byte[] data = new byte[toRead];
            ByteBuffer buf = ByteBuffer.wrap(data);
            FileChannel ch = FileChannel.open(file, new OpenOption[]{StandardOpenOption.READ});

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

            offset = start + lastNl + 1L;
            if (offset > size) {
               offset = size;
            }

            String complete = new String(data, begin, lastNl - begin + 1, StandardCharsets.UTF_8);

            for (String raw : complete.split("\n")) {
               processLine(raw);
            }
         } catch (IOException var19) {
         }
      }
   }

   private static void processLine(String line) {
      int eq = line.indexOf("==== ");
      if (eq >= 0) {
         if (line.indexOf("Recording Start", eq) >= 0) {
            recording = true;
            eventHits++;
            lastEvent = "rec_start";
         } else if (line.indexOf("Recording Stop", eq) >= 0) {
            recording = false;
            eventHits++;
            lastEvent = "rec_stop";
         } else if (line.indexOf("Streaming Start", eq) >= 0) {
            streaming = true;
            eventHits++;
            lastEvent = "str_start";
         } else if (line.indexOf("Streaming Stop", eq) >= 0) {
            streaming = false;
            eventHits++;
            lastEvent = "str_stop";
         } else if (line.indexOf("Virtual Camera Start", eq) >= 0) {
            virtualCam = true;
            eventHits++;
            lastEvent = "vc_start";
         } else if (line.indexOf("Virtual Camera Stop", eq) >= 0) {
            virtualCam = false;
            eventHits++;
            lastEvent = "vc_stop";
         } else if (line.indexOf("Replay Buffer Start", eq) >= 0) {
            replayBuffer = true;
            eventHits++;
            lastEvent = "rb_start";
         } else if (line.indexOf("Replay Buffer Stop", eq) >= 0) {
            replayBuffer = false;
            eventHits++;
            lastEvent = "rb_stop";
         } else if (line.indexOf("Shutting down", eq) >= 0) {
            clearFlags("shutdown");
            eventHits++;
         }
      }
   }
}
