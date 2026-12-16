package com.bbgboard.keyboard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Lightweight, 100% offline spatial + path glide typing decoder.
 * Matches a finger stroke trajectory across active QWERTY/Latin {@code KeyPoint} centers against
 * the active dictionary (English, Hinglish/Benglish, or any active Latin language) using
 * SHARK2-style equidistant polyline shape similarity + start/end key proximity + inflection anchors
 * + dictionary frequency weighting, returning the top candidates in well under 15ms.
 */
public final class BkeyGlideDecoder {

    public static final class TouchPoint {
        public final float x;
        public final float y;

        public TouchPoint(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    public static final class KeyPoint {
        public final char ch;
        public final float x;
        public final float y;

        public KeyPoint(char ch, float x, float y) {
            this.ch = ch;
            this.x = x;
            this.y = y;
        }
    }

    private static final int SHAPE_SAMPLES = 20;
    private static final int MAX_WORDS_EVALUATED = 900;

    private BkeyGlideDecoder() {}

    public static List<String> decode(
            List<TouchPoint> rawPath,
            Map<Character, KeyPoint> keyLayout,
            Map<String, Integer> dictionary,
            int maxResults) {
        if (rawPath == null || rawPath.size() < 2
                || keyLayout == null || keyLayout.size() < 4
                || dictionary == null || dictionary.isEmpty()
                || maxResults <= 0) {
            return Collections.emptyList();
        }

        float keyUnit = estimateKeyUnit(keyLayout);
        float maxAnchorDist = keyUnit * 1.48f;

        TouchPoint startPt = rawPath.get(0);
        TouchPoint endPt = rawPath.get(rawPath.size() - 1);

        List<Character> startKeys = nearestKeys(startPt.x, startPt.y, keyLayout, maxAnchorDist, 3);
        List<Character> endKeys = nearestKeys(endPt.x, endPt.y, keyLayout, maxAnchorDist, 3);
        if (startKeys.isEmpty() || endKeys.isEmpty()) {
            return Collections.emptyList();
        }

        // Resample the finger path by arc length so swipe speed never distorts geometry.
        float[] userSampleX = new float[SHAPE_SAMPLES];
        float[] userSampleY = new float[SHAPE_SAMPLES];
        float pathLength = resamplePolyline(rawPath, userSampleX, userSampleY);
        if (pathLength < keyUnit * 0.45f) {
            return Collections.emptyList();
        }

        Set<Character> startSet = new HashSet<>(startKeys);
        Set<Character> endSet = new HashSet<>(endKeys);
        boolean[] startMask = new boolean[128];
        boolean[] endMask = new boolean[128];
        for (int i = 0; i < startKeys.size(); i++) {
            char ch = startKeys.get(i);
            if (ch < 128) startMask[ch] = true;
        }
        for (int i = 0; i < endKeys.size(); i++) {
            char ch = endKeys.get(i);
            if (ch < 128) endMask[ch] = true;
        }
        Map<Character, Integer> startRank = new HashMap<>();
        for (int i = 0; i < startKeys.size(); i++) startRank.put(startKeys.get(i), i);
        Map<Character, Integer> endRank = new HashMap<>();
        for (int i = 0; i < endKeys.size(); i++) endRank.put(endKeys.get(i), i);

        // Extract inflection (sharp corner) points + visited nearest keys to reject shortcuts
        // that miss obvious detours the user deliberately made.
        List<TouchPoint> inflections = extractInflections(rawPath, keyUnit);
        Set<Character> pathKeyPool = collectPathKeyPool(userSampleX, userSampleY, keyLayout, keyUnit * 1.25f);

        // Collect candidate words passing fast zero-allocation start/end key pruning.
        List<CandidateRaw> filtered = new ArrayList<>(256);
        for (Map.Entry<String, Integer> entry : dictionary.entrySet()) {
            String rawWord = entry.getKey();
            if (rawWord == null) continue;
            int rawLen = rawWord.length();
            if (rawLen < 2 || rawLen > 22) continue;

            char c0 = rawWord.charAt(0);
            char cLast = rawWord.charAt(rawLen - 1);
            if (!isPunctuationSkipped(c0) && !isPunctuationSkipped(cLast)) {
                char f0 = fastFoldLower(c0);
                if (!matchesAnchor(f0, startMask, startSet)) continue;
                char fLast = fastFoldLower(cLast);
                if (!matchesAnchor(fLast, endMask, endSet)) continue;
            }

            String norm = normalizeForLayout(rawWord, keyLayout);
            if (norm == null || norm.length() < 2) continue;

            char first = norm.charAt(0);
            char last = norm.charAt(norm.length() - 1);
            if (!matchesAnchor(first, startMask, startSet) || !matchesAnchor(last, endMask, endSet)) continue;

            int freq = entry.getValue() != null ? entry.getValue() : 1;
            filtered.add(new CandidateRaw(rawWord, norm, freq));
        }

        if (filtered.isEmpty()) {
            return Collections.emptyList();
        }

        // If dictionary is huge, sort by frequency + start/end rank before detailed shape scoring
        // so the full scoring pass stays bounded well under 15ms even on 40k-word dictionaries.
        if (filtered.size() > MAX_WORDS_EVALUATED) {
            Collections.sort(filtered, (a, b) -> {
                int ra = startRank.get(a.norm.charAt(0)) + endRank.get(a.norm.charAt(a.norm.length() - 1));
                int rb = startRank.get(b.norm.charAt(0)) + endRank.get(b.norm.charAt(b.norm.length() - 1));
                if (ra != rb) return Integer.compare(ra, rb);
                return Integer.compare(b.freq, a.freq);
            });
            filtered = filtered.subList(0, MAX_WORDS_EVALUATED);
        }

        float[] wordPtsX = new float[24];
        float[] wordPtsY = new float[24];
        char[] wordChars = new char[24];
        float[] idealSampleX = new float[SHAPE_SAMPLES];
        float[] idealSampleY = new float[SHAPE_SAMPLES];

        List<ScoredWord> scored = new ArrayList<>(Math.min(filtered.size(), 128));
        for (int idx = 0; idx < filtered.size(); idx++) {
            CandidateRaw cand = filtered.get(idx);
            String norm = cand.norm;
            int uLen = buildCollapsedKeyCoords(norm, keyLayout, wordPtsX, wordPtsY, wordChars);
            if (uLen <= 0) continue;

            // Anchor check: start and end distance in key-width units.
            float startDist = dist(startPt.x, startPt.y, wordPtsX[0], wordPtsY[0]) / keyUnit;
            float endDist = dist(endPt.x, endPt.y, wordPtsX[uLen - 1], wordPtsY[uLen - 1]) / keyUnit;

            float idealLen = resampleCoords(wordPtsX, wordPtsY, uLen, idealSampleX, idealSampleY);
            if (uLen >= 2 && idealLen > 0.01f) {
                float lenRatio = Math.max(pathLength, idealLen) / Math.max(1f, Math.min(pathLength, idealLen));
                if (lenRatio > 2.35f) continue;
            }

            // Shape channel: average Euclidean distance between resampled path & ideal word polyline.
            float shapeSum = 0f;
            for (int k = 0; k < SHAPE_SAMPLES; k++) {
                shapeSum += dist(userSampleX[k], userSampleY[k], idealSampleX[k], idealSampleY[k]);
            }
            float shapeScore = (shapeSum / SHAPE_SAMPLES) / keyUnit;

            // Inflection / detour coverage: every sharp corner in the user's swipe should correspond
            // to some key present in the word's trajectory.
            float inflectionPenalty = 0f;
            for (int p = 0; p < inflections.size(); p++) {
                TouchPoint inf = inflections.get(p);
                float minInfDist = Float.MAX_VALUE;
                for (int k = 0; k < uLen; k++) {
                    float d = dist(inf.x, inf.y, wordPtsX[k], wordPtsY[k]);
                    if (d < minInfDist) minInfDist = d;
                }
                float normDist = minInfDist / keyUnit;
                if (normDist > 1.15f) {
                    inflectionPenalty += (normDist - 1.15f) * 0.85f;
                }
            }

            // Missing-key penalty: letters in the word that never came near the user's path.
            float coveragePenalty = 0f;
            for (int k = 0; k < uLen; k++) {
                char kc = wordChars[k];
                // Check distance from key to closest point along user path
                float minD = Float.MAX_VALUE;
                for (int s = 0; s < SHAPE_SAMPLES; s++) {
                    float d = dist(userSampleX[s], userSampleY[s], wordPtsX[k], wordPtsY[k]);
                    if (d < minD) minD = d;
                }
                float nd = minD / keyUnit;
                if (nd > 1.05f) {
                    coveragePenalty += (nd - 1.05f) * 0.90f;
                }
                if (!pathKeyPool.contains(kc)) {
                    coveragePenalty += 0.02f;
                }
            }

            // Frequency bonus: higher frequency words win ties cleanly without beating poor matches.
            float freqBonus = 0.095f * (float) Math.log10(Math.max(1, cand.freq) + 1.0);
            float totalCost = shapeScore * 1.35f
                    + startDist * 0.55f
                    + endDist * 0.65f
                    + inflectionPenalty
                    + coveragePenalty
                    - freqBonus;

            scored.add(new ScoredWord(cand.raw, totalCost));
        }

        if (scored.isEmpty()) {
            return Collections.emptyList();
        }

        Collections.sort(scored, new Comparator<ScoredWord>() {
            @Override
            public int compare(ScoredWord a, ScoredWord b) {
                return Float.compare(a.cost, b.cost);
            }
        });

        List<String> results = new ArrayList<>(maxResults);
        Set<String> seenLower = new HashSet<>();
        for (int i = 0; i < scored.size() && results.size() < maxResults; i++) {
            String w = scored.get(i).word;
            String low = w.toLowerCase(Locale.ROOT);
            if (seenLower.add(low)) {
                results.add(w);
            }
        }
        return results;
    }

    private static float estimateKeyUnit(Map<Character, KeyPoint> layout) {
        if (layout.size() < 2) return 100f;
        float sumMinDist = 0f;
        int count = 0;
        for (KeyPoint a : layout.values()) {
            float minD = Float.MAX_VALUE;
            for (KeyPoint b : layout.values()) {
                if (a == b) continue;
                float d = dist(a.x, a.y, b.x, b.y);
                if (d > 4f && d < minD) minD = d;
            }
            if (minD < Float.MAX_VALUE) {
                sumMinDist += minD;
                count++;
                if (count >= 12) break;
            }
        }
        return count > 0 ? Math.max(24f, sumMinDist / count) : 100f;
    }

    private static List<Character> nearestKeys(
            float x, float y, Map<Character, KeyPoint> layout, float maxDist, int limit) {
        List<CharDist> list = new ArrayList<>(6);
        for (Map.Entry<Character, KeyPoint> e : layout.entrySet()) {
            KeyPoint kp = e.getValue();
            float d = dist(x, y, kp.x, kp.y);
            if (d <= maxDist) {
                list.add(new CharDist(e.getKey(), d));
            }
        }
        Collections.sort(list, (a, b) -> Float.compare(a.d, b.d));
        List<Character> out = new ArrayList<>(Math.min(limit, list.size()));
        for (int i = 0; i < list.size() && i < limit; i++) {
            out.add(list.get(i).ch);
        }
        return out;
    }

    private static Set<Character> collectPathKeyPool(
            float[] sx, float[] sy, Map<Character, KeyPoint> layout, float radius) {
        Set<Character> pool = new HashSet<>();
        float r2 = radius * radius;
        for (Map.Entry<Character, KeyPoint> e : layout.entrySet()) {
            KeyPoint kp = e.getValue();
            for (int i = 0; i < sx.length; i++) {
                float dx = sx[i] - kp.x;
                float dy = sy[i] - kp.y;
                if (dx * dx + dy * dy <= r2) {
                    pool.add(e.getKey());
                    break;
                }
            }
        }
        return pool;
    }

    private static List<TouchPoint> extractInflections(List<TouchPoint> pts, float keyUnit) {
        if (pts.size() < 3) return Collections.emptyList();
        // Thin points first so noisy micro-jitter doesn't create false turns.
        List<TouchPoint> thinned = new ArrayList<>(pts.size());
        TouchPoint prev = pts.get(0);
        thinned.add(prev);
        float minSeg = keyUnit * 0.45f;
        for (int i = 1; i < pts.size() - 1; i++) {
            TouchPoint cur = pts.get(i);
            if (dist(prev.x, prev.y, cur.x, cur.y) >= minSeg) {
                thinned.add(cur);
                prev = cur;
            }
        }
        thinned.add(pts.get(pts.size() - 1));
        if (thinned.size() < 3) return Collections.emptyList();

        List<TouchPoint> corners = new ArrayList<>(6);
        for (int i = 1; i < thinned.size() - 1; i++) {
            TouchPoint a = thinned.get(i - 1);
            TouchPoint b = thinned.get(i);
            TouchPoint c = thinned.get(i + 1);
            float v1x = b.x - a.x;
            float v1y = b.y - a.y;
            float v2x = c.x - b.x;
            float v2y = c.y - b.y;
            float l1 = (float) Math.sqrt(v1x * v1x + v1y * v1y);
            float l2 = (float) Math.sqrt(v2x * v2x + v2y * v2y);
            if (l1 < 1f || l2 < 1f) continue;
            float cos = (v1x * v2x + v1y * v2y) / (l1 * l2);
            if (cos < 0.42f) {
                corners.add(b);
            }
        }
        return corners;
    }

    private static boolean isPunctuationSkipped(char c) {
        return c == '\'' || c == '\u2019' || c == '-';
    }

    private static char fastFoldLower(char c) {
        if (c >= 'A' && c <= 'Z') {
            return (char) (c + ('a' - 'A'));
        }
        if (c >= 'a' && c <= 'z') {
            return c;
        }
        return foldAccent(Character.toLowerCase(c));
    }

    private static boolean matchesAnchor(char c, boolean[] mask, Set<Character> set) {
        return c < 128 ? mask[c] : set.contains(c);
    }

    private static String normalizeForLayout(String raw, Map<Character, KeyPoint> layout) {
        int len = raw.length();
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            char orig = raw.charAt(i);
            if (isPunctuationSkipped(orig)) continue;
            char c = (orig >= 'A' && orig <= 'Z') ? (char) (orig + 32)
                    : (orig < 128 ? orig : Character.toLowerCase(orig));
            if (layout.containsKey(c)) {
                sb.append(c);
            } else {
                char folded = foldAccent(c);
                if (layout.containsKey(folded)) {
                    sb.append(folded);
                } else {
                    return null;
                }
            }
        }
        return sb.toString();
    }

    private static char foldAccent(char c) {
        switch (c) {
            case 'á': case 'à': case 'â': case 'ä': case 'ã': case 'å': return 'a';
            case 'é': case 'è': case 'ê': case 'ë': return 'e';
            case 'í': case 'ì': case 'î': case 'ï': return 'i';
            case 'ó': case 'ò': case 'ô': case 'ö': case 'õ': return 'o';
            case 'ú': case 'ù': case 'û': case 'ü': return 'u';
            case 'ñ': return 'n';
            case 'ç': return 'c';
            case 'ß': return 's';
            case 'ğ': return 'g';
            case 'ş': return 's';
            case 'ı': return 'i';
            case 'ł': return 'l';
            case 'ż': case 'ź': return 'z';
            default: return c;
        }
    }

    private static int buildCollapsedKeyCoords(
            String norm, Map<Character, KeyPoint> layout, float[] outX, float[] outY, char[] outChars) {
        int count = 0;
        char lastChar = 0;
        for (int i = 0; i < norm.length() && count < outX.length; i++) {
            char c = norm.charAt(i);
            if (c == lastChar) continue;
            KeyPoint kp = layout.get(c);
            if (kp == null) return 0;
            outX[count] = kp.x;
            outY[count] = kp.y;
            outChars[count] = c;
            count++;
            lastChar = c;
        }
        return count;
    }

