package com.bbgboard.keyboard;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Telex, the usual way to type Vietnamese on a plain QWERTY keyboard: aa ee oo → â ê ô, aw ow uw →
 * ă ơ ư, dd → đ, and s f r x j → the five tones (z takes the tone off). The same key again undoes
 * it ("as" → á, "ass" → as). Each key is worked out from the word before the cursor alone, and only
 * when the result can be a Vietnamese syllable, so English words are typed as they are.
 */
final class VietnameseTelex {
    private VietnameseTelex() {}

    // One row per vowel: no tone, then sắc, huyền, hỏi, ngã, nặng (keys s f r x j).
    private static final String[] VOWELS = {
            "aáàảãạ", "ăắằẳẵặ", "âấầẩẫậ", "eéèẻẽẹ", "êếềểễệ", "iíìỉĩị",
            "oóòỏõọ", "ôốồổỗộ", "ơớờởỡợ", "uúùủũụ", "ưứừửữự", "yýỳỷỹỵ"
    };
    private static final String BARE = "aaaeeiooouuy";
    private static final String TONE_KEYS = "sfrxj";

    private static final String[] INITIALS = {"ngh", "ng", "nh", "gh", "gi", "kh", "ph", "qu", "th", "tr", "ch",
            "b", "c", "d", "đ", "g", "h", "k", "l", "m", "n", "p", "r", "s", "t", "v", "x", ""};
    private static final String[] FINALS = {"ng", "nh", "ch", "c", "m", "n", "p", "t", ""};
    // Vowel groups, with those still waiting for their mark ("uo" on the way to "uô" or "ươ").
    private static final Set<String> NUCLEI = new HashSet<>(Arrays.asList(("a ă â e ê i o ô ơ u ư y ai ao au ay âu ây eo eu êu"
            + " ia ie iê iu ieu iêu ye yê yeu yêu oa oă oe oi oo ôi ơi oai oay oao oeo ua uâ ue uê ui uo uô uơ uy"
            + " ưo ưoi ưou uoi uôi uya uye uyê uyu uay uây ưa ưi ươ ưu uou ươi ươu").split(" ")));

    private static final Set<String> UNFINISHED = new HashSet<>(Arrays.asList("ye", "ie", "uo", "ue", "uye", "eu"));

    /** The word without its tone, letter by letter; the tone's row and place beside it. */
    private static final class Syllable {
        final char[] letters;
        final boolean[] upper;
        int tone;        // 0 none, else 1-5
        int toneAt = -1;

        Syllable(String word) {
            letters = new char[word.length()];
            upper = new boolean[word.length()];
            for (int i = 0; i < letters.length; i++) {
                char c = word.charAt(i);
                char l = Character.toLowerCase(c);
                upper[i] = l != c;
                int t = toneOf(l);
                if (t > 0) { tone = t; toneAt = i; }
                letters[i] = toneless(l);
            }
        }

        Syllable(char[] letters, boolean[] upper, int tone, int toneAt) {
            this.letters = letters;
            this.upper = upper;
            this.tone = tone;
            this.toneAt = toneAt;
        }

        Syllable plus(char lower, boolean up) {
            int n = letters.length;
            char[] l = Arrays.copyOf(letters, n + 1);
            boolean[] u = Arrays.copyOf(upper, n + 1);
            l[n] = lower;
            u[n] = up;
            return new Syllable(l, u, tone, toneAt);
        }

        Syllable copy() {
            return new Syllable(letters.clone(), upper.clone(), tone, toneAt);
        }

        /** Where the vowels start and end, and where the final consonants do; null if this is no syllable. */
        int[] vowels() {
            String s = new String(letters);
            for (String ini : INITIALS) {
                if (!s.startsWith(ini)) continue;
                int from = ini.length();
                // "gì": the i is the vowel when no other follows; "giá" has it in the consonant.
                if ("gi".equals(ini) && (s.length() == 2 || rowOf(s.charAt(2)) < 0)) from = 1;
                for (String fin : FINALS) {
                    if (!s.endsWith(fin)) continue;
                    int to = s.length() - fin.length();
                    if (to > from && NUCLEI.contains(s.substring(from, to))) return new int[]{from, to};
                    if (!fin.isEmpty()) return null;
                }
                return null;
            }
            return null;
        }

