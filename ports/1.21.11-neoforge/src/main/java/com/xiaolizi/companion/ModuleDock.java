package com.xiaolizi.companion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/** 标题屏模块坞：只暴露目标版已有且可编译的核心模块。 */
public final class ModuleDock {
    private static final int SIZE=18, GAP=4;
    private static final String[] LABELS={"面板","设置","工具箱","地图","联机","指南"};
    private static final String[] IDS={"panel","settings","toolbox","map","lan","guide"};
    private ModuleDock(){}
    public static void render(GuiGraphics g,Screen screen,int mx,int my){
        Minecraft mc=Minecraft.getInstance(); int x=10,y=screen.height-10-SIZE;
        for(int i=0;i<LABELS.length;i++){ int cx=x+i*(SIZE+GAP);
            boolean hover=mx>=cx&&mx<=cx+SIZE&&my>=y&&my<=y+SIZE;
            Paint.roundRect(g,cx,y,SIZE,SIZE,5,Paint.withAlpha(Theme.panelBody(),hover?220:150));
            Paint.stroke(g,cx,y,SIZE,SIZE,5,Paint.withAlpha(hover?Theme.accentOrZero():0x7AA09A,hover?220:120));
            g.fill(cx+5,y+5,cx+13,y+7,hover?Theme.accentOrZero():0xB8C9C3);
            g.fill(cx+5,y+9,cx+13,y+11,hover?Theme.accentOrZero():0xB8C9C3);
            if(hover){ int tw=mc.font.width(LABELS[i])+10, tx=Math.min(screen.width-tw-4,cx);
                Paint.roundRect(g,tx,y-18,tw,15,7,Paint.withAlpha(Theme.panelBody(),230));
                g.drawString(mc.font,LABELS[i],tx+5,y-15,Theme.pick(0xF5FBF7,0x17211D),false);
            }
        }
    }
    public static boolean click(Screen parent,double mx,double my){
        int x=10,y=parent.height-10-SIZE;
        for(int i=0;i<IDS.length;i++){ int cx=x+i*(SIZE+GAP);
            if(mx>=cx&&mx<=cx+SIZE&&my>=y&&my<=y+SIZE){ open(parent,IDS[i]); return true; }
        }
        return false;
    }
    private static void open(Screen parent,String id){ Minecraft mc=Minecraft.getInstance();
        switch(id){
            case "panel" -> mc.setScreenAndShow(new CompanionScreen(parent));
            case "settings" -> mc.setScreenAndShow(new CompanionSettingsScreen(parent));
            case "toolbox" -> mc.setScreenAndShow(new ToolboxScreen(parent));
            case "map" -> mc.setScreenAndShow(new XiaoliziMapScreen(parent));
            case "lan" -> mc.setScreenAndShow(new LanScreen(parent));
            case "guide" -> mc.setScreenAndShow(new GuideScreen(parent));
        }
    }
}