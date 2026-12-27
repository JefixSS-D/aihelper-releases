package local.evohelper;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.CopyOption;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileAttribute;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class UpdateCore {
   public static final String MOD_ID = "evohelper";
   public static final String DEFAULT_REPO = "JefixSS-D/aihelper-releases";
   public static final long MIN_JAR_BYTES = 1024L;
   public static final long MAX_JAR_BYTES = 52428800L;
   public static final long MAX_CHECKSUM_BYTES = 65536L;
   private static final int MAX_ZIP_ENTRIES = 10000;
   private static final int MAX_MANIFEST_BYTES = 65536;
   private static final Pattern REPO_PATTERN = Pattern.compile("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$");
   private static final Pattern SAFE_JAR_NAME = Pattern.compile("^[A-Za-z0-9._+-]+\\.jar$");
   private static final Pattern HEX64 = Pattern.compile("^[0-9a-fA-F]{64}$");
   private static final Pattern SHA_LINE = Pattern.compile("^([0-9a-fA-F]{64})(?:\\s+[\\s*]?(.+))?$");
   private static final Pattern DIGITS = Pattern.compile("^\\d+$");
   private static final Set<String> ALLOWED_DOWNLOAD_HOSTS = Set.of(
      "github.com", "api.github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com", "github-releases.githubusercontent.com"
   );
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

   private UpdateCore() {
   }

   public static boolean isValidRepo(String repo) {
      return repo != null && REPO_PATTERN.matcher(repo).matches() ? !repo.contains("..") : false;
   }

   public static boolean isSafeJarName(String name) {
      if (name == null || name.isBlank() || name.length() > 160) {
         return false;
      } else {
         return !name.contains("..") && !name.contains("/") && !name.contains("\\") ? SAFE_JAR_NAME.matcher(name).matches() : false;
      }
   }

   public static boolean isInstallableModJarName(String name) {
      if (!isSafeJarName(name)) {
         return false;
      }

      String lower = name.toLowerCase(Locale.ROOT);
      return !lower.contains("-sources") && !lower.contains("-javadoc") && !lower.contains("-dev");
   }

   public static boolean isAllowedDownloadUrl(String rawUrl) {
      if (rawUrl != null && !rawUrl.isBlank()) {
         try {
            URI uri = URI.create(rawUrl);
            if (!"https".equalsIgnoreCase(uri.getScheme())) {
               return false;
            }

            if (uri.getRawUserInfo() != null) {
               return false;
            }

            String host = uri.getHost();
            return host == null ? false : ALLOWED_DOWNLOAD_HOSTS.contains(host.toLowerCase(Locale.ROOT));
         } catch (IllegalArgumentException e) {
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean isAllowedReleaseUrl(String rawUrl, String repo) {
      if (isValidRepo(repo) && rawUrl != null && !rawUrl.isBlank()) {
         if (rawUrl.chars().anyMatch(c -> c <= 32 || c == 34 || c == 39 || c == 96 || c == 60 || c == 62)) {
            return false;
         }

         try {
            URI uri = URI.create(rawUrl);
            if (!"https".equalsIgnoreCase(uri.getScheme())) {
               return false;
            }

            if (uri.getRawUserInfo() != null) {
               return false;
            }

            if (!"github.com".equalsIgnoreCase(uri.getHost())) {
               return false;
            }

            String path = uri.getPath();
            if (path == null) {
               return false;
            }

            String prefix = "/" + repo + "/releases";
            return path.equals(prefix) || path.startsWith(prefix + "/");
         } catch (IllegalArgumentException e) {
            return false;
         }
      } else {
         return false;
      }
   }

   public static String normalizeVersion(String raw) {
      if (raw == null) {
         return "";
      }

      String s = raw.strip();
      if (s.startsWith("v") || s.startsWith("V")) {
         s = s.substring(1).strip();
      }

      int plus = s.indexOf(43);
      if (plus >= 0) {
         s = s.substring(0, plus).strip();
      }

      return s;
   }

   public static int compareVersions(String a, String b) {
      String na = normalizeVersion(a);
      String nb = normalizeVersion(b);
      if (na.equals(nb)) {
         return 0;
      }

      String coreA = na;
      String preA = "";
      int dashA = na.indexOf(45);
      if (dashA >= 0) {
         coreA = na.substring(0, dashA);
         preA = na.substring(dashA + 1);
      }

      String coreB = nb;
      String preB = "";
      int dashB = nb.indexOf(45);
      if (dashB >= 0) {
         coreB = nb.substring(0, dashB);
         preB = nb.substring(dashB + 1);
      }

      int[] numsA = parseCoreSegments(coreA);
      int[] numsB = parseCoreSegments(coreB);
      if (numsA != null && numsB != null) {
         int max = Math.max(numsA.length, numsB.length);

         for (int i = 0; i < max; i++) {
            int va = i < numsA.length ? numsA[i] : 0;
            int vb = i < numsB.length ? numsB[i] : 0;
            if (va != vb) {
               return Integer.compare(va, vb);
            }
         }

         if (preA.isEmpty() && preB.isEmpty()) {
            return 0;
         } else if (preA.isEmpty()) {
            return 1;
         } else {
            return preB.isEmpty() ? -1 : comparePreRelease(preA, preB);
         }
      } else {
         return na.compareToIgnoreCase(nb);
      }
   }

   private static int[] parseCoreSegments(String core) {
      if (core != null && !core.isBlank()) {
         String[] parts = core.split("\\.");
         int[] out = new int[parts.length];

         for (int i = 0; i < parts.length; i++) {
            if (!DIGITS.matcher(parts[i]).matches()) {
               return null;
            }

            try {
               out[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException e) {
               return null;
            }
         }

         return out;
      } else {
         return null;
      }
   }

   private static int comparePreRelease(String a, String b) {
      String[] pa = a.split("\\.");
      String[] pb = b.split("\\.");
      int n = Math.min(pa.length, pb.length);

      for (int i = 0; i < n; i++) {
         String sa = pa[i];
         String sb = pb[i];
         if (!sa.equals(sb)) {
            boolean da = DIGITS.matcher(sa).matches();
            boolean db = DIGITS.matcher(sb).matches();
            if (da && db) {
               try {
                  return Integer.compare(Integer.parseInt(sa), Integer.parseInt(sb));
               } catch (NumberFormatException var11) {
               }
            }

            if (da) {
               return -1;
            }

            if (db) {
               return 1;
            }

            return sa.compareToIgnoreCase(sb);
         }
      }

      return Integer.compare(pa.length, pb.length);
   }

   public static UpdateCore.ReleaseInfo parseRelease(String json, String repo) {
      if (json != null && !json.isBlank()) {
         JsonObject root = JsonParser.parseString(json).getAsJsonObject();
         if (!getBoolean(root, "draft") && !getBoolean(root, "prerelease")) {
            String tag = getString(root, "tag_name");
            String version = normalizeVersion(tag);
            if (version.isEmpty()) {
               return null;
            }

            String htmlUrl = getString(root, "html_url");
            if (!isAllowedReleaseUrl(htmlUrl, repo)) {
               htmlUrl = "https://github.com/" + repo + "/releases";
            }

            JsonArray assets = root.has("assets") && root.get("assets").isJsonArray() ? root.getAsJsonArray("assets") : new JsonArray();
            UpdateCore.AssetInfo jar = selectJarAsset(assets, version);
            UpdateCore.AssetInfo checksum = jar == null ? null : selectChecksumAsset(assets, jar.name());
            String notes = cleanReleaseNotes(getString(root, "body"), 2500);
            return new UpdateCore.ReleaseInfo(tag, version, htmlUrl, notes, jar, checksum);
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   public static String cleanReleaseNotes(String raw, int maxChars) {
      if (raw != null && !raw.isBlank()) {
         String s = raw.replace("\r\n", "\n").replace('\r', '\n');
         s = s.replaceAll("(?s)<!--.*?-->", "");
         StringBuilder out = new StringBuilder();
         boolean prevBlank = false;

         for (String rawLine : s.split("\n")) {
            String line = rawLine.replaceAll("[\\p{Cntrl}&&[^\\t]]", "").trim();
            line = line.replaceAll("^#{1,6}\\s+", "");
            line = line.replace("**", "").replace("`", "");
            line = line.replaceAll("^>\\s*", "");
            if (line.isEmpty()) {
               if (!prevBlank && !out.isEmpty()) {
                  out.append('\n');
                  prevBlank = true;
               }
            } else {
               prevBlank = false;
               if (!out.isEmpty()) {
                  out.append('\n');
               }

               out.append(line);
               if (out.length() >= maxChars) {
                  break;
               }
            }
         }

         String result = out.toString().trim();
         if (result.length() > maxChars) {
            int cut = result.lastIndexOf(32, maxChars - 3);
            result = result.substring(0, cut > maxChars / 2 ? cut : maxChars - 3).trim() + "...";
         }

         return result;
      } else {
         return "";
      }
   }

   public static UpdateCore.AssetInfo selectJarAsset(JsonArray assets, String version) {
      String norm = normalizeVersion(version).toLowerCase(Locale.ROOT);
      List<UpdateCore.AssetInfo> candidates = new ArrayList();

      for (JsonElement el : assets) {
         if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            String name = getString(o, "name");
            String url = getString(o, "browser_download_url");
            long size = getLong(o, "size", -1L);
            String digest = parseSha256Digest(getString(o, "digest"));
            if (isInstallableModJarName(name) && isAllowedDownloadUrl(url) && (size < 0L || size >= 1024L && size <= 52428800L)) {
               candidates.add(new UpdateCore.AssetInfo(name, url, size, digest));
            }
         }
      }

      if (candidates.isEmpty()) {
         return null;
      }

      String exact = ("aihelper-" + norm + ".jar").toLowerCase(Locale.ROOT);
      String exactV = ("aihelper-v" + norm + ".jar").toLowerCase(Locale.ROOT);

      for (UpdateCore.AssetInfo a : candidates) {
         if (a.name().toLowerCase(Locale.ROOT).equals(exact)) {
            return a;
         }
      }

      for (UpdateCore.AssetInfo a : candidates) {
         if (a.name().toLowerCase(Locale.ROOT).equals(exactV)) {
            return a;
         }
      }

      for (UpdateCore.AssetInfo a : candidates) {
         if (a.name().toLowerCase(Locale.ROOT).startsWith("evohelper-")) {
            return a;
         }
      }

      for (UpdateCore.AssetInfo a : candidates) {
         if (a.name().toLowerCase(Locale.ROOT).startsWith("aihelper-")) {
            return a;
         }
      }

      return candidates.size() == 1 ? (UpdateCore.AssetInfo)candidates.get(0) : null;
   }

   public static UpdateCore.AssetInfo selectChecksumAsset(JsonArray assets, String jarName) {
      String wanted = (jarName + ".sha256").toLowerCase(Locale.ROOT);
      UpdateCore.AssetInfo fallback = null;

      for (JsonElement el : assets) {
         if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            String name = getString(o, "name");
            String url = getString(o, "browser_download_url");
            long size = getLong(o, "size", -1L);
            if (isAllowedDownloadUrl(url) && (size < 0L || size <= 65536L)) {
               String lower = name.toLowerCase(Locale.ROOT);
               if (lower.equals(wanted)) {
                  return new UpdateCore.AssetInfo(name, url, size, null);
               }

               if (lower.equals("sha256sums.txt") || lower.equals("sha256sums")) {
                  fallback = new UpdateCore.AssetInfo(name, url, size, null);
               }
            }
         }
      }

      return fallback;
   }

   public static String parseSha256Digest(String digest) {
      if (digest != null && !digest.isBlank()) {
         String s = digest.strip();
         if (s.regionMatches(true, 0, "sha256:", 0, 7)) {
            s = s.substring(7).strip();
         }

         return HEX64.matcher(s).matches() ? s.toLowerCase(Locale.ROOT) : null;
      } else {
         return null;
      }
   }

   public static String parseSha256Text(String text, String jarName) {
      if (text != null && !text.isBlank()) {
         String firstBare = null;
         String[] lines = text.split("\\r?\\n");
         int nonEmpty = 0;

         for (String rawLine : lines) {
            String line = rawLine.strip();
            if (!line.isEmpty() && !line.startsWith("#")) {
               nonEmpty++;
               Matcher m = SHA_LINE.matcher(line);
               if (m.matches()) {
                  String hash = m.group(1).toLowerCase(Locale.ROOT);
                  String file = m.group(2);
                  if (file != null && !file.isBlank()) {
                     String cleanFile = file.strip();
                     if (cleanFile.startsWith("*")) {
                        cleanFile = cleanFile.substring(1);
                     }

                     int slash = Math.max(cleanFile.lastIndexOf(47), cleanFile.lastIndexOf(92));
                     if (slash >= 0) {
                        cleanFile = cleanFile.substring(slash + 1);
                     }

                     if (jarName != null && cleanFile.equalsIgnoreCase(jarName)) {
                        return hash;
                     }
                  } else if (firstBare == null) {
                     firstBare = hash;
                  }
               }
            }
         }

         return nonEmpty == 1 ? firstBare : null;
      } else {
         return null;
      }
   }

   public static String resolveExpectedSha256(String digestHash, String checksumFileHash) {
      String d = digestHash == null ? null : digestHash.toLowerCase(Locale.ROOT);
      String f = checksumFileHash == null ? null : checksumFileHash.toLowerCase(Locale.ROOT);
      if (d != null && f != null) {
         return constantTimeEqualsHex(d, f) ? d : null;
      } else {
         return d != null ? d : f;
      }
   }

   public static boolean constantTimeEqualsHex(String a, String b) {
      return a != null && b != null && HEX64.matcher(a).matches() && HEX64.matcher(b).matches()
         ? MessageDigest.isEqual(HexFormat.of().parseHex(a.toLowerCase(Locale.ROOT)), HexFormat.of().parseHex(b.toLowerCase(Locale.ROOT)))
         : false;
   }

   public static String sha256Hex(Path file) throws IOException {
      MessageDigest md;
      try {
         md = MessageDigest.getInstance("SHA-256");
      } catch (NoSuchAlgorithmException e) {
         throw new IllegalStateException("SHA-256 unavailable", e);
      }

      byte[] buf = new byte[16384];
      InputStream in = Files.newInputStream(file, new OpenOption[0]);

      int read;
      try {
         while ((read = in.read(buf)) >= 0) {
            if (read > 0) {
               md.update(buf, 0, read);
            }
         }
      } catch (Throwable var8) {
         if (in != null) {
            try {
               in.close();
            } catch (Throwable var6) {
               var8.addSuppressed(var6);
            }
         }

         throw var8;
      }

      if (in != null) {
         in.close();
      }

      return HexFormat.of().formatHex(md.digest());
   }

   public static String verifyJar(Path jarPath, String expectedModId, String expectedVersion, String expectedSha256) {
      if (jarPath == null || !Files.isRegularFile(jarPath, new LinkOption[0])) {
         return "файл JAR не найден";
      }

      if (expectedSha256 != null && HEX64.matcher(expectedSha256).matches()) {
         try {
            long size = Files.size(jarPath);
            if (size >= 1024L && size <= 52428800L) {
               String actualSha = sha256Hex(jarPath);
               if (!constantTimeEqualsHex(actualSha, expectedSha256)) {
                  return "не совпал SHA-256 (ожидался " + shortHash(expectedSha256) + ", получен " + shortHash(actualSha) + ")";
               }

               boolean hasClasses = false;
               String manifestJson = null;
               ZipFile zip = new ZipFile(jarPath.toFile(), StandardCharsets.UTF_8);

               String var27;
               label173: {
                  String var29;
                  label172: {
                     String var16;
                     label189: {
                        try {
                           Enumeration<? extends ZipEntry> entries = zip.entries();
                           int count = 0;

                           while (entries.hasMoreElements()) {
                              if (++count > 10000) {
                                 var27 = "слишком много файлов в архиве JAR";
                                 break label173;
                              }

                              ZipEntry entry = (ZipEntry)entries.nextElement();
                              String name = entry.getName();
                              if (!isSafeZipEntry(name)) {
                                 var29 = "небезопасный путь внутри JAR: " + name;
                                 break label172;
                              }

                              if (name.startsWith("local/" + expectedModId + "/") && name.endsWith(".class")) {
                                 hasClasses = true;
                              }

                              if (name.equals("fabric.mod.json")) {
                                 InputStream in = zip.getInputStream(entry);

                                 label192: {
                                    try {
                                       byte[] data = in.readNBytes(65537);
                                       if (data.length <= 65536) {
                                          manifestJson = new String(data, StandardCharsets.UTF_8);
                                          break label192;
                                       }

                                       var16 = "слишком большой fabric.mod.json";
                                    } catch (Throwable var21) {
                                       if (in != null) {
                                          try {
                                             in.close();
                                          } catch (Throwable var19) {
                                             var21.addSuppressed(var19);
                                          }
                                       }

                                       throw var21;
                                    }

                                    if (in != null) {
                                       in.close();
                                    }
                                    break label189;
                                 }

                                 if (in != null) {
                                    in.close();
                                 }
                              }

                              if (!entry.isDirectory()) {
                                 InputStream in = zip.getInputStream(entry);

                                 try {
                                    byte[] buf = new byte[8192];

                                    while (in.read(buf) >= 0) {
                                    }
                                 } catch (Throwable var20) {
                                    if (in != null) {
                                       try {
                                          in.close();
                                       } catch (Throwable var18) {
                                          var20.addSuppressed(var18);
                                       }
                                    }

                                    throw var20;
                                 }

                                 if (in != null) {
                                    in.close();
                                 }
                              }
                           }
                        } catch (Throwable var22) {
                           try {
                              zip.close();
                           } catch (Throwable var17) {
                              var22.addSuppressed(var17);
                           }

                           throw var22;
                        }

                        zip.close();
                        if (manifestJson == null) {
                           return "в JAR отсутствует fabric.mod.json";
                        }

                        if (!hasClasses) {
                           return "в JAR отсутствуют классы мода";
                        }

                        JsonObject mod = JsonParser.parseString(manifestJson).getAsJsonObject();
                        String id = getString(mod, "id");
                        String ver = getString(mod, "version");
                        if (!expectedModId.equals(id)) {
                           return "неверный id мода в JAR: " + id;
                        }

                        if (expectedVersion != null && !expectedVersion.isBlank() && compareVersions(ver, expectedVersion) != 0) {
                           return "версия в JAR (" + ver + ") не совпадает с релизом (" + expectedVersion + ")";
                        }

                        return null;
                     }

                     zip.close();
                     return var16;
                  }

                  zip.close();
                  return var29;
               }

               zip.close();
               return var27;
            } else {
               return "недопустимый размер JAR: " + size + " байт";
            }
         } catch (Exception e) {
            return "повреждённый JAR: " + e.getMessage();
         }
      } else {
         return "отсутствует контрольная сумма SHA-256";
      }
   }

   private static boolean isSafeZipEntry(String name) {
      if (name != null && !name.isEmpty()) {
         if (!name.startsWith("/") && !name.startsWith("\\") && name.indexOf(58) < 0) {
            String normalized = name.replace('\\', '/');

            for (String part : normalized.split("/")) {
               if ("..".equals(part)) {
                  return false;
               }
            }

            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static String shortHash(String hash) {
      return hash != null && hash.length() >= 12 ? hash.substring(0, 12) : String.valueOf(hash);
   }

   public static void moveAtomically(Path source, Path target) throws IOException {
      Files.createDirectories(target.getParent(), new FileAttribute[0]);

      try {
         Files.move(source, target, new CopyOption[]{StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING});
      } catch (AtomicMoveNotSupportedException e) {
         Files.move(source, target, new CopyOption[]{StandardCopyOption.REPLACE_EXISTING});
      }
   }

   public static void writePendingAtomic(Path pendingFile, UpdateCore.PendingUpdate pending) throws IOException {
      Files.createDirectories(pendingFile.getParent(), new FileAttribute[0]);
      Path tmp = pendingFile.resolveSibling(pendingFile.getFileName().toString() + ".tmp");
      Files.writeString(tmp, GSON.toJson(pending), StandardCharsets.UTF_8, new OpenOption[0]);
      moveAtomically(tmp, pendingFile);
   }

   public static UpdateCore.PendingUpdate readPending(Path pendingFile) {
      try {
         if (!Files.isRegularFile(pendingFile, new LinkOption[0])) {
            return null;
         }

         UpdateCore.PendingUpdate p = (UpdateCore.PendingUpdate)GSON.fromJson(
            Files.readString(pendingFile, StandardCharsets.UTF_8), UpdateCore.PendingUpdate.class
         );
         if (p == null) {
            return null;
         }

         if (!isInstallableModJarName(p.file()) || !isSafeJarName(p.oldJar())) {
            return null;
         }

         if (p.version() != null && !normalizeVersion(p.version()).isEmpty()) {
            if (p.sha256() == null || !HEX64.matcher(p.sha256()).matches()) {
               return null;
            } else {
               return p.targetDir() != null && !p.targetDir().isBlank() ? p : null;
            }
         } else {
            return null;
         }
      } catch (Exception e) {
         return null;
      }
   }

   public static String posixApplyScript() {
      return "#!/bin/sh\nset -eu\n\nlog() {\n  printf '%s %s\\n' \"$(date -u '+%Y-%m-%dT%H:%M:%SZ' 2>/dev/null || echo '-')\" \"$1\" >> \"$AIHELPER_LOG_FILE\" 2>/dev/null || true\n}\n\ncalc_sha256() {\n  if command -v sha256sum >/dev/null 2>&1; then\n    sha256sum \"$1\" | awk '{print tolower($1)}'\n  elif command -v shasum >/dev/null 2>&1; then\n    shasum -a 256 \"$1\" | awk '{print tolower($1)}'\n  else\n    echo \"\"\n  fi\n}\n\nexpected=\"$(printf '%s' \"$AIHELPER_EXPECTED_SHA\" | tr '[:upper:]' '[:lower:]')\"\ntarget_tmp=\"$AIHELPER_MODS_DIR/$AIHELPER_NEW_NAME.part\"\ntarget_jar=\"$AIHELPER_MODS_DIR/$AIHELPER_NEW_NAME\"\nold_jar=\"$AIHELPER_MODS_DIR/$AIHELPER_OLD_NAME\"\nrollback_jar=\"\"\n\ni=0\nwhile [ \"$i\" -lt 120 ]; do\n  if ! kill -0 \"$AIHELPER_PID\" 2>/dev/null; then\n    break\n  fi\n  sleep 1\n  i=$((i + 1))\ndone\nif kill -0 \"$AIHELPER_PID\" 2>/dev/null; then\n  log \"FAIL timeout waiting for PID $AIHELPER_PID\"\n  exit 1\nfi\n\nif [ ! -f \"$AIHELPER_STAGED_JAR\" ]; then\n  log \"FAIL staged jar missing\"\n  exit 1\nfi\n\nactual=\"$(calc_sha256 \"$AIHELPER_STAGED_JAR\")\"\nif [ -z \"$actual\" ] || [ \"$actual\" != \"$expected\" ]; then\n  log \"FAIL staged sha256 mismatch\"\n  rm -f \"$target_tmp\"\n  exit 1\nfi\n\nmkdir -p \"$AIHELPER_ROLLBACK_DIR\"\nrm -f \"$target_tmp\"\nif ! cp \"$AIHELPER_STAGED_JAR\" \"$target_tmp\"; then\n  log \"FAIL copy to temp jar failed\"\n  rm -f \"$target_tmp\"\n  exit 1\nfi\n\ntmp_sha=\"$(calc_sha256 \"$target_tmp\")\"\nif [ \"$tmp_sha\" != \"$expected\" ]; then\n  log \"FAIL copied temp sha256 mismatch\"\n  rm -f \"$target_tmp\"\n  exit 1\nfi\n\nif [ -f \"$old_jar\" ]; then\n  stamp=\"$(date -u '+%Y%m%d%H%M%S' 2>/dev/null || echo 'bak')\"\n  rollback_jar=\"$AIHELPER_ROLLBACK_DIR/$AIHELPER_OLD_NAME\"\n  if [ -e \"$rollback_jar\" ]; then\n    rollback_jar=\"$AIHELPER_ROLLBACK_DIR/$AIHELPER_OLD_NAME.$stamp.bak\"\n  fi\n  if ! mv \"$old_jar\" \"$rollback_jar\"; then\n    log \"FAIL move old jar to rollback failed\"\n    rm -f \"$target_tmp\"\n    exit 1\n  fi\nfi\n\nif ! mv -f \"$target_tmp\" \"$target_jar\"; then\n  log \"FAIL move new jar into mods failed; restoring rollback\"\n  rm -f \"$target_tmp\"\n  if [ -n \"$rollback_jar\" ] && [ -f \"$rollback_jar\" ]; then\n    mv -f \"$rollback_jar\" \"$old_jar\" || true\n  fi\n  exit 1\nfi\n\nfinal_sha=\"$(calc_sha256 \"$target_jar\")\"\nif [ \"$final_sha\" != \"$expected\" ]; then\n  log \"FAIL final sha256 mismatch; restoring rollback\"\n  rm -f \"$target_jar\"\n  if [ -n \"$rollback_jar\" ] && [ -f \"$rollback_jar\" ]; then\n    mv -f \"$rollback_jar\" \"$old_jar\" || true\n  fi\n  exit 1\nfi\n\nrm -f \"$AIHELPER_PENDING_FILE\" \"$AIHELPER_STAGED_JAR\"\nlog \"OK installed $AIHELPER_NEW_NAME (rollback: ${rollback_jar:-none})\"\n";
   }

   public static String windowsApplyScript() {
      return "$ErrorActionPreference = 'Stop'\n$targetPid = [int]$env:AIHELPER_PID\n$stagedJar = $env:AIHELPER_STAGED_JAR\n$modsDir = $env:AIHELPER_MODS_DIR\n$newName = $env:AIHELPER_NEW_NAME\n$oldName = $env:AIHELPER_OLD_NAME\n$expected = $env:AIHELPER_EXPECTED_SHA.ToLowerInvariant()\n$pendingFile = $env:AIHELPER_PENDING_FILE\n$rollbackDir = $env:AIHELPER_ROLLBACK_DIR\n$logFile = $env:AIHELPER_LOG_FILE\n\nfunction Write-Log([string]$msg) {\n    $ts = [DateTime]::UtcNow.ToString('o')\n    Add-Content -LiteralPath $logFile -Value \"$ts $msg\" -Encoding UTF8 -ErrorAction SilentlyContinue\n}\n\n$targetTmp = Join-Path $modsDir ($newName + '.part')\n$targetJar = Join-Path $modsDir $newName\n$oldJar = Join-Path $modsDir $oldName\n$rollbackJar = $null\n\ntry {\n    $deadline = (Get-Date).AddSeconds(120)\n    while ((Get-Date) -lt $deadline) {\n        if (-not (Get-Process -Id $targetPid -ErrorAction SilentlyContinue)) { break }\n        Start-Sleep -Milliseconds 500\n    }\n    if (Get-Process -Id $targetPid -ErrorAction SilentlyContinue) {\n        Write-Log \"FAIL timeout waiting for PID $targetPid\"\n        exit 1\n    }\n    if (-not (Test-Path -LiteralPath $stagedJar -PathType Leaf)) {\n        Write-Log \"FAIL staged jar missing\"\n        exit 1\n    }\n    $actual = (Get-FileHash -LiteralPath $stagedJar -Algorithm SHA256).Hash.ToLowerInvariant()\n    if ($actual -ne $expected) {\n        Write-Log \"FAIL staged sha256 mismatch\"\n        exit 1\n    }\n    New-Item -ItemType Directory -Force -Path $rollbackDir | Out-Null\n    if (Test-Path -LiteralPath $targetTmp) { Remove-Item -LiteralPath $targetTmp -Force }\n    Copy-Item -LiteralPath $stagedJar -Destination $targetTmp -Force\n    $tmpSha = (Get-FileHash -LiteralPath $targetTmp -Algorithm SHA256).Hash.ToLowerInvariant()\n    if ($tmpSha -ne $expected) {\n        Remove-Item -LiteralPath $targetTmp -Force -ErrorAction SilentlyContinue\n        Write-Log \"FAIL copied temp sha256 mismatch\"\n        exit 1\n    }\n    if (Test-Path -LiteralPath $oldJar -PathType Leaf) {\n        $rollbackJar = Join-Path $rollbackDir $oldName\n        if (Test-Path -LiteralPath $rollbackJar) {\n            $stamp = [DateTime]::UtcNow.ToString('yyyyMMddHHmmss')\n            $rollbackJar = Join-Path $rollbackDir ($oldName + '.' + $stamp + '.bak')\n        }\n        Move-Item -LiteralPath $oldJar -Destination $rollbackJar -Force\n    }\n    Move-Item -LiteralPath $targetTmp -Destination $targetJar -Force\n    $finalSha = (Get-FileHash -LiteralPath $targetJar -Algorithm SHA256).Hash.ToLowerInvariant()\n    if ($finalSha -ne $expected) {\n        Remove-Item -LiteralPath $targetJar -Force -ErrorAction SilentlyContinue\n        if ($rollbackJar -and (Test-Path -LiteralPath $rollbackJar -PathType Leaf)) {\n            Move-Item -LiteralPath $rollbackJar -Destination $oldJar -Force -ErrorAction SilentlyContinue\n        }\n        Write-Log \"FAIL final sha256 mismatch; restored rollback\"\n        exit 1\n    }\n    Remove-Item -LiteralPath $pendingFile -Force -ErrorAction SilentlyContinue\n    Remove-Item -LiteralPath $stagedJar -Force -ErrorAction SilentlyContinue\n    Write-Log \"OK installed $newName\"\n} catch {\n    if (Test-Path -LiteralPath $targetTmp) { Remove-Item -LiteralPath $targetTmp -Force -ErrorAction SilentlyContinue }\n    if ($rollbackJar -and (Test-Path -LiteralPath $rollbackJar -PathType Leaf) -and (-not (Test-Path -LiteralPath $oldJar))) {\n        Move-Item -LiteralPath $rollbackJar -Destination $oldJar -Force -ErrorAction SilentlyContinue\n    }\n    Write-Log (\"FAIL \" + $_.Exception.Message)\n    exit 1\n}\n";
   }

   private static String getString(JsonObject o, String key) {
      return o != null && o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
   }

   private static boolean getBoolean(JsonObject o, String key) {
      return o != null && o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsBoolean() : false;
   }

   private static long getLong(JsonObject o, String key, long def) {
      if (o != null && o.has(key) && !o.get(key).isJsonNull()) {
         try {
            return o.get(key).getAsLong();
         } catch (Exception e) {
            return def;
         }
      } else {
         return def;
      }
   }

   public record AssetInfo(String name, String downloadUrl, long size, String sha256Digest) {
   }

   public record PendingUpdate(String version, String file, String sha256, String targetDir, String oldJar, String createdAt) {
   }

   public record ReleaseInfo(String tagName, String version, String htmlUrl, String body, UpdateCore.AssetInfo jarAsset, UpdateCore.AssetInfo checksumAsset) {
   }
}