        /** The word as written, its tone on the letter that carries it (hòa, hoàn, tiếng, người). */
        String text() {
            int at = toneAt;
            int[] v = tone > 0 ? vowels() : null;
            if (v != null) {
                at = -1;
                for (int i = v[0]; i < v[1]; i++) if ("ăâêôơư".indexOf(letters[i]) >= 0) at = i;
                int n = v[1] - v[0];
                if (at < 0) at = n == 1 ? v[0] : v[1] < letters.length ? v[1] - 1 : n >= 3 ? v[0] + 1 : v[0];
            }
            StringBuilder sb = new StringBuilder(letters.length);
            for (int i = 0; i < letters.length; i++) {
                char c = letters[i];
                int row = rowOf(c);
                if (tone > 0 && i == at && row >= 0) c = VOWELS[row].charAt(tone);
                sb.append(upper[i] ? Character.toUpperCase(c) : c);
            }
            return sb.toString();
        }
    }

    /** The word after a key is typed at its end. Without a Telex meaning, simply the word and the key. */
    static String type(String word, char key) {
        String plain = word + key;
        char k = Character.toLowerCase(key);
        boolean up = k != key;
        if (word.isEmpty() || k < 'a' || k > 'z') return plain;
        Syllable s = new Syllable(word);
        int[] v = s.vowels();
        int tone = TONE_KEYS.indexOf(k) + 1;
        if (tone > 0 || k == 'z') {
            if (v == null || (tone == 0 && s.tone == 0)) return plain;
            // Vowels no syllable ends with until they get their mark: "yes", "lies" are typed as they are.
            if (s.tone == 0 && v[1] == s.letters.length
                    && UNFINISHED.contains(new String(s.letters, v[0], v[1] - v[0]))) return plain;
            if (tone > 0 && s.tone == tone) {
                s.tone = 0;
                return s.text() + key;
            }
            // A syllable closed by c, ch, p or t only takes sắc or nặng.
            char last = s.letters[s.letters.length - 1];
            boolean stopped = v[1] < s.letters.length && ("cpt".indexOf(last) >= 0
                    || (last == 'h' && s.letters[s.letters.length - 2] == 'c'));
            if (stopped && tone > 1 && tone < 5) return plain;
            s.tone = tone;
            return s.text();
        }
        if (k == 'd' && (v != null || word.length() == 1)) {
            if (s.letters[0] == 'd') {
                s.letters[0] = 'đ';
                return s.text();
            }
            if (s.letters[0] == 'đ') {
                s.letters[0] = 'd';
                return s.text() + key;
            }
        }
        if (v != null && (k == 'a' || k == 'e' || k == 'o')) {
            String hat = k == 'a' ? "â" : k == 'e' ? "ê" : "ô";
            for (int i = v[1] - 1; i >= v[0]; i--) {
                char c = s.letters[i];
                if (bare(c) != k) continue;
                if (c == hat.charAt(0)) {
                    s.letters[i] = k;
                    return s.text() + key;
                }
                Syllable t = s.copy();
                t.letters[i] = hat.charAt(0);
                if (k == 'o' && i > v[0] && t.letters[i - 1] == 'ư') t.letters[i - 1] = 'u';   // ươ → uô
                if (t.vowels() != null) return t.text();
                break;
            }
        }
        if (k == 'w') {
            if (v == null) {
                // Only the consonants so far: "nhw" is như.
                boolean consonants = !word.equals("q") && !word.equals("Q");
                for (char c : s.letters) if (rowOf(c) >= 0 || "bcdđghklmnprstvx".indexOf(c) < 0) consonants = false;
                Syllable t = s.plus('ư', up);
                return consonants && t.vowels() != null ? t.text() : plain;
            }
            Syllable hooked = hook(s, v);
            if (hooked != null) return hooked.text();
            boolean undone = false;
            for (int i = v[0]; i < v[1]; i++) {
                char c = s.letters[i];
                if (c == 'ă' || c == 'ơ' || c == 'ư') {
                    s.letters[i] = bare(c);
                    undone = true;
                }
            }
            return undone ? s.text() + key : plain;
        }
        // An ordinary letter: the tone may move ("hòa" + n → hoàn), and uơ becomes ươ once closed.
        if (v == null || (s.tone == 0 && new String(s.letters).indexOf("uơ") < 0)) return plain;
        Syllable t = s.plus(k, up);
        int uo = new String(t.letters).indexOf("uơ");
        if (uo >= v[0] && uo + 2 < t.letters.length) t.letters[uo] = 'ư';
        return t.vowels() != null ? t.text() : plain;
    }

