package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

final class EmojiSuggester {
    private EmojiSuggester() {}

    private static final Map<String, String> MAP = new HashMap<>();
    // Spanish-only: many of these words (no, sol, pan, mar...) are ordinary English words,
    // so they are only consulted while the Spanish layout is active.
    private static final Map<String, String> ES_MAP = new HashMap<>();
    // French-only, for the same reason (pain, mer, plat, sol...).
    private static final Map<String, String> FR_MAP = new HashMap<>();
    // Urdu words (Arabic script but different spellings: ک ی ہ), used only on the Urdu keyboard.
    private static final Map<String, String> UR_MAP = new HashMap<>();
    private static final Map<String, String> ID_MAP = new HashMap<>();
    private static final Map<String, String> RU_MAP = new HashMap<>();
    private static final Map<String, String> DE_MAP = new HashMap<>();
    // Persian words (Arabic script, Persian spellings with ی ک), used only on the Persian keyboard.
    private static final Map<String, String> FA_MAP = new HashMap<>();
    // Turkish, used only on the Turkish keyboard (many look like English words: "su", "at").
    private static final Map<String, String> TR_MAP = new HashMap<>();
    // Filipino, used only on the Filipino keyboard.
    private static final Map<String, String> FIL_MAP = new HashMap<>();
    // Italian, used only on the Italian keyboard (some look like English words: "come", "pane").
    private static final Map<String, String> IT_MAP = new HashMap<>();
    // Malay, used only on the Malay keyboard (some look like English words: "makan", "air").
    private static final Map<String, String> MS_MAP = new HashMap<>();
    // Polish, used only on the Polish keyboard (some look like English words: "list", "pies").
    private static final Map<String, String> PL_MAP = new HashMap<>();
    // Dutch, used only on the Dutch keyboard (some look like English words: "kat", "hond", "boek").
    private static final Map<String, String> NL_MAP = new HashMap<>();
    // Ukrainian, used only on the Ukrainian keyboard (kept apart from the Russian words).
    private static final Map<String, String> UK_MAP = new HashMap<>();
    // Romanian, used only on the Romanian keyboard.
    private static final Map<String, String> RO_MAP = new HashMap<>();
    // Czech, used only on the Czech keyboard.
    private static final Map<String, String> CS_MAP = new HashMap<>();
    // Catalan, used only on the Catalan keyboard (some look like Spanish words with another meaning: "vi", "pa").
    private static final Map<String, String> CA_MAP = new HashMap<>();
    // Swedish, used only on the Swedish keyboard (some look like words of other languages: "bil", "kram").
    private static final Map<String, String> SV_MAP = new HashMap<>();
    // Hungarian, used only on the Hungarian keyboard (some look like words of other languages: "hal", "nap").
    private static final Map<String, String> HU_MAP = new HashMap<>();
    // Swahili, used only while it is active.
    private static final Map<String, String> SW_MAP = new HashMap<>();
    // Greek, used only on the Greek keyboard.
    private static final Map<String, String> EL_MAP = new HashMap<>();
    // Vietnamese, used only on its own keyboard and matched with its marks: "ma" and "mã" are different words.
    private static final Map<String, String> VI_MAP = new HashMap<>();
    // Hinglish, used only while it is active.
    private static final Map<String, String> HINGLISH_MAP = new HashMap<>();
    // Portuguese (Portugal and Brazil), used only while one of them is active.
    private static final Map<String, String> PT_MAP = new HashMap<>();
    // English (India): Hinglish, Benglish, and Pan-India Roman everyday emoji triggers.
    private static final Map<String, String> EN_IN_MAP = new HashMap<>();
    static {

        put("مبروك", "🎉");
        put("مبارك", "🎉");
        put("الحمدلله", "🤲");
        put("الحمدالله", "🤲");
        put("حبيبي", "❤️");
        put("حبيبتي", "❤️");
        put("احبك", "❤️");
        put("ضحك", "😂");
        put("هههه", "😂");
        put("ههههه", "😂");
        put("حزين", "😢");
        put("حزينة", "😢");
        put("ابكي", "😭");
        put("يعطيك العافيه", "💪");
        put("يعطيك العافية", "💪");
        put("الله يحفظك", "🤲");
        put("الله يعافيك", "🤲");
        put("مطر", "🌧️");
        put("قهوة", "☕");
        put("قهوه", "☕");
        put("شاي", "🍵");
        put("نار", "🔥");
        put("تمام", "👍");
        put("ممتاز", "👌");
        put("موافق", "✅");
        put("سلام", "👋");
        put("صباح الخير", "☀️");
        put("مساء الخير", "🌙");
        put("عيد", "🎉");
        put("رمضان", "🌙");
        put("جميل", "😍");
        put("رهيب", "🔥");
        put("تعبان", "😩");
        put("تعبانه", "😩");
        put("نايم", "😴");
        put("جوعان", "🍽️");
        put("فلوس", "💰");
        put("سيارة", "🚗");
        put("سياره", "🚗");
        put("سكين", "🔪");
        put("بيت", "🏠");
        put("سفر", "✈️");
        put("بحر", "🌊");
        put("موسيقى", "🎵");
        put("رياضة", "⚽");
        put("رياضه", "⚽");

        put("congrats", "🎉");
        put("congratulations", "🎉");
        put("love", "❤️");
        put("happy", "😊");
        put("sad", "😢");
        put("haha", "😂");
        put("lol", "😂");
        put("thanks", "🙏");
        put("thank you", "🙏");
        put("good", "👍");
        put("ok", "👌");
        put("yes", "✅");
        put("no", "❌");
        put("fire", "🔥");
        put("cool", "😎");
        put("party", "🎉");
        put("birthday", "🎂");
        put("coffee", "☕");
        put("tea", "🍵");
        put("car", "🚗");
        put("knife", "🔪");
        put("home", "🏠");
        put("travel", "✈️");
        put("music", "🎵");
        put("tired", "😩");
        put("sleep", "😴");
        put("hungry", "🍽️");
        put("money", "💰");

        addAll(

            "سعيد|😊 سعيده|😊 فرحان|😄 فرحانه|😄 زعلان|😞 زعلانه|😞 غضبان|😠 معصب|😡 خايف|😨 مستحي|😳 مصدوم|😱 متحمس|🤩 مبسوط|😁 مبسوطه|😁 ضايق|😔 قلقان|😟 مشتاق|🥺 اشتقت|🥺 وحشتني|🥺 وحشتيني|🥺 بكيت|😭 ضحكت|😂 يضحك|😂 اضحك|😂 حلو|😍 حلوه|😍 جميله|😍 روعه|🤩 خرافي|🤯 مذهل|🤩 ابداع|👏 برافو|👏 كفو|👏 شكرا|🙏 شكراً|🙏 مشكور|🙏 يسلمو|🙏 يعطيك|💪 تسلم|🙏 عفوا|🤝 اسف|🙏 آسف|🙏 سامحني|🙏 تعال|👋 اهلا|👋 هلا|👋 مرحبا|👋 يا هلا|👋 مع السلامه|👋 تصبح على خير|🌙 صباح النور|☀️ مساء النور|🌙 الله يسلمك|🤲 ان شاء الله|🤲 الله يرحمه|🤲 الله يهديك|🤲 بالتوفيق|🍀 موفق|🍀 ناجح|🏆 نجاح|🏆 فوز|🏆 مبروك النجاح|🎓 تخرج|🎓 زواج|💍 عروس|👰 عريس|🤵 مولود|👶 طفل|👶 قلبي|❤️ عمري|❤️ روحي|❤️ حياتي|❤️ غالي|❤️ غاليه|❤️ يا قلبي|💕 وردة|🌹 ورد|🌹 زهرة|🌸 قمر|🌙 نجمة|⭐ نجوم|✨ شمس|☀️ سماء|☁️ غيم|☁️ ثلج|❄️ برد|🥶 حر|🥵 حار|🥵 رياح|💨 عاصفه|⛈️ رعد|⚡ سيل|🌊 جبل|⛰️ صحراء|🏜️ شجرة|🌳 زرع|🌱 ",

            "اكل|🍽️ اكلة|🍽️ غداء|🍛 عشاء|🍽️ فطور|🍳 رز|🍚 دجاج|🍗 لحم|🥩 سمك|🐟 برجر|🍔 بيتزا|🍕 شورما|🌯 مندي|🍖 كبسة|🍛 معجنات|🥐 خبز|🍞 جبن|🧀 بيض|🥚 حليب|🥛 عصير|🧃 ماء|💧 مويه|💧 كولا|🥤 ايس كريم|🍦 حلا|🍰 حلى|🍰 كيك|🎂 كيكة|🎂 شوكولاتة|🍫 شوكلاته|🍫 تمر|🌴 موز|🍌 تفاح|🍎 برتقال|🍊 فراولة|🍓 عنب|🍇 بطيخ|🍉 كرز|🍒 سلطة|🥗 شوربة|🍲 ",

            "مدرسة|🏫 جامعة|🎓 شغل|💼 دوام|💼 عمل|💼 مكتب|🏢 اجتماع|📅 مستشفى|🏥 دكتور|👨‍⚕️ طبيب|👨‍⚕️ دواء|💊 صيدلية|💊 سوق|🛒 مول|🛍️ مطعم|🍴 كافيه|☕ مسجد|🕌 صلاة|🕌 صلي|🕌 قرآن|📖 قران|📖 دعاء|🤲 مكة|🕋 الكعبه|🕋 عمرة|🕋 حج|🕋 مطار|✈️ طيارة|✈️ طائرة|✈️ قطار|🚆 باص|🚌 سيارتي|🚗 بنزين|⛽ سفره|🧳 اجازة|🏖️ فندق|🏨 شاطئ|🏖️ مسبح|🏊 جيم|🏋️ تمرين|💪 كرة|⚽ مباراة|⚽ هدف|🥅 لعب|🎮 العاب|🎮 فيلم|🎬 مسلسل|📺 اغنية|🎵 صوره|📷 تصوير|📸 كتاب|📚 قراءة|📖 دراسة|📚 امتحان|📝 اختبار|📝 واجب|📝 نوم|😴 احلام|💭 ",

            "جوال|📱 هاتف|📱 اتصل|📞 اتصال|📞 رسالة|💬 ايميل|📧 بريد|📧 هدية|🎁 هديه|🎁 هدايا|🎁 مفتاح|🔑 قفل|🔒 فكرة|💡 مهم|❗ تنبيه|⚠️ خطر|⚠️ ممنوع|🚫 صح|✅ خطأ|❌ غلط|❌ سؤال|❓ وقت|⏰ ساعة|⏰ منبه|⏰ تاريخ|📅 موعد|📅 كمبيوتر|💻 لابتوب|💻 انترنت|🌐 واي فاي|📶 شاحن|🔌 بطارية|🔋 ",

            "قطه|🐱 قط|🐱 كلب|🐶 حصان|🐴 جمل|🐪 ناقه|🐪 اسد|🦁 ذئب|🐺 طير|🐦 صقر|🦅 سمكه|🐠 دب|🐻 ",

            "happy|😊 glad|😊 excited|🤩 angry|😠 mad|😡 upset|😞 scared|😨 afraid|😨 shocked|😱 surprised|😮 nervous|😬 embarrassed|😳 lonely|😔 bored|😐 sorry|🙏 please|🙏 welcome|🤝 hello|👋 hi|👋 hey|👋 bye|👋 goodbye|👋 goodnight|🌙 good night|🌙 good morning|☀️ good evening|🌆 great|👍 awesome|🤩 amazing|🤩 wow|😮 perfect|👌 nice|👍 beautiful|😍 cute|🥰 lovely|😍 miss you|🥺 miss|🥺 hug|🤗 kiss|😘 laugh|😂 funny|😂 smile|😊 cry|😭 crying|😭 tears|😢 sick|🤒 ill|🤒 hurt|🤕 pain|🤕 headache|🤕 dead|💀 dying|💀 hot|🥵 cold|🥶 hurry|🏃 run|🏃 fast|⚡ slow|🐢 busy|⏳ ready|✅ done|✅ finished|✅ welcome back|🤗 ",

            "food|🍽️ eat|🍽️ lunch|🍛 dinner|🍽️ breakfast|🍳 pizza|🍕 burger|🍔 fries|🍟 chicken|🍗 rice|🍚 fish|🐟 meat|🥩 bread|🍞 cheese|🧀 egg|🥚 milk|🥛 juice|🧃 water|💧 drink|🥤 beer|🍺 wine|🍷 cake|🍰 cookie|🍪 chocolate|🍫 candy|🍬 ice cream|🍦 apple|🍎 banana|🍌 orange|🍊 strawberry|🍓 grapes|🍇 watermelon|🍉 salad|🥗 soup|🍲 school|🏫 college|🎓 university|🎓 graduation|🎓 work|💼 job|💼 office|🏢 meeting|📅 boss|👔 hospital|🏥 doctor|👨‍⚕️ medicine|💊 pharmacy|💊 shop|🛒 shopping|🛍️ mall|🛍️ restaurant|🍴 cafe|☕ mosque|🕌 prayer|🕌 pray|🤲 quran|📖 mecca|🕋 hajj|🕋 umrah|🕋 airport|✈️ plane|✈️ flight|✈️ train|🚆 bus|🚌 taxi|🚕 gas|⛽ trip|🧳 vacation|🏖️ holiday|🏖️ hotel|🏨 beach|🏖️ pool|🏊 gym|🏋️ workout|💪 football|⚽ soccer|⚽ goal|🥅 game|🎮 games|🎮 movie|🎬 film|🎬 show|📺 song|🎵 photo|📷 picture|📸 book|📚 read|📖 study|📚 exam|📝 test|📝 homework|📝 dream|💭 phone|📱 call|📞 text|💬 message|💬 email|📧 mail|📧 gift|🎁 present|🎁 key|🔑 lock|🔒 idea|💡 important|❗ warning|⚠️ danger|⚠️ stop|🛑 correct|✅ wrong|❌ question|❓ time|⏰ clock|⏰ alarm|⏰ date|📅 computer|💻 laptop|💻 internet|🌐 wifi|📶 charger|🔌 battery|🔋 sun|☀️ moon|🌙 star|⭐ stars|✨ rain|🌧️ snow|❄️ storm|⛈️ wind|💨 cloud|☁️ flower|🌸 rose|🌹 tree|🌳 mountain|⛰️ ocean|🌊 sea|🌊 dog|🐶 cat|🐱 horse|🐴 bird|🐦 lion|🦁 bear|🐻 wedding|💍 married|💍 baby|👶 kid|👶 heart|❤️ darling|❤️ honey|❤️ sweet|🍯 sweetheart|💕 luck|🍀 good luck|🍀 success|🏆 win|🏆 winner|🏆 champion|🏆 trophy|🏆 prize|🏆 celebrate|🎉 celebration|🎉 congrats|🎊 new year|🎆 christmas|🎄 ramadan|🌙 eid|🎉 pray for|🤲 god|🙏 amen|🤲 peace|☮️ victory|✌️ strong|💪 power|💪 secret|🤫 shh|🤫 think|🤔 thinking|🤔 maybe|🤔 idk|🤷 sure|👍 of course|👍 okay|👌 fine|👌 agree|🤝 deal|🤝 promise|🤞 hope|🤞 wish|🤞 pray|🙏 bless|🙏 blessed|🙏 thank|🙏 thx|🙏 ty|🙏 omg|😱 oops|🙈 ugh|😩 yay|🎉 yeah|🙌 cheers|🥂 bravo|👏 clap|👏 applause|👏 "
        );

        addAll(
            "بوسه|😘 بوس|😘 بوسة|😘 قبلة|😘 قبله|😘 مستغرب|😲 مستغربه|😲 مستغربة|😲 استغراب|😲 يستغرب|😲 صدمه|😱 صدمة|😱 مصدومه|😲 مصدومة|😲 اوك|👌 اوكي|👌 اوكى|👌 تك|👌 يب|👍 ايوه|👍 ايوا|👍 خلاص|✅ يلا|🏃 يالله|🏃 هيا|🏃 زين|👍 طيب|👌 طيّب|👌 حركات|🙄 طق|🙄 فل|🔥 احم|😅 هاه|😮 اها|🤔 امم|🤔 اووف|😩 اوف|😩 يع|🤢 مقرف|🤢 قرف|🤢 بشع|🤮 فظيع|😖 ملل|😐 زهقان|😒 زهقانه|😒 استانس|😌 مستانس|😌 فرحتني|🥹 محبط|😞 محبطه|😞 عتاب|😕 مشتاقلك|🥺 اشتقتلك|🥺 يقهر|😤 يضايق|😤 شكله|🤨 يادوب|😅 ماشاءالله|🤍 ماشاء الله|🤍 تبارك الله|🤍 حسبي الله|🙏 استغفرالله|🙏 استغفر الله|🙏 سبحان الله|🙏 الله اكبر|🙏 لا اله الا الله|🙏 يختي|😅 يخوي|😅 والله ضحكتني|😂 موت من الضحك|😂 مت ضحك|😂 اقسم بالله|🙏 عادي|😌 ولا يهمك|😉 خلك قوي|💪 الحمدلله على كل حال|🤲 ",
            "kiss|😘 xoxo|😘 smooch|😘 mwah|😘 confused|😕 confusing|🤔 weird|😳 ok|👌 okay|👌 kk|👌 meh|😐 idk|🤷 lmao|😂 rofl|🤣 bruh|😑 oof|😬 yikes|😬 ugh|😩 nvm|🤷 lowkey|😅 highkey|😤 same|🤝 mood|😌 vibe|✨ slay|💅 facts|💯 bet|👍 no cap|💯 based|😎 extra|🙄 shade|😏 tea|☕ shook|😲 gross|🤢 yuck|🤮 bored|😐 relax|😌 chill|😌 whatever|🤷 "
        );

        addAll(
            "السعودية|🇸🇦 السعوديه|🇸🇦 سعودية|🇸🇦 سعوديه|🇸🇦 الامارات|🇦🇪 امارات|🇦🇪 الكويت|🇰🇼 كويت|🇰🇼 قطر|🇶🇦 البحرين|🇧🇭 بحرين|🇧🇭 عمان|🇴🇲 اليمن|🇾🇪 يمن|🇾🇪 الاردن|🇯🇴 اردن|🇯🇴 العراق|🇮🇶 عراق|🇮🇶 سوريا|🇸🇾 سوريه|🇸🇾 لبنان|🇱🇧 فلسطين|🇵🇸 مصر|🇪🇬 السودان|🇸🇩 سودان|🇸🇩 ليبيا|🇱🇾 تونس|🇹🇳 الجزائر|🇩🇿 جزائر|🇩🇿 المغرب|🇲🇦 مغرب|🇲🇦 موريتانيا|🇲🇷 الصومال|🇸🇴 صومال|🇸🇴 تركيا|🇹🇷 ايران|🇮🇷 باكستان|🇵🇰 الهند|🇮🇳 هند|🇮🇳 امريكا|🇺🇸 الولايات المتحدة|🇺🇸 بريطانيا|🇬🇧 انجلترا|🇬🇧 فرنسا|🇫🇷 المانيا|🇩🇪 اسبانيا|🇪🇸 ايطاليا|🇮🇹 البرازيل|🇧🇷 برازيل|🇧🇷 الارجنتين|🇦🇷 ارجنتين|🇦🇷 الصين|🇨🇳 صين|🇨🇳 اليابان|🇯🇵 يابان|🇯🇵 كوريا|🇰🇷 روسيا|🇷🇺 كندا|🇨🇦 استراليا|🇦🇺 اوستراليا|🇦🇺 جنوب افريقيا|🇿🇦 نيجيريا|🇳🇬 كينيا|🇰🇪 اثيوبيا|🇪🇹 غانا|🇬🇭 السنغال|🇸🇳 سنغال|🇸🇳 ساحل العاج|🇨🇮 الكاميرون|🇨🇲 كاميرون|🇨🇲 اوغندا|🇺🇬 تنزانيا|🇹🇿 زيمبابوي|🇿🇼 اندونيسيا|🇮🇩 ماليزيا|🇲🇾 سنغافورة|🇸🇬 تايلاند|🇹🇭 فيتنام|🇻🇳 الفلبين|🇵🇭 فلبين|🇵🇭 بنغلاديش|🇧🇩 سريلانكا|🇱🇰 نيبال|🇳🇵 افغانستان|🇦🇫 كازاخستان|🇰🇿 اوزبكستان|🇺🇿 اذربيجان|🇦🇿 ارمينيا|🇦🇲 جورجيا|🇬🇪 هولندا|🇳🇱 بلجيكا|🇧🇪 سويسرا|🇨🇭 النمسا|🇦🇹 نمسا|🇦🇹 السويد|🇸🇪 سويد|🇸🇪 النرويج|🇳🇴 نرويج|🇳🇴 الدنمارك|🇩🇰 دنمارك|🇩🇰 فنلندا|🇫🇮 بولندا|🇵🇱 البرتغال|🇵🇹 برتغال|🇵🇹 اليونان|🇬🇷 يونان|🇬🇷 ايرلندا|🇮🇪 التشيك|🇨🇿 المجر|🇭🇺 رومانيا|🇷🇴 اوكرانيا|🇺🇦 المكسيك|🇲🇽 مكسيك|🇲🇽 تشيلي|🇨🇱 كولومبيا|🇨🇴 بيرو|🇵🇪 فنزويلا|🇻🇪 كوبا|🇨🇺 نيوزيلندا|🇳🇿 ",
            "saudi|🇸🇦 saudi arabia|🇸🇦 uae|🇦🇪 emirates|🇦🇪 kuwait|🇰🇼 qatar|🇶🇦 bahrain|🇧🇭 oman|🇴🇲 yemen|🇾🇪 jordan|🇯🇴 iraq|🇮🇶 syria|🇸🇾 lebanon|🇱🇧 palestine|🇵🇸 egypt|🇪🇬 sudan|🇸🇩 libya|🇱🇾 tunisia|🇹🇳 algeria|🇩🇿 morocco|🇲🇦 mauritania|🇲🇷 somalia|🇸🇴 turkey|🇹🇷 iran|🇮🇷 pakistan|🇵🇰 india|🇮🇳 usa|🇺🇸 america|🇺🇸 uk|🇬🇧 britain|🇬🇧 england|🇬🇧 france|🇫🇷 germany|🇩🇪 spain|🇪🇸 italy|🇮🇹 brazil|🇧🇷 argentina|🇦🇷 china|🇨🇳 japan|🇯🇵 korea|🇰🇷 russia|🇷🇺 canada|🇨🇦 australia|🇦🇺 south africa|🇿🇦 nigeria|🇳🇬 kenya|🇰🇪 ethiopia|🇪🇹 ghana|🇬🇭 senegal|🇸🇳 cameroon|🇨🇲 uganda|🇺🇬 tanzania|🇹🇿 zimbabwe|🇿🇼 indonesia|🇮🇩 malaysia|🇲🇾 singapore|🇸🇬 thailand|🇹🇭 vietnam|🇻🇳 philippines|🇵🇭 bangladesh|🇧🇩 sri lanka|🇱🇰 nepal|🇳🇵 afghanistan|🇦🇫 kazakhstan|🇰🇿 uzbekistan|🇺🇿 azerbaijan|🇦🇿 armenia|🇦🇲 georgia|🇬🇪 netherlands|🇳🇱 belgium|🇧🇪 switzerland|🇨🇭 austria|🇦🇹 sweden|🇸🇪 norway|🇳🇴 denmark|🇩🇰 finland|🇫🇮 poland|🇵🇱 portugal|🇵🇹 greece|🇬🇷 ireland|🇮🇪 czech republic|🇨🇿 hungary|🇭🇺 romania|🇷🇴 ukraine|🇺🇦 mexico|🇲🇽 chile|🇨🇱 colombia|🇨🇴 peru|🇵🇪 venezuela|🇻🇪 cuba|🇨🇺 new zealand|🇳🇿 "
        );

        addAll(
            "प्यार|❤️ प्रेम|❤️ मोहब्बत|❤️ इश्क|❤️ दिल|❤️ मुस्कान|😊 खुश|😊 ख़ुश|😊 खुशी|😊 हँसी|😂 हंसी|😂 हाहा|😂 हाहाहा|😂 उदास|😢 दुखी|😢 रोना|😭 गुस्सा|😠 नाराज़|😠 नाराज|😠 डर|😨 डरा|😨 थका|😩 थकान|😩 नींद|😴 सोना|😴 ",
            "धन्यवाद|🙏 शुक्रिया|🙏 शुक्रिया|🙏 नमस्ते|🙏 नमस्कार|🙏 प्रणाम|🙏 राम|🙏 जय|🙏 भगवान|🙏 ईश्वर|🙏 प्रार्थना|🙏 आशीर्वाद|🙏 ",
            "बधाई|🎉 शुभकामनाएँ|🎉 शुभकामनाएं|🎉 मुबारक|🎉 जन्मदिन|🎂 केक|🎂 पार्टी|🎉 दिवाली|🪔 दीपावली|🪔 दीवाली|🪔 होली|🎨 राखी|🧵 ईद|🌙 रमज़ान|🌙 रमजान|🌙 क्रिसमस|🎄 त्योहार|🎊 ",
            "अच्छा|👍 बढ़िया|👍 बढ़िया|👌 ठीक|👌 हाँ|✅ हां|✅ नहीं|❌ बिल्कुल|💯 शानदार|🔥 जबरदस्त|🔥 कमाल|🤩 सुंदर|😍 खूबसूरत|😍 प्यारा|🥰 मस्त|😎 ",
            "खाना|🍽️ भोजन|🍽️ नाश्ता|🍳 दोपहर|🍛 रात|🌙 चाय|🍵 कॉफ़ी|☕ कॉफी|☕ पानी|💧 दूध|🥛 रोटी|🫓 चावल|🍚 दाल|🍲 समोसा|🥟 पिज़्ज़ा|🍕 पिज्जा|🍕 बर्गर|🍔 मिठाई|🍬 आइसक्रीम|🍦 फल|🍎 आम|🥭 केला|🍌 सेब|🍎 ",
            "घर|🏠 स्कूल|🏫 कॉलेज|🎓 दफ़्तर|🏢 दफ्तर|🏢 काम|💼 मीटिंग|📅 अस्पताल|🏥 डॉक्टर|👨‍⚕️ दवा|💊 पैसा|💰 पैसे|💰 रुपया|💰 रुपये|💰 गाड़ी|🚗 कार|🚗 बस|🚌 ट्रेन|🚆 रेल|🚆 विमान|✈️ हवाई|✈️ यात्रा|✈️ सफ़र|✈️ सफर|✈️ ",
            "फोन|📱 फ़ोन|📱 मोबाइल|📱 कॉल|📞 संदेश|💬 मैसेज|💬 ईमेल|📧 उपहार|🎁 तोहफा|🎁 तोहफ़ा|🎁 किताब|📚 पढ़ाई|📖 संगीत|🎵 गाना|🎵 गीत|🎵 फिल्म|🎬 फ़िल्म|🎬 खेल|⚽ क्रिकेट|🏏 ",
            "सुबह|☀️ सुप्रभात|☀️ शाम|🌆 शुभरात्रि|🌙 रात्रि|🌙 चाँद|🌙 चांद|🌙 सूरज|☀️ बारिश|🌧️ बादल|☁️ बर्फ|❄️ गर्मी|🥵 सर्दी|🥶 हवा|🌬️ आग|🔥 फूल|🌸 गुलाब|🌹 पेड़|🌳 समुद्र|🌊 नदी|🏞️ पहाड़|⛰️ ",
            "कुत्ता|🐶 बिल्ली|🐱 गाय|🐄 घोड़ा|🐴 शेर|🦁 हाथी|🐘 बंदर|🐒 मछली|🐟 पक्षी|🐦 चिड़िया|🐦 साँप|🐍 सांप|🐍 मोर|🦚 ",
            "भारत|🇮🇳 हिंदुस्तान|🇮🇳 इंडिया|🇮🇳 पाकिस्तान|🇵🇰 नेपाल|🇳🇵 बांग्लादेश|🇧🇩 श्रीलंका|🇱🇰 अमेरिका|🇺🇸 ब्रिटेन|🇬🇧 दुबई|🇦🇪 सऊदी|🇸🇦 "
        );

        // Extra colloquial words for emojis that had no word yet.
        addAll(
            "مهرج|🤡 بهلوان|🤡 ياساتر|🤦 شرير|😈 شيطان|😈 خبيث|😈 شبح|👻 عفريت|👻 زباله|💩 مليونير|🤑 ثري|🤑 ملاك|😇 ",
            "بريء|😇 ناعس|🥱 نعسان|🥱 تثاوب|🥱 ابشر|🫡 حاضر|🫡 مجنون|🤪 مجنونه|🤪 هبله|🤪 حفله|🥳 شتم|🤬 زكام|🤧 ",
            "رشح|🤧 كمامه|😷 كسرت خاطري|💔 فراق|💔 هجران|💔 فراشه|🦋 مخك|🧠 تاج|👑 ملكه|👑 الماس|💎 حسد|🧿 حسود|🧿 ",
            "صاروخ|🚀 قوس قزح|🌈 كاريوكي|🎤 جيتار|🎸 جرس|🔔 دايخ|😵 دوخه|😵 سكران|🥴 لذيذ|😋 يمي|😋 ساخر|🙃 مضاربه|👊 ",
            "عراك|👊 قنبله|💣 انفجار|💥 بوم|💥 قبر|🪦 بوبا|🧋 دونات|🍩 شطه|🌶️ كرة سله|🏀 سباق|🏎️ دباب|🏍️ هليكوبتر|🚁 ",
            "قارب|⛵ شراع|⛵ يخت|⛵ دبدوب|🧸 دميه|🧸 بالون|🎈 بلونه|🎈 هالوين|🎃 روبوت|🤖 فضائي|👽 صوت عالي|🔊 كتم|🔇 ",
            "صامت|🔇 سماعه|🎧 سماعات|🎧 المركز الاول|🥇 فيديو|🎥 كاميرا|🎥 فاتوره|🧾 صرفت|💸 بذخ|💸 بنك|🏦 مصرف|🏦 مكنسه|🧹 ",
            "تنظيف|🧹 صابون|🧼 فرشاة اسنان|🪥 دش|🚿 شاور|🚿 استحمام|🚿 بانيو|🛁 سرير|🛌 فراش|🛌 كنبه|🛋️ كنب|🛋️ باب|🚪 ",
            "خروف|🐑 غنم|🐑 ماعز|🐐 ديك|🐓 دجاجه|🐔 بطه|🦆 بومه|🦉 خفاش|🦇 قرش|🦈 دولفين|🐬 حوت|🐳 اخطبوط|🐙 ",
            "سلطعون|🦀 نحله|🐝 دعسوقه|🐞 عنكبوت|🕷️ عقرب|🦂 صبار|🌵 كاكتس|🌵 خريف|🍂 دوار الشمس|🌻 اعصار|🌪️ زوبعه|🌪️ مظله|☂️ ",
            "رجل الثلج|⛄ كنيسه|⛪ شطرنج|♟️ اسكت|🤐 حضن|🫂 ",
            "clown|🤡 clowning|🤡 facepalm|🤦 smh|🤦 oopsie|🤭 teehee|🤭 hehe|🤭 devil|😈 evil|😈 naughty|😈 ghost|👻 boo|👻 ",
            "poop|💩 crap|💩 rich|🤑 cash|🤑 angel|😇 innocent|😇 yawn|🥱 sleepy|🥱 salute|🫡 aye|🫡 crazy|🤪 silly|🤪 ",
            "goofy|🤪 partying|🥳 nerd|🤓 geek|🤓 nerdy|🤓 cursing|🤬 swearing|🤬 flu|🤧 sneeze|🤧 mask|😷 heartbreak|💔 heartbroken|💔 ",
            "breakup|💔 butterfly|🦋 brain|🧠 brains|🧠 crown|👑 queen|👑 king|👑 diamond|💎 evil eye|🧿 rocket|🚀 rainbow|🌈 bullseye|🎯 ",
            "karaoke|🎤 mic|🎤 guitar|🎸 bell|🔔 dizzy|😵 drunk|🥴 yum|😋 yummy|😋 tasty|😋 sarcasm|🙃 sarcastic|🙃 punch|👊 ",
            "fistbump|👊 call me|🤙 bomb|💣 boom|💥 explosion|💥 grave|🪦 rip|🪦 boba|🧋 donut|🍩 doughnut|🍩 spicy|🌶️ chili|🌶️ ",
            "ice|🧊 basketball|🏀 race|🏎️ racing|🏎️ motorcycle|🏍️ motorbike|🏍️ helicopter|🚁 boat|⛵ sailboat|⛵ yacht|⛵ teddy|🧸 balloon|🎈 ",
            "halloween|🎃 pumpkin|🎃 robot|🤖 alien|👽 loud|🔊 volume|🔊 mute|🔇 silent|🔇 headphones|🎧 earphones|🎧 first place|🥇 gold medal|🥇 ",
            "video|🎥 camera|🎥 receipt|🧾 invoice|🧾 spend|💸 spent|💸 broke|💸 bank|🏦 broom|🧹 sweep|🧹 clean|🧹 soap|🧼 ",
            "toothbrush|🪥 shower|🚿 bath|🛁 bathtub|🛁 bed|🛌 bedtime|🛌 couch|🛋️ sofa|🛋️ door|🚪 sheep|🐑 goat|🐐 rooster|🐓 ",
            "hen|🐔 duck|🦆 owl|🦉 shark|🦈 dolphin|🐬 whale|🐳 octopus|🐙 crab|🦀 bee|🐝 ladybug|🐞 spider|🕷️ scorpion|🦂 ",
            "cactus|🌵 autumn|🍂 sunflower|🌻 tornado|🌪️ umbrella|☂️ snowman|⛄ church|⛪ chess|♟️ shut up|🤐 zip it|🤐 bear hug|🫂 ",
            "जोकर|🤡 शैतान|😈 शरारती|😈 भूत|👻 अमीर|🤑 फरिश्ता|😇 मासूम|😇 जम्हाई|🥱 सलाम|🫡 पागल|🤪 पढ़ाकू|🤓 गाली|🤬 ",
            "जुकाम|🤧 खांसी|🤧 मास्क|😷 ब्रेकअप|💔 तितली|🦋 दिमाग|🧠 ताज|👑 रानी|👑 राजा|👑 हीरा|💎 नजर|🧿 रॉकेट|🚀 ",
            "इंद्रधनुष|🌈 माइक|🎤 गिटार|🎸 घंटी|🔔 चक्कर|😵 स्वादिष्ट|😋 चटपटा|😋 व्यंग्य|🙃 मुक्का|👊 लड़ाई|👊 बम|💣 धमाका|💥 ",
            "कब्र|🪦 डोनट|🍩 मिर्च|🌶️ तीखा|🌶️ बास्केटबॉल|🏀 बाइक|🏍️ हेलीकॉप्टर|🚁 नाव|⛵ टेडी|🧸 गुब्बारा|🎈 कद्दू|🎃 रोबोट|🤖 ",
            "एलियन|👽 आवाज़|🔊 हेडफोन|🎧 पहला स्थान|🥇 वीडियो|🎥 रसीद|🧾 खर्च|💸 खर्चा|💸 बैंक|🏦 झाड़ू|🧹 सफाई|🧹 साबुन|🧼 ",
            "नहाना|🚿 स्नान|🛁 बिस्तर|🛌 सोफा|🛋️ दरवाज़ा|🚪 भेड़|🐑 बकरी|🐐 मुर्गा|🐓 मुर्गी|🐔 बत्तख|🦆 उल्लू|🦉 चमगादड़|🦇 ",
            "शार्क|🦈 डॉल्फ़िन|🐬 व्हेल|🐳 ऑक्टोपस|🐙 केकड़ा|🦀 मधुमक्खी|🐝 मकड़ी|🕷️ बिच्छू|🦂 कैक्टस|🌵 पतझड़|🍂 सूरजमुखी|🌻 आंधी|🌪️ ",
            "छाता|☂️ चर्च|⛪ शतरंज|♟️ चुप रहो|🤐 "
        );

        for (int i = 2; i <= 25; i++) {
            char[] rep = new char[i];
            java.util.Arrays.fill(rep, 'ه');
            put(new String(rep), "😂");
        }

        addAllTo(EN_IN_MAP,
            "namaste|🙏 namaskar|🙏 nomoshkar|🙏 vanakkam|🙏 namaskaram|🙏 pranam|🙏 shukriya|🙏 dhanyavaad|🙏 dhanyawad|🙏 dhonnobad|🙏 nandri|🙏 ",
            "chai|☕ biryani|🍛 biriyani|🍛 roti|🫓 paratha|🫓 samosa|🥟 mithai|🍬 mishti|🍬 khana|🍽️ khabar|🍽️ tiffin|🍽️ paani|💧 jol|💧 ",
            "diwali|🪔 deepavali|🪔 diya|🪔 puja|🪔 pujo|🪔 holi|🎨 eid|🌙 ramzan|🌙 navratri|🪔 ganpati|🪔 rakhi|🎁 ",
            "bhalo|😊 valo|😊 khush|😊 khushi|😊 majama|😊 sukham|😊 bhalobashi|❤️ pyaar|❤️ pyar|❤️ mohabbat|❤️ ishq|❤️ dil|❤️ ",
            "hasi|😂 hashi|😂 mazaak|😂 mazak|😂 rona|😭 kanna|😭 udaas|😢 dukh|😢 kosto|😢 gussa|😠 neend|😴 ghum|😴 ",
            "bhai|🤝 bhaiya|🤝 dada|🤝 dost|🤝 yaar|🤝 bondhu|🤝 macha|🤝 machan|🤝 paaji|🤝 bhau|🤝 ",
            "theek|👍 thik|👍 accha|👍 acha|👍 badiya|👌 badhiya|👌 mast|🔥 zabardast|🔥 jhakaas|🔥 darun|🔥 fatafati|🔥 adipoli|🔥 pwoli|🔥 ",
            "paisa|💰 paise|💰 rupee|💰 rupees|💰 taka|💰 crore|💰 lakh|💰 cricket|🏏 ipl|🏏 india|🇮🇳 bharat|🇮🇳 hindustan|🇮🇳 ",
            "mubarak|🎉 badhai|🎉 shuvo|🎉 shubho|🎉 dua|🤲 ameen|🤲 inshallah|🤲 mashallah|🤲 alhamdulillah|🤲 salam|👋 ",
            "baarish|🌧️ barish|🌧️ brishti|🌧️ subah|☀️ sokal|☀️ raat|🌙 chaand|🌙 suraj|☀️ phool|🌸 ghar|🏠 bari|🏠 "
        );
    }

