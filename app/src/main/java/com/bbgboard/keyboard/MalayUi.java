package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Malay text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class MalayUi {
    private MalayUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Tangkapan skrin disalin — tampalkannya di sini");
        TEXT.put("Delete", "Padam");
        TEXT.put("Screenshot", "Tangkapan skrin");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "Mod inkognito dihidupkan\nPapan keratan disembunyikan dan tiada yang baharu disimpan");
        TEXT.put("Nothing copied yet", "Belum ada yang disalin");
        TEXT.put("Unpin", "Nyahsemat");
        TEXT.put("Pin", "Semat");
        TEXT.put("Expand", "Kembangkan");
        TEXT.put("Collapse", "Runtuhkan");
        TEXT.put("Search KLIPY...", "Cari KLIPY...");
        TEXT.put("Search emoji...", "Cari emoji...");
        TEXT.put("No emoji found", "Tiada emoji ditemui");
        TEXT.put("Undo", "Buat asal");
        TEXT.put("No recent emojis yet", "Belum ada emoji terbaharu");
        TEXT.put("No recent GIFs yet", "Belum ada GIF terbaharu");
        TEXT.put("No recent kaomoji yet", "Belum ada kaomoji terbaharu");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Tekan lama mana-mana emoji untuk memadamnya");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Tekan lama mana-mana GIF untuk memadamnya");
        TEXT.put("Loading...", "Memuatkan...");
        TEXT.put("Couldn't load: ", "Tidak dapat dimuatkan: ");
        TEXT.put("No results", "Tiada hasil");
        TEXT.put("Recently used", "Digunakan baru-baru ini");
        TEXT.put("Search results", "Hasil carian");
        TEXT.put("Trending now", "Sohor kini");
        TEXT.put("This app doesn't allow sending GIFs here", "Apl ini tidak membenarkan GIF dihantar di sini");
        TEXT.put("This app doesn't allow sending screenshots here", "Apl ini tidak membenarkan tangkapan skrin dihantar di sini");
        TEXT.put("Couldn't load GIF", "Tidak dapat memuatkan GIF");
        TEXT.put("Couldn't load the sticker", "Tidak dapat memuatkan pelekat");
        TEXT.put("Microphone permission is needed", "Kebenaran mikrofon diperlukan");
        TEXT.put("No internet connection for voice typing", "Tiada sambungan Internet untuk taipan suara");
        TEXT.put("Listening… tap to pause", "Mendengar… ketik untuk jeda");
        TEXT.put("Paused. Tap to continue", "Dijeda. Ketik untuk sambung");
        TEXT.put("Voice typing failed", "Taipan suara gagal");
        TEXT.put("Voice typing isn't available on this device", "Taipan suara tidak tersedia pada peranti ini");
        TEXT.put("GIF copied — paste it here", "GIF disalin — tampalkannya di sini");
        TEXT.put("Text editing", "Pengeditan teks");
        TEXT.put("Shortcuts", "Pintasan");
        TEXT.put("Incognito mode", "Mod inkognito");
        TEXT.put("Share", "Kongsi");
        TEXT.put("Stickers", "Pelekat");
        TEXT.put("My stickers", "Pelekat saya");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Tekan lama pelekat anda untuk memadamnya");
        TEXT.put("New sticker", "Pelekat baharu");
        TEXT.put("Type your sticker's words...", "Taip perkataan pelekat...");
        TEXT.put("Tap to change color", "Ketik untuk tukar warna");
        TEXT.put("My sticker", "Pelekat saya");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Tekan lama mana-mana pelekat untuk memadamnya");
        TEXT.put("All stickers", "Semua pelekat");
        TEXT.put("This app doesn't allow sending stickers here", "Apl ini tidak membenarkan penghantaran pelekat di sini");
        TEXT.put("Preferences", "Keutamaan");
        TEXT.put("Settings", "Tetapan");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Papan keratan");
        TEXT.put("Classic", "Klasik");
        TEXT.put("Smiling", "Senyum");
        TEXT.put("Love", "Cinta");
        TEXT.put("Hugging", "Pelukan");
        TEXT.put("Flexing", "Kuat");
        TEXT.put("Animals", "Haiwan");
        TEXT.put("Sad", "Sedih");
        TEXT.put("Angry", "Marah");
        TEXT.put("Surprised", "Terkejut");
        TEXT.put("Shrug", "Entahlah");
        TEXT.put("One-handed", "Satu tangan");
        TEXT.put("Resize", "Ubah saiz");
        TEXT.put("Themes", "Tema");
        TEXT.put("Languages", "Bahasa");
        TEXT.put("Tap + or − to pick the bar's tools", "Ketik + atau − untuk memilih alat bar");
        TEXT.put("The bar is full; remove a tool first", "Bar penuh; buang satu alat dahulu");
        TEXT.put("Select", "Pilih");
        TEXT.put("Select all", "Pilih semua");
        TEXT.put("Copy", "Salin");
        TEXT.put("Paste", "Tampal");
    }

    /** Malay for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String ms = TEXT.get(english);
        return ms != null ? ms : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Digunakan baru-baru ini",
        "Smiley dan emosi",
        "Orang dan badan",
        "Alam dan acara",
        "Haiwan",
        "Makanan dan minuman",
        "Perjalanan dan tempat",
        "Simbol dan bendera"
    };
}
