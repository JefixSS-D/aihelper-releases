package local.aihelper.evo;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Подсветка игроков по кланам/врагам — рамка вокруг модели.
 *
 * По умолчанию рисуется обычным линиями с тестом глубины, поэтому игрока за стеной не видно
 * («работает, но не сквозь стены»). Пункт «сквозь стены» в меню отключает глубину только для этой отрисовки.
 */
public final class ClanHighlight {
	private ClanHighlight() {
	}

	public static void register() {
		WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
			try {
				render(ctx.matrixStack());
			} catch (Throwable ignored) {
			}
		});
	}

	private static void render(PoseStack pose) {
		EvoConfig cfg = EvoConfig.get();
		if (!cfg.highlight || !cfg.highlight_players || !cfg.active()) return;
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null || mc.player == null) return;

		Camera camera = mc.gameRenderer.getMainCamera();
		Vec3 cam = camera.getPosition();
		MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
		VertexConsumer lines = buffers.getBuffer(RenderType.lines());
		int alpha = Math.max(0, Math.min(255, Math.round(cfg.highlight_alpha / 100.0F * 255.0F)));
		boolean drawn = false;

		for (AbstractClientPlayer player : level.players()) {
			if (player == mc.player || player.isSpectator()) continue;
			String nick = player.getGameProfile().getName();
			ClanPlayer data = ClanBase.get(nick);
			boolean enemy = cfg.isEnemy(nick);
			boolean friend = cfg.isFriend(nick);
			if (data == null && !enemy && !friend) continue;
			if (cfg.highlight_range > 0 && player.distanceTo(mc.player) > cfg.highlight_range) continue;

			int color = cfg.colorFor(nick, data == null ? "" : data.clan, alpha);
			float r = (color >> 16 & 0xFF) / 255.0F;
			float gg = (color >> 8 & 0xFF) / 255.0F;
			float b = (color & 0xFF) / 255.0F;
			float a = (color >> 24 & 0xFF) / 255.0F;

			AABB box = player.getBoundingBox().inflate(0.08);
			pose.pushPose();
			pose.translate(-cam.x, -cam.y, -cam.z);
			LevelRenderer.renderLineBox(pose, lines, box, r, gg, b, a);
			LevelRenderer.renderLineBox(pose, lines, box.inflate(0.06), r, gg, b, a * 0.55F);
			pose.popPose();
			drawn = true;
		}
		if (!drawn) return;

		// Подсветка сквозь блоки запрещена: конвейер всегда с тестом глубины,
		// поэтому игрока за стеной не видно. Отключать это возможности нет.
		RenderSystem.enableDepthTest();
		buffers.endBatch(RenderType.lines());
	}
}