    static {
        addAllTo(ES_MAP,
            "amor|❤️ te quiero|❤️ te amo|❤️ cariño|❤️ corazón|❤️ beso|😘 besos|😘 abrazo|🤗 feliz|😊 contento|😊 contenta|😊 alegre|😄 alegría|😄 sonrisa|😊 risa|😂 jaja|😂 jajaja|😂 jeje|😂 jajajaja|😂 gracioso|😂 triste|😢 tristeza|😢 llorar|😭 lloro|😭 enojado|😠 enojada|😠 enfadado|😠 rabia|😡 miedo|😨 susto|😱 sorpresa|😮 nervioso|😬 vergüenza|😳 cansado|😴 cansada|😴 sueño|😴 dormir|😴 aburrido|😐 enfermo|🤒 enferma|🤒 fiebre|🤒 guay|😎 genial|🤩 increíble|🤩 fantástico|🤩 perfecto|👌 excelente|🔥 bueno|👍 buena|👍 vale|👌 claro|👌 dale|👌 sí|✅ no|❌ ok|👌 bien|👍 mal|👎 cuidado|⚠️ peligro|⚠️ ojo|👀 ",
            "gracias|🙏 muchas|🙏 por favor|🙏 perdón|🙏 disculpa|🙏 lo siento|🙏 bienvenido|🤝 bienvenida|🤝 hola|👋 adiós|👋 chao|👋 hasta luego|👋 saludos|👋 buenos días|☀️ buenas noches|🌙 buenas tardes|🌆 felicidades|🎉 enhorabuena|🎉 cumpleaños|🎂 fiesta|🎉 pastel|🎂 tarta|🎂 regalo|🎁 navidad|🎄 sorpresas|🎁 bendiciones|🙏 dios|🙏 oración|🙏 rezar|🙏 amén|🙏 amigo|🤝 amiga|🤝 amigos|🤝 familia|👨‍👩‍👧 mamá|👩 papá|👨 bebé|👶 hijo|👦 hija|👧 abuela|👵 abuelo|👴 novio|💑 novia|💑 boda|💒 ",
            "comida|🍽️ comer|🍽️ desayuno|🍳 almuerzo|🍛 cena|🍽️ hambre|🍽️ pizza|🍕 hamburguesa|🍔 tacos|🌮 taco|🌮 pollo|🍗 carne|🥩 pescado|🐟 arroz|🍚 pan|🍞 queso|🧀 huevo|🥚 huevos|🥚 leche|🥛 jugo|🧃 agua|💧 bebida|🥤 cerveza|🍺 vino|🍷 café|☕ té|🍵 helado|🍦 pastel|🍰 chocolate|🍫 fruta|🍎 manzana|🍎 plátano|🍌 naranja|🍊 fresa|🍓 sandía|🍉 ensalada|🥗 sopa|🍲 postre|🍰 dulce|🍬 galleta|🍪 ",
            "casa|🏠 hogar|🏠 escuela|🏫 colegio|🏫 universidad|🎓 trabajo|💼 oficina|🏢 reunión|📅 hospital|🏥 doctor|👨‍⚕️ médico|👨‍⚕️ medicina|💊 farmacia|💊 tienda|🛒 compras|🛍️ restaurante|🍴 teléfono|📱 móvil|📱 celular|📱 llamada|📞 llamar|📞 mensaje|💬 correo|📧 llave|🔑 idea|💡 importante|❗ dinero|💰 plata|💰 pago|💳 coche|🚗 carro|🚗 auto|🚗 autobús|🚌 tren|🚆 avión|✈️ vuelo|✈️ viaje|🧳 playa|🏖️ mar|🌊 montaña|⛰️ ciudad|🏙️ ",
            "sol|☀️ calor|🥵 frío|🥶 lluvia|🌧️ llueve|🌧️ nieve|❄️ viento|💨 tormenta|⛈️ luna|🌙 estrella|⭐ noche|🌙 mañana|🌅 tarde|🌆 hoy|📅 fútbol|⚽ gol|⚽ partido|⚽ música|🎵 canción|🎶 baile|💃 bailar|💃 película|🎬 cine|🎬 libro|📚 leer|📖 estudiar|📚 examen|📝 tarea|📝 juego|🎮 jugar|🎮 foto|📸 fotos|📸 ",
            "perro|🐶 gato|🐱 caballo|🐴 vaca|🐄 pájaro|🐦 pez|🐟 león|🦁 oso|🐻 mono|🐒 conejo|🐰 flor|🌸 flores|🌹 rosa|🌹 árbol|🌳 fuego|🔥 victoria|🏆 ganar|🏆 campeón|🏆 fuerza|💪 fuerte|💪 ánimo|💪 suerte|🍀 bravo|👏 aplausos|👏 felicitaciones|👏 listo|👍 gol|⚽ ",
            "españa|🇪🇸 méxico|🇲🇽 mexico|🇲🇽 argentina|🇦🇷 colombia|🇨🇴 chile|🇨🇱 perú|🇵🇪 peru|🇵🇪 venezuela|🇻🇪 cuba|🇨🇺 ecuador|🇪🇨 bolivia|🇧🇴 uruguay|🇺🇾 paraguay|🇵🇾 brasil|🇧🇷 portugal|🇵🇹 estados unidos|🇺🇸 ",
            "payaso|🤡 madre mia|🤦 ups|🤭 diablo|😈 travieso|😈 fantasma|👻 caca|💩 millonario|🤑 ángel|😇 inocente|😇 bostezo|🥱 a la orden|🫡 ",
            "loco|🤪 loca|🤪 locura|🤪 cerebrito|🤓 maldición|🤬 gripe|🤧 resfriado|🤧 mascarilla|😷 desamor|💔 mariposa|🦋 cerebro|🧠 corona|👑 ",
            "reina|👑 rey|👑 diamante|💎 mal de ojo|🧿 cohete|🚀 arcoíris|🌈 karaoke|🎤 guitarra|🎸 campana|🔔 mareado|😵 borracho|🥴 sabroso|😋 ",
            "sarcasmo|🙃 puñetazo|👊 pelea|👊 llámame|🤙 bomba|💣 explosión|💥 tumba|🪦 dona|🍩 rosquilla|🍩 picante|🌶️ chile|🌶️ hielo|🧊 ",
            "baloncesto|🏀 básquet|🏀 carrera|🏎️ moto|🏍️ helicóptero|🚁 barco|⛵ velero|⛵ peluche|🧸 globo|🎈 calabaza|🎃 halloween|🎃 robot|🤖 ",
            "extraterrestre|👽 volumen|🔊 silencio|🔇 auriculares|🎧 audífonos|🎧 primer lugar|🥇 vídeo|🎥 factura|🧾 recibo|🧾 gastar|💸 gasté|💸 banco|🏦 ",
            "escoba|🧹 limpiar|🧹 jabón|🧼 cepillo de dientes|🪥 ducha|🚿 bañera|🛁 cama|🛌 sofá|🛋️ puerta|🚪 oveja|🐑 cabra|🐐 gallo|🐓 ",
            "gallina|🐔 pato|🦆 búho|🦉 murciélago|🦇 tiburón|🦈 delfín|🐬 ballena|🐳 pulpo|🐙 cangrejo|🦀 abeja|🐝 mariquita|🐞 araña|🕷️ ",
            "escorpión|🦂 cactus|🌵 otoño|🍂 girasol|🌻 tornado|🌪️ paraguas|☂️ muñeco de nieve|⛄ iglesia|⛪ ajedrez|♟️ cállate|🤐 "
        );

    }