    /** ă, ơ or ư (ươ together) in place of the plain vowel, or null when none fits. */
    private static Syllable hook(Syllable s, int[] v) {
        Syllable t = s.copy();
        String n = new String(s.letters, v[0], v[1] - v[0]);
        int at = -1;
        for (String uo : new String[]{"uo", "uô", "ưo"}) if (at < 0) at = n.indexOf(uo);
        if (at >= 0) {
            t.letters[v[0] + at + 1] = 'ơ';
            // Alone at the end it can still be uơ (thuở); followed by anything it is ươ.
            if (n.charAt(at) == 'ư' || v[0] + at + 2 < s.letters.length) t.letters[v[0] + at] = 'ư';
            return t.vowels() != null ? t : null;
        }
        for (String from : new String[]{"uaư", "aă", "âă", "oơ", "ôơ", "uư"}) {
            String find = from.substring(0, from.length() - 1);
            int i = n.indexOf(find);
            if (i < 0) continue;
            t = s.copy();
            t.letters[v[0] + i] = from.charAt(from.length() - 1);
            if (t.vowels() != null) return t;
        }
        return null;
    }

    private static int rowOf(char lower) {
        for (int i = 0; i < VOWELS.length; i++) if (VOWELS[i].indexOf(lower) >= 0) return i;
        return -1;
    }

    /** The tone a small letter carries: 0 for none, 1-5 for sắc, huyền, hỏi, ngã, nặng. */
    private static int toneOf(char lower) {
        int row = rowOf(lower);
        return row < 0 ? 0 : VOWELS[row].indexOf(lower);
    }

    private static char toneless(char lower) {
        int row = rowOf(lower);
        return row < 0 ? lower : VOWELS[row].charAt(0);
    }

    /** The plain Latin letter under a small Vietnamese one (ế → e, đ → d). */
    static char bare(char lower) {
        if (lower == 'đ') return 'd';
        int row = rowOf(lower);
        return row < 0 ? lower : BARE.charAt(row);
    }

    /** A small-letter word without tones or marks ("tiếng" → "tieng"). */
    static String bare(String word) {
        return map(word, true);
    }

    /** A small-letter word without its tone only ("tiếng" → "tiêng"). */
    static String toneless(String word) {
        return map(word, false);
    }

    private static String map(String word, boolean marksToo) {
        StringBuilder sb = null;
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            char r = c < 128 ? c : marksToo ? bare(c) : toneless(c);
            if (r != c && sb == null) sb = new StringBuilder(word.length()).append(word, 0, i);
            if (sb != null) sb.append(r);
        }
        return sb == null ? word : sb.toString();
    }

    /** The tone of a small-letter word: 0 for none. */
    static int tone(String word) {
        for (int i = 0; i < word.length(); i++) {
            if (word.charAt(i) < 128) continue;
            int t = toneOf(word.charAt(i));
            if (t > 0) return t;
        }
        return 0;
    }
}
