package local.evohelper;

import java.util.function.Consumer;

public final class VirtualInput implements UiInput {
   private final String hint;
   private final int maxLen;
   private final Consumer<String> onChange;
   private String value;
   private int x;
   private int y;
   private int w;
   private boolean visible;
   private boolean focused;
   private int cursor;
   private boolean selectAll;
   private boolean lastMasked;

   public VirtualInput(String hint, int maxLen, String initial, Consumer<String> onChange) {
      this.hint = hint == null ? "" : hint;
      this.maxLen = Math.max(1, maxLen);
      this.onChange = onChange;
      this.value = initial == null ? "" : initial;
      if (this.value.length() > this.maxLen) {
         this.value = this.value.substring(0, this.maxLen);
      }

      this.cursor = this.value.length();
   }

   @Override
   public String getValue() {
      return this.value;
   }

   @Override
   public void setValue(String v) {
      String next = v == null ? "" : v;
      if (next.length() > this.maxLen) {
         next = next.substring(0, this.maxLen);
      }

      this.value = next;
      this.cursor = Math.min(this.cursor, next.length());
      this.selectAll = false;
      if (this.onChange != null) {
         this.onChange.accept(this.value);
      }
   }

   @Override
   public void setX(int x) {
      this.x = x;
   }

   @Override
   public void setY(int y) {
      this.y = y;
   }

   @Override
   public void setWidth(int w) {
      this.w = w;
   }

   @Override
   public void setVisible(boolean v) {
      this.visible = v;
   }

   @Override
   public boolean isVisible() {
      return this.visible;
   }

   @Override
   public boolean isFocused() {
      return this.focused;
   }

   @Override
   public void setFocused(boolean f) {
      this.focused = f;
      if (!f) {
         this.selectAll = false;
      } else {
         this.cursor = Math.min(this.cursor, this.value.length());
      }
   }

   @Override
   public boolean isVirtual() {
      return true;
   }

   @Override
   public void render(UiCanvas g, boolean masked) {
      this.lastMasked = masked;
      if (this.visible) {
         int maxW = Math.max(8, this.w);
         if (this.value.isEmpty()) {
            String shownHint = g.plainSubstrByWidth(this.hint, maxW);
            g.text(shownHint, this.x, this.y, -10065030);
            if (this.focused && blink()) {
               g.fill(this.x, this.y - 1, this.x + 1, this.y + 9, -1644826);
            }
         } else {
            String full = masked ? "*".repeat(this.value.length()) : this.value;
            int start = 0;
            int c = Math.max(0, Math.min(this.cursor, full.length()));

            while (start < c && g.width(full.substring(start, c)) > maxW - 6) {
               start++;
            }

            String shown = g.plainSubstrByWidth(full.substring(start), maxW);
            if (this.selectAll && this.focused) {
               int sw = Math.min(maxW, g.width(shown));
               g.fill(this.x, this.y - 1, this.x + sw, this.y + 9, -14136454);
            }

            g.text(shown, this.x, this.y, -1644826);
            if (this.focused && !this.selectAll && blink()) {
               int rel = Math.max(0, Math.min(shown.length(), c - start));
               int cx = this.x + g.width(shown.substring(0, rel));
               g.fill(cx, this.y - 1, cx + 1, this.y + 9, -1);
            }
         }
      }
   }

   @Override
   public void onChar(char ch) {
      if (this.focused) {
         if (ch >= ' ' && ch != 127) {
            this.insert(String.valueOf(ch));
         }
      }
   }

   @Override
   public boolean onKey(int code, boolean ctrl, boolean shift, UiCanvas clipboard) {
      if (!this.focused) {
         return false;
      }

      if (ctrl) {
         if (code == 65) {
            this.selectAll = !this.value.isEmpty();
            this.cursor = this.value.length();
            return true;
         }

         if (code == 67) {
            if (!this.lastMasked && clipboard != null && !this.value.isEmpty()) {
               clipboard.setClipboard(this.value);
            }

            return true;
         }

         if (code == 88) {
            if (!this.lastMasked && clipboard != null && !this.value.isEmpty()) {
               clipboard.setClipboard(this.value);
            }

            if (this.selectAll || !this.value.isEmpty()) {
               this.value = "";
               this.cursor = 0;
               this.selectAll = false;
               if (this.onChange != null) {
                  this.onChange.accept(this.value);
               }
            }

            return true;
         }

         if (code == 86) {
            if (clipboard != null) {
               String clip = clipboard.getClipboard();
               if (clip != null && !clip.isEmpty()) {
                  clip = clip.replace("\r", "").replace("\n", " ");
                  this.insert(clip);
               }
            }

            return true;
         }
      }

      switch (code) {
         case 8:
            if (this.selectAll) {
               this.value = "";
               this.cursor = 0;
               this.selectAll = false;
               if (this.onChange != null) {
                  this.onChange.accept(this.value);
               }
            } else if (this.cursor > 0) {
               this.value = this.value.substring(0, this.cursor - 1) + this.value.substring(this.cursor);
               this.cursor--;
               if (this.onChange != null) {
                  this.onChange.accept(this.value);
               }
            }

            return true;
         case 35:
            this.selectAll = false;
            this.cursor = this.value.length();
            return true;
         case 36:
            this.selectAll = false;
            this.cursor = 0;
            return true;
         case 37:
            this.selectAll = false;
            if (this.cursor > 0) {
               this.cursor--;
            }

            return true;
         case 39:
            this.selectAll = false;
            if (this.cursor < this.value.length()) {
               this.cursor++;
            }

            return true;
         case 127:
            if (this.selectAll) {
               this.value = "";
               this.cursor = 0;
               this.selectAll = false;
               if (this.onChange != null) {
                  this.onChange.accept(this.value);
               }
            } else if (this.cursor < this.value.length()) {
               this.value = this.value.substring(0, this.cursor) + this.value.substring(this.cursor + 1);
               if (this.onChange != null) {
                  this.onChange.accept(this.value);
               }
            }

            return true;
         default:
            return false;
      }
   }

   private void insert(String txt) {
      if (this.selectAll) {
         this.value = "";
         this.cursor = 0;
         this.selectAll = false;
      }

      int room = this.maxLen - this.value.length();
      if (room > 0) {
         if (txt.length() > room) {
            txt = txt.substring(0, room);
         }

         this.value = this.value.substring(0, this.cursor) + txt + this.value.substring(this.cursor);
         this.cursor = this.cursor + txt.length();
         if (this.onChange != null) {
            this.onChange.accept(this.value);
         }
      }
   }

   private static boolean blink() {
      return System.currentTimeMillis() / 500L % 2L == 0L;
   }
}
