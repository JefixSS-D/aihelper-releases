package local.evohelper;

/**
 * Чистит «зависшие» ошибки GLFW, оставленные чужим кодом до glfwInit.
 *
 * В 26.2 первый шаг GLX._initGlfw — Window.checkGlfwError(), и любая ошибка,
 * лежащая в очереди GLFW к этому моменту, валит игру с
 * "GLFW error before init: [0x10001] The GLFW library is not initialized".
 * Кладёт её туда любой мод, дёрнувший GLFW слишком рано (например,
 * KeyMapping.getTranslatedKeyMessage() → GLFW.glfwGetKeyName в onInitializeClient).
 *
 * Такие ошибки информативны только для автора того мода, а игру убивают целиком,
 * поэтому перед ванильной проверкой их вычитываем и пишем в boot.log.
 */
public final class GlfwPreInit {
   private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(EvoPaths.MOD_ID);
   /** Заведомо больше любого реального «мусора»: застрявший источник не держит игру. */
   private static final int MAX_DRAIN = 16;

   private GlfwPreInit() {
   }

   /** Гасит все накопленные ошибки (не больше {@link #MAX_DRAIN}) и возвращает их число. */
   public static int drain() {
      int drained = 0;

      try {
         while (drained < MAX_DRAIN) {
            int code;
            String text;

            try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
               org.lwjgl.PointerBuffer buffer = stack.mallocPointer(1);
               code = org.lwjgl.glfw.GLFW.glfwGetError(buffer);
               if (code == 0) {
                  break;
               }

               long address = buffer.get(0);
               text = address == 0L ? null : org.lwjgl.system.MemoryUtil.memUTF8(address);
            }

            drained++;
            EvoBoot.note("glfw: до glfwInit была чужая ошибка [0x" + Integer.toHexString(code) + "]"
               + (text == null ? "" : " " + text) + " — погашена, игра продолжает запуск");
         }
      } catch (Throwable t) {
         EvoBoot.note("glfw: очередь ошибок недоступна (" + t.getClass().getSimpleName() + ")");
      }

      if (drained == 0) {
         EvoBoot.note("glfw: очередь чистая, чужих ранних ошибок нет");
      }

      LOG.warn("EvoHelper: ранних ошибок GLFW погашено: {}", drained);
      return drained;
   }
}
