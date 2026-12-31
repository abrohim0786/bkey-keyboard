package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * The words on the stickers, per keyboard language. The keyboard draws each sticker from its
 * words when it is shown or sent (StickerRenderer), so no pictures are stored.
 */
final class StickerPhrases {
    private StickerPhrases() {}

    private static final Map<String, String[]> PHRASES = new HashMap<>();

    static {
        PHRASES.put(KeyboardPreferences.LANG_EN, new String[]{"Thanks!", "OK", "Haha", "Good morning", "Good night",
                "Congrats!", "Love you", "Miss you", "Sorry", "Wow!", "Hello!", "Bye!", "On my way", "Happy birthday!",
                "Yes!", "No way!",
                "Welcome!", "Good luck!", "Take care", "See you soon", "Call me", "Busy", "Please", "No problem", "Get well soon", "Well done!",
                "Good evening", "Cool!", "Deal", "Let's go!", "Hugs", "Wait for me", "Happy New Year!",
                "Amazing!", "I'm here", "Never mind",
                "Good afternoon", "Have a nice day", "Sweet dreams"});
        PHRASES.put(KeyboardPreferences.LANG_EN_IN, PHRASES.get(KeyboardPreferences.LANG_EN));
        PHRASES.put(KeyboardPreferences.LANG_AR, new String[]{"شكراً", "تم", "هههه", "صباح الخير", "تصبح على خير",
                "مبروك", "أحبك", "وحشتني", "آسف", "واو!", "يا هلا", "مع السلامة", "في الطريق", "عيد ميلاد سعيد",
                "إيه", "مستحيل!", "الله يعافيك", "إن شاء الله", "الحمدلله",
                "أهلاً وسهلاً", "بالتوفيق", "انتبه لنفسك", "أشوفك قريب", "كلمني", "مشغول", "لو سمحت", "ولا يهمك", "سلامتك", "كفو!",
                "مساء الخير", "رهيب!", "اتفقنا", "يلا!", "انتظرني", "على راسي", "كل عام وأنتم بخير",
                "روعة!", "وصلت", "ما عليه",
                "صباح النور", "مساء النور", "يومك سعيد"});
        PHRASES.put(KeyboardPreferences.LANG_ES, new String[]{"¡Gracias!", "OK", "Jajaja", "Buenos días", "Buenas noches",
                "¡Felicidades!", "Te quiero", "Te extraño", "Lo siento", "¡Guau!", "¡Hola!", "¡Adiós!", "Voy en camino",
                "¡Feliz cumpleaños!", "¡Sí!", "¡Ni loco!",
                "¡Bienvenido!", "¡Suerte!", "Cuídate", "Nos vemos", "Llámame", "Ocupado", "Por favor", "No pasa nada", "Que te mejores", "¡Bien hecho!",
                "Buenas tardes", "¡Genial!", "Trato hecho", "¡Vamos!", "Abrazos", "Espérame", "¡Feliz Año Nuevo!",
                "¡Increíble!", "Ya llegué", "Olvídalo",
                "Feliz día", "Dulces sueños", "¡Buen finde!"});
        PHRASES.put(KeyboardPreferences.LANG_FR, new String[]{"Merci\u00A0!", "OK", "Mdr", "Bonjour", "Bonne nuit",
                "Félicitations\u00A0!", "Je t'aime", "Tu me manques", "Désolé", "Waouh\u00A0!", "Salut\u00A0!", "Bye\u00A0!", "J'arrive",
                "Joyeux anniversaire\u00A0!", "Oui\u00A0!", "Jamais\u00A0!",
                "Bienvenue\u00A0!", "Bonne chance\u00A0!", "Prends soin de toi", "À bientôt", "Appelle-moi", "Occupé", "S'il te plaît", "Pas de souci", "Bon rétablissement", "Bravo\u00A0!",
                "Bonsoir", "Trop bien\u00A0!", "Marché conclu", "On y va\u00A0!", "Bisous", "Attends-moi", "Bonne année\u00A0!",
                "Incroyable\u00A0!", "Je suis là", "Laisse tomber",
                "Bon après-midi", "Bonne journée", "Fais de beaux rêves"});
        PHRASES.put(KeyboardPreferences.LANG_DE, new String[]{"Danke!", "OK", "Haha", "Guten Morgen", "Gute Nacht",
                "Glückwunsch!", "Hab dich lieb", "Vermiss dich", "Sorry", "Wow!", "Hallo!", "Tschüss!", "Bin unterwegs",
                "Alles Gute!", "Ja!", "Niemals!",
                "Willkommen!", "Viel Glück!", "Pass auf dich auf", "Bis bald", "Ruf mich an", "Beschäftigt", "Bitte", "Kein Problem", "Gute Besserung", "Gut gemacht!",
                "Guten Abend", "Cool!", "Abgemacht", "Los geht's!", "Umarmung", "Warte auf mich", "Frohes neues Jahr!",
                "Wahnsinn!", "Bin da", "Schon gut",
                "Schönen Nachmittag", "Schönen Tag!", "Süße Träume"});
        PHRASES.put(KeyboardPreferences.LANG_IT, new String[]{"Grazie!", "OK", "Ahah", "Buongiorno", "Buonanotte",
                "Congratulazioni!", "Ti voglio bene", "Mi manchi", "Scusa", "Wow!", "Ciao!", "A presto!", "Sto arrivando",
                "Buon compleanno!", "Sì!", "Neanche per sogno!",
                "Benvenuto!", "In bocca al lupo!", "Abbi cura di te", "Ci vediamo", "Chiamami", "Occupato", "Per favore", "Nessun problema", "Guarisci presto", "Ben fatto!",
                "Buonasera", "Forte!", "Affare fatto", "Andiamo!", "Abbracci", "Aspettami", "Buon anno!",
                "Fantastico!", "Sono qui", "Lascia stare",
                "Buon pomeriggio", "Buona giornata", "Sogni d'oro"});
        PHRASES.put(KeyboardPreferences.LANG_PT, new String[]{"Obrigado!", "OK", "Ahah", "Bom dia", "Boa noite",
                "Parabéns!", "Amo-te", "Tenho saudades", "Desculpa", "Uau!", "Olá!", "Adeus!", "A caminho",
                "Feliz aniversário!", "Sim!", "Nem pensar!",
                "Bem-vindo!", "Boa sorte!", "Cuida-te", "Até breve", "Liga-me", "Ocupado", "Por favor", "Não faz mal", "As melhoras", "Muito bem!",
                "Boa tarde", "Fixe!", "Combinado", "Vamos!", "Abraços", "Espera por mim", "Feliz Ano Novo!",
                "Incrível!", "Já cheguei", "Deixa lá",
                "Tem um bom dia", "Bons sonhos", "Bom fim de semana"});
        PHRASES.put(KeyboardPreferences.LANG_PT_BR, new String[]{"Obrigado!", "OK", "Kkkkk", "Bom dia", "Boa noite",
                "Parabéns!", "Te amo", "Saudade", "Desculpa", "Uau!", "Oi!", "Tchau!", "Tô chegando",
                "Feliz aniversário!", "Sim!", "Nem pensar!",
                "Bem-vindo!", "Boa sorte!", "Se cuida", "Até logo", "Me liga", "Ocupado", "Por favor", "De boa", "Melhoras!", "Mandou bem!",
                "Boa tarde", "Show!", "Fechado", "Bora!", "Abraços", "Me espera", "Feliz Ano Novo!",
                "Incrível!", "Cheguei", "Deixa pra lá",
                "Tenha um ótimo dia", "Bons sonhos", "Bom fim de semana"});
        PHRASES.put(KeyboardPreferences.LANG_NL, new String[]{"Bedankt!", "OK", "Haha", "Goedemorgen", "Welterusten",
                "Gefeliciteerd!", "Hou van je", "Mis je", "Sorry", "Wauw!", "Hoi!", "Doei!", "Ik kom eraan",
                "Fijne verjaardag!", "Ja!", "Echt niet!",
                "Welkom!", "Succes!", "Pas goed op jezelf", "Tot snel", "Bel me", "Druk", "Alsjeblieft", "Geen probleem", "Beterschap", "Goed gedaan!",
                "Goedenavond", "Gaaf!", "Deal", "Kom op!", "Knuffel", "Wacht op me", "Gelukkig nieuwjaar!",
                "Geweldig!", "Ik ben er", "Laat maar",
                "Goedemiddag", "Fijne dag!", "Slaap lekker"});
        PHRASES.put(KeyboardPreferences.LANG_PL, new String[]{"Dzięki!", "OK", "Haha", "Dzień dobry", "Dobranoc",
                "Gratulacje!", "Kocham cię", "Tęsknię", "Przepraszam", "Wow!", "Cześć!", "Pa pa!", "Już jadę",
                "Sto lat!", "Tak!", "Nie ma mowy!",
                "Witaj!", "Powodzenia!", "Trzymaj się", "Do zobaczenia", "Zadzwoń", "Zajęty", "Proszę", "Nie ma sprawy", "Zdrowiej szybko", "Brawo!",
                "Dobry wieczór", "Super!", "Umowa stoi", "Jedziemy!", "Przytulam", "Poczekaj na mnie", "Szczęśliwego Nowego Roku!",
                "Niesamowite!", "Jestem", "Nieważne",
                "Miłego dnia!", "Słodkich snów", "Udanego weekendu!"});
        PHRASES.put(KeyboardPreferences.LANG_RO, new String[]{"Mulțumesc!", "OK", "Haha", "Bună dimineața", "Noapte bună",
                "Felicitări!", "Te iubesc", "Mi-e dor de tine", "Scuze", "Uau!", "Salut!", "Pa!", "Sunt pe drum",
                "La mulți ani!", "Da!", "Nici vorbă!",
                "Bine ai venit!", "Baftă!", "Ai grijă de tine", "Pe curând", "Sună-mă", "Ocupat", "Te rog", "Nicio problemă", "Însănătoșire grabnică", "Bravo!",
                "Bună seara", "Tare!", "S-a făcut", "Hai!", "Te îmbrățișez", "Așteaptă-mă", "An Nou Fericit!",
                "Uimitor!", "Am ajuns", "Lasă",
                "Bună ziua", "O zi frumoasă!", "Vise plăcute"});
        PHRASES.put(KeyboardPreferences.LANG_CS, new String[]{"Díky!", "OK", "Haha", "Dobré ráno", "Dobrou noc",
                "Gratuluju!", "Miluju tě", "Chybíš mi", "Promiň", "Páni!", "Ahoj!", "Čau!", "Už jedu",
                "Všechno nejlepší!", "Jo!", "Ani náhodou!",
                "Vítej!", "Hodně štěstí!", "Opatruj se", "Brzy se uvidíme", "Zavolej mi", "Mám práci", "Prosím", "V pohodě", "Brzy se uzdrav", "Dobrá práce!",
                "Dobrý večer", "Super!", "Platí", "Jdeme na to!", "Objímám", "Počkej na mě", "Šťastný nový rok!",
                "Úžasné!", "Jsem tady", "To nic",
                "Dobré odpoledne", "Hezký den!", "Sladké sny"});
        PHRASES.put(KeyboardPreferences.LANG_CA, new String[]{"Gràcies!", "D'acord", "Ja ja ja", "Bon dia", "Bona nit",
                "Felicitats!", "T'estimo", "Et trobo a faltar", "Ho sento", "Uau!", "Hola!", "Adéu!", "Ja vinc",
                "Per molts anys!", "Sí!", "Ni parlar-ne!",
                "Benvingut!", "Molta sort!", "Cuida't", "Fins aviat", "Truca'm", "Ocupat", "Si us plau", "Cap problema", "Que et milloris", "Molt bé!",
                "Bona tarda", "Genial!", "Tracte fet", "Som-hi!", "Abraçades", "Espera'm", "Bon any nou!",
                "Increïble!", "Ja hi soc", "Deixa-ho",
                "Bona jornada", "Dolços somnis", "Bon cap de setmana"});
        PHRASES.put(KeyboardPreferences.LANG_SV, new String[]{"Tack!", "OK", "Haha", "God morgon", "God natt",
                "Grattis!", "Älskar dig", "Saknar dig", "Förlåt", "Wow!", "Hej!", "Hej då!", "Är på väg",
                "Grattis på födelsedagen!", "Ja!", "Aldrig!",
                "Välkommen!", "Lycka till!", "Ta hand om dig", "Vi ses snart", "Ring mig", "Upptagen", "Snälla", "Inga problem", "Krya på dig", "Bra jobbat!",
                "God kväll", "Coolt!", "Kör till", "Nu kör vi!", "Kram", "Vänta på mig", "Gott nytt år!",
                "Fantastiskt!", "Jag är här", "Strunt i det",
                "God eftermiddag", "Ha en bra dag!", "Sov gott"});
        PHRASES.put(KeyboardPreferences.LANG_HU, new String[]{"Köszi!", "OK", "Haha", "Jó reggelt", "Jó éjszakát",
                "Gratulálok!", "Szeretlek", "Hiányzol", "Bocsi", "Hűha!", "Szia!", "Viszlát!", "Úton vagyok",
                "Boldog szülinapot!", "Igen!", "Szó sem lehet róla!",
                "Üdv nálunk!", "Sok sikert!", "Vigyázz magadra", "Hamarosan találkozunk", "Hívj fel", "Elfoglalt vagyok", "Kérlek", "Semmi baj", "Jobbulást!", "Ügyes vagy!",
                "Jó estét", "Szuper!", "Megegyeztünk", "Gyerünk!", "Ölelés", "Várj meg", "Boldog új évet!",
                "Csodálatos!", "Itt vagyok", "Hagyd csak",
                "Jó napot", "Szép napot!", "Szép álmokat"});
        PHRASES.put(KeyboardPreferences.LANG_TR, new String[]{"Teşekkürler!", "Tamam", "Hahaha", "Günaydın", "İyi geceler",
                "Tebrikler!", "Seni seviyorum", "Seni özledim", "Özür dilerim", "Vay!", "Merhaba!", "Görüşürüz!",
                "Yoldayım", "İyi ki doğdun!", "Evet!", "Asla!",
                "Hoş geldin!", "Bol şans!", "Kendine iyi bak", "Görüşmek üzere", "Beni ara", "Meşgulüm", "Lütfen", "Sorun değil", "Geçmiş olsun", "Aferin!",
                "İyi akşamlar", "Harika!", "Anlaştık", "Hadi!", "Sarılıyorum", "Beni bekle", "Yeni yılın kutlu olsun!",
                "Muhteşem!", "Geldim", "Boş ver",
                "Tünaydın", "İyi günler", "Tatlı rüyalar"});
        PHRASES.put(KeyboardPreferences.LANG_ID, new String[]{"Makasih!", "Oke", "Wkwkwk", "Selamat pagi", "Selamat tidur",
                "Selamat!", "Sayang kamu", "Kangen kamu", "Maaf", "Wah!", "Halo!", "Dah!", "Lagi di jalan",
                "Selamat ulang tahun!", "Iya!", "Nggak mungkin!",
                "Selamat datang!", "Semoga sukses!", "Jaga diri", "Sampai jumpa", "Telepon aku", "Sibuk", "Tolong", "Nggak apa-apa", "Cepat sembuh", "Mantap!",
                "Selamat sore", "Keren!", "Deal", "Ayo!", "Peluk", "Tungguin aku", "Selamat tahun baru!",
                "Luar biasa!", "Aku sudah sampai", "Lupakan saja",
                "Selamat siang", "Semoga harimu indah", "Mimpi indah"});
        PHRASES.put(KeyboardPreferences.LANG_MS, new String[]{"Terima kasih!", "Okey", "Hahaha", "Selamat pagi",
                "Selamat malam", "Tahniah!", "Sayang awak", "Rindu awak", "Maaf", "Wah!", "Hai!", "Bye!",
                "Dalam perjalanan", "Selamat hari jadi!", "Ya!", "Tak mungkin!",
                "Selamat datang!", "Semoga berjaya!", "Jaga diri", "Jumpa lagi", "Telefon saya", "Sibuk", "Tolong", "Tak apa", "Semoga cepat sembuh", "Syabas!",
                "Selamat petang", "Hebat!", "Setuju", "Jom!", "Peluk", "Tunggu saya", "Selamat tahun baru!",
                "Menakjubkan!", "Saya dah sampai", "Lupakan saja",
                "Selamat tengah hari", "Mimpi indah", "Selamat hujung minggu"});
        PHRASES.put(KeyboardPreferences.LANG_FIL, new String[]{"Salamat!", "Sige", "Hahaha", "Magandang umaga",
                "Magandang gabi", "Congrats!", "Mahal kita", "Miss na kita", "Sorry", "Wow!", "Hello!", "Bye!",
                "Papunta na", "Maligayang kaarawan!", "Oo!", "Ayoko!",
                "Maligayang pagdating!", "Good luck!", "Ingat ka", "Kita-kits", "Tawagan mo ako", "Busy", "Pakiusap", "Walang problema", "Pagaling ka", "Galing!",
                "Magandang hapon", "Astig!", "Deal", "Tara na!", "Yakap", "Hintayin mo ako", "Manigong Bagong Taon!",
                "Ang galing!", "Nandito na ako", "Hayaan mo na",
                "Magandang tanghali", "Magandang araw", "Matamis na panaginip"});
        PHRASES.put(KeyboardPreferences.LANG_SW, new String[]{"Asante!", "Sawa", "Hahaha", "Habari za asubuhi",
                "Usiku mwema", "Hongera!", "Nakupenda", "Nimekumiss", "Samahani", "Lo!", "Habari!", "Kwaheri!",
                "Niko njiani", "Heri ya kuzaliwa!", "Ndiyo!", "Hapana!",
                "Karibu!", "Kila la heri!", "Jitunze", "Tuonane", "Nipigie", "Nina shughuli", "Tafadhali", "Hakuna matata", "Ugua pole", "Umefanya vizuri!",
                "Habari za jioni", "Poa!", "Tumekubaliana", "Twende!", "Kumbatio", "Nisubiri", "Heri ya mwaka mpya!",
                "Ajabu!", "Nimefika", "Usijali",
                "Habari za mchana", "Siku njema!", "Ndoto njema"});
        PHRASES.put(KeyboardPreferences.LANG_VI, new String[]{"Cảm ơn!", "OK", "Haha", "Chào buổi sáng", "Chúc ngủ ngon",
                "Chúc mừng!", "Yêu bạn", "Nhớ bạn", "Xin lỗi", "Wow!", "Xin chào!", "Tạm biệt!", "Đang đến đây",
                "Chúc mừng sinh nhật!", "Vâng!", "Không đời nào!",
                "Chào mừng bạn!", "Chúc may mắn!", "Giữ sức khỏe nhé", "Hẹn gặp lại", "Gọi cho mình nhé", "Đang bận", "Làm ơn", "Không sao đâu", "Mau khỏe nhé", "Giỏi lắm!",
                "Chào buổi tối", "Tuyệt vời!", "Đồng ý", "Đi thôi!", "Ôm một cái", "Đợi mình nhé", "Chúc mừng năm mới!",
                "Không thể tin được!", "Mình đến rồi", "Không sao",
                "Chào buổi trưa", "Chúc một ngày tốt lành!", "Mơ đẹp nhé"});
        PHRASES.put(KeyboardPreferences.LANG_EL, new String[]{"Ευχαριστώ!", "ΟΚ", "Χαχαχα", "Καλημέρα", "Καληνύχτα",
                "Συγχαρητήρια!", "Σ' αγαπώ", "Μου λείπεις", "Συγγνώμη", "Ουάου!", "Γεια!", "Τα λέμε!",
                "Έρχομαι", "Χρόνια πολλά!", "Ναι!", "Με τίποτα!",
                "Καλώς ήρθες!", "Καλή τύχη!", "Να προσέχεις", "Τα λέμε σύντομα", "Πάρε με τηλέφωνο", "Είμαι απασχολημένος", "Παρακαλώ", "Κανένα πρόβλημα", "Περαστικά", "Μπράβο!",
                "Καλησπέρα", "Τέλειο!", "Συμφωνώ", "Πάμε!", "Αγκαλιά", "Περίμενέ με", "Καλή χρονιά!",
                "Απίστευτο!", "Έφτασα", "Δεν πειράζει",
                "Καλό μεσημέρι", "Καλή σου μέρα!", "Όνειρα γλυκά"});
        PHRASES.put(KeyboardPreferences.LANG_RU, new String[]{"Спасибо!", "ОК", "Ахаха", "Доброе утро", "Спокойной ночи",
                "Поздравляю!", "Люблю тебя", "Скучаю", "Прости", "Вау!", "Привет!", "Пока!", "Уже еду",
                "С днём рождения!", "Да!", "Ни за что!",
                "Добро пожаловать!", "Удачи!", "Береги себя", "До скорого", "Позвони мне", "Занят", "Пожалуйста", "Без проблем", "Выздоравливай", "Молодец!",
                "Добрый вечер", "Круто!", "Договорились", "Погнали!", "Обнимаю", "Подожди меня", "С Новым годом!",
                "Потрясающе!", "Я на месте", "Неважно",
                "Добрый день", "Хорошего дня!", "Сладких снов"});
        PHRASES.put(KeyboardPreferences.LANG_UK, new String[]{"Дякую!", "ОК", "Ахаха", "Доброго ранку", "На добраніч",
                "Вітаю!", "Кохаю тебе", "Сумую", "Вибач", "Вау!", "Привіт!", "Бувай!", "Вже їду",
                "З днем народження!", "Так!", "Нізащо!",
                "Ласкаво просимо!", "Удачі!", "Бережи себе", "До зустрічі", "Подзвони мені", "Зайнятий", "Будь ласка", "Без проблем", "Одужуй", "Молодець!",
                "Добрий вечір", "Круто!", "Домовились", "Погнали!", "Обіймаю", "Зачекай мене", "З Новим роком!",
                "Неймовірно!", "Я на місці", "Неважливо",
                "Добрий день", "Гарного дня!", "Солодких снів"});
        PHRASES.put(KeyboardPreferences.LANG_HI_LATN, new String[]{"Shukriya!", "Theek hai", "Hahaha", "Suprabhat",
                "Shubh ratri", "Janamdin mubarak!", "Kya baat hai!"});
        PHRASES.put(KeyboardPreferences.LANG_HI, new String[]{"धन्यवाद!", "ठीक है", "हाहाहा", "सुप्रभात", "शुभ रात्रि",
                "बधाई हो!", "प्यार है", "याद आ रही है", "माफ़ करना", "वाह!", "नमस्ते!", "अलविदा!", "आ रहा हूँ",
                "जन्मदिन मुबारक!", "हाँ!", "बिल्कुल नहीं!",
                "स्वागत है!", "शुभकामनाएँ!", "अपना ख्याल रखना", "जल्द मिलते हैं", "मुझे कॉल करो", "व्यस्त हूँ", "कृपया", "कोई बात नहीं", "जल्दी ठीक हो जाओ", "शाबाश!",
                "शुभ संध्या", "बढ़िया!", "पक्का", "चलो!", "झप्पी", "मेरा इंतज़ार करो", "नया साल मुबारक!",
                "कमाल!", "मैं पहुँच गया", "छोड़ो",
                "नमस्ते", "आपका दिन शुभ हो", "मीठे सपने"});
        PHRASES.put(KeyboardPreferences.LANG_BN, new String[]{"ধন্যবাদ!", "ঠিক আছে", "হাহাহা", "শুভ সকাল", "শুভ রাত্রি",
                "অভিনন্দন!", "ভালোবাসি", "মিস করছি", "দুঃখিত", "বাহ!", "হ্যালো!", "বিদায়!", "আসছি",
                "শুভ জন্মদিন!", "হ্যাঁ!", "কখনোই না!",
                "স্বাগতম!", "শুভকামনা!", "নিজের যত্ন নিও", "শীঘ্রই দেখা হবে", "ফোন দিও", "ব্যস্ত", "প্লিজ", "সমস্যা নেই", "তাড়াতাড়ি সুস্থ হও", "সাবাশ!",
                "শুভ সন্ধ্যা", "দারুণ!", "পাকা কথা", "চলো!", "জড়িয়ে ধরলাম", "আমার জন্য অপেক্ষা করো", "শুভ নববর্ষ!",
                "অসাধারণ!", "পৌঁছে গেছি", "বাদ দাও",
                "শুভ দুপুর", "দিনটা ভালো কাটুক", "মিষ্টি স্বপ্ন"});
        PHRASES.put(KeyboardPreferences.LANG_FA, new String[]{"مرسی!", "باشه", "خخخخ", "صبح بخیر", "شب بخیر",
                "تبریک!", "دوستت دارم", "دلم برات تنگ شده", "ببخشید", "وای!", "سلام!", "خداحافظ!", "دارم میام",
                "تولدت مبارک!", "آره!", "عمراً!",
                "خوش اومدی!", "موفق باشی!", "مراقب خودت باش", "به زودی می‌بینمت", "بهم زنگ بزن", "سرم شلوغه", "لطفاً", "مشکلی نیست", "بلا دور باشه", "آفرین!",
                "عصر بخیر", "عالیه!", "قبوله", "بزن بریم!", "بغل", "منتظرم باش", "سال نو مبارک!",
                "فوق‌العاده!", "رسیدم", "بی‌خیال",
                "روز بخیر", "روز خوبی داشته باشی", "خواب‌های خوب ببینی"});
        PHRASES.put(KeyboardPreferences.LANG_UR, new String[]{"شکریہ!", "ٹھیک ہے", "ہاہاہا", "صبح بخیر", "شب بخیر",
                "مبارک ہو!", "پیار ہے", "یاد آ رہی ہے", "معاف کیجیے", "واہ!", "السلام علیکم", "خدا حافظ!",
                "آ رہا ہوں", "سالگرہ مبارک!", "جی ہاں!", "ہرگز نہیں!",
                "خوش آمدید!", "گڈ لک!", "اپنا خیال رکھنا", "جلد ملتے ہیں", "مجھے کال کرو", "مصروف ہوں", "براہ کرم", "کوئی بات نہیں", "جلد صحت یاب ہوں", "شاباش!",
                "شام بخیر", "زبردست!", "پکی بات", "چلو!", "جپھی", "میرا انتظار کرو", "نیا سال مبارک!",
                "کمال!", "میں پہنچ گیا", "چھوڑو",
                "دوپہر بخیر", "آپ کا دن اچھا ہو", "اچھے خواب"});
    }

    /** The stickers' words for a keyboard language; English where a language has none. */
    static String[] forLanguage(String code) {
        String[] p = code == null ? null : PHRASES.get(code);
        return p != null ? p : PHRASES.get(KeyboardPreferences.LANG_EN);
    }
}
