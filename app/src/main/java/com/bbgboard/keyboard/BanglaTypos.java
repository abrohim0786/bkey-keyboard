package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/** Certain Bangla misspellings (never right on their own), each with its standard spelling. */
final class BanglaTypos {
    private BanglaTypos() {}

    private static final Map<String, String> MAP = new HashMap<>();
    static {
        String[] p = {
            "সহযোগীতা", "সহযোগিতা",
            "প্রতিযোগীতা", "প্রতিযোগিতা",
            "আকাংখা", "আকাঙ্ক্ষা",
            "পরিস্কার", "পরিষ্কার",
            "বিভিষিকা", "বিভীষিকা",
            "সমীচিন", "সমীচীন",
            "মন্ত্রীপরিষদ", "মন্ত্রিপরিষদ",
            "শারিরীক", "শারীরিক",
            "তিরষ্কার","তিরস্কার", "ব্যপার","ব্যাপার", "শিরচ্ছেদ","শিরশ্ছেদ",
            "প্রযুজ্য","প্রযোজ্য", "নিদ্দিষ্ট","নির্দিষ্ট", "ব্যাবধান","ব্যবধান",
            "সৌজন্যতা","সৌজন্য", "উচিৎ","উচিত", "মুহুর্ত","মুহূর্ত", "আশির্বাদ","আশীর্বাদ", "প্রানী","প্রাণী", "পূরষ্কার","পুরস্কার", "ভূল","ভুল", "কারন","কারণ", "পরিক্ষা","পরীক্ষা", "দূর্নীতি","দুর্নীতি", "দূর্ঘটনা","দুর্ঘটনা", "অত্যাধিক","অত্যধিক", "ব্যাক্তি","ব্যক্তি", "উজ্বল","উজ্জ্বল"
        };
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
