package com.bbgboard.keyboard;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class OtpDetector {
    private OtpDetector() {}

    private static final String[] CODE_HINTS = {
            "رمز", "كود", "رمزك", "كودك", "code", "otp", "pin", "verification",
            "تحقق", "التحقق", "password", "كلمة المرور المؤقتة", "passcode", "رمز التحقق",
            "سري", "السري", "الرقم السري",
            // Spanish
            "código", "codigo", "verificación", "verificacion", "contraseña", "clave",
            // French
            "vérification", "mot de passe", "code secret",
            // Hindi
            "कोड", "ओटीपी", "सत्यापन", "वेरिफिकेशन", "पासवर्ड",
            // Urdu
            "کوڈ", "تصدیق", "تصدیقی", "پاس ورڈ", "خفیہ",
            // Indonesian
            "kode", "verifikasi", "kata sandi",
            // Portuguese ("código" is in the Spanish line)
            "verificação", "verificacao", "senha", "palavra-passe", "autenticação", "autenticacao",
            // Bangla
            "কোড", "কোডটি", "ওটিপি", "ও.টি.পি", "ভেরিফিকেশন", "সত্যায়ন",
            "পিন", "পাসওয়ার্ড", "নিরাপত্তা কোড", "এক্সেস কোড", "কনফার্মেশন",
            // Russian (Cyrillic, so no other language's message changes)
            "код", "пароль", "подтвержд", "проверочн",
            // German ("Code", "Bestätigungscode" already match "code")
            "passwort", "kennwort",
            // Persian (Persian letters ک ی; "رمز" is above). "کد" only with the word after it, so an
            // Urdu word that happens to contain those two letters never counts.
            "کد تایید", "کد تأیید", "کد ورود", "کد امنیتی", "کد فعال", "کد یکبار", "کد یک‌بار",
            "تایید", "تأیید", "یکبار مصرف", "یک‌بار مصرف", "گذرواژه",
            // Turkish
            "doğrulama", "dogrulama", "kodunuz", "şifre", "sifre", "tek kullanımlık",
            // Italian ("password", "OTP" are above)
            "codice", "di verifica",
            // Malay ("OTP" is above)
            "kod", "pengesahan", "kata laluan",
            // Polish ("kod" is in the Malay line)
            "weryfikac", "jednorazow", "hasło", "haslo", "uwierzytelni",
            // Dutch ("code", "verificatiecode", "inlogcode" already match "code")
            "verificatie", "wachtwoord", "eenmalig",
            // Ukrainian ("код", "пароль" are in the Russian line; Cyrillic, so no other language changes)
            "підтвердж", "одноразов", "перевірочн",
            // Romanian (specific forms, so no other language gains a hint)
            "codul", "cod de", "cod:", "verificare", "parola", "parolă", "unică",
            // Czech (specific forms, so no other language gains a hint)
            "kód", "ověřovací", "jednorázov",
            // Catalan (specific forms, so no other language gains a hint; "verificació" is inside the Spanish "verificación")
            "codi de", "codi:", "teu codi", "vostre codi", "verificació", "contrasenya", "d'un sol ús",
            // Swedish ("kod", "koden", "engångskod" already match "kod" in the Malay line)
            "lösenord", "engångs", "verifiering",
            // Hungarian ("kód" is in the Czech line)
            "jelszó", "egyszer használatos", "hitelesít", "megerősít", "ellenőrző",
            // Swahili
            "msimbo", "nambari ya siri", "neno la siri", "uthibitisho", "thibitisha",
            // Greek (Greek letters, so no other language changes)
            "κωδικ", "επιβεβαίωσ", "επαλήθευσ", "μιας χρήσης", "συνθηματικ",
            // Vietnamese (with its marks, so no other language changes)
            "mã xác", "mã otp", "mã của bạn", "xác thực", "xác minh", "xác nhận", "mật khẩu"
    };

    private static final String[] NOT_CODE_HINTS = {
            "بطاقة", "card", "تنتهي", "ending", "مبلغ", "amount", "ريال", "sar", "rs.",
            "رصيد", "balance", "حساب", "account", "هاتف", "phone", "%", "دقيقة", "دقائق",
            "ثانية", "ثواني", "minute", "second", "usd", "$", "aed", "kwd", "bhd", "qar",
            // Spanish
            "tarjeta", "termina en", "importe", "monto", "saldo", "cuenta", "teléfono",
            "telefono", "minuto", "segundo", "eur", "mxn", "€",
            // French
            "carte", "se termine", "montant", "solde", "compte", "téléphone",
            "telephone", "seconde", "gbp", "£",
            // Hindi
            "कार्ड", "राशि", "रुपये", "₹", "बैलेंस", "शेष", "खाता", "फोन", "फ़ोन",
            "मिनट", "सेकंड", "inr",
            // Urdu
            "کارڈ", "رقم", "روپے", "بیلنس", "اکاؤنٹ", "فون", "منٹ", "سیکنڈ", "pkr",
            // Indonesian
            "kartu", "berakhiran", "jumlah", "rekening", "telepon", "menit", "detik", "idr", "rp ", "rp.",
            // Portuguese (only words no other language uses, so their messages read the same)
            "cartão", "cartao", "termina em", "telefone", "telemóvel", "telemovel", "brl", "r$",
            // Bangla
            "কার্ড", "টাকা", "ব্যালেন্স", "হিসাব", "ফোন", "মিনিট", "সেকেন্ড", "৳",
            // Russian
            "карт", "сумм", "баланс", "счёт", "счет", "телефон", "минут", "секунд", "руб", "₽",
            // German ("Minute", "€", "eur" are covered above)
            "karte", "endet auf", "betrag", "konto", "guthaben", "telefon", "sekunde",
            // Persian
            "کارت", "مبلغ", "موجودی", "حساب", "تلفن", "دقیقه", "ثانیه", "ریال", "تومان", "irr",
            // Turkish
            "kartın", "kartı", "tutar", "bakiye", "hesab", "hesap", "dakika", "saniye", "₺",
            // Italian ("saldo", "minuto", "telefono", "secondi", "€" are covered above)
            "importo", "addebit", "accredit", "carta di",
            // Malay
            "akaun", "baki", "kad kredit", "kad debit", "minit",
            // Polish ("konto", "saldo", "telefon" are covered above)
            "karty", "kartą", "karcie", "kwota", "kwotę", "kwoty", "rachunek", "rachunku", "zł", "pln",
            // Dutch ("saldo", "rekening", "minuten", "seconden", "€" are covered above)
            "kaart", "eindigend op", "bedrag", "telefoon",
            // Ukrainian ("карт", "баланс", "телефон" are in the Russian line)
            "сума", "суму", "рахун", "хвилин", "грн", "₴",
            // Romanian ("lei" is left out: it is also Italian for "she")
            "sumă", "suma de", "plată", "plata", "cardul", "contul",
            // Czech
            "částka", "částku", "platba", "platbu", "kartou", "zůstatek", "účet č", "kč",
            // Catalan ("compte", "saldo", "€" are covered above; "import" alone would also match English "important")
            "targeta", "import de", "pagament", "telèfon", "segons",
            // Swedish ("konto", "saldo", "telefon", "minuter" are covered above)
            "kortet", "belopp", "betalning", "sekunder",
            // Hungarian
            "összeg", "egyenleg", "kártya", "kártyá", "számla", "számlá", "fizetés", "forint", "perc", "másodperc",
            // Swahili (money messages: "Umepokea Tsh 5,000", "Salio lako ni")
            "salio lako", "akaunti", "malipo", "umepokea", "umetuma",
            // Greek
            "λογαριασμ", "υπόλοιπ", "ποσό", "κάρτα", "πληρωμ", "ευρώ",
            // Vietnamese
            "tài khoản", "số dư", "số tiền", "thanh toán", "vnd", "₫"
    };

    private static final Pattern DIGIT_RUN = Pattern.compile("\\d+(?:[ \\-]\\d+)*");

    static String extract(String body) {
        if (body == null || body.isEmpty()) return null;
        // Bengali digits are BMP characters; normalising them to ASCII keeps indices aligned.
        String normalized = body;
        for (int d = 0; d < 10; d++) {
            normalized = normalized.replace((char) (0x09E6 + d), (char) ('0' + d));
            // Persian/Urdu digits ۰-۹, one character each like the ASCII digits they become.
            normalized = normalized.replace((char) (0x06F0 + d), (char) ('0' + d));
        }
        String lower = normalized.toLowerCase(Locale.ROOT);
        if (!containsAny(lower, CODE_HINTS)) return null;

        Matcher m = DIGIT_RUN.matcher(normalized);
        while (m.find()) {
            String digitsOnly = m.group().replaceAll("[^0-9]", "");
            if (digitsOnly.length() < 4 || digitsOnly.length() > 8) continue;

            int start = Math.max(0, m.start() - 80);
            int end = Math.min(body.length(), m.end() + 80);
            String window = normalized.substring(start, end).toLowerCase(Locale.ROOT);

            int narrowStart = Math.max(0, m.start() - 15);
            int narrowEnd = Math.min(body.length(), m.end() + 15);
            String narrowWindow = normalized.substring(narrowStart, narrowEnd).toLowerCase(Locale.ROOT);

            if (containsAny(narrowWindow, NOT_CODE_HINTS)) continue;
            if (containsAny(window, CODE_HINTS)) return digitsOnly;
        }
        return null;
    }

    private static boolean containsAny(String haystackLower, String[] needles) {
        for (String n : needles) {
            if (haystackLower.contains(n)) return true;
        }
        return false;
    }
}
