package dev.jeremydevv.exilesplus.guide;

import java.text.Normalizer;
import java.util.Locale;

/** A pre-folded wiki label. The small edit-distance buffer belongs to one query, never a frame. */
final class SearchText {
    static final int MISS = 1000;
    private final String phrase, joined;
    private final String[] words;

    SearchText(String label) {
        phrase = fold(label);
        joined = phrase.replace(" ", "");
        words = phrase.split(" ");
    }

    static String fold(String text) {
        String lower = Normalizer.normalize(text, Normalizer.Form.NFKD).toLowerCase(Locale.ROOT);
        var out = new StringBuilder(lower.length());
        boolean space = false;
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                if (space) out.append(' ');
                out.append(c);
                space = false;
            } else if (c != '\'' && c != '’' && Character.getType(c) != Character.NON_SPACING_MARK) {
                space = !out.isEmpty();
            }
        }
        return out.toString();
    }

    static final class Query {
        final SearchText text;
        final char mine;
        private final int[][] rows = new int[3][36];

        Query(String input) {
            text = new SearchText(input);
            mine = mineLetter(text.phrase, text.joined, input.strip());
        }

        // A space separates "mine s" from the generic plural "mines".
        private static char mineLetter(String phrase, String joined, String original) {
            if (joined.isEmpty() || joined.equals("mine") || joined.equals("min")
                    || joined.equals("mines") && phrase.equals("mines") && !original.equals("mineS")) return 0;
            char first = joined.charAt(0);
            if (joined.length() == 1) return first;
            if (joined.length() == 5 && joined.startsWith("mine")) return joined.charAt(4);
            String rest = joined.substring(1);
            if (rest.equals("mine") || rest.equals("mines") || rest.equals("mien")
                    || rest.equals("mi") || rest.equals("min") || phrase.length() == 3 && phrase.endsWith(" m"))
                return first;
            if (phrase.length() == 5 && phrase.startsWith("min ")) return joined.charAt(3);
            return 0;
        }

        boolean mines() { return text.joined.equals("mine") || text.joined.equals("mines"); }
        boolean flights() { return text.phrase.startsWith("flight "); }
        boolean singleLetter() { return text.joined.length() == 1; }
        boolean empty() { return text.joined.isEmpty(); }
        boolean canCorrect() {
            for (var word : text.words) if (word.length() >= 4) return true;
            return false;
        }

        // Optimal string alignment, with a tiny band and early rejection of distant words.
        private boolean typo(String a, String b) {
            int n = a.length(), m = b.length(), k = n >= 8 ? 2 : 1;
            if (n < 4 || m < 3 || n > 32 || Math.abs(n - m) > k) return false;
            for (int j = 0; j <= m; j++) rows[0][j] = j;
            for (int i = 1; i <= n; i++) {
                int[] current = rows[i % 3], prev = rows[(i + 2) % 3], prior = rows[(i + 1) % 3];
                int lo = Math.max(1, i - k), hi = Math.min(m, i + k);
                current[0] = i;
                if (lo > 1) current[lo - 1] = k + 1;
                current[hi + 1] = k + 1;
                int min = k + 1;
                for (int j = lo; j <= hi; j++) {
                    int value = Math.min(1 + Math.min(prev[j], current[j - 1]),
                            prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                    if (i >= 2 && j >= 2 && a.charAt(i - 1) == b.charAt(j - 2)
                            && a.charAt(i - 2) == b.charAt(j - 1)) value = Math.min(value, prior[j - 2] + 1);
                    current[j] = value;
                    min = Math.min(min, value);
                }
                if (min > k) return false;
            }
            return rows[n % 3][m] <= k;
        }
    }

    int score(Query q, boolean fuzzy) {
        SearchText needle = q.text;
        if (joined.equals(needle.joined)) return 0;
        if (phrase.startsWith(needle.phrase) || joined.startsWith(needle.joined)) return 2;
        if (q.singleLetter()) return MISS;
        if (needle.words.length > words.length || words.length > 63) return MISS;
        int cost = 3;
        long used = 0;
        for (String token : needle.words) {
            int best = MISS, bestIndex = -1;
            for (int i = 0; i < words.length; i++) {
                if ((used & (1L << i)) != 0) continue;
                String word = words[i];
                int rank;
                if (word.equals(token)) rank = 0;
                else if (word.startsWith(token)) rank = 1;
                else if (word.length() >= 3 && token.length() == word.length() + 1
                        && token.endsWith("s") && token.startsWith(word)) rank = 2;
                else if (token.length() >= 3 && word.contains(token)) rank = 4;
                else if (fuzzy && q.typo(token, word)) rank = 12;
                else continue;
                if (rank < best) { bestIndex = i; best = rank; }
                if (best == 0) break;
            }
            if (bestIndex < 0) return MISS;
            used |= 1L << bestIndex;
            cost += best;
        }
        return cost + (fuzzy ? Math.max(0, words.length - needle.words.length) : 0);
    }
}
