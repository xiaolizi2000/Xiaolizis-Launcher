package com.xiaolizi.companion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;

/**
 * 基岩版那款"纸娃娃"：游戏里屏幕角落一个立着的自己，跟着走路摆手摆腿、蹲下、抬头低头。
 *
 * <p>1.21.1 还没有 26.x 的 EntityRenderState 体系，直接复用原版背包预览
 * {@link InventoryScreen#renderEntityInInventoryFollowsMouse}，朝向、缩放和裁剪都由原版处理。</p>
 */
public final class PaperDoll {

    /** 纸娃娃的"观感高度"占九格皮肤的 1.8 格。 */
    private static final float MODEL_HEIGHT = 1.8f;

    /** 左上角时给模组 HUD 面板让出的最小高度；实际按面板行数动态加高。 */
    private static final int HUD_CLEARANCE = 82;

    private PaperDoll() {
    }

    public static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !CompanionConfig.dollEnabled()) return;
        // 只在游戏内画：标题屏、任何界面打开时都不画（F1 隐藏 HUD 时本回调也不会触发）
        if (mc.gui == null || mc.screen != null || mc.getOverlay() != null || mc.gameMode == null) return;
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || p.isSpectator()) return;

        try {
            int h = CompanionConfig.dollHeight();
            float scale = h / MODEL_HEIGHT;
            // 裁剪框得留余量：模型居中在框里，框小了会把头顶/脚底直接切平
            int boxW = Math.round(h * 0.98f);
            int boxH = Math.round(h * 1.30f);

            boolean right = "right".equals(CompanionConfig.dollPos());
            boolean hudLeft = CompanionConfig.hudEnabled() && !"right".equals(CompanionConfig.hudPos());
            int clearance = Math.max(HUD_CLEARANCE, HudOverlay.lastPanelHeight() + 8);
            int top = right || !hudLeft ? 10 : 10 + clearance;
            int x0 = right ? g.guiWidth() - 10 - boxW : 10;
            int y0 = top;
            x0 = Math.max(0, Math.min(Math.max(0, g.guiWidth() - boxW), x0 + CompanionConfig.dollOffsetX()));
            y0 = Math.max(0, Math.min(Math.max(0, g.guiHeight() - boxH), y0 + CompanionConfig.dollOffsetY()));
            int x1 = x0 + boxW;
            int y1 = y0 + boxH;

            // 鼠标指向框中心，头部保持正面；身体朝向由原版固定为 180°。
            InventoryScreen.renderEntityInInventoryFollowsMouse(
                    g, x0, y0, x1, y1, Math.max(1, Math.round(scale)),
                    0f, (x0 + x1) / 2f, (y0 + y1) / 2f, p);
        } catch (Throwable t) {
            // 渲染层永远不该把游戏带走
        }
    }
}