    static {
        addAllTo(UR_MAP,
            "محبت|❤️ پیار|❤️ دل|❤️ جان|😘 جانو|😘 خوش|😊 خوشی|😊 مسکراہٹ|😊 ہنسی|😂 ہنسنا|😂 ہاہا|😂 ہاہاہا|😂 مذاق|😂 مزاق|😂 اداس|😢 دکھ|😢 رونا|😭 غصہ|😠 ناراض|😠 ڈر|😨 حیران|😮 شرم|😳 تھکا|😴 تھکی|😴 نیند|😴 بیمار|🤒 بخار|🤒 زبردست|🤩 کمال|🤩 بہترین|👌 واہ|👏 شاباش|👏 پیاری|🥰 پیارا|🥰 خوبصورت|😍",
            "شکریہ|🙏 مہربانی|🙏 معاف|🙏 معافی|🙏 سلام|👋 خداحافظ|👋 حافظ|👋 صبح|☀️ رات|🌙 مبارک|🎉 مبارکباد|🎉 سالگرہ|🎂 عید|🌙 رمضان|🌙 نماز|🤲 دعا|🤲 الحمدللہ|🤲 ماشاءاللہ|😍 انشاءاللہ|🤲 آمین|🤲 دوست|🤝 یار|🤝 خاندان|👨‍👩‍👧 امی|👩 ابو|👨 بچہ|👶 بھائی|👦 بہن|👧 شادی|💒",
            "کھانا|🍽️ بھوک|🍽️ چائے|☕ کافی|☕ پانی|💧 روٹی|🍞 بریانی|🍛 گوشت|🥩 مرغی|🍗 مچھلی|🐟 آم|🥭 سیب|🍎 کیلا|🍌 کیک|🎂 گاڑی|🚗 سفر|✈️ پیسہ|💰 پیسے|💰 فون|📱 کرکٹ|🏏 فٹبال|⚽ دھوپ|☀️ بارش|🌧️ سردی|🥶 ٹھنڈ|🥶 گرمی|🥵 پھول|🌸 بلی|🐱 کتا|🐶 آگ|🔥 ستارہ|⭐ پاکستان|🇵🇰 جیت|🏆 تحفہ|🎁 گانا|🎵 کتاب|📚 اسکول|🏫 سکول|🏫 ڈاکٹر|👨‍⚕️ ہسپتال|🏥 دوائی|💊 جلدی|⏰"
        );
        addAllTo(FR_MAP,
            "amour|❤️ je t'aime|❤️ jtm|❤️ chéri|❤️ chérie|❤️ coeur|❤️ cœur|❤️ bisou|😘 bisous|😘 câlin|🤗 câlins|🤗 heureux|😊 heureuse|😊 content|😊 contente|😊 joie|😄 sourire|😊 rire|😂 mdr|😂 lol|😂 haha|😂 hahaha|😂 drôle|😂 triste|😢 tristesse|😢 pleurer|😭 pleure|😭 fâché|😠 fâchée|😠 colère|😡 peur|😨 surprise|😮 gêne|😳 fatigué|😴 fatiguée|😴 sommeil|😴 dormir|😴 ennui|😐 malade|🤒 fièvre|🤒 cool|😎 génial|🤩 super|🤩 incroyable|🤩 parfait|👌 bravo|👏",
            "merci|🙏 beaucoup|🙏 s'il te plaît|🙏 s'il vous plaît|🙏 svp|🙏 pardon|🙏 désolé|🙏 désolée|🙏 excuse|🙏 bienvenue|🤝 bonjour|👋 salut|👋 coucou|👋 au revoir|👋 adieu|👋 à bientôt|👋 bonne journée|☀️ bonsoir|🌆 bonne nuit|🌙 félicitations|🎉 anniversaire|🎂 fête|🎉 gâteau|🎂 cadeau|🎁 noël|🎄 dieu|🙏 prière|🙏 prier|🙏 ami|🤝 amie|🤝 amis|🤝 famille|👨‍👩‍👧 maman|👩 papa|👨 bébé|👶 fils|👦 fille|👧 grand-mère|👵 grand-père|👴 mariage|💒",
            "nourriture|🍽️ manger|🍽️ déjeuner|🍛 dîner|🍽️ petit-déjeuner|🍳 faim|🍽️ pizza|🍕 burger|🍔 poulet|🍗 viande|🥩 poisson|🐟 pain|🍞 baguette|🥖 croissant|🥐 fromage|🧀 gâteau|🍰 chocolat|🍫 glace|🍦 café|☕ thé|🍵 eau|💧 jus|🧃 lait|🥛 bière|🍺 vin|🍷 pomme|🍎 banane|🍌 fraise|🍓 orange|🍊 citron|🍋 pizza|🍕 frites|🍟 salade|🥗 riz|🍚 pâtes|🍝 oeuf|🥚 œuf|🥚",
            "maison|🏠 école|🏫 université|🎓 travail|💼 bureau|🏢 réunion|📅 hôpital|🏥 médecin|👨‍⚕️ docteur|👨‍⚕️ voiture|🚗 avion|✈️ train|🚆 vélo|🚲 bus|🚌 plage|🏖️ montagne|🏔️ ville|🏙️ voyage|🧳 vacances|🏝️ argent|💰 téléphone|📱 ordinateur|💻 musique|🎵 film|🎬 football|⚽ jeu|🎮 livre|📚",
            "soleil|☀️ chaud|🥵 froid|🥶 pluie|🌧️ pleut|🌧️ neige|❄️ vent|💨 orage|⛈️ lune|🌙 étoile|⭐ nuit|🌙 matin|🌅 soir|🌆 chien|🐶 chat|🐱 cheval|🐴 vache|🐄 oiseau|🐦 lion|🦁 ours|🐻 singe|🐒 lapin|🐰 fleur|🌸 fleurs|🌹 rose|🌹 arbre|🌳 feu|🔥 coeur|❤️",
            "france|🇫🇷 paris|🇫🇷 belgique|🇧🇪 suisse|🇨🇭 canada|🇨🇦 maroc|🇲🇦 algérie|🇩🇿 tunisie|🇹🇳 sénégal|🇸🇳 espagne|🇪🇸 italie|🇮🇹 allemagne|🇩🇪 arabie saoudite|🇸🇦 égypte|🇪🇬 ",
            "clown|🤡 pitié|🤦 oups|🤭 diable|😈 coquin|😈 fantôme|👻 caca|💩 riche|🤑 ange|😇 innocent|😇 baille|🥱 à vos ordres|🫡 ",
            "fou|🤪 folle|🤪 intello|🤓 grippe|🤧 rhume|🤧 masque|😷 chagrin|💔 papillon|🦋 cerveau|🧠 couronne|👑 reine|👑 roi|👑 ",
            "diamant|💎 mauvais oeil|🧿 fusée|🚀 arc-en-ciel|🌈 karaoké|🎤 guitare|🎸 cloche|🔔 étourdi|😵 saoul|🥴 miam|😋 délicieux|😋 ironie|🙃 ",
            "bagarre|👊 appelle-moi|🤙 bombe|💣 explosion|💥 tombe|🪦 donut|🍩 piment|🌶️ épicé|🌶️ glaçon|🧊 basket|🏀 course|🏎️ moto|🏍️ ",
            "hélicoptère|🚁 bateau|⛵ voilier|⛵ nounours|🧸 peluche|🧸 citrouille|🎃 halloween|🎃 robot|🤖 extraterrestre|👽 volume|🔊 silence|🔇 casque|🎧 ",
            "écouteurs|🎧 première|🥇 place|🥇 vidéo|🎥 facture|🧾 reçu|🧾 dépenser|💸 dépense|💸 banque|🏦 balai|🧹 nettoyer|🧹 savon|🧼 ",
            "brosse à dents|🪥 douche|🚿 baignoire|🛁 bain|🛁 lit|🛌 canapé|🛋️ porte|🚪 mouton|🐑 chèvre|🐐 coq|🐓 poule|🐔 canard|🦆 ",
            "hibou|🦉 chauve-souris|🦇 requin|🦈 dauphin|🐬 baleine|🐳 pieuvre|🐙 crabe|🦀 abeille|🐝 coccinelle|🐞 araignée|🕷️ scorpion|🦂 cactus|🌵 ",
            "automne|🍂 tournesol|🌻 tornade|🌪️ parapluie|☂️ bonhomme de neige|⛄ église|⛪ échecs|♟️ tais-toi|🤐 "
        );
    }

