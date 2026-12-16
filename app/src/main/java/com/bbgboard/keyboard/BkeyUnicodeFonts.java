package com.bbgboard.keyboard;

/**
 * 100% offline Unicode stylized text mapper for BKey Keyboard.
 * Maps ASCII Latin letters ({@code A-Z}, {@code a-z}) into mathematical/styled Unicode blocks
 * while safely keeping digits, emojis, punctuation, whitespace, and non-Latin scripts untouched.
 */
public final class BkeyUnicodeFonts {

    public static final int STYLE_NORMAL = 0;
    public static final int STYLE_BOLD = 1;
    public static final int STYLE_ITALIC = 2;
    public static final int STYLE_BOLD_ITALIC = 3;
    public static final int STYLE_SCRIPT = 4;
    public static final int STYLE_MONOSPACE = 5;
    public static final int STYLE_BUBBLE = 6;
    public static final int STYLE_SMALL_CAPS = 7;
    public static final int STYLE_DOUBLE_STRUCK = 8;
    public static final int STYLE_COUNT = 9;

    private static final String[] SMALL_CAPS_LOWER = {
            "ᴀ", "ʙ", "ᴄ", "ᴅ", "ᴇ", "ꜰ", "ɢ", "ʜ", "ɪ", "ᴊ",
            "ᴋ", "ʟ", "ᴍ", "ɴ", "ᴏ", "ᴘ", "ǫ", "ʀ", "ꜱ", "ᴛ",
            "ᴜ", "ᴠ", "ᴡ", "x", "ʏ", "ᴢ"
    };

    private BkeyUnicodeFonts() {}

    public static int clampStyle(int style) {
        return (style >= STYLE_NORMAL && style < STYLE_COUNT) ? style : STYLE_NORMAL;
    }

    public static String styleLabel(int style) {
        switch (clampStyle(style)) {
            case STYLE_BOLD: return "𝐁𝐨𝐥𝐝";
            case STYLE_ITALIC: return "𝐼𝑡𝑎𝑙𝑖𝑐";
            case STYLE_BOLD_ITALIC: return "𝑩𝒐𝒍𝒅";
            case STYLE_SCRIPT: return "𝓢𝓬𝓻𝓲𝓹𝓽";
            case STYLE_MONOSPACE: return "𝙼𝚘𝚗𝚘";
            case STYLE_BUBBLE: return "Ⓑⓤⓑⓑⓛⓔ";
            case STYLE_SMALL_CAPS: return "Sᴍᴀʟʟ Cᴀᴘs";
            case STYLE_DOUBLE_STRUCK: return "𝔻𝕠𝕦𝕓𝕝𝕖";
            case STYLE_NORMAL:
            default: return "Normal";
        }
    }

    public static String styleBadge(int style) {
        switch (clampStyle(style)) {
            case STYLE_BOLD: return "𝐁𝐨𝐥𝐝";
            case STYLE_ITALIC: return "𝐼𝑡𝑎𝑙𝑖𝑐";
            case STYLE_BOLD_ITALIC: return "𝑩𝒐𝒍𝒅+";
            case STYLE_SCRIPT: return "𝓢𝓬𝓻𝓲𝓹𝓽";
            case STYLE_MONOSPACE: return "𝙼𝚘𝚗𝚘";
            case STYLE_BUBBLE: return "Ⓑⓤⓑ";
            case STYLE_SMALL_CAPS: return "Sᴍᴀʟʟ";
            case STYLE_DOUBLE_STRUCK: return "𝔻𝕓𝕝";
            case STYLE_NORMAL:
            default: return "";
        }
    }

    public static String transform(String input, int style) {
        if (input == null || input.isEmpty()) return input == null ? "" : input;
        int s = clampStyle(style);
        if (s == STYLE_NORMAL) return input;

        StringBuilder sb = new StringBuilder(input.length() * 2);
        int i = 0;
        final int len = input.length();
        while (i < len) {
            int cp = input.codePointAt(i);
            int charCount = Character.charCount(cp);
            if (cp >= 'A' && cp <= 'Z') {
                appendMappedUpper(sb, cp, s);
            } else if (cp >= 'a' && cp <= 'z') {
                appendMappedLower(sb, cp, s);
            } else {
                sb.appendCodePoint(cp);
            }
            i += charCount;
        }
        return sb.toString();
    }

    private static void appendMappedUpper(StringBuilder sb, int cp, int style) {
        int idx = cp - 'A';
        switch (style) {
            case STYLE_BOLD:
                sb.appendCodePoint(0x1D400 + idx);
                break;
            case STYLE_ITALIC:
                sb.appendCodePoint(0x1D434 + idx);
                break;
            case STYLE_BOLD_ITALIC:
                sb.appendCodePoint(0x1D468 + idx);
                break;
            case STYLE_SCRIPT:
                // Mathematical Bold Script has a complete, hole-free A-Z/a-z block.
                sb.appendCodePoint(0x1D4D0 + idx);
                break;
            case STYLE_MONOSPACE:
                sb.appendCodePoint(0x1D670 + idx);
                break;
            case STYLE_BUBBLE:
                sb.appendCodePoint(0x24B6 + idx);
                break;
            case STYLE_SMALL_CAPS:
                sb.appendCodePoint(cp);
                break;
            case STYLE_DOUBLE_STRUCK:
                sb.appendCodePoint(doubleStruckUpper(cp, idx));
                break;
            case STYLE_NORMAL:
            default:
                sb.appendCodePoint(cp);
                break;
        }
    }

    private static void appendMappedLower(StringBuilder sb, int cp, int style) {
        int idx = cp - 'a';
        switch (style) {
            case STYLE_BOLD:
                sb.appendCodePoint(0x1D41A + idx);
                break;
            case STYLE_ITALIC:
                // Mathematical Italic 'h' lives at U+210E (Planck constant).
                sb.appendCodePoint(cp == 'h' ? 0x210E : (0x1D44E + idx));
                break;
            case STYLE_BOLD_ITALIC:
                sb.appendCodePoint(0x1D482 + idx);
                break;
            case STYLE_SCRIPT:
                sb.appendCodePoint(0x1D4EA + idx);
                break;
            case STYLE_MONOSPACE:
                sb.appendCodePoint(0x1D68A + idx);
                break;
            case STYLE_BUBBLE:
                sb.appendCodePoint(0x24D0 + idx);
                break;
            case STYLE_SMALL_CAPS:
                sb.append(SMALL_CAPS_LOWER[idx]);
                break;
            case STYLE_DOUBLE_STRUCK:
                sb.appendCodePoint(0x1D552 + idx);
                break;
            case STYLE_NORMAL:
            default:
                sb.appendCodePoint(cp);
                break;
        }
    }

    private static int doubleStruckUpper(int cp, int idx) {
        switch (cp) {
            case 'C': return 0x2102;
            case 'H': return 0x210D;
            case 'N': return 0x2115;
            case 'P': return 0x2119;
            case 'Q': return 0x211A;
            case 'R': return 0x211D;
            case 'Z': return 0x2124;
            default: return 0x1D538 + idx;
        }
    }
}