    private static float resamplePolyline(List<TouchPoint> pts, float[] outX, float[] outY) {
        int n = pts.size();
        float[] px = new float[n];
        float[] py = new float[n];
        for (int i = 0; i < n; i++) {
            TouchPoint p = pts.get(i);
            px[i] = p.x;
            py[i] = p.y;
        }
        return resampleCoords(px, py, n, outX, outY);
    }

    private static float resampleCoords(float[] px, float[] py, int n, float[] outX, float[] outY) {
        if (n <= 0) return 0f;
        if (n == 1) {
            for (int k = 0; k < outX.length; k++) {
                outX[k] = px[0];
                outY[k] = py[0];
            }
            return 0f;
        }
        float[] cum = new float[n];
        cum[0] = 0f;
        for (int i = 1; i < n; i++) {
            cum[i] = cum[i - 1] + dist(px[i - 1], py[i - 1], px[i], py[i]);
        }
        float totalLen = cum[n - 1];
        if (totalLen <= 0.001f) {
            for (int k = 0; k < outX.length; k++) {
                outX[k] = px[0];
                outY[k] = py[0];
            }
            return 0f;
        }

        int m = outX.length;
        int seg = 0;
        for (int k = 0; k < m; k++) {
            float target = (k / (float) (m - 1)) * totalLen;
            while (seg < n - 2 && cum[seg + 1] < target) {
                seg++;
            }
            float segLen = cum[seg + 1] - cum[seg];
            float t = segLen > 0.0001f ? (target - cum[seg]) / segLen : 0f;
            if (t < 0f) t = 0f;
            if (t > 1f) t = 1f;
            outX[k] = px[seg] + t * (px[seg + 1] - px[seg]);
            outY[k] = py[seg] + t * (py[seg + 1] - py[seg]);
        }
        return totalLen;
    }

    private static float dist(float x1, float y1, float x2, float y2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private static final class CharDist {
        final char ch;
        final float d;

        CharDist(char ch, float d) {
            this.ch = ch;
            this.d = d;
        }
    }

    private static final class CandidateRaw {
        final String raw;
        final String norm;
        final int freq;

        CandidateRaw(String raw, String norm, int freq) {
            this.raw = raw;
            this.norm = norm;
            this.freq = freq;
        }
    }

    private static final class ScoredWord {
        final String word;
        final float cost;

        ScoredWord(String word, float cost) {
            this.word = word;
            this.cost = cost;
        }
    }
}
