package com.example.wacompanion;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/**
 * Petits utilitaires texte partagés par le cerveau WA-Bot.
 * Java 8, aucune dépendance, aucun accès réseau.
 */
final class WaBotText {

    private WaBotText() {
    }

    /** Minuscules, sans accents ni ponctuation : "J'aime ça" -> "j aime ca". */
    static String normalize(String value) {
        if (value == null) return "";
        String text = Normalizer.normalize(value, Normalizer.Form.NFD);
        text = text.replaceAll("\\p{M}", "");
        text = text.toLowerCase(Locale.ROOT);
        text = text.replace("œ", "oe").replace("æ", "ae");
        text = text.replaceAll("[^a-z0-9 ]", " ");
        return text.replaceAll(" +", " ").trim();
    }

    static boolean containsAny(String text, String... needles) {
        if (text == null) return false;
        for (int i = 0; i < needles.length; i++) {
            if (needles[i] != null && text.contains(needles[i])) {
                return true;
            }
        }
        return false;
    }

    static boolean hasWord(String normalized, String word) {
        return normalized != null
                && (" " + normalized + " ").contains(" " + word + " ");
    }

    static String clean(String raw) {
        if (raw == null) return "";
        return raw.trim()
                .replaceAll("[.!?…]+$", "")
                .replaceAll("\\s+", " ")
                .trim();
    }

    static String cleanItem(String raw) {
        String item = clean(raw);
        item = item.replaceAll("(?i)\\s+(stp|s['’]il te pla[iî]t|merci)$", "")
                .trim();
        item = item.replaceAll("(?i)^(beaucoup|trop|vraiment|grave)\\s+", "")
                .trim();
        if (item.length() > 80) {
            item = item.substring(0, 80).trim();
        }
        return item;
    }

    static String capitalize(String value) {
        if (value == null || value.isEmpty()) return "";
        return value.substring(0, 1).toUpperCase(Locale.FRENCH)
                + value.substring(1);
    }

    static String join(List<String> values) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                out.append(i == values.size() - 1 ? " et " : ", ");
            }
            out.append(values.get(i));
        }
        return out.toString();
    }

    /**
     * Deux textes se recouvrent-ils assez pour parler de la même chose ?
     * Comparaison sur mots significatifs, pour éviter les faux positifs
     * du type "a" contenu partout.
     */
    static boolean overlaps(String normalizedA, String normalizedB) {
        if (normalizedA == null || normalizedB == null
                || normalizedA.isEmpty() || normalizedB.isEmpty()) {
            return false;
        }
        if (normalizedA.equals(normalizedB)) return true;
        if (normalizedB.length() > 3
                && (" " + normalizedA + " ")
                        .contains(" " + normalizedB + " ")) {
            return true;
        }
        if (normalizedA.length() > 3
                && (" " + normalizedB + " ")
                        .contains(" " + normalizedA + " ")) {
            return true;
        }
        String[] words = normalizedB.split(" ");
        for (int i = 0; i < words.length; i++) {
            if (words[i].length() > 3
                    && hasWord(normalizedA, words[i])) {
                return true;
            }
        }
        return false;
    }

    static boolean containsNormalized(List<String> values, String value) {
        String target = normalize(value);
        for (int i = 0; i < values.size(); i++) {
            if (normalize(values.get(i)).equals(target)) {
                return true;
            }
        }
        return false;
    }
}
