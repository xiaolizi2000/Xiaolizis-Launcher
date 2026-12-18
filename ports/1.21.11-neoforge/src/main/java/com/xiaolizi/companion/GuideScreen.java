package com.xiaolizi.companion;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.List;

/** 内置指南：离线说明常用功能。 */
public final class GuideScreen extends GlassScreen {
    private record Entry(String tag, String title, String body) {}
    private static final List<Entry> ENTRIES = List.of(
        new Entry("开始", "第一次进世界", "F9 主面板，F7 工具箱，F10 设置，F8 联机，End 控制音乐。"),
        new Entry("按键", "常用快捷键", "M 地图，J 聊天记录，G 材料账本，K 复制坐标，P 快速堆叠。"),
        new Entry("生存", "死亡坐标", "死亡时聊天栏给出坐标，整行可点击复制；K 键可随时复制当前位置。"),
        new Entry("生存", "耐久告急", "背包或护甲耐久低于阈值时提醒，同一物品每 30 秒最多提示一次。"),
        new Entry("地图", "地图与远征", "小地图和大地图使用原版地图瓦片；支持标记、导航与多维度坐标。"),
        new Entry("堆叠", "附近箱子堆叠", "使用 /xlstack [半径]，默认半径 8，范围限制为 2 到 24 格，不移动装备。"),
        new Entry("指令", "闹钟与下载", "使用 /xl clock alarm、/xl clock timer、/xl clock reset 和 /xl download <url>。"),
        new Entry("安全", "下载校验", "下载器支持 HTTP Range 分段和 SHA-256 校验，文件保存在游戏目录下的下载文件夹。")
    );
    private double scroll;
    public GuideScreen(Screen parent) { super(Component.literal("内置指南"), parent); }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        drawFrame(g); drawHeader(g, "内置指南", "离线说明，按滚轮浏览", null);
        int x=contentX(), y=contentY()+34, w=contentW(), h=contentH()-42;
        g.enableScissor(x,y,x+w,y+h); int cy=y-(int)scroll;
        for (Entry e:ENTRIES) {
            int cardH=52;
            if(cy+cardH>=y&&cy<=y+h){
                Paint.roundRect(g,x+8,cy,w-16,cardH-4,9,Paint.withAlpha(Theme.panelBody(),210));
                Paint.stroke(g,x+8,cy,w-16,cardH-4,9,Paint.withAlpha(Theme.accentOrZero(),90));
                g.drawString(font,Component.literal(e.tag()),x+18,cy+8,Theme.accentOrZero(),false);
                g.drawString(font,Component.literal(e.title()),x+18+font.width(e.tag())+10,cy+8,Theme.pick(0xF5FBF7,0x17211D),false);
                g.drawString(font,Component.literal(font.substrByWidth(Component.literal(e.body()),w-38).getString()),x+18,cy+24,Theme.pick(0xA7B7B1,0x53635D),false);
            }
            cy+=cardH;
        }
        g.disableScissor();
    }
    @Override public boolean mouseScrolled(double mouseX,double mouseY,double scrollX,double scrollY){
        scroll=Math.max(0,Math.min(ENTRIES.size()*52-Math.max(1,contentH()-42),scroll-scrollY*18)); return true;
    }
}