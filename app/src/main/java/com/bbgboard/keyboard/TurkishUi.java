package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Turkish text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class TurkishUi {
    private TurkishUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Ekran görüntüsü kopyalandı — buraya yapıştırın");
        TEXT.put("Delete", "Sil");
        TEXT.put("Screenshot", "Ekran görüntüsü");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved",
                "Gizli mod açık\nPano gizli ve yeni hiçbir şey kaydedilmiyor");
        TEXT.put("Nothing copied yet", "Henüz bir şey kopyalanmadı");
        TEXT.put("Unpin", "Sabitlemeyi kaldır");
        TEXT.put("Pin", "Sabitle");
        TEXT.put("Expand", "Genişlet");
        TEXT.put("Collapse", "Daralt");
        TEXT.put("Search KLIPY...", "KLIPY'de ara...");
        TEXT.put("Search emoji...", "Emoji ara...");
        TEXT.put("No emoji found", "Emoji bulunamadı");
        TEXT.put("Undo", "Geri al");
        TEXT.put("No recent emojis yet", "Henüz son kullanılan emoji yok");
        TEXT.put("No recent GIFs yet", "Henüz son kullanılan GIF yok");
        TEXT.put("No recent kaomoji yet", "Henüz son kullanılan kaomoji yok");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Silmek için bir emojiye uzun basın");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Silmek için bir GIF'e uzun basın");
        TEXT.put("Loading...", "Yükleniyor...");
        TEXT.put("Couldn't load: ", "Yüklenemedi: ");
        TEXT.put("No results", "Sonuç yok");
        TEXT.put("Recently used", "Son kullanılanlar");
        TEXT.put("Search results", "Arama sonuçları");
        TEXT.put("Trending now", "Şu anda popüler");
        TEXT.put("This app doesn't allow sending GIFs here", "Bu uygulama buradan GIF gönderilmesine izin vermiyor");
        TEXT.put("This app doesn't allow sending screenshots here", "Bu uygulama buradan ekran görüntüsü gönderilmesine izin vermiyor");
        TEXT.put("Couldn't load GIF", "GIF yüklenemedi");
        TEXT.put("Couldn't load the sticker", "Çıkartma yüklenemedi");
        TEXT.put("Microphone permission is needed", "Mikrofon izni gerekiyor");
        TEXT.put("No internet connection for voice typing", "Sesle yazma için internet bağlantısı yok");
        TEXT.put("Listening… tap to pause", "Dinliyorum… duraklatmak için dokunun");
        TEXT.put("Paused. Tap to continue", "Duraklatıldı. Devam etmek için dokunun");
        TEXT.put("Voice typing failed", "Sesle yazma başarısız oldu");
        TEXT.put("Voice typing isn't available on this device", "Sesle yazma bu cihazda kullanılamıyor");
        TEXT.put("GIF copied — paste it here", "GIF kopyalandı — buraya yapıştırın");
        TEXT.put("Text editing", "Metin düzenleme");
        TEXT.put("Shortcuts", "Kısayollar");
        TEXT.put("Incognito mode", "Gizli mod");
        TEXT.put("Share", "Paylaş");
        TEXT.put("Stickers", "Çıkartmalar");
        TEXT.put("My stickers", "Çıkartmalarım");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Silmek için çıkartmanıza uzun basın");
        TEXT.put("New sticker", "Yeni çıkartma");
        TEXT.put("Type your sticker's words...", "Çıkartmanın sözlerini yazın...");
        TEXT.put("Tap to change color", "Rengi değiştirmek için dokunun");
        TEXT.put("My sticker", "Çıkartmam");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Silmek için bir çıkartmaya uzun basın");
        TEXT.put("All stickers", "Tüm çıkartmalar");
        TEXT.put("This app doesn't allow sending stickers here", "Bu uygulama burada çıkartma gönderilmesine izin vermiyor");
        TEXT.put("Preferences", "Tercihler");
        TEXT.put("Settings", "Ayarlar");
        TEXT.put("Emoji", "Emoji");
        TEXT.put("Clipboard", "Pano");
        TEXT.put("Classic", "Klasik");
        TEXT.put("Smiling", "Gülen");
        TEXT.put("Love", "Aşk");
        TEXT.put("Hugging", "Sarılma");
        TEXT.put("Flexing", "Güç");
        TEXT.put("Animals", "Hayvanlar");
        TEXT.put("Sad", "Üzgün");
        TEXT.put("Angry", "Kızgın");
        TEXT.put("Surprised", "Şaşkın");
        TEXT.put("Shrug", "Omuz silkme");
        TEXT.put("One-handed", "Tek el");
        TEXT.put("Resize", "Yeniden boyutlandır");
        TEXT.put("Themes", "Temalar");
        TEXT.put("Languages", "Diller");
        TEXT.put("Tap + or − to pick the bar's tools", "Çubuğun araçlarını seçmek için + veya −'ye dokunun");
        TEXT.put("The bar is full; remove a tool first", "Çubuk dolu; önce bir aracı kaldırın");
        TEXT.put("Select", "Seç");
        TEXT.put("Select all", "Tümünü seç");
        TEXT.put("Copy", "Kopyala");
        TEXT.put("Paste", "Yapıştır");
    }

    /** Turkish for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String tr = TEXT.get(english);
        return tr != null ? tr : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Son kullanılanlar",
        "İfadeler ve duygular",
        "İnsanlar ve vücut",
        "Doğa ve etkinlikler",
        "Hayvanlar",
        "Yiyecek ve içecek",
        "Seyahat ve yerler",
        "Semboller ve bayraklar"
    };
}
