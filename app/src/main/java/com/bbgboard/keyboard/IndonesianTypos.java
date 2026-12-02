package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/** Certain Indonesian misspellings (never right on their own), each with its standard spelling. */
final class IndonesianTypos {
    private IndonesianTypos() {}

    private static final Map<String, String> MAP = new HashMap<>();
    static {
        String[] p = {
            "apotik","apotek", "atlit","atlet", "aktifitas","aktivitas", "analisa","analisis",
            "nasehat","nasihat", "resiko","risiko", "ijin","izin", "sekedar","sekadar",
            "kwalitas","kualitas", "karir","karier", "kreatifitas","kreativitas", "hipotesa","hipotesis",
            "silahkan","silakan", "merubah","mengubah", "ketrampilan","keterampilan", "komplek","kompleks",
            "dimana","di mana", "kemana","ke mana", "darimana","dari mana", "disini","di sini", "disana","di sana",
            "kesini","ke sini", "kesana","ke sana",
            "rapot","rapor", "terimakasih","terima kasih", "ahir","akhir", "akir","akhir",
            "ahlak","akhlak", "ihlas","ikhlas", "ijasah","ijazah", "tehnik","teknik",
            "tehnologi","teknologi", "tehnisi","teknisi", "managemen","manajemen", "musium","museum",
            "azas","asas", "azasi","asasi", "difinisi","definisi", "penasehat","penasihat",
            "motifasi","motivasi", "masarakat","masyarakat", "anggauta","anggota", "illustrasi","ilustrasi",
            "varitas","varietas", "standarisasi","standardisasi", "aktip","aktif", "positip","positif",
            "produktip","produktif", "tarip","tarif", "kwantum","kuantum", "kwota","kuota",
            "kwalifikasi","kualifikasi", "likwidasi","likuidasi", "konsekuwensi","konsekuensi", "arkheologi","arkeologi",
            "psikhologi","psikologi", "psikhis","psikis", "sintesa","sintesis", "menganalisa","menganalisis",
            "lajim","lazim", "intensip","intensif", "konggres","kongres", "tapsiran","tafsiran"
        };
        for (int i = 0; i + 1 < p.length; i += 2) MAP.put(p[i], p[i + 1]);
    }

    /** The standard spelling for a certain misspelling (lowercase key), or null. */
    static String get(String lowerWord) {
        return MAP.get(lowerWord);
    }

    static Map<String, String> all() {
        return MAP;
    }
}
