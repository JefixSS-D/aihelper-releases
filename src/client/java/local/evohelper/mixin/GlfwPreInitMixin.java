package local.evohelper.mixin;

import java.util.function.LongSupplier;
import local.evohelper.GlfwPreInit;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Вешается на самый первый шаг запуска GLFW в 26.2.
 *
 * Ванильный GLX._initGlfw первым делом вызывает Window.checkGlfwError() и падает,
 * если очередь ошибок GLFW не пуста. Ошибку туда кладёт любой мод, дёрнувший GLFW
 * до glfwInit. Вычитываем очередь ДО ванильной проверки — тогда glfwInit проходит
 * штатно, а в boot.log остаётся строка о том, что кто-то был слишком ранним.
 *
 * Своих вызовов GLFW до glfwInit у мода нет (см. Keys.rawId), это защита от чужих.
 */
@Mixin(targets = "com.mojang.blaze3d.platform.GLX")
abstract class GlfwPreInitMixin {
   @Inject(method = "_initGlfw", at = @At("HEAD"))
   private static void evohelper$clearPendingGlfwErrors(CallbackInfoReturnable<LongSupplier> cir) {
      GlfwPreInit.drain();
   }
}
