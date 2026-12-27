package local.evohelper.mixin;

import local.evohelper.evo.ClanOutline;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Копия подхода PlayerHighlightMixin из EvoChat 1.2.0, посаженная на API 26.2.
 *
 * Там: @Inject в EntityRenderer.updateRenderState (ловим сущность) +
 * @ModifyVariable(argsOnly) в render (подменяем MultiBufferSource на тонированный).
 * Здесь: один @Inject в хвост EntityRenderer.extractRenderState(T entity, S state, float) —
 * единственное место, где в 26.2 рядом и сущность, и её render state, — и state.outlineColor
 * красится в цвет клана. Дальше ванильный рендер рисует контур в этом цвете.
 */
@Mixin(targets = "net.minecraft.client.renderer.entity.EntityRenderer")
abstract class EvoOutlineMixin {
   @Inject(method = "extractRenderState", at = @At("TAIL"))
   private void evohelper$clanOutline(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
      ClanOutline.apply(entity, state);
   }
}
