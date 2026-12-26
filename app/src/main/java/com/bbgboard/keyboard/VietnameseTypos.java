package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Certain Vietnamese misspellings of everyday syllables: ươ written uơ ("nguời" -> "người"), and a
 * syllable ending in c, ch, p or t left without the tone it must have, when only one word has those
 * letters ("viêc" -> "việc"). Every wrong form is rejected by the Vietnamese Hunspell dictionary and
 * is not a word in any of the keyboard's dictionaries. Syllables that could be two words ("thât" for
 * thật / thất) and words typed with no marks at all are never changed.
 */
final class VietnameseTypos {
    private VietnameseTypos() {}

    private static final Map<String, String> MAP = new HashMap<>();
    static {
        put(new String[]{
            "khơp", "khớp", "băc", "bắc", "truợt", "trượt", "trươt", "trượt", "nguyêt", "nguyệt", "đăp", "đắp",
            "nuớng", "nướng", "huớc", "hước", "hươc", "hước", "duới", "dưới", "đưt", "đứt", "ngưc", "ngực",
            "hêt", "hết", "đuợc", "được", "đươc", "được", "trât", "trật", "nâp", "nấp", "thuờng", "thường",
            "vuớng", "vướng", "tuơng", "tương", "truơng", "trương", "tăt", "tắt", "vuờn", "vườn",
            "siêt", "siết", "nưt", "nứt", "rưc", "rực", "thuợng", "thượng", "luợc", "lược", "lươc", "lược",
            "tuớc", "tước", "tươc", "tước", "sôc", "sốc", "thuơng", "thương", "chiêc", "chiếc", "uớc", "ước",
            "ươc", "ước", "nhâp", "nhập", "dôc", "dốc", "chưc", "chức", "suât", "suất", "giât", "giật",
            "nghiêt", "nghiệt", "giêt", "giết", "duợc", "dược", "dươc", "dược", "buớc", "bước", "bươc", "bước",
            "khăp", "khắp", "suờn", "sườn", "buôc", "buộc", "muời", "mười", "thuởng", "thưởng",
            "vuơng", "vương", "giâc", "giấc", "nuơng", "nương", "ruợu", "rượu", "muơi", "mươi", "thăc", "thắc",
            "kêt", "kết", "nguợc", "ngược", "ngươc", "ngược", "săp", "sắp", "khuât", "khuất", "mêt", "mệt",
            "nguời", "người", "đep", "đẹp", "cuờng", "cường", "điêp", "điệp", "lơp", "lớp", "luât", "luật",
            "chăc", "chắc", "phưc", "phức", "khiêt", "khiết", "rơt", "rớt", "chăt", "chặt", "băp", "bắp",
            "băt", "bắt", "xuơng", "xương", "dưt", "dứt", "găp", "gặp", "bêp", "bếp", "duyêt", "duyệt",
            "nôt", "nốt", "truợng", "trượng", "duỡng", "dưỡng", "điêc", "điếc", "sưc", "sức", "chuôt", "chuột",
            "diêt", "diệt", "diêp", "diệp", "nhưc", "nhức", "đơt", "đợt", "ngôt", "ngột", "ngôc", "ngốc",
            "hâp", "hấp", "nhiêt", "nhiệt", "nhuợc", "nhược", "nhươc", "nhược", "uớp", "ướp", "ươp", "ướp",
            "mâp", "mập", "luợt", "lượt", "bâc", "bậc", "tuởng", "tưởng", "đât", "đất", "ngât", "ngất",
            "hăc", "hắc", "cuời", "cười", "xiêc", "xiếc", "chôc", "chốc", "xuât", "xuất", "bơt", "bớt",
            "nhuợng", "nhượng", "huớng", "hướng", "răc", "rắc", "ruởi", "rưởi", "chuởng", "chưởng",
            "truớc", "trước", "trươc", "trước", "nôp", "nộp", "khiêp", "khiếp", "cưc", "cực", "thuớc", "thước",
            "thươc", "thước", "hôp", "hộp", "suơng", "sương", "vuợt", "vượt", "vươt", "vượt", "vưc", "vực",
            "nghiêp", "nghiệp", "quyêt", "quyết", "trưc", "trực", "lưc", "lực", "thăt", "thắt", "uớt", "ướt",
            "ươt", "ướt", "luờng", "lường", "chơt", "chợt", "cuỡi", "cưỡi", "hoăc", "hoặc", "dâp", "dập",
            "tiêp", "tiếp", "cuớc", "cước", "nhiêp", "nhiếp", "nhâc", "nhấc", "luớt", "lướt", "nuớc", "nước",
            "nươc", "nước", "luơng", "lương", "ruỡi", "rưỡi", "thăp", "thắp", "tuơi", "tươi", "luới", "lưới",
            "săt", "sắt", "liêt", "liệt", "phuớc", "phước", "phươc", "phước", "tât", "tất", "giuờng", "giường",
            "đâp", "đập", "khăc", "khắc", "nguơi", "ngươi", "guơng", "gương", "môt", "một", "ruôt", "ruột",
            "sôt", "sốt", "viêt", "viết", "hiêp", "hiệp", "tâp", "tập", "cuớp", "cướp", "cươp", "cướp",
            "cuới", "cưới", "chuớc", "chước", "truờng", "trường", "luợn", "lượn", "chuơng", "chương",
            "ngâp", "ngập", "truởng", "trưởng", "nguỡng", "ngưỡng", "xuởng", "xưởng", "cuôc", "cuộc",
            "rôt", "rốt", "tưc", "tức", "huởng", "hưởng", "suôt", "suốt", "râp", "rập", "rât", "rất",
            "duơng", "dương", "thuyêt", "thuyết", "đuơng", "đương", "thuât", "thuật", "giăt", "giặt",
            "viêc", "việc", "căt", "cắt", "huơng", "hương", "chêt", "chết", "muợn", "mượn", "đuờng", "đường",
            "guơm", "gươm", "lât", "lật", "sêp", "sếp", "cuợc", "cược", "buớm", "bướm", "tuớng", "tướng",
            "tuợng", "tượng", "gôc", "gốc", "suớng", "sướng", "quôc", "quốc", "duờng", "dường", "vưt", "vứt",
            "xêp", "xếp", "suởi", "sưởi", "phuơng", "phương", "luỡi", "lưỡi", "kiêp", "kiếp", "cuỡng", "cưỡng",
            "năp", "nắp", "luời", "lười", "hơp", "hợp", "nhuờng", "nhường", "luợng", "lượng", "luỡng", "lưỡng",
            "cuơng", "cương", "nhăc", "nhắc", "uơng", "ương", "tuờng", "tường"
        });
    }

    private static void put(String[] p) {
        for (int i = 0; i + 1 < p.length; i += 2) MAP.put(p[i], p[i + 1]);
    }

    /** The standard spelling for a certain misspelling, or null. */
    static String get(String word) {
        return MAP.get(word);
    }

    static Map<String, String> all() {
        return MAP;
    }
}
