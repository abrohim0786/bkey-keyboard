package com.bbgboard.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Certain Russian misspellings (never right on their own), each with its standard spelling.
 * Every pair was checked three ways: the misspelling is not a word in any of the keyboard's
 * dictionaries and is rejected by the LibreOffice Hunspell dictionary, and the correction is in
 * the Russian list and accepted by Hunspell. Colloquial forms people write on purpose
 * ("щас", "ваще") are left out.
 */
final class RussianTypos {
    private RussianTypos() {}

    private static final Map<String, String> MAP = new HashMap<>();
    static {
        String[] p = {
            "здраствуйте", "здравствуйте", "здраствуй", "здравствуй",
            "извени", "извини", "извените", "извините",
            "севодня", "сегодня", "сдесь", "здесь",
            "зделать", "сделать", "зделал", "сделал", "зделала", "сделала",
            "расчитать", "рассчитать", "расчитывать", "рассчитывать",
            "попробывать", "попробовать",
            "пожалуста", "пожалуйста", "пожалуйсто", "пожалуйста", "пожайлуста", "пожалуйста",
            "вобщем", "в общем", "вообщем", "в общем", "впринципе", "в принципе",
            "незнаю", "не знаю", "немогу", "не могу", "нехочу", "не хочу",
            "чуствовать", "чувствовать", "чуство", "чувство", "чуствую", "чувствую",
            "учавствовать", "участвовать", "симпотичный", "симпатичный",
            "эксперемент", "эксперимент", "обезательно", "обязательно", "обязатльно", "обязательно",
            "интиресно", "интересно", "агенство", "агентство",
            "будующий", "будущий", "будующем", "будущем", "черезчур", "чересчур",
            "вкраце", "вкратце", "лесница", "лестница", "грусный", "грустный",
            "тоесть", "то есть", "координально", "кардинально",
            "прецендент", "прецедент", "инциндент", "инцидент", "компромис", "компромисс",
            "мущина", "мужчина", "пологаю", "полагаю", "росскажу", "расскажу",
            "придъявить", "предъявить", "приемущество", "преимущество", "приимущество", "преимущество",
            "привелегия", "привилегия", "воопще", "вообще", "жолтый", "жёлтый",
            "еслиб", "если бы", "какбудто", "как будто", "както", "как-то"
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
