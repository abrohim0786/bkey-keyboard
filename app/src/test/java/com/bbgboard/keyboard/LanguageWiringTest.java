package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.Test;

/**
 * Every language in ALL_LANGUAGES has to be wired into all the places a language needs. A new
 * language that misses one of them fails here, before it reaches anyone's phone.
 */
public class LanguageWiringTest {

    private static final String SRC = "src/main/java/com/bbgboard/keyboard/";
    private static final String ASSETS = "src/main/assets/";
    // Languages from before the slip lists (keytypos_xx.txt) were added.
    private static final Set<String> NO_KEY_SLIPS = new HashSet<>(Arrays.asList("ar", "en", "es", "hi", "fr", "ur", "bn"));
    // Older languages wired their own way (English is the base layout; Spanish shares the Latin
    // defaults), and the two languages whose names come from the app's own Arabic/English text.
    private static final Set<String> OWN_WIRING = new HashSet<>(Arrays.asList("en", "es"));
    private static final Set<String> NAME_NOT_TRANSLATED = new HashSet<>(Arrays.asList("en", "ar"));

    private static String read(String path) throws Exception {
        return new String(Files.readAllBytes(new File(path).toPath()), StandardCharsets.UTF_8);
    }

    private static String constantFor(String code) throws Exception {
        Matcher m = Pattern.compile("public static final String (LANG_\\w+) = \"" + Pattern.quote(code) + "\";")
                .matcher(read(SRC + "KeyboardPreferences.java"));
        assertTrue("no LANG_ constant for " + code, m.find());
        return m.group(1);
    }

    private static int count(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        int n = 0;
        while (m.find()) n++;
        return n;
    }

    @Test
    public void everyLanguageIsWiredEverywhere() throws Exception {
        String view = read(SRC + "BlackBerryKeyboardView.java");
        String ime = read(SRC + "BlackBerryImeService.java");
        String main = read(SRC + "MainActivity.java");
        String engine = read(SRC + "PredictionEngine.java");
        String settingsText = read(SRC + "SettingsText.java");
        List<String> problems = new ArrayList<>();
        for (String code : KeyboardPreferences.ALL_LANGUAGES) {
            String c = constantFor(code);
            String ref = "\\b" + c + "\\b";
            if (!new File(ASSETS + "dict_" + code + ".txt").exists()) problems.add(code + ": no dict_" + code + ".txt");
            if (!new File(ASSETS + "emoji_kw/" + code + ".txt").exists()) problems.add(code + ": no emoji_kw/" + code + ".txt");
            if (!NO_KEY_SLIPS.contains(code) && !new File(ASSETS + "keytypos_" + code + ".txt").exists()) {
                problems.add(code + ": no keytypos_" + code + ".txt");
            }
            if (count(view, ref) < 1 && !OWN_WIRING.contains(code)) problems.add(code + ": keyboard view (name)");
            if (count(ime, ref) < 3) problems.add(code + ": IME service (emoji titles, panel text, voice)");
            if (count(engine, ref) < 3 && !"en".equals(code)) problems.add(code + ": prediction engine");
            if (count(main, ref) < 4 && !OWN_WIRING.contains(code)) problems.add(code + ": settings (name, country, layout, chart)");

            // The language's English name shows in the settings, in all five translated languages.
            Matcher n = Pattern.compile(c + "\\.equals\\(code\\)\\) return tr\\(\"[^\"]*\", \"([^\"]+)\"\\)").matcher(main);
            if (!n.find()) {
                if (!"en".equals(code)) problems.add(code + ": no name in MainActivity");
            } else if (!NAME_NOT_TRANSLATED.contains(code)) {
                int names = count(settingsText, "\"" + Pattern.quote(n.group(1)) + "\", \"");
                if (names < 5) problems.add(code + ": \"" + n.group(1) + "\" in " + names + " of 5 SettingsText languages");
            }
        }
        assertTrue(String.join("\n", problems), problems.isEmpty());
    }

    @Test
    public void statsChartListsLineUp() throws Exception {
        String main = read(SRC + "MainActivity.java");
        int at = main.indexOf("java.util.List<String> codeList");
        assertTrue(at >= 0);
        String chart = main.substring(at, main.indexOf("java.util.List<Integer> colorList", at) + 2000);
        int codes = count(chart.substring(0, chart.indexOf("nameList")), "KeyboardPreferences\\.LANG_\\w+");
        String names = chart.substring(chart.indexOf("nameList"), chart.indexOf("colorList"));
        int arNames = count(names.substring(0, names.indexOf("new String[]", names.indexOf("new String[]") + 1)), "\"[^\"]+\"");
        int colorsAt = chart.indexOf("colorList");
        int colors = count(chart.substring(colorsAt, chart.indexOf(")));", colorsAt)), "Color\\.parseColor");
        int all = KeyboardPreferences.ALL_LANGUAGES.length;
        assertEquals("chart codes", all, codes);
        assertEquals("chart names", all, arNames);
        assertEquals("chart colours", all, colors);
    }

    @Test
    public void readmeCountsMatch() throws Exception {
        int others = KeyboardPreferences.ALL_LANGUAGES.length - 1;
        for (String f : new String[]{"README.md", "README.ar.md", "README.es.md", "README.fr.md", "README.hi.md"}) {
            String text = read("../" + f);
            assertTrue(f + " badge", text.contains("English%20%2B" + others));
        }
    }
}