    static {
        addAllTo(ID_MAP,
            "cinta|❤️ sayang|❤️ aku cinta kamu|❤️ kangen|🥺 rindu|🥺 peluk|🤗 cium|😘 senang|😊 bahagia|😊 gembira|😄 senyum|😊 tertawa|😂 ketawa|😂 haha|😂 hahaha|😂 wkwk|😂 wkwkwk|😂 lucu|😂 sedih|😢 menangis|😭 nangis|😭 marah|😠 kesal|😤 takut|😨 kaget|😮 malu|😳 capek|😴 lelah|😴 ngantuk|😴 tidur|😴 bosan|😐 sakit|🤒 demam|🤒 keren|😎 hebat|🤩 mantap|👍 sempurna|👌 bagus|👍 oke|👌 setuju|👍 bahaya|⚠️ ",
            "terima kasih|🙏 makasih|🙏 tolong|🙏 maaf|🙏 mohon|🙏 selamat datang|🤝 halo|👋 hai|👋 sampai jumpa|👋 selamat pagi|☀️ selamat siang|🌞 selamat sore|🌆 selamat malam|🌙 selamat|🎉 ulang tahun|🎂 pesta|🎉 kue|🎂 hadiah|🎁 natal|🎄 lebaran|🌙 ramadan|🌙 ramadhan|🌙 doa|🤲 berdoa|🤲 amin|🤲 alhamdulillah|🤲 insyaallah|🤲 teman|🤝 sahabat|🤝 keluarga|👨‍👩‍👧 ibu|👩 ayah|👨 bayi|👶 nikah|💒 pernikahan|💒 ",
            "makan|🍽️ makanan|🍽️ lapar|🍽️ sarapan|🍳 nasi|🍚 nasi goreng|🍛 mie|🍜 bakso|🍜 sate|🍢 ayam|🍗 daging|🥩 ikan|🐟 roti|🍞 telur|🥚 susu|🥛 kopi|☕ teh|🍵 es krim|🍦 cokelat|🍫 buah|🍎 apel|🍎 pisang|🍌 jeruk|🍊 mangga|🥭 semangka|🍉 pizza|🍕 ",
            "rumah|🏠 sekolah|🏫 kampus|🎓 kerja|💼 kantor|🏢 rapat|📅 rumah sakit|🏥 dokter|👨‍⚕️ obat|💊 belanja|🛍️ uang|💰 duit|💰 telepon|📞 pesan|💬 mobil|🚗 motor|🏍️ bus|🚌 kereta|🚆 pesawat|✈️ liburan|🏖️ pantai|🏖️ laut|🌊 gunung|⛰️ kota|🏙️ ",
            "matahari|☀️ panas|🥵 dingin|🥶 hujan|🌧️ angin|💨 badai|⛈️ bintang|⭐ malam|🌙 pagi|🌅 sepak bola|⚽ bola|⚽ musik|🎵 lagu|🎶 nyanyi|🎤 film|🎬 buku|📚 belajar|📚 ujian|📝 tugas|📝 foto|📸 ",
            "anjing|🐶 kucing|🐱 kuda|🐴 sapi|🐄 burung|🐦 singa|🦁 beruang|🐻 monyet|🐒 kelinci|🐰 bunga|🌸 mawar|🌹 pohon|🌳 api|🔥 menang|🏆 juara|🏆 kuat|💪 semangat|💪 tepuk tangan|👏 indonesia|🇮🇩 malaysia|🇲🇾 "
        );
    }

