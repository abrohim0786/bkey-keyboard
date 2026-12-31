package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Vietnamese text for the keyboard's own drawers (clipboard, emoji, GIF, text editing), keyed by the
 * English string the drawer code already carries. Anything missing falls back to the English text.
 */
final class VietnameseUi {
    private VietnameseUi() {}

    private static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Screenshot copied — paste it here", "Đã sao chép ảnh chụp màn hình — dán vào đây");
        TEXT.put("Delete", "Xóa");
        TEXT.put("Screenshot", "Ảnh chụp màn hình");
        TEXT.put("Incognito mode is on\nClipboard is hidden and nothing new is being saved", "Chế độ ẩn danh đang bật\nBảng nhớ tạm bị ẩn và không lưu gì mới");
        TEXT.put("Nothing copied yet", "Chưa sao chép gì");
        TEXT.put("Unpin", "Bỏ ghim");
        TEXT.put("Pin", "Ghim");
        TEXT.put("Expand", "Mở rộng");
        TEXT.put("Collapse", "Thu gọn");
        TEXT.put("Search KLIPY...", "Tìm trên KLIPY...");
        TEXT.put("Search emoji...", "Tìm biểu tượng cảm xúc...");
        TEXT.put("No emoji found", "Không tìm thấy biểu tượng cảm xúc");
        TEXT.put("Undo", "Hoàn tác");
        TEXT.put("No recent emojis yet", "Chưa có biểu tượng cảm xúc gần đây");
        TEXT.put("No recent GIFs yet", "Chưa có GIF gần đây");
        TEXT.put("No recent kaomoji yet", "Chưa có kaomoji gần đây");
        TEXT.put("  •  Long-press any emoji to delete it", "  •  Nhấn giữ một biểu tượng để xóa");
        TEXT.put("  •  Long-press any GIF to delete it", "  •  Nhấn giữ một GIF để xóa");
        TEXT.put("Loading...", "Đang tải...");
        TEXT.put("Couldn't load: ", "Không tải được: ");
        TEXT.put("No results", "Không có kết quả");
        TEXT.put("Recently used", "Đã dùng gần đây");
        TEXT.put("Search results", "Kết quả tìm kiếm");
        TEXT.put("Trending now", "Thịnh hành");
        TEXT.put("This app doesn't allow sending GIFs here", "Ứng dụng này không cho phép gửi GIF ở đây");
        TEXT.put("This app doesn't allow sending screenshots here", "Ứng dụng này không cho phép gửi ảnh chụp màn hình ở đây");
        TEXT.put("Couldn't load GIF", "Không tải được GIF");
        TEXT.put("Couldn't load the sticker", "Không tải được nhãn dán");
        TEXT.put("Microphone permission is needed", "Cần quyền truy cập micrô");
        TEXT.put("No internet connection for voice typing", "Không có kết nối mạng để nhập bằng giọng nói");
        TEXT.put("Listening… tap to pause", "Đang nghe… nhấn để tạm dừng");
        TEXT.put("Paused. Tap to continue", "Đã tạm dừng. Nhấn để tiếp tục");
        TEXT.put("Voice typing failed", "Nhập bằng giọng nói không thành công");
        TEXT.put("Voice typing isn't available on this device", "Thiết bị này không hỗ trợ nhập bằng giọng nói");
        TEXT.put("GIF copied — paste it here", "Đã sao chép GIF — dán vào đây");
        TEXT.put("Text editing", "Chỉnh sửa văn bản");
        TEXT.put("Settings", "Cài đặt");
        TEXT.put("Emoji", "Biểu tượng cảm xúc");
        TEXT.put("Clipboard", "Bảng nhớ tạm");
        TEXT.put("Classic", "Cổ điển");
        TEXT.put("Smiling", "Mỉm cười");
        TEXT.put("Love", "Tình yêu");
        TEXT.put("Hugging", "Ôm");
        TEXT.put("Flexing", "Sức mạnh");
        TEXT.put("Animals", "Động vật");
        TEXT.put("Sad", "Buồn");
        TEXT.put("Angry", "Tức giận");
        TEXT.put("Surprised", "Ngạc nhiên");
        TEXT.put("Shrug", "Nhún vai");
        TEXT.put("One-handed", "Một tay");
        TEXT.put("Resize", "Đổi kích thước");
        TEXT.put("Themes", "Giao diện");
        TEXT.put("Languages", "Ngôn ngữ");
        TEXT.put("Preferences", "Tùy chọn");
        TEXT.put("Shortcuts", "Phím tắt");
        TEXT.put("Incognito mode", "Chế độ ẩn danh");
        TEXT.put("Share", "Chia sẻ");
        TEXT.put("Stickers", "Nhãn dán");
        TEXT.put("My stickers", "Nhãn dán của tôi");
        TEXT.put("  •  Long-press your sticker to delete it", "  •  Nhấn giữ nhãn dán của bạn để xóa");
        TEXT.put("New sticker", "Nhãn dán mới");
        TEXT.put("Type your sticker's words...", "Nhập chữ cho nhãn dán...");
        TEXT.put("Tap to change color", "Chạm để đổi màu");
        TEXT.put("My sticker", "Nhãn dán của tôi");
        TEXT.put("  •  Long-press any sticker to delete it", "  •  Nhấn giữ một nhãn dán để xóa");
        TEXT.put("All stickers", "Tất cả nhãn dán");
        TEXT.put("This app doesn't allow sending stickers here", "Ứng dụng này không cho phép gửi nhãn dán ở đây");
        TEXT.put("Tap + or − to pick the bar's tools", "Chạm + hoặc − để chọn công cụ trên thanh");
        TEXT.put("The bar is full; remove a tool first", "Thanh đã đầy; hãy bỏ bớt một công cụ trước");
        TEXT.put("Select", "Chọn");
        TEXT.put("Select all", "Chọn tất cả");
        TEXT.put("Copy", "Sao chép");
        TEXT.put("Paste", "Dán");
    }

    /** Vietnamese for the given English drawer text, or the English text itself if not translated yet. */
    static String get(String english) {
        String vi = TEXT.get(english);
        return vi != null ? vi : english;
    }

    static final String[] EMOJI_CATEGORIES = {
        "Gần đây",
        "Mặt cười và cảm xúc",
        "Con người và cơ thể",
        "Thiên nhiên và sự kiện",
        "Động vật",
        "Đồ ăn và thức uống",
        "Du lịch và địa điểm",
        "Biểu tượng và cờ"
    };
}
