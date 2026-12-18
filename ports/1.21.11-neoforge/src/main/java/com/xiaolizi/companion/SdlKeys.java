package com.xiaolizi.companion;

/**
 * MC 26.3 改用 SDL：KeyEvent.key() 是 SDL 扫描码、KeyEvent.keycode() 是 SDL 字符码，
 * 和老 GLFW 的 32/256/257/259… 编号对不上，导致空格、回车、退格、ESC 全部失灵。
 * 这里统一换算回老编号，并给没有 char 事件的输入框提供字符兜底。
 */
public final class SdlKeys {
    private SdlKeys() {
    }

    /** 把 SDL 扫描码/字符码换算成旧的 GLFW 键值；其余原样返回。 */
    public static int norm(int key, int keycode) {
        if (keycode == 27 || key == 41) return 256;                                // ESC
        if (keycode == 13 || keycode == 10 || key == 40 || key == 88) return 257;   // Enter / 小键盘 Enter
        if (keycode == 8 || key == 42) return 259;                                 // Backspace
        if (keycode == 127 || key == 76) return 261;                               // Delete
        if (keycode == 32 || key == 44) return 32;                                 // Space
        if (keycode == 9 || key == 43) return 258;                                 // Tab
        if (keycode == 0x4000004F || key == 79) return 262;                        // Right
        if (keycode == 0x40000050 || key == 80) return 263;                        // Left
        if (keycode == 0x40000052 || key == 82) return 265;                        // Up
        if (keycode == 0x40000051 || key == 81) return 264;                        // Down
        if (keycode == 0x4000004A || key == 74) return 268;                        // Home
        if (keycode == 0x4000004D || key == 77) return 269;                        // End
        if (keycode == 0x4000004B || key == 75) return 266;                        // PageUp
        if (keycode == 0x4000004E || key == 78) return 267;                        // PageDown
        if (keycode == 0x4000003E || key == 62) return 294;                        // F5
        return key;
    }

    /** keyPressed 兜底：不依赖 SDL char 事件，直接把可打印键转成字符。 */
    public static String printable(int key, int keycode, int mods) {
        if ((mods & 2) != 0 || (mods & 4) != 0) return null; // Ctrl / Alt 组合键不写字符
        boolean shift = (mods & 1) != 0;
        // 26.3 的 keycode 就是字符码（a-z / 0-9 / 标点 / 空格），直接拿来用最稳。
        if (keycode >= 32 && keycode <= 126) {
            char c = (char) keycode;
            if (c >= 'a' && c <= 'z' && shift) c = Character.toUpperCase(c);
            else if (c >= 'A' && c <= 'Z' && !shift) c = Character.toLowerCase(c);
            return String.valueOf(c);
        }
        if (key >= 65 && key <= 90) {
            return String.valueOf((char) (shift ? key : key + 32));
        }
        if (key >= 48 && key <= 57) {
            if (!shift) return String.valueOf((char) key);
            return switch (key) {
                case 48 -> ")";
                case 49 -> "!";
                case 50 -> "@";
                case 51 -> "#";
                case 52 -> "$";
                case 53 -> "%";
                case 54 -> "^";
                case 55 -> "&";
                case 56 -> "*";
                case 57 -> "(";
                default -> null;
            };
        }
        return switch (key) {
            case 32 -> " ";
            case 45 -> shift ? "_" : "-";
            case 61 -> shift ? "+" : "=";
            case 91 -> shift ? "{" : "[";
            case 93 -> shift ? "}" : "]";
            case 92 -> shift ? "|" : "\\";
            case 59 -> shift ? ":" : ";";
            case 39 -> shift ? "\"" : "'";
            case 96 -> shift ? "~" : "`";
            case 44 -> shift ? "<" : ",";
            case 46 -> shift ? ">" : ".";
            case 47 -> shift ? "?" : "/";
            default -> null;
        };
    }
}