    static {
        addAllTo(RU_MAP,
            "любовь|❤️ люблю|❤️ люблю тебя|❤️ любимый|❤️ любимая|❤️ скучаю|🥺 обнимаю|🤗 целую|😘 поцелуй|😘 счастлив|😊 счастлива|😊 рад|😊 рада|😊 улыбка|😊 смешно|😂 хаха|😂 ахаха|😂 грустно|😢 плачу|😭 злой|😠 злюсь|😠 страшно|😨 устал|😴 устала|😴 спать|😴 сплю|😴 болею|🤒 круто|😎 класс|👍 супер|🤩 отлично|👌 хорошо|👍 окей|👌 согласен|👍 согласна|👍 осторожно|⚠️ ",
            "спасибо|🙏 пожалуйста|🙏 извини|🙏 извините|🙏 привет|👋 здравствуйте|👋 доброе утро|☀️ добрый день|🌞 добрый вечер|🌆 спокойной ночи|🌙 поздравляю|🎉 день рождения|🎂 праздник|🎉 торт|🎂 подарок|🎁 новый год|🎄 друг|🤝 подруга|🤝 друзья|🤝 семья|👨‍👩‍👧 мама|👩 папа|👨 ребенок|👶 малыш|👶 свадьба|💒 ",
            "еда|🍽️ голоден|🍽️ голодна|🍽️ завтрак|🍳 обед|🍽️ ужин|🍽️ кофе|☕ чай|🍵 хлеб|🍞 яйцо|🥚 молоко|🥛 рис|🍚 курица|🍗 мясо|🥩 рыба|🐟 пицца|🍕 мороженое|🍦 шоколад|🍫 фрукты|🍎 яблоко|🍎 банан|🍌 апельсин|🍊 пиво|🍺 вино|🍷 ",
            "дом|🏠 школа|🏫 университет|🎓 работа|💼 офис|🏢 встреча|📅 больница|🏥 врач|👨‍⚕️ лекарство|💊 магазин|🛍️ деньги|💰 телефон|📱 сообщение|💬 машина|🚗 автобус|🚌 поезд|🚆 самолет|✈️ отпуск|🏖️ пляж|🏖️ море|🌊 горы|⛰️ город|🏙️ ",
            "солнце|☀️ жарко|🥵 холодно|🥶 дождь|🌧️ ветер|💨 снег|❄️ звезда|⭐ луна|🌙 футбол|⚽ мяч|⚽ музыка|🎵 песня|🎶 фильм|🎬 книга|📚 учеба|📚 экзамен|📝 фото|📸 ",
            "собака|🐶 кошка|🐱 кот|🐱 лошадь|🐴 корова|🐄 птица|🐦 лев|🦁 медведь|🐻 обезьяна|🐒 кролик|🐰 цветы|💐 цветок|🌸 роза|🌹 дерево|🌳 огонь|🔥 победа|🏆 сила|💪 россия|🇷🇺 "
        );
    }

    static {
        addAllTo(PT_MAP,
            "amor|❤️ te amo|❤️ amo-te|❤️ querido|❤️ querida|❤️ saudade|🥺 saudades|🥺 abraço|🤗 abraços|🤗 beijo|😘 beijos|😘 beijinhos|😘 feliz|😊 alegre|😄 sorriso|😊 rir|😂 riso|😂 haha|😂 hahaha|😂 kkk|😂 kkkk|😂 rsrs|😂 engraçado|😂 triste|😢 chorar|😭 choro|😭 zangado|😠 bravo|😠 medo|😨 susto|😮 vergonha|😳 cansado|😴 cansada|😴 sono|😴 dormir|😴 doente|🤒 febre|🤒 fixe|😎 legal|😎 incrível|🤩 perfeito|👌 ótimo|👍 boa|👍 ok|👌 cuidado|⚠️ ",
            "obrigado|🙏 obrigada|🙏 por favor|🙏 desculpa|🙏 desculpe|🙏 bem-vindo|🤝 olá|👋 oi|👋 adeus|👋 tchau|👋 bom dia|☀️ boa tarde|🌇 boa noite|🌙 parabéns|🎉 aniversário|🎂 festa|🎉 bolo|🎂 presente|🎁 natal|🎄 páscoa|🐣 amigo|🤝 amiga|🤝 amigos|🤝 família|👨‍👩‍👧 mãe|👩 pai|👨 bebé|👶 bebê|👶 casamento|💒 ",
            "comer|🍽️ comida|🍽️ fome|🍽️ almoço|🍽️ jantar|🍽️ pequeno-almoço|🍳 café|☕ chá|🍵 pão|🍞 ovo|🥚 leite|🥛 arroz|🍚 frango|🍗 carne|🥩 peixe|🐟 pizza|🍕 hambúrguer|🍔 gelado|🍦 sorvete|🍦 chocolate|🍫 fruta|🍎 maçã|🍎 banana|🍌 laranja|🍊 vinho|🍷 cerveja|🍺 ",
            "casa|🏠 escola|🏫 faculdade|🎓 universidade|🎓 trabalho|💼 escritório|🏢 reunião|📅 hospital|🏥 médico|👨‍⚕️ remédio|💊 compras|🛍️ dinheiro|💰 telefone|📞 telemóvel|📱 celular|📱 mensagem|💬 carro|🚗 autocarro|🚌 ônibus|🚌 comboio|🚆 trem|🚆 avião|✈️ férias|🏖️ praia|🏖️ mar|🌊 montanha|⛰️ cidade|🏙️ ",
            "sol|☀️ calor|🥵 frio|🥶 chuva|🌧️ vento|💨 tempestade|⛈️ estrela|⭐ lua|🌙 futebol|⚽ bola|⚽ golo|⚽ gol|⚽ música|🎵 canção|🎶 cantar|🎤 filme|🎬 livro|📚 estudar|📚 exame|📝 prova|📝 foto|📸 ",
            "cão|🐶 cachorro|🐶 gato|🐱 cavalo|🐴 vaca|🐄 pássaro|🐦 leão|🦁 urso|🐻 macaco|🐒 coelho|🐰 flor|🌸 flores|💐 rosa|🌹 árvore|🌳 fogo|🔥 ganhar|🏆 campeão|🏆 força|💪 aplausos|👏 portugal|🇵🇹 brasil|🇧🇷 "
        );
    }

    private static void addAll(String... chunks) {
        addAllTo(MAP, chunks);
    }

    static {
        addAllTo(FA_MAP,
            "عشق|❤️ دوستت|❤️ قلب|❤️ عزیزم|😘 بوس|😘 بغل|🤗 خوشحال|😊 شاد|😊 لبخند|😊 خنده|😂 جوک|😂 هههه|😂 غمگین|😢 ناراحت|😢 گریه|😭 عصبانی|😠 ترس|😨 تعجب|😮 خسته|😴 خواب|😴 مریض|🤒 بیمار|🤒 تب|🤒 عالی|🤩 باحال|😎 آفرین|👏 قشنگ|😍 زیبا|😍 خوشگل|😍",
            "ممنون|🙏 مرسی|🙏 سپاس|🙏 متشکرم|🙏 ببخشید|🙏 لطفا|🙏 سلام|👋 درود|👋 خداحافظ|👋 صبح|☀️ شب|🌙 تبریک|🎉 مبارک|🎉 تولد|🎂 جشن|🎉 کادو|🎁 هدیه|🎁 نوروز|🌸 یلدا|🍉 عید|🎉 رمضان|🌙 نماز|🤲 دعا|🤲 دوست|🤝 رفیق|🤝 خانواده|👨‍👩‍👧 مامان|👩 مادر|👩 بابا|👨 پدر|👨 بچه|👶 نوزاد|👶 عروسی|💒",
            "غذا|🍽️ گرسنه|🍽️ صبحانه|🍳 ناهار|🍽️ شام|🍽️ چای|🍵 قهوه|☕ آب|💧 نان|🍞 برنج|🍚 کباب|🍢 مرغ|🍗 گوشت|🥩 ماهی|🐟 پیتزا|🍕 بستنی|🍦 شکلات|🍫 کیک|🎂 میوه|🍎 سیب|🍎 موز|🍌 پرتقال|🍊 هندوانه|🍉",
            "خانه|🏠 خونه|🏠 مدرسه|🏫 دانشگاه|🎓 کار|💼 دفتر|🏢 بیمارستان|🏥 دکتر|👨‍⚕️ دارو|💊 خرید|🛍️ پول|💰 گوشی|📱 موبایل|📱 پیام|💬 ماشین|🚗 اتوبوس|🚌 قطار|🚆 هواپیما|✈️ سفر|🧳 دریا|🌊 کوه|⛰️ شهر|🏙️",
            "آفتاب|☀️ خورشید|☀️ گرم|🥵 گرما|🥵 سرد|🥶 سرما|🥶 باران|🌧️ برف|❄️ باد|💨 ستاره|⭐ فوتبال|⚽ توپ|⚽ موسیقی|🎵 آهنگ|🎶 فیلم|🎬 کتاب|📚 درس|📚 امتحان|📝 عکس|📸",
            "سگ|🐶 گربه|🐱 اسب|🐴 گاو|🐄 پرنده|🐦 خرس|🐻 میمون|🐒 خرگوش|🐰 گل|🌸 رز|🌹 درخت|🌳 آتش|🔥 برنده|🏆 قوی|💪 ایران|🇮🇷"
        );
    }

