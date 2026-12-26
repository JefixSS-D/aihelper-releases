package local.evohelper.highlight;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import local.evohelper.Config;
import local.evohelper.EvoHelperClient;
import local.evohelper.data.DataManager;
import local.evohelper.data.PlayerData;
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
 * Важно: рамка рисуется обычным RenderType.lines() без отключения теста глубины, поэтому
 * игрока за стеной не видно (это и просили: «работала, но не сквозь стены»). Если нужно
 * наоборот, включите «сквозь стены» в настройках — тогда тест глубины отключается.
 */
public final class Highlight {
	private Highlight() {}

	public static void register() {
		WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
			try {
				render(ctx.matrixStack());
			} catch (Throwable t) {
				EvoHelperClient.LOG.warn("Ошибка отрисовки подсветки", t);
			}
		});
	}

	/** pose — матрица мира из события отрисовки (камера уже учтена). */
	private static void render(PoseStack pose) {
		Config cfg = Config.get();
		if (!cfg.highlight || !cfg.active() || !cfg.highlight_players) return;
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null || mc.player == null) return;

		Camera camera = mc.gameRenderer.getMainCamera();
		Vec3 cam = camera.getPosition();
		MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
		VertexConsumer lines = buffers.getBuffer(RenderType.lines());
		int alpha = Math.max(0, Math.min(255, Math.round(cfg.highlight_alpha / 100f * 255f)));
		boolean drawn = false;

		for (AbstractClientPlayer player : level.players()) {
			if (player == mc.player || player.isSpectator()) continue;
			String nick = player.getGameProfile().getName();
			PlayerData data = DataManager.get(nick);
			boolean enemy = cfg.isEnemy(nick);
			boolean friend = cfg.isFriend(nick);
			if (data == null && !enemy && !friend) continue;
			if (cfg.highlight_range > 0 && player.distanceTo(mc.player) > cfg.highlight_range) continue;

			int color = cfg.colorFor(nick, data == null ? "" : data.clan, alpha);
			float r = ((color >> 16) & 0xFF) / 255f;
			float gg = ((color >> 8) & 0xFF) / 255f;
			float b = (color & 0xFF) / 255f;
			float a = ((color >> 24) & 0xFF) / 255f;

			AABB box = player.getBoundingBox().inflate(0.08);
			pose.pushPose();
			pose.translate(-cam.x, -cam.y, -cam.z);
			LevelRenderer.renderLineBox(pose, lines, box, r, gg, b, a);
			// вторая, внешняя рамка — чуть заметнее
			LevelRenderer.renderLineBox(pose, lines, box.inflate(0.06), r, gg, b, a * 0.55f);
			pose.popPose();
			drawn = true;
		}
		if (!drawn) return;

		if (cfg.highlight_through_walls) {
			// «сквозь стены»: отключаем глубину только на время отрисовки буфера
			RenderSystem.disableDepthTest();
			buffers.endBatch(RenderType.lines());
			RenderSystem.enableDepthTest();
		} else {
			buffers.endBatch(RenderType.lines());
		}
	}
}