    static {
        addAllTo(DE_MAP,
            "liebe|❤️ ich liebe dich|❤️ hab dich lieb|❤️ vermisse dich|🥺 umarmung|🤗 kuss|😘 küsschen|😘 glücklich|😊 froh|😊 lächeln|😊 lustig|😂 haha|😂 hahaha|😂 traurig|😢 weinen|😭 wütend|😠 sauer|😠 angst|😨 müde|😴 schlafen|😴 krank|🤒 cool|😎 super|👍 toll|🤩 perfekt|👌 okay|👌 ok|👌 einverstanden|👍 vorsicht|⚠️ ",
            "danke|🙏 dankeschön|🙏 bitte|🙏 entschuldigung|🙏 sorry|🙏 hallo|👋 hi|👋 tschüss|👋 guten morgen|☀️ guten tag|🌞 guten abend|🌆 gute nacht|🌙 glückwunsch|🎉 herzlichen glückwunsch|🎉 geburtstag|🎂 alles gute|🎉 feier|🎉 party|🥳 torte|🎂 kuchen|🍰 geschenk|🎁 weihnachten|🎄 frohe weihnachten|🎄 silvester|🎆 freund|🤝 freundin|🤝 freunde|🤝 familie|👨‍👩‍👧 mama|👩 papa|👨 baby|👶 hochzeit|💒 ",
            "essen|🍽️ hunger|🍽️ frühstück|🍳 mittagessen|🍽️ abendessen|🍽️ kaffee|☕ tee|🍵 brot|🍞 brötchen|🥐 ei|🥚 milch|🥛 reis|🍚 hähnchen|🍗 fleisch|🥩 fisch|🐟 pizza|🍕 eis|🍦 schokolade|🍫 obst|🍎 apfel|🍎 banane|🍌 orange|🍊 bier|🍺 wein|🍷 brezel|🥨 wurst|🌭 ",
            "zuhause|🏠 haus|🏠 schule|🏫 uni|🎓 arbeit|💼 büro|🏢 termin|📅 krankenhaus|🏥 arzt|👨‍⚕️ ärztin|👩‍⚕️ medikament|💊 einkaufen|🛍️ geld|💰 handy|📱 nachricht|💬 auto|🚗 bus|🚌 zug|🚆 bahn|🚆 flugzeug|✈️ urlaub|🏖️ strand|🏖️ meer|🌊 berge|⛰️ stadt|🏙️ ",
            "sonne|☀️ heiß|🥵 warm|☀️ kalt|🥶 regen|🌧️ wind|💨 schnee|❄️ stern|⭐ mond|🌙 fußball|⚽ ball|⚽ musik|🎵 lied|🎶 film|🎬 buch|📚 lernen|📚 prüfung|📝 foto|📸 ",
            "hund|🐶 katze|🐱 pferd|🐴 kuh|🐄 vogel|🐦 löwe|🦁 bär|🐻 affe|🐒 hase|🐰 blumen|💐 blume|🌸 rose|🌹 baum|🌳 feuer|🔥 sieg|🏆 stark|💪 deutschland|🇩🇪 österreich|🇦🇹 schweiz|🇨🇭 "
        );
    }

    static {
        addAllTo(TR_MAP,
            "aşk|❤️ seviyorum|❤️ sevgilim|❤️ kalp|❤️ canım|😘 öpücük|😘 sarıl|🤗 mutlu|😊 gülümse|😊 komik|😂 haha|😂 hahaha|😂 üzgün|😢 ağla|😭 ağlıyorum|😭 kızgın|😠 sinirli|😠 korku|😨 yorgun|😴 uyku|😴 hasta|🤒 havalı|😎 süper|👍 harika|🤩 mükemmel|👌 tamam|👌 dikkat|⚠️ ",
            "teşekkürler|🙏 teşekkür|🙏 sağol|🙏 lütfen|🙏 özür|🙏 pardon|🙏 merhaba|👋 selam|👋 görüşürüz|👋 günaydın|☀️ iyi geceler|🌙 tebrikler|🎉 kutlu|🎉 doğum günü|🎂 parti|🥳 pasta|🎂 hediye|🎁 bayram|🎉 ramazan|🌙 dua|🤲 arkadaş|🤝 aile|👨‍👩‍👧‍👦 ",
            "yemek|🍽️ açım|🍽️ kahvaltı|🍳 akşam yemeği|🍽️ çay|🍵 kahve|☕ su|💧 ekmek|🍞 pilav|🍚 kebap|🍢 tavuk|🍗 balık|🐟 pizza|🍕 dondurma|🍦 çikolata|🍫 meyve|🍎 elma|🍎 muz|🍌 portakal|🍊 karpuz|🍉 ",
            "ev|🏠 okul|🏫 üniversite|🎓 iş|💼 ofis|🏢 hastane|🏥 doktor|👨‍⚕️ ilaç|💊 alışveriş|🛍️ para|💰 telefon|📱 mesaj|💬 araba|🚗 otobüs|🚌 tren|🚆 uçak|✈️ tatil|🏖️ deniz|🌊 dağ|⛰️ şehir|🏙️ ",
            "güneş|☀️ sıcak|🥵 soğuk|🥶 yağmur|🌧️ kar|❄️ rüzgar|💨 yıldız|⭐ futbol|⚽ top|⚽ müzik|🎵 şarkı|🎶 film|🎬 kitap|📚 ders|📚 sınav|📝 fotoğraf|📸 ",
            "köpek|🐶 kedi|🐱 inek|🐄 kuş|🐦 aslan|🦁 ayı|🐻 maymun|🐒 tavşan|🐰 çiçek|🌸 ağaç|🌳 ateş|🔥 zafer|🏆 güçlü|💪 türkiye|🇹🇷 "
        );
    }

    static {
        addAllTo(FIL_MAP,
            "mahal|❤️ puso|❤️ halik|😘 yakap|🤗 masaya|😊 saya|😊 tawa|😂 nakakatawa|😂 malungkot|😢 iyak|😭 umiiyak|😭 galit|😠 takot|😨 pagod|😴 antok|😴 tulog|😴 sakit|🤒 maysakit|🤒 astig|😎 ayos|👌 salamat|🙏 pasensya|🙏 patawad|🙏 kumusta|👋 paalam|👋 umaga|☀️ gabi|🌙 binabati|🎉 kaarawan|🎂 regalo|🎁 pasko|🎄 dasal|🙏 kaibigan|🤝 pamilya|👨‍👩‍👧‍👦 ",
            "pagkain|🍽️ gutom|🍽️ almusal|🍳 kape|☕ tubig|💧 kanin|🍚 tinapay|🍞 manok|🍗 isda|🐟 baboy|🐖 karne|🥩 prutas|🍎 saging|🍌 mangga|🥭 ",
            "bahay|🏠 paaralan|🏫 eskwela|🏫 trabaho|💼 opisina|🏢 ospital|🏥 doktor|👨‍⚕️ gamot|💊 pera|💰 sasakyan|🚗 dyip|🚙 eroplano|✈️ dagat|🌊 bundok|⛰️ araw|☀️ ulan|🌧️ bagyo|🌀 init|🥵 lamig|🥶 bituin|⭐ bulaklak|🌸 apoy|🔥 ",
            "aso|🐶 pusa|🐱 ibon|🐦 musika|🎵 kanta|🎶 pelikula|🎬 libro|📚 aklat|📚 litrato|📸 pilipinas|🇵🇭 "
        );
    }

    static {
        addAllTo(IT_MAP,
            "amore|❤️ cuore|❤️ bacio|😘 baci|😘 abbraccio|🤗 felice|😊 sorriso|😊 ridere|😂 risata|😂 triste|😢 piangere|😭 arrabbiato|😠 paura|😨 stanco|😴 sonno|😴 dormire|😴 malato|🤒 forte|💪 ok|👌 grazie|🙏 scusa|🙏 ciao|👋 buongiorno|☀️ buonanotte|🌙 auguri|🎉 compleanno|🎂 regalo|🎁 festa|🎉 natale|🎄 pregare|🙏 amico|🤝 amici|🤝 famiglia|👨‍👩‍👧‍👦 ",
            "cibo|🍽️ fame|🍽️ colazione|🍳 caffè|☕ acqua|💧 pane|🍞 pizza|🍕 pasta|🍝 spaghetti|🍝 gelato|🍨 vino|🍷 birra|🍺 pollo|🍗 pesce|🐟 carne|🥩 frutta|🍎 mela|🍎 banana|🍌 torta|🍰 formaggio|🧀 ",
            "casa|🏠 scuola|🏫 lavoro|💼 ufficio|🏢 ospedale|🏥 medico|👨‍⚕️ medicina|💊 soldi|💰 macchina|🚗 auto|🚗 treno|🚆 aereo|✈️ mare|🌊 spiaggia|🏖️ montagna|⛰️ sole|☀️ pioggia|🌧️ neve|❄️ caldo|🥵 freddo|🥶 stella|⭐ fiore|🌸 fiori|💐 fuoco|🔥 ",
            "cane|🐶 gatto|🐱 uccello|🐦 musica|🎵 canzone|🎶 film|🎬 libro|📚 foto|📸 calcio|⚽ vittoria|🏆 italia|🇮🇹 "
        );
    }

    static {
        addAllTo(MS_MAP,
            "cinta|❤️ sayang|❤️ hati|❤️ cium|😘 peluk|🤗 gembira|😊 senyum|😊 ketawa|😂 lucu|😂 sedih|😢 menangis|😭 marah|😠 takut|😨 penat|😴 tidur|😴 sakit|🤒 kuat|💪 ok|👌 kasih|🙏 maaf|🙏 hai|👋 helo|👋 tahniah|🎉 hadiah|🎁 doa|🤲 kawan|🤝 keluarga|👨‍👩‍👧‍👦 ",
            "makan|🍽️ lapar|🍽️ sarapan|🍳 kopi|☕ teh|🍵 air|💧 roti|🍞 nasi|🍚 ayam|🍗 ikan|🐟 daging|🥩 buah|🍎 epal|🍎 pisang|🍌 kek|🍰 durian|🥭 ",
            "rumah|🏠 sekolah|🏫 kerja|💼 pejabat|🏢 hospital|🏥 doktor|👨‍⚕️ ubat|💊 duit|💰 wang|💰 kereta|🚗 keretapi|🚆 kapal|🚢 pantai|🏖️ gunung|⛰️ matahari|☀️ hujan|🌧️ panas|🥵 sejuk|🥶 bintang|⭐ bunga|🌸 api|🔥 ",
            "kucing|🐱 burung|🐦 lagu|🎶 muzik|🎵 filem|🎬 buku|📚 gambar|📸 bola|⚽ menang|🏆 malaysia|🇲🇾 raya|🌙 "
        );
    }

    static {
        addAllTo(PL_MAP,
            "miłość|❤️ kocham|❤️ serce|❤️ buziak|😘 buziaki|😘 całus|😘 przytulas|🤗 szczęśliwy|😊 szczęśliwa|😊 uśmiech|😊 śmiech|😂 śmieszne|😂 smutny|😢 smutna|😢 płacz|😭 płaczę|😭 zły|😠 zła|😠 strach|😨 zmęczony|😴 zmęczona|😴 spać|😴 śpię|😴 chory|🤒 chora|🤒 silny|💪 ok|👌 dziękuję|🙏 dzięki|🙏 przepraszam|🙏 cześć|👋 hej|👋 dobranoc|🌙 gratulacje|🎉 urodziny|🎂 prezent|🎁 impreza|🎉 święta|🎄 modlitwa|🙏 przyjaciel|🤝 przyjaciele|🤝 rodzina|👨‍👩‍👧‍👦 ",
            "jedzenie|🍽️ głodny|🍽️ głodna|🍽️ śniadanie|🍳 kawa|☕ herbata|🍵 woda|💧 chleb|🍞 pizza|🍕 makaron|🍝 lody|🍨 wino|🍷 piwo|🍺 kurczak|🍗 ryba|🐟 mięso|🥩 owoce|🍎 jabłko|🍎 banan|🍌 ciasto|🍰 tort|🎂 ser|🧀 pierogi|🥟 ",
            "dom|🏠 szkoła|🏫 praca|💼 biuro|🏢 szpital|🏥 lekarz|👨‍⚕️ lekarstwo|💊 pieniądze|💰 kasa|💰 samochód|🚗 auto|🚗 pociąg|🚆 samolot|✈️ morze|🌊 plaża|🏖️ góry|⛰️ słońce|☀️ deszcz|🌧️ śnieg|❄️ gorąco|🥵 zimno|🥶 gwiazda|⭐ kwiat|🌸 kwiaty|💐 ogień|🔥 ",
            "pies|🐶 kot|🐱 ptak|🐦 muzyka|🎵 piosenka|🎶 film|🎬 książka|📚 zdjęcie|📸 piłka|⚽ zwycięstwo|🏆 polska|🇵🇱 "
        );
    }

    static {
        addAllTo(NL_MAP,
            "liefde|❤️ hou|❤️ hart|❤️ kus|😘 kusjes|😘 knuffel|🤗 blij|😊 gelukkig|😊 glimlach|😊 lachen|😂 grappig|😂 haha|😂 verdrietig|😢 huilen|😭 boos|😠 bang|😨 moe|😴 slapen|😴 slaap|😴 ziek|🤒 sterk|💪 oké|👌 bedankt|🙏 dank|🙏 sorry|🙏 hoi|👋 hallo|👋 doei|👋 welterusten|🌙 gefeliciteerd|🎉 proficiat|🎉 verjaardag|🎂 jarig|🎂 cadeau|🎁 cadeautje|🎁 feest|🎉 kerst|🎄 kerstmis|🎄 bidden|🙏 vriend|🤝 vrienden|🤝 familie|👨‍👩‍👧‍👦 ",
            "eten|🍽️ honger|🍽️ ontbijt|🍳 koffie|☕ thee|🍵 water|💧 brood|🍞 pizza|🍕 pasta|🍝 ijs|🍨 wijn|🍷 bier|🍺 kip|🍗 vis|🐟 vlees|🥩 fruit|🍎 appel|🍎 banaan|🍌 taart|🍰 kaas|🧀 friet|🍟 frietjes|🍟 ",
            "huis|🏠 thuis|🏠 school|🏫 werk|💼 kantoor|🏢 ziekenhuis|🏥 dokter|👨‍⚕️ arts|👨‍⚕️ medicijn|💊 medicijnen|💊 geld|💰 auto|🚗 fiets|🚲 trein|🚆 vliegtuig|✈️ zee|🌊 strand|🏖️ berg|⛰️ bergen|⛰️ zon|☀️ regen|🌧️ sneeuw|❄️ warm|🥵 heet|🥵 koud|🥶 ster|⭐ bloem|🌸 bloemen|💐 tulpen|🌷 vuur|🔥 ",
            "hond|🐶 kat|🐱 poes|🐱 vogel|🐦 muziek|🎵 liedje|🎶 film|🎬 boek|📚 foto|📸 voetbal|⚽ bal|⚽ winnen|🏆 gewonnen|🏆 nederland|🇳🇱 "
        );
    }

    static {
        addAllTo(UK_MAP,
            "кохання|❤️ кохаю|❤️ люблю|❤️ серце|❤️ сумую|🥺 обіймаю|🤗 цілую|😘 поцілунок|😘 щасливий|😊 щаслива|😊 радий|😊 рада|😊 усмішка|😊 смішно|😂 хаха|😂 сумно|😢 плачу|😭 злий|😠 страшно|😨 втомився|😴 втомилася|😴 спати|😴 хворію|🤒 круто|😎 клас|👍 супер|🤩 чудово|👌 добре|👍 гаразд|👌 ",
            "дякую|🙏 будь ласка|🙏 вибач|🙏 вибачте|🙏 привіт|👋 вітаю|🎉 доброго ранку|☀️ добраніч|🌙 день народження|🎂 свято|🎉 торт|🎂 подарунок|🎁 друг|🤝 подруга|🤝 друзі|🤝 сім'я|👨‍👩‍👧 мама|👩 тато|👨 дитина|👶 весілля|💒 ",
            "їжа|🍽️ голодний|🍽️ голодна|🍽️ сніданок|🍳 обід|🍽️ вечеря|🍽️ кава|☕ чай|🍵 хліб|🍞 вода|💧 молоко|🥛 борщ|🍲 вареники|🥟 курка|🍗 м'ясо|🥩 риба|🐟 піца|🍕 морозиво|🍦 шоколад|🍫 фрукти|🍎 яблуко|🍎 банан|🍌 пиво|🍺 вино|🍷 ",
            "дім|🏠 вдома|🏠 школа|🏫 робота|💼 лікарня|🏥 лікар|👨‍⚕️ гроші|💰 машина|🚗 поїзд|🚆 літак|✈️ море|🌊 сонце|☀️ дощ|🌧️ сніг|❄️ спекотно|🥵 холодно|🥶 зірка|⭐ квіти|💐 вогонь|🔥 собака|🐶 кіт|🐱 музика|🎵 пісня|🎶 фільм|🎬 книга|📚 футбол|⚽ перемога|🏆 україна|🇺🇦 "
        );
    }

    static {
        addAllTo(RO_MAP,
            "dragoste|❤️ iubesc|❤️ inimă|❤️ dor|🥺 îmbrățișare|🤗 pupici|😘 pup|😘 sărut|😘 fericit|😊 fericită|😊 bucuros|😊 zâmbet|😊 haha|😂 amuzant|😂 trist|😢 plâng|😭 supărat|😠 nervos|😠 frică|😨 obosit|😴 obosită|😴 somn|😴 bolnav|🤒 tare|😎 super|🤩 perfect|👌 bine|👍 ok|👌 ",
            "mulțumesc|🙏 mersi|🙏 scuze|🙏 salut|👋 bună|👋 felicitări|🎉 dimineața|☀️ noapte|🌙 aniversare|🎂 tort|🎂 cadou|🎁 petrecere|🎉 prieten|🤝 prietena|🤝 familie|👨‍👩‍👧 mama|👩 tata|👨 copil|👶 nuntă|💒 ",
            "mâncare|🍽️ foame|🍽️ cafea|☕ ceai|🍵 pâine|🍞 apă|💧 lapte|🥛 pizza|🍕 înghețată|🍦 ciocolată|🍫 măr|🍎 banană|🍌 bere|🍺 vin|🍷 ",
            "casa|🏠 acasă|🏠 școală|🏫 muncă|💼 spital|🏥 doctor|👨‍⚕️ bani|💰 mașină|🚗 tren|🚆 avion|✈️ mare|🌊 soare|☀️ ploaie|🌧️ zăpadă|❄️ cald|🥵 frig|🥶 stea|⭐ flori|💐 foc|🔥 câine|🐶 pisică|🐱 muzică|🎵 film|🎬 carte|📚 fotbal|⚽ victorie|🏆 românia|🇷🇴 crăciun|🎄 "
        );
    }

    static {
        addAllTo(CS_MAP,
            "láska|❤️ miluju|❤️ miluji|❤️ srdce|❤️ stýská|🥺 objetí|🤗 pusa|😘 polibek|😘 šťastný|😊 šťastná|😊 radost|😊 úsměv|😊 haha|😂 vtipné|😂 smutný|😢 smutná|😢 brečím|😭 naštvaný|😠 strach|😨 unavený|😴 unavená|😴 spát|😴 nemocný|🤒 super|🤩 paráda|🤩 perfektní|👌 dobře|👍 ",
            "děkuji|🙏 děkuju|🙏 díky|🙏 promiň|🙏 ahoj|👋 čau|👋 gratuluji|🎉 ráno|☀️ noc|🌙 narozeniny|🎂 dort|🎂 dárek|🎁 oslava|🎉 kamarád|🤝 kamarádka|🤝 rodina|👨‍👩‍👧 máma|👩 táta|👨 dítě|👶 svatba|💒 ",
            "jídlo|🍽️ hlad|🍽️ káva|☕ kafe|☕ čaj|🍵 chleba|🍞 voda|💧 mléko|🥛 pizza|🍕 zmrzlina|🍦 čokoláda|🍫 jablko|🍎 banán|🍌 pivo|🍺 víno|🍷 ",
            "doma|🏠 domů|🏠 škola|🏫 práce|💼 nemocnice|🏥 doktor|👨‍⚕️ peníze|💰 auto|🚗 vlak|🚆 letadlo|✈️ moře|🌊 slunce|☀️ déšť|🌧️ sníh|❄️ horko|🥵 zima|🥶 hvězda|⭐ květiny|💐 oheň|🔥 pes|🐶 kočka|🐱 hudba|🎵 film|🎬 kniha|📚 fotbal|⚽ hokej|🏒 vítězství|🏆 česko|🇨🇿 vánoce|🎄 "
        );
    }

    static {
        addAllTo(CA_MAP,
            "amor|❤️ estimo|❤️ cor|❤️ enyoro|🥺 abraçada|🤗 abraçades|🤗 petó|😘 petons|😘 feliç|😊 content|😊 contenta|😊 alegria|😊 somriure|😊 haha|😂 trist|😢 trista|😢 plorar|😭 ploro|😭 enfadat|😠 enfadada|😠 cansat|😴 cansada|😴 dormir|😴 malalt|🤒 malalta|🤒 genial|🤩 perfecte|👌 bé|👍 ",
            "gràcies|🙏 mercès|🙏 perdó|🙏 hola|👋 adéu|👋 felicitats|🎉 enhorabona|🎉 bon dia|☀️ bona nit|🌙 aniversari|🎂 pastís|🎂 regal|🎁 festa|🎉 amic|🤝 amiga|🤝 amics|🤝 família|👨‍👩‍👧 mare|👩 pare|👨 nen|👶 nena|👶 casament|💒 ",
            "menjar|🍽️ gana|🍽️ esmorzar|🍳 dinar|🍽️ sopar|🍽️ cafè|☕ aigua|💧 pa|🍞 llet|🥛 pizza|🍕 gelat|🍦 xocolata|🍫 poma|🍎 plàtan|🍌 cervesa|🍺 vi|🍷 paella|🥘 ",
            "casa|🏠 escola|🏫 feina|💼 hospital|🏥 metge|👨‍⚕️ diners|💰 cotxe|🚗 tren|🚆 avió|✈️ mar|🌊 platja|🏖️ muntanya|⛰️ sol|☀️ pluja|🌧️ neu|❄️ calor|🥵 fred|🥶 estrella|⭐ flors|💐 foc|🔥 gos|🐶 gat|🐱 música|🎵 cançó|🎶 pel·lícula|🎬 llibre|📚 foto|📸 futbol|⚽ victòria|🏆 nadal|🎄 "
        );
    }

    static {
        addAllTo(HU_MAP,
            "szerelem|❤️ szeretlek|❤️ szeretet|❤️ szív|❤️ hiányzol|🥺 ölelés|🤗 ölellek|🤗 puszi|😘 csók|😘 boldog|😊 öröm|😊 mosoly|😊 haha|😂 vicces|😂 szomorú|😢 sírok|😭 dühös|😠 mérges|😠 félek|😨 fáradt|😴 alvás|😴 álmos|😴 beteg|🤒 szuper|🤩 csodás|🤩 tökéletes|👌 jó|👍 rendben|👍 ",
            "köszönöm|🙏 köszi|🙏 bocsánat|🙏 kérlek|🙏 szia|👋 sziasztok|👋 helló|👋 viszlát|👋 gratulálok|🎉 reggel|☀️ éjszaka|🌙 születésnap|🎂 szülinap|🎂 torta|🎂 ajándék|🎁 buli|🎉 barát|🤝 barátok|🤝 család|👨‍👩‍👧 anya|👩 anyu|👩 apa|👨 apu|👨 baba|👶 esküvő|💒 ",
            "étel|🍽️ éhes|🍽️ reggeli|🍳 ebéd|🍽️ vacsora|🍽️ kávé|☕ tea|🍵 víz|💧 kenyér|🍞 tej|🥛 pizza|🍕 fagyi|🍦 fagylalt|🍦 csoki|🍫 csokoládé|🍫 alma|🍎 banán|🍌 sör|🍺 bor|🍷 gulyás|🍲 leves|🍲 ",
            "otthon|🏠 ház|🏠 iskola|🏫 munka|💼 kórház|🏥 orvos|👨‍⚕️ pénz|💰 autó|🚗 vonat|🚆 repülő|✈️ tenger|🌊 strand|🏖️ hegy|⛰️ napsütés|☀️ eső|🌧️ hó|❄️ meleg|🥵 hideg|🥶 csillag|⭐ virág|💐 virágok|💐 tűz|🔥 kutya|🐶 macska|🐱 cica|🐱 hal|🐟 zene|🎵 film|🎬 könyv|📚 fotó|📸 foci|⚽ győzelem|🏆 karácsony|🎄 magyarország|🇭🇺 "
        );
    }

    static {
        addAllTo(SV_MAP,
            "kärlek|❤️ älskar|❤️ hjärta|❤️ saknar|🥺 kram|🤗 kramar|🤗 puss|😘 pussar|😘 glad|😊 lycklig|😊 glädje|😊 leende|😊 haha|😂 ledsen|😢 gråta|😭 gråter|😭 arg|😠 trött|😴 sova|😴 sjuk|🤒 grym|🤩 perfekt|👌 bra|👍 ",
            "tack|🙏 förlåt|🙏 hej|👋 hejdå|👋 grattis|🎉 godmorgon|☀️ godnatt|🌙 födelsedag|🎂 tårta|🎂 present|🎁 fest|🎉 vän|🤝 vänner|🤝 kompis|🤝 familj|👨‍👩‍👧 mamma|👩 pappa|👨 bebis|👶 bröllop|💒 ",
            "mat|🍽️ hungrig|🍽️ frukost|🍳 lunch|🍽️ middag|🍽️ kaffe|☕ fika|☕ vatten|💧 bröd|🍞 mjölk|🥛 pizza|🍕 glass|🍦 choklad|🍫 äpple|🍎 banan|🍌 öl|🍺 vin|🍷 kanelbulle|🥐 ",
            "hem|🏠 skola|🏫 jobb|💼 sjukhus|🏥 läkare|👨‍⚕️ pengar|💰 bil|🚗 tåg|🚆 flyg|✈️ hav|🌊 strand|🏖️ berg|⛰️ sol|☀️ regn|🌧️ snö|❄️ varmt|🥵 kallt|🥶 stjärna|⭐ blommor|💐 eld|🔥 hund|🐶 katt|🐱 musik|🎵 låt|🎶 film|🎬 bok|📚 foto|📸 fotboll|⚽ vinst|🏆 jul|🎄 midsommar|🌸 "
        );
    }

    static {
        addAllTo(SW_MAP,
            "upendo|❤️ nakupenda|❤️ ninakupenda|❤️ mpenzi|❤️ moyo|❤️ busu|😘 furaha|😊 tabasamu|😊 kicheko|😂 haha|😂 huzuni|😢 kulia|😭 hasira|😠 uchovu|😴 usingizi|😴 mgonjwa|🤒 safi|👌 vizuri|👍 nzuri|👍 ",
            "asante|🙏 ahsante|🙏 samahani|🙏 hujambo|👋 habari|👋 kwaheri|👋 hongera|🎉 sherehe|🎉 zawadi|🎁 keki|🎂 rafiki|🤝 marafiki|🤝 familia|👨‍👩‍👧 mama|👩 baba|👨 mtoto|👶 harusi|💒 ",
            "chakula|🍽️ njaa|🍽️ kifungua|🍳 chai|☕ kahawa|☕ maji|💧 mkate|🍞 maziwa|🥛 wali|🍚 ugali|🍽️ nyama|🍖 samaki|🐟 ndizi|🍌 embe|🥭 nanasi|🍍 chungwa|🍊 ",
            "nyumbani|🏠 shule|🏫 kazi|💼 hospitali|🏥 daktari|👨‍⚕️ pesa|💰 fedha|💰 gari|🚗 basi|🚌 treni|🚆 ndege|✈️ bahari|🌊 ufukwe|🏖️ mlima|⛰️ jua|☀️ mvua|🌧️ joto|🥵 baridi|🥶 nyota|⭐ maua|💐 moto|🔥 mbwa|🐶 paka|🐱 simba|🦁 tembo|🐘 twiga|🦒 muziki|🎵 wimbo|🎶 filamu|🎬 kitabu|📚 picha|📸 mpira|⚽ ushindi|🏆 krismasi|🎄 safari|🧳 "
        );
    }

    static {
        addAllTo(HINGLISH_MAP,
            "pyaar|❤️ pyar|❤️ ishq|❤️ dil|❤️ jaan|🥰 khush|😊 khushi|😊 hansi|😂 haha|😂 dukhi|😢 rona|😭 gussa|😠 thak|😴 neend|😴 bimaar|🤒 mast|😎 sundar|😍 khoobsurat|😍 accha|👍 acha|👍 theek|👌 thik|👌 sahi|👌 darr|😨 sharm|😳 ",
            "shukriya|🙏 dhanyavaad|🙏 namaste|🙏 namaskar|🙏 maaf|🙏 alvida|👋 mubarak|🎉 badhai|🎉 janamdin|🎂 dost|🤝 parivar|👨‍👩‍👧 maa|👩 pitaji|👨 bacha|👶 baccha|👶 bhai|👬 shaadi|💒 shadi|💒 ",
            "khana|🍽️ bhookh|🍽️ roti|🫓 chawal|🍚 biryani|🍛 daal|🍲 samosa|🥟 chai|☕ paani|💧 pani|💧 doodh|🥛 aam|🥭 kela|🍌 seb|🍎 mithai|🍬 mirchi|🌶️ ",
            "ghar|🏠 kaam|💼 paisa|💰 paise|💰 gaadi|🚗 jahaj|✈️ samundar|🌊 pahad|⛰️ suraj|☀️ chaand|🌙 barish|🌧️ baarish|🌧️ garmi|🥵 thand|🥶 aag|🔥 phool|💐 gulab|🌹 kutta|🐶 billi|🐱 sher|🦁 hathi|🐘 gaay|🐄 bandar|🐒 kitaab|📚 gaana|🎵 diwali|🪔 holi|🎨 desh|🇮🇳 bharat|🇮🇳 "
        );
        addAllTo(VI_MAP,
            "yêu|❤️ tim|❤️ thương|🥰 nhớ|🥺 hôn|😘 vui|😊 cười|😂 haha|😂 hihi|😄 buồn|😢 khóc|😭 giận|😠 tức|😠 mệt|😴 ngủ|😴 ốm|🤒 tuyệt|👌 đẹp|😍 tốt|👍 đồng ý|👍 giỏi|👏 sợ|😨 ",
            "cảm ơn|🙏 xin lỗi|🙏 chào|👋 tạm biệt|👋 chúc mừng|🎉 tiệc|🎉 sinh nhật|🎂 bánh|🍰 quà|🎁 bạn|🤝 gia đình|👨‍👩‍👧 mẹ|👩 bố|👨 bé|👶 cưới|💒 ",
            "phở|🍜 mì|🍜 bún|🍜 cơm|🍚 đói|🍽️ trứng|🍳 cà phê|☕ trà|🍵 nước|💧 sữa|🥛 cá|🐟 tôm|🦐 gà|🍗 thịt|🥩 kem|🍦 kẹo|🍬 táo|🍎 chuối|🍌 xoài|🥭 dứa|🍍 dừa|🥥 bia|🍺 rượu|🍷 ",
            "nhà|🏠 trường|🏫 việc|💼 bệnh viện|🏥 bác sĩ|👨‍⚕️ tiền|💰 xe|🚗 tàu|🚆 biển|🌊 núi|⛰️ mưa|🌧️ nắng|☀️ tuyết|❄️ nóng|🥵 lạnh|🥶 sao|⭐ trăng|🌙 hoa|💐 sen|🪷 lửa|🔥 chó|🐶 mèo|🐱 trâu|🐃 heo|🐷 nhạc|🎵 phim|🎬 sách|📚 ảnh|📸 tết|🧧 pháo hoa|🎆 "
        );
        addAllTo(EL_MAP,
            "αγάπη|❤️ αγαπώ|❤️ καρδιά|❤️ μου λείπεις|🥺 φιλιά|😘 φιλάκια|😘 φιλί|😘 χαρά|😊 χαρούμενος|😊 χαρούμενη|😊 χαμόγελο|😊 χαχα|😂 αστείο|😂 λύπη|😢 κλαίω|😭 θυμός|😠 κουρασμένος|😴 κουρασμένη|😴 ύπνος|😴 άρρωστος|🤒 τέλεια|👌 ωραία|👍 εντάξει|👌 τέλειο|🤩 ",
            "ευχαριστώ|🙏 παρακαλώ|🙏 συγγνώμη|🙏 γεια|👋 καλημέρα|☀️ καληνύχτα|🌙 συγχαρητήρια|🎉 γιορτή|🎉 γενέθλια|🎂 τούρτα|🎂 δώρο|🎁 φίλος|🤝 φίλη|🤝 φίλοι|🤝 οικογένεια|👨‍👩‍👧 μαμά|👩 μπαμπάς|👨 μωρό|👶 γάμος|💒 ",
            "φαγητό|🍽️ πεινάω|🍽️ πρωινό|🍳 καφές|☕ τσάι|🍵 νερό|💧 ψωμί|🍞 γάλα|🥛 πίτσα|🍕 σουβλάκι|🥙 ψάρι|🐟 κρέας|🥩 κοτόπουλο|🍗 παγωτό|🍦 σοκολάτα|🍫 μήλο|🍎 μπύρα|🍺 κρασί|🍷 ",
            "σπίτι|🏠 σχολείο|🏫 δουλειά|💼 νοσοκομείο|🏥 γιατρός|👨‍⚕️ λεφτά|💰 αυτοκίνητο|🚗 λεωφορείο|🚌 αεροπλάνο|✈️ θάλασσα|🌊 παραλία|🏖️ ήλιος|☀️ βροχή|🌧️ χιόνι|❄️ ζέστη|🥵 κρύο|🥶 αστέρι|⭐ λουλούδια|💐 φωτιά|🔥 σκύλος|🐶 γάτα|🐱 μουσική|🎵 τραγούδι|🎶 ταινία|🎬 βιβλίο|📚 ποδόσφαιρο|⚽ νίκη|🏆 χριστούγεννα|🎄 ελλάδα|🇬🇷 "
        );
    }

    private static void addAllTo(Map<String, String> target, String... chunks) {
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("([^|]+?)\\|(\\S+)(?:\\s+|$)");
        for (String chunk : chunks) {
            java.util.regex.Matcher m = p.matcher(chunk);
            while (m.find()) {
                String k = fold(m.group(1));
                if (!k.isEmpty() && !target.containsKey(k)) target.put(k, m.group(2));
            }
        }
    }

    private static void put(String word, String emoji) {
        MAP.put(fold(word), emoji);
    }

    static String suggestFor(String word) {
        return suggestFor(word, null);
    }

    static String suggestFor(String word, String langCode) {
        if (word == null || word.isEmpty()) return null;
        String k = fold(word);
        if (KeyboardPreferences.LANG_ES.equals(langCode)) {
            String e = ES_MAP.get(k);
            if (e != null) return e;
        }
        if (KeyboardPreferences.LANG_FR.equals(langCode)) {
            String e = FR_MAP.get(k);
            if (e != null) return e;
        }
        if (KeyboardPreferences.LANG_PT.equals(langCode) || KeyboardPreferences.LANG_PT_BR.equals(langCode)) {
            // Portuguese words only: many look like English words with another meaning ("pain", "mar").
            return PT_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_RU.equals(langCode)) {
            // Russian words only: the other lists never match Cyrillic anyway.
            return RU_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_DE.equals(langCode)) {
            // German words only: many look like English words with another meaning ("gift", "rat").
            return DE_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_MS.equals(langCode)) {
            // Malay words only: some look like English words with another meaning ("air", "bunga").
            return MS_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_PL.equals(langCode)) {
            // Polish words only: some look like English words with another meaning ("list", "pies").
            return PL_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_RO.equals(langCode)) {
            // Romanian words only.
            return RO_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_CS.equals(langCode)) {
            // Czech words only: some look like words of other languages ("pes", "auto").
            return CS_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_CA.equals(langCode)) {
            // Catalan words only: some look like Spanish words with another meaning ("vi", "pa").
            return CA_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_SV.equals(langCode)) {
            // Swedish words only: some look like words of other languages ("bil", "kram").
            return SV_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_HU.equals(langCode)) {
            // Hungarian words only: some look like words of other languages ("hal", "nap").
            return HU_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_SW.equals(langCode)) {
            // Swahili words only: some look like English words with another meaning ("mama", "pole").
            return SW_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_HI_LATN.equals(langCode)) {
            // Hinglish words only: some look like English words with another meaning ("the", "do").
            return HINGLISH_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_EL.equals(langCode)) {
            // Greek words only.
            return EL_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_UK.equals(langCode)) {
            // Ukrainian words only, never the Russian list.
            return UK_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_NL.equals(langCode)) {
            // Dutch words only: some look like English words with another meaning ("kat", "hond").
            return NL_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_IT.equals(langCode)) {
            // Italian words only: some look like English words with another meaning ("come", "pane").
            return IT_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_FIL.equals(langCode)) {
            // Filipino words only: English emoji words never show here, and the other way round.
            return FIL_MAP.get(fold(word));
        }
        if (KeyboardPreferences.LANG_TR.equals(langCode)) {
            // Turkish words only: many look like English words with another meaning ("su", "at").
            return TR_MAP.get(fold(TurkishCase.lowerIs(word)));
        }
        if (KeyboardPreferences.LANG_FA.equals(langCode)) {
            // Persian words only: the Arabic and Urdu lists spell words differently and would match by accident.
            return FA_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_ID.equals(langCode)) {
            // Indonesian words only: many look like English words with another meaning ("air").
            return ID_MAP.get(k);
        }
        if (KeyboardPreferences.LANG_UR.equals(langCode)) {
            // Urdu has its own words; the Arabic list would only match by accident.
            String e = UR_MAP.get(k);
            return e != null ? e : MAP.get(k) != null && isLatin(k) ? MAP.get(k) : null;
        }
        if (KeyboardPreferences.LANG_EN_IN.equals(langCode)) {
            String e = EN_IN_MAP.get(k);
            if (e != null) return e;
        }
        return MAP.get(k);
    }

    private static boolean isLatin(String s) {
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) >= 0x0600 && s.charAt(i) <= 0x06FF) return false;
        return true;
    }

    static String fold(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = Character.toLowerCase(s.charAt(i));
            if (c == 'أ' || c == 'إ' || c == 'آ') c = 'ا';
            else if (c == 'ى') c = 'ي';
            else if (c == 'ة') c = 'ه';
            else if (c >= 0x064B && c <= 0x0652) continue;
            else if (c == 'á') c = 'a';
            else if (c == 'é') c = 'e';
            else if (c == 'í') c = 'i';
            else if (c == 'ó') c = 'o';
            else if (c == 'ú' || c == 'ü') c = 'u';
            else if (c == 'ñ') c = 'n';
            else if (c == 'è' || c == 'ê' || c == 'ë') c = 'e';
            else if (c == 'à' || c == 'â' || c == 'ã') c = 'a';
            else if (c == 'î' || c == 'ï' || c == 'ì') c = 'i';
            else if (c == 'ô' || c == 'õ' || c == 'ò') c = 'o';
            else if (c == 'ù' || c == 'û') c = 'u';
            else if (c == 'ç') c = 'c';
            // Polish letters (no other language's emoji words use them).
            else if (c == 'ą') c = 'a';
            else if (c == 'ć') c = 'c';
            else if (c == 'ę') c = 'e';
            else if (c == 'ł') c = 'l';
            else if (c == 'ń') c = 'n';
            else if (c == 'ś') c = 's';
            else if (c == 'ź' || c == 'ż') c = 'z';
            // Turkish.
            else if (c == 'ı') c = 'i';
            else if (c == 'ğ') c = 'g';
            else if (c == 'ş') c = 's';
            else if (c == 'ö') c = 'o';
            // Czech.
            else if (c == 'č') c = 'c';
            else if (c == 'ď') c = 'd';
            else if (c == 'ě') c = 'e';
            else if (c == 'ň') c = 'n';
            else if (c == 'ř') c = 'r';
            else if (c == 'š') c = 's';
            else if (c == 'ť') c = 't';
            else if (c == 'ů') c = 'u';
            else if (c == 'ž') c = 'z';
            // Romanian.
            else if (c == 'ă') c = 'a';
            else if (c == 'ș') c = 's';
            else if (c == 'ț') c = 't';
            // Swedish.
            else if (c == 'å' || c == 'ä') c = 'a';
            // Vietnamese.
            else if (c == 'đ') c = 'd';
            // Farsi / Urdu.
            else if (c == 'ی') c = 'ي';
            else if (c == 'ک') c = 'ك';
            else if (c == 'œ') c = 'o';
            else if (c == 'ё') c = 'е';
            // Greek: the tonos and dialytika, and a final ς (no other language's words use them).
            else if (c == 'ά') c = 'α';
            else if (c == 'έ') c = 'ε';
            else if (c == 'ή') c = 'η';
            else if (c == 'ί' || c == 'ϊ' || c == 'ΐ') c = 'ι';
            else if (c == 'ό') c = 'ο';
            else if (c == 'ύ' || c == 'ϋ' || c == 'ΰ') c = 'υ';
            else if (c == 'ώ') c = 'ω';
            else if (c == 'ς') c = 'σ';
            else if (c == '’') c = '\'';
            else if (c == 0x093C || c == 0x200C || c == 0x200D) continue;
            else if (c == 0x0901) c = (char) 0x0902;
            sb.append(c);
        }
        return sb.toString().trim();
    }
}
