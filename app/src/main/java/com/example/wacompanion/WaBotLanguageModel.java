package com.example.wacompanion;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Grand cerveau local de WA-Bot : Markov ordre 2 et 3.
 *
 * Adapté de TaskBotLanguageModel (Claude), avec trois corrections
 * importantes pour WA Companion :
 * - corpus filtré : les phrases entreprise/tâches de Claude sont
 *   écartées, l'amorce historique de WA-Bot garde le poids fort ;
 * - migration de l'ancien modèle 2.3 (wa_bot_markov) sans perdre
 *   l'apprentissage ni le niveau enfant ;
 * - amorce paresseuse : rien n'est construit à l'ouverture de
 *   l'application, seulement au premier usage de WA-Bot.
 *
 * Il apprend uniquement des phrases écrites à WA-Bot, jamais des
 * conversations WhatsApp. Ce n'est pas un LLM : il recombine des
 * morceaux de phrases et note ses candidates avant de parler.
 */
final class WaBotLanguageModel {

    private static final String START = "<s>";
    private static final String END = "</s>";
    private static final int MAX_LEARNED_CONTEXTS = 3000;
    private static final int MAX_NEXT_PER_CONTEXT = 16;
    private static final int MIN_WORDS_TO_LEARN = 3;
    private static final int MAX_WORDS_TO_LEARN = 40;
    private static final int MAX_GENERATED_WORDS = 12;

    static final class Generation {
        final String sentence;
        final String reflection;

        Generation(String sentence, String reflection) {
            this.sentence = sentence;
            this.reflection = reflection;
        }
    }

    // Amorce reconstruite en mémoire, jamais sauvegardée.
    private final HashMap<String, HashMap<String, Integer>> seedOrder2 =
            new HashMap<String, HashMap<String, Integer>>();
    private final HashMap<String, HashMap<String, Integer>> seedOrder3 =
            new HashMap<String, HashMap<String, Integer>>();
    // Amorce historique seule : sert à migrer/exporter l'ancien format.
    private final HashMap<String, HashMap<String, Integer>>
            legacySeedOrder3 =
            new HashMap<String, HashMap<String, Integer>>();
    // Apprentissage de Vioue : seul sauvegardé.
    private final HashMap<String, HashMap<String, Integer>>
            learnedOrder2 =
            new HashMap<String, HashMap<String, Integer>>();
    private final HashMap<String, HashMap<String, Integer>>
            learnedOrder3 =
            new HashMap<String, HashMap<String, Integer>>();

    private final ArrayList<String> recentLearnedPhrases =
            new ArrayList<String>();
    private int learnedPhrases;
    private int learnedWords;
    private boolean seedReady = false;
    private final Random random = new Random();

    synchronized int learnedPhrases() {
        return learnedPhrases;
    }

    synchronized void setLearnedPhrases(int value) {
        learnedPhrases = Math.max(0, value);
    }

    synchronized String levelName() {
        if (learnedPhrases < 10) return "bébé 👶";
        if (learnedPhrases < 50) return "enfant 🧒";
        if (learnedPhrases < 150) return "ado 😎";
        if (learnedPhrases < 400) return "jeune adulte 🎓";
        return "adulte 🧠";
    }

    synchronized int seedPhraseCount() {
        return CURRENT_SEED.length + CLAUDE_SEED.length
                + CURRENT_STARTS.length * CURRENT_MIDDLES.length * 2
                + 240;
    }

    // ----------------------------------------------------------
    // Apprentissage
    // ----------------------------------------------------------

    /** Apprend d'une phrase écrite à WA-Bot. True si retenue. */
    synchronized boolean learn(String message) {
        List<String> words = tokenize(message);
        if (words.size() < MIN_WORDS_TO_LEARN
                || words.size() > MAX_WORDS_TO_LEARN) {
            return false;
        }
        if (looksLikeGibberish(words)) {
            return false;
        }
        addTransitions(learnedOrder2, words, 2, 3, true);
        addTransitions(learnedOrder3, words, 3, 3, true);
        learnedPhrases++;
        learnedWords += words.size();
        recentLearnedPhrases.add(joinWords(words));
        while (recentLearnedPhrases.size() > 12) {
            recentLearnedPhrases.remove(0);
        }
        pruneIfNeeded(learnedOrder2);
        pruneIfNeeded(learnedOrder3);
        return true;
    }

    synchronized void clearLearned() {
        learnedOrder2.clear();
        learnedOrder3.clear();
        recentLearnedPhrases.clear();
        learnedPhrases = 0;
        learnedWords = 0;
    }

    // ----------------------------------------------------------
    // Génération réfléchie : candidates notées, meilleure gardée
    // ----------------------------------------------------------

    synchronized Generation generate(boolean preferLearned) {
        ensureSeed();
        ArrayList<String> candidates = new ArrayList<String>();
        ArrayList<Integer> scores = new ArrayList<Integer>();
        for (int attempt = 0; attempt < 2; attempt++) {
            for (int i = 0; i < 8; i++) {
                String candidate = generateOnce(preferLearned);
                if (candidate == null
                        || candidates.contains(candidate)) {
                    continue;
                }
                candidates.add(candidate);
                scores.add(Integer.valueOf(score(candidate)));
            }
            int best = -1000;
            for (int i = 0; i < scores.size(); i++) {
                best = Math.max(best, scores.get(i).intValue());
            }
            if (best >= 45 || candidates.size() >= 12) break;
        }
        if (candidates.isEmpty()) {
            return new Generation(
                    "Je suis encore un bébé modèle, parle-moi plus "
                            + "et je grandirai.",
                    "🧠 J'ai essayé, mais je connais encore trop "
                            + "peu de mots.");
        }
        for (int i = 0; i < candidates.size(); i++) {
            for (int j = i + 1; j < candidates.size(); j++) {
                if (scores.get(j).intValue()
                        > scores.get(i).intValue()) {
                    String tmpText = candidates.get(i);
                    candidates.set(i, candidates.get(j));
                    candidates.set(j, tmpText);
                    Integer tmpScore = scores.get(i);
                    scores.set(i, scores.get(j));
                    scores.set(j, tmpScore);
                }
            }
        }
        StringBuilder reflection = new StringBuilder();
        reflection.append("🧠 J'ai envisagé ")
                .append(candidates.size()).append(" phrases :");
        int shown = Math.min(3, candidates.size());
        for (int i = 0; i < shown; i++) {
            reflection.append("\n").append(i + 1).append(". « ")
                    .append(candidates.get(i)).append(" » (note ")
                    .append(scores.get(i)).append(")");
        }
        reflection.append("\nJe garde la 1re : longueur ok, "
                + "pas de boucle, transitions fortes.");
        return new Generation(candidates.get(0),
                reflection.toString());
    }

    private String generateOnce(boolean preferLearned) {
        ArrayList<String> words = new ArrayList<String>();
        HashSet<String> seenContexts = new HashSet<String>();
        String prev2 = START;
        String prev1 = START;
        for (int step = 0; step < MAX_GENERATED_WORDS; step++) {
            String context = prev2 + " " + prev1;
            if (!seenContexts.add(context) && words.size() >= 4) {
                break;
            }
            String next = pickNext(prev2, prev1, preferLearned);
            if (next == null || END.equals(next)) break;
            if (words.size() >= 2
                    && next.equals(words.get(words.size() - 1))
                    && next.equals(words.get(words.size() - 2))) {
                break;
            }
            words.add(next);
            prev2 = prev1;
            prev1 = next;
        }
        if (words.size() < 3) return null;
        String phrase = WaBotText.capitalize(joinWords(words));
        return phrase + (random.nextInt(6) == 0 ? " !" : ".");
    }

    private String pickNext(String prev2, String prev1,
                            boolean preferLearned) {
        HashMap<String, Integer> options =
                new HashMap<String, Integer>();
        mergeOptions(options, seedOrder3.get(prev2 + " " + prev1), 1);
        mergeOptions(options,
                learnedOrder3.get(prev2 + " " + prev1),
                preferLearned ? 8 : 3);
        if (options.isEmpty()) {
            mergeOptions(options, seedOrder2.get(prev1), 1);
            mergeOptions(options, learnedOrder2.get(prev1),
                    preferLearned ? 8 : 3);
        }
        if (options.isEmpty()) return null;
        int total = 0;
        for (Integer weight : options.values()) {
            total += Math.max(1, weight.intValue());
        }
        int roll = random.nextInt(Math.max(1, total));
        for (Map.Entry<String, Integer> entry : options.entrySet()) {
            roll -= Math.max(1, entry.getValue().intValue());
            if (roll < 0) return entry.getKey();
        }
        return null;
    }

    private void mergeOptions(HashMap<String, Integer> target,
                              HashMap<String, Integer> source,
                              int multiplier) {
        if (source == null) return;
        for (Map.Entry<String, Integer> entry : source.entrySet()) {
            Integer current = target.get(entry.getKey());
            int add = entry.getValue().intValue() * multiplier;
            target.put(entry.getKey(), Integer.valueOf(
                    current == null ? add
                            : current.intValue() + add));
        }
    }

    /** Note : longueur, variété, voyelles, transitions apprises. */
    private int score(String sentence) {
        List<String> words = tokenize(sentence);
        if (words.size() < 3) return -50;
        int score = 0;
        if (words.size() >= 5 && words.size() <= 9) score += 30;
        else if (words.size() == 4 || words.size() <= 11) score += 18;
        else score += 5;
        HashSet<String> unique = new HashSet<String>();
        int letters = 0;
        int vowels = 0;
        for (int i = 0; i < words.size(); i++) {
            unique.add(words.get(i));
            if (i > 0 && words.get(i).equals(words.get(i - 1))) {
                score -= 15;
            }
            String word = words.get(i);
            for (int j = 0; j < word.length(); j++) {
                char c = word.charAt(j);
                if (Character.isLetter(c)) {
                    letters++;
                    if ("aeiouyàâéèêëîïôùû".indexOf(c) >= 0) {
                        vowels++;
                    }
                }
            }
        }
        score += (int) (20.0 * unique.size() / words.size());
        double vowelRatio = letters == 0 ? 0
                : (double) vowels / letters;
        if (vowelRatio >= 0.28 && vowelRatio <= 0.58) score += 10;
        else if (vowelRatio < 0.18) score -= 20;
        String last = words.get(words.size() - 1);
        if ("et".equals(last) || "de".equals(last)
                || "à".equals(last) || "que".equals(last)
                || "pour".equals(last) || "avec".equals(last)) {
            score -= 12;
        }
        ArrayList<String> seq = new ArrayList<String>();
        seq.add(START);
        seq.add(START);
        seq.addAll(words);
        seq.add(END);
        HashSet<String> contexts = new HashSet<String>();
        int strong = 0;
        for (int i = 2; i < seq.size(); i++) {
            String context = seq.get(i - 2) + " " + seq.get(i - 1);
            if (!contexts.add(context)) score -= 12;
            int learned = weight(learnedOrder3, context, seq.get(i));
            int seed = weight(seedOrder3, context, seq.get(i));
            score += Math.min(6, learned * 2 + seed);
            if (learned >= 3) strong++;
        }
        score += Math.min(16, strong * 4);
        if (sentence.endsWith(".") || sentence.endsWith("!")) {
            score += 5;
        }
        return score;
    }

    private int weight(
            HashMap<String, HashMap<String, Integer>> table,
            String context, String next) {
        HashMap<String, Integer> nexts = table.get(context);
        if (nexts == null) return 0;
        Integer value = nexts.get(next);
        return value == null ? 0 : value.intValue();
    }

    synchronized int vocabularySize() {
        ensureSeed();
        return vocabulary().size();
    }

    synchronized HashSet<String> vocabularyNormalized() {
        ensureSeed();
        HashSet<String> out = new HashSet<String>();
        for (String word : vocabulary()) {
            out.add(WaBotText.normalize(word));
        }
        return out;
    }

    private HashSet<String> vocabulary() {
        HashSet<String> vocab = new HashSet<String>();
        collectVocabulary(seedOrder3, vocab);
        collectVocabulary(learnedOrder3, vocab);
        collectVocabulary(learnedOrder2, vocab);
        vocab.remove(START);
        vocab.remove(END);
        return vocab;
    }

    private void collectVocabulary(
            HashMap<String, HashMap<String, Integer>> table,
            HashSet<String> vocab) {
        for (Map.Entry<String, HashMap<String, Integer>> entry
                : table.entrySet()) {
            String[] parts = entry.getKey().split(" ");
            for (int i = 0; i < parts.length; i++) {
                vocab.add(parts[i]);
            }
            vocab.addAll(entry.getValue().keySet());
        }
    }

    synchronized int learnedContextCount() {
        return learnedOrder2.size() + learnedOrder3.size();
    }

    // ----------------------------------------------------------
    // Persistance v2 et migration de l'ancien modèle
    // ----------------------------------------------------------

    synchronized JSONObject exportJson() {
        JSONObject json = new JSONObject();
        try {
            json.put("version", 2);
            json.put("learnedPhrases", learnedPhrases);
            json.put("learnedWords", learnedWords);
            json.put("order2", exportTransitions(learnedOrder2));
            json.put("order3", exportTransitions(learnedOrder3));
            JSONArray recent = new JSONArray();
            for (int i = 0; i < recentLearnedPhrases.size(); i++) {
                recent.put(recentLearnedPhrases.get(i));
            }
            json.put("recent", recent);
        } catch (JSONException ignored) {
            // Sauvegarde partielle plutôt qu'échec complet.
        }
        return json;
    }

    synchronized void loadJson(JSONObject json, int fallbackPhrases) {
        clearLearned();
        if (json == null) {
            learnedPhrases = Math.max(0, fallbackPhrases);
            return;
        }
        learnedPhrases = Math.max(0, json.optInt("learnedPhrases",
                fallbackPhrases));
        learnedWords = Math.max(0, json.optInt("learnedWords", 0));
        importTransitions(json.optJSONObject("order2"),
                learnedOrder2, false);
        importTransitions(json.optJSONObject("order3"),
                learnedOrder3, false);
        JSONArray recent = json.optJSONArray("recent");
        if (recent != null) {
            for (int i = 0; i < recent.length() && i < 12; i++) {
                String phrase = recent.optString(i, "").trim();
                if (!phrase.isEmpty()) {
                    recentLearnedPhrases.add(phrase);
                }
            }
        }
        pruneIfNeeded(learnedOrder2);
        pruneIfNeeded(learnedOrder3);
    }

    /**
     * Ancien format 2.3 : paires "mot1 mot2" -> suivants, amorce et
     * apprentissage mélangés. On retire l'amorce historique connue
     * pour ne garder que ce que Vioue a vraiment appris, puis on
     * reconstruit aussi l'ordre 2.
     */
    synchronized void loadLegacy(JSONObject legacy,
                                 int fallbackPhrases) {
        clearLearned();
        learnedPhrases = Math.max(0, fallbackPhrases);
        if (legacy == null || legacy.length() == 0) return;
        ensureSeed();
        HashMap<String, HashMap<String, Integer>> imported =
                new HashMap<String, HashMap<String, Integer>>();
        importTransitions(legacy, imported, true);
        for (Map.Entry<String, HashMap<String, Integer>> entry
                : imported.entrySet()) {
            String context = entry.getKey();
            HashMap<String, Integer> seedNexts =
                    legacySeedOrder3.get(context);
            for (Map.Entry<String, Integer> next
                    : entry.getValue().entrySet()) {
                int seedWeight = 0;
                if (seedNexts != null
                        && seedNexts.containsKey(next.getKey())) {
                    seedWeight = seedNexts.get(next.getKey())
                            .intValue();
                }
                int learnedWeight =
                        next.getValue().intValue() - seedWeight;
                if (learnedWeight > 0) {
                    putTransition(learnedOrder3, context,
                            next.getKey(), learnedWeight, true);
                    String[] parts = context.split(" ");
                    if (parts.length == 2) {
                        putTransition(learnedOrder2, parts[1],
                                next.getKey(), learnedWeight, true);
                    }
                }
            }
        }
        pruneIfNeeded(learnedOrder2);
        pruneIfNeeded(learnedOrder3);
    }

    /**
     * Réexporte l'ancien format pour les sauvegardes et un éventuel
     * retour à une ancienne version. Plafonné comme en 2.3.
     */
    synchronized JSONObject exportLegacyJson() {
        ensureSeed();
        HashMap<String, HashMap<String, Integer>> merged =
                new HashMap<String, HashMap<String, Integer>>();
        mergeTable(merged, legacySeedOrder3);
        mergeTable(merged, learnedOrder3);
        ArrayList<String[]> rows = new ArrayList<String[]>();
        for (Map.Entry<String, HashMap<String, Integer>> entry
                : merged.entrySet()) {
            for (Map.Entry<String, Integer> next
                    : entry.getValue().entrySet()) {
                rows.add(new String[]{entry.getKey(), next.getKey(),
                        String.valueOf(next.getValue())});
            }
        }
        Collections.sort(rows, new Comparator<String[]>() {
            @Override
            public int compare(String[] a, String[] b) {
                return Integer.parseInt(b[2])
                        - Integer.parseInt(a[2]);
            }
        });
        JSONObject root = new JSONObject();
        try {
            int limit = Math.min(rows.size(), 4000);
            for (int i = 0; i < limit; i++) {
                String context = rows.get(i)[0]
                        .replace(START, "^");
                String next = END.equals(rows.get(i)[1])
                        ? "$" : rows.get(i)[1];
                JSONObject nexts = root.optJSONObject(context);
                if (nexts == null) {
                    nexts = new JSONObject();
                    root.put(context, nexts);
                }
                nexts.put(next, Integer.parseInt(rows.get(i)[2]));
            }
        } catch (JSONException ignored) {
            // Ancien format facultatif : le v2 reste autoritaire.
        }
        return root;
    }

    private void mergeTable(
            HashMap<String, HashMap<String, Integer>> target,
            HashMap<String, HashMap<String, Integer>> source) {
        for (Map.Entry<String, HashMap<String, Integer>> entry
                : source.entrySet()) {
            for (Map.Entry<String, Integer> next
                    : entry.getValue().entrySet()) {
                putTransition(target, entry.getKey(), next.getKey(),
                        next.getValue().intValue(), false);
            }
        }
    }

    private JSONObject exportTransitions(
            HashMap<String, HashMap<String, Integer>> transitions)
            throws JSONException {
        JSONObject root = new JSONObject();
        for (Map.Entry<String, HashMap<String, Integer>> entry
                : transitions.entrySet()) {
            JSONObject nexts = new JSONObject();
            for (Map.Entry<String, Integer> next
                    : entry.getValue().entrySet()) {
                nexts.put(next.getKey(), next.getValue().intValue());
            }
            root.put(entry.getKey(), nexts);
        }
        return root;
    }

    private void importTransitions(
            JSONObject root,
            HashMap<String, HashMap<String, Integer>> target,
            boolean legacyTokens) {
        if (root == null) return;
        Iterator<String> keys = root.keys();
        while (keys.hasNext()) {
            String context = keys.next();
            JSONObject nexts = root.optJSONObject(context);
            if (nexts == null) continue;
            String cleanContext = legacyTokens
                    ? context.replace("^", START) : context;
            Iterator<String> nextKeys = nexts.keys();
            while (nextKeys.hasNext()) {
                String word = nextKeys.next();
                int count = nexts.optInt(word, 1);
                if (count <= 0) continue;
                String cleanWord = legacyTokens && "$".equals(word)
                        ? END : word;
                putTransition(target, cleanContext, cleanWord,
                        Math.min(count, 999), true);
            }
        }
    }

    // ----------------------------------------------------------
    // Mécanique Markov
    // ----------------------------------------------------------

    private void addTransitions(
            HashMap<String, HashMap<String, Integer>> table,
            List<String> words, int order, int weight,
            boolean bounded) {
        ArrayList<String> padded = new ArrayList<String>();
        for (int i = 0; i < order - 1; i++) padded.add(START);
        padded.addAll(words);
        padded.add(END);
        for (int i = order - 1; i < padded.size(); i++) {
            StringBuilder context = new StringBuilder();
            for (int j = i - (order - 1); j < i; j++) {
                if (context.length() > 0) context.append(' ');
                context.append(padded.get(j));
            }
            putTransition(table, context.toString(), padded.get(i),
                    weight, bounded);
        }
    }

    private void putTransition(
            HashMap<String, HashMap<String, Integer>> table,
            String context, String next, int weight,
            boolean bounded) {
        HashMap<String, Integer> nexts = table.get(context);
        if (nexts == null) {
            if (bounded && table.size() >= MAX_LEARNED_CONTEXTS) {
                return;
            }
            nexts = new HashMap<String, Integer>();
            table.put(context, nexts);
        }
        Integer current = nexts.get(next);
        if (current == null && bounded
                && nexts.size() >= MAX_NEXT_PER_CONTEXT) {
            return;
        }
        nexts.put(next, Integer.valueOf(current == null
                ? weight
                : Math.min(999, current.intValue() + weight)));
    }

    private void pruneIfNeeded(
            HashMap<String, HashMap<String, Integer>> table) {
        if (table.size() <= MAX_LEARNED_CONTEXTS) return;
        Iterator<Map.Entry<String, HashMap<String, Integer>>> it =
                table.entrySet().iterator();
        while (it.hasNext()
                && table.size() > MAX_LEARNED_CONTEXTS * 9 / 10) {
            Map.Entry<String, HashMap<String, Integer>> entry =
                    it.next();
            boolean onlyRare = true;
            for (Integer count : entry.getValue().values()) {
                if (count.intValue() > 3) {
                    onlyRare = false;
                    break;
                }
            }
            if (onlyRare) it.remove();
        }
    }

    private List<String> tokenize(String message) {
        ArrayList<String> words = new ArrayList<String>();
        if (message == null) return words;
        String lower = message.toLowerCase(Locale.FRENCH)
                .replace('’', '\'');
        String[] parts = lower.split(
                "[^a-zàâäéèêëîïôöùûüç0-9']+");
        for (int i = 0; i < parts.length; i++) {
            String word = parts[i].replaceAll("^'+|'+$", "").trim();
            if (!word.isEmpty() && word.length() <= 24) {
                words.add(word);
            }
        }
        return words;
    }

    private boolean looksLikeGibberish(List<String> words) {
        int letters = 0;
        int vowels = 0;
        int weird = 0;
        for (int i = 0; i < words.size(); i++) {
            String word = words.get(i);
            boolean hasVowel = false;
            for (int j = 0; j < word.length(); j++) {
                char c = word.charAt(j);
                if (c >= 'a' && c <= 'z') {
                    letters++;
                    if ("aeiouy".indexOf(c) >= 0) {
                        vowels++;
                        hasVowel = true;
                    }
                }
            }
            if (word.length() >= 5 && !hasVowel) weird++;
            if (word.matches(".*(.)\\1\\1\\1.*")) weird++;
        }
        if (letters < 8) return true;
        if (vowels * 100 / Math.max(1, letters) < 18) return true;
        return weird * 2 >= words.size();
    }

    private String joinWords(List<String> words) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < words.size(); i++) {
            if (out.length() > 0) out.append(' ');
            out.append(words.get(i));
        }
        return out.toString();
    }

    // ----------------------------------------------------------
    // Amorce paresseuse : historique fort, Claude filtré léger
    // ----------------------------------------------------------

    synchronized void ensureSeed() {
        if (seedReady) return;
        seedReady = true;
        for (int i = 0; i < CURRENT_SEED.length; i++) {
            List<String> words = tokenize(CURRENT_SEED[i]);
            addTransitions(seedOrder2, words, 2, 3, false);
            addTransitions(seedOrder3, words, 3, 3, false);
            addTransitions(legacySeedOrder3, words, 3, 1, false);
        }
        for (int i = 0; i < CURRENT_STARTS.length; i++) {
            for (int j = 0; j < CURRENT_MIDDLES.length; j++) {
                String shortPhrase = CURRENT_STARTS[i] + " "
                        + CURRENT_MIDDLES[j];
                String longPhrase = shortPhrase + " "
                        + CURRENT_ENDS[(i + j) % CURRENT_ENDS.length];
                List<String> shortWords = tokenize(shortPhrase);
                List<String> longWords = tokenize(longPhrase);
                addTransitions(seedOrder2, shortWords, 2, 2, false);
                addTransitions(seedOrder3, shortWords, 3, 2, false);
                addTransitions(seedOrder2, longWords, 2, 2, false);
                addTransitions(seedOrder3, longWords, 3, 2, false);
                addTransitions(legacySeedOrder3, shortWords, 3, 1,
                        false);
                addTransitions(legacySeedOrder3, longWords, 3, 1,
                        false);
            }
        }
        for (int i = 0; i < CLAUDE_SEED.length; i++) {
            List<String> words = tokenize(CLAUDE_SEED[i]);
            addTransitions(seedOrder2, words, 2, 1, false);
            addTransitions(seedOrder3, words, 3, 1, false);
        }
        // Gabarits Claude adaptés, échantillonnés pour rester léger.
        int made = 0;
        for (int i = 0; i < CLAUDE_OPENINGS.length && made < 240;
                i++) {
            for (int j = 0; j < CLAUDE_MIDDLES.length
                    && made < 240; j++) {
                for (int k = 0; k < CLAUDE_ENDINGS.length
                        && made < 240; k++) {
                    if ((i + j + k) % 3 != 0) continue;
                    List<String> words = tokenize(
                            CLAUDE_OPENINGS[i] + " "
                                    + CLAUDE_MIDDLES[j] + " "
                                    + CLAUDE_ENDINGS[k]);
                    addTransitions(seedOrder2, words, 2, 1, false);
                    addTransitions(seedOrder3, words, 3, 1, false);
                    made++;
                }
            }
        }
    }

    private static final String[] CURRENT_SEED = {
            "salut ça va bien et toi",
            "je vais bien merci et toi",
            "aujourd'hui il fait beau dehors",
            "je regarde un film ce soir",
            "tu veux jouer avec moi",
            "je suis content de te parler",
            "on se parle demain matin",
            "je ne sais pas encore",
            "c'est une bonne idée ça",
            "tu as raison je crois",
            "je préfère rester à la maison",
            "on va manger une pizza",
            "j'aime bien la musique douce",
            "tu écoutes quoi en ce moment",
            "je joue à un jeu vidéo",
            "c'est trop bien ce truc",
            "je suis un peu fatigué ce soir",
            "demain je me lève tôt",
            "tu peux me raconter une blague",
            "je ris toujours à tes blagues",
            "on a bien rigolé hier",
            "je te réponds tout de suite",
            "attends je regarde mon téléphone",
            "j'ai reçu plein de messages",
            "tu as vu le dernier épisode",
            "je finis mon travail et je rentre",
            "on part en vacances bientôt",
            "j'adore les chats et les chiens",
            "le soleil brille sur la ville",
            "je bois un verre d'eau",
            "tu veux un café ou un thé",
            "je code une nouvelle fonction",
            "ça marche enfin c'est génial",
            "il y a un petit bug ici",
            "je corrige ça tout de suite",
            "on teste la nouvelle version",
            "tu es mon meilleur ami",
            "je te fais confiance tu sais",
            "merci pour ton aide précieuse",
            "de rien avec grand plaisir",
            "je pense à toi souvent",
            "tu me manques un peu",
            "on se voit ce week end",
            "je prépare un bon repas",
            "c'est délicieux merci beaucoup",
            "je vais courir dans le parc",
            "le sport ça fait du bien",
            "je lis un livre passionnant",
            "tu connais cette chanson là",
            "je chante sous la douche",
            "on danse comme des fous",
            "je rêve de voyager loin",
            "la mer est calme aujourd'hui",
            "je regarde les étoiles ce soir",
            "tu as un beau sourire",
            "je suis fier de toi",
            "on avance petit à petit",
            "chaque jour je progresse un peu",
            "je retiens tout ce que tu dis",
            "parle moi de ta journée",
            "raconte moi un souvenir drôle",
            "je t'écoute je suis là",
            "prends ton temps tranquille",
            "respire un coup ça va aller",
            "je suis là si tu veux",
            "on trouve une solution ensemble",
            "c'est pas grave on recommence",
            "tu apprends vite c'est impressionnant",
            "je grandis à chaque phrase",
            "tes mots me rendent plus fort",
            "je parle comme un petit robot",
            "bientôt je parlerai comme toi",
            "continue de me parler souvent",
            "j'aime nos discussions du soir",
            "tu es gentil avec moi",
            "je garde tes secrets précieusement",
            "tout reste sur ton téléphone",
            "personne ne lit nos phrases",
            "c'est notre petit coin à nous",
            "allez on y va ensemble",
            "bonne nuit dors bien fort",
            "à demain mon ami robot",
            "je veille pendant que tu dors",
            "le matin je suis en forme",
            "un nouveau jour commence bien"
    };
    private static final String[] CLAUDE_SEED = {
            "salut comment ça va aujourd'hui",
            "chaque jour est une nouvelle chance d'avancer",
            "je préfère faire les choses calmement",
            "tu as bien travaillé aujourd'hui bravo",
            "parfois il faut juste respirer un grand coup",
            "je vais ranger ma chambre ce soir",
            "demain je réviserai mes leçons tranquillement",
            "les maths deviennent plus faciles avec la pratique",
            "j'aime écouter de la musique quand je travaille",
            "un bon film peut changer toute la soirée",
            "les jeux vidéo sont encore meilleurs entre amis",
            "faire du sport donne plein d'énergie",
            "un bon repas réconforte toujours",
            "les animaux comprennent beaucoup de choses",
            "la technologie avance très vite en ce moment",
            "l'intelligence artificielle reste un outil à bien utiliser",
            "voyager ouvre l'esprit et crée des souvenirs",
            "la famille compte énormément dans la vie",
            "les vrais amis sont là dans les moments difficiles",
            "rire un bon coup fait toujours du bien",
            "je suis un peu fatigué mais ça va aller",
            "une pause courte peut tout débloquer",
            "le sommeil aide la mémoire à bien travailler",
            "boire de l'eau régulièrement c'est important",
            "je veux apprendre quelque chose de nouveau",
            "les petits progrès finissent par devenir grands",
            "il ne faut pas abandonner au premier obstacle",
            "chaque erreur apprend quelque chose d'utile",
            "le matin je préfère commencer doucement",
            "le soir je prépare la journée du lendemain",
            "je note mes idées avant de les oublier",
            "la patience est une force tranquille",
            "on peut toujours recommencer plus simplement",
            "je crois en mes capacités même quand c'est dur",
            "les habitudes se construisent jour après jour",
            "je découpe les gros projets en petites étapes",
            "le temps passe vite quand on est concentré",
            "parler avec quelqu'un aide à y voir clair",
            "je garde le sourire même les jours compliqués",
            "la curiosité rend la vie plus intéressante",
            "lire quelques pages le soir me détend",
            "la nature fait du bien au moral",
            "marcher un peu éclaircit les idées",
            "je préfère la qualité à la quantité",
            "un compliment sincère peut illuminer une journée",
            "être gentil ne coûte rien et change beaucoup",
            "je suis fier de ce que j'ai accompli",
            "demain sera peut-être plus simple qu'aujourd'hui",
            "je fais de mon mieux et c'est déjà bien",
            "les rêves demandent du travail mais valent le coup",
            "apprendre une langue ouvre plein de portes",
            "la musique peut raconter ce que les mots ne disent pas",
            "un match entre amis reste un bon souvenir",
            "cuisiner soi-même a un goût particulier",
            "les chats ont un talent pour dormir partout",
            "les chiens sont fidèles et toujours contents",
            "regarder les étoiles rend humble et rêveur",
            "la pluie peut aussi être agréable à écouter",
            "le soleil du matin donne envie de bouger",
            "je termine ce que je commence quand je peux",
            "demander de l'aide n'est pas une faiblesse",
            "écouter vraiment quelqu'un est un cadeau rare",
            "je choisis mes batailles avec soin",
            "le calme intérieur se travaille comme un muscle",
            "chaque semaine apporte son lot de surprises",
            "je note trois bonnes choses chaque soir",
            "la gratitude change le regard sur la journée",
            "un projet passionnant fait oublier l'heure",
            "mieux vaut fait que parfait dans bien des cas",
            "je commence par le plus simple pour lancer la machine",
            "les retards se rattrapent un par un",
            "je me pardonne les jours sans énergie",
            "avancer lentement reste avancer quand même",
            "je protège mon temps comme un trésor",
            "dire non parfois permet de dire oui à l'essentiel",
            "la confiance se gagne par de petites preuves",
            "je célèbre les petites victoires sans attendre",
            "un bon sommeil vaut mieux qu'une nuit blanche",
            "je prépare mes affaires la veille au soir",
            "la simplicité rend beaucoup de choses plus belles",
            "je garde toujours un peu de temps pour moi",
            "les idées viennent souvent en marchant",
            "écrire aide à mettre de l'ordre dans la tête",
            "je relis mes notes avant un contrôle important",
            "pratiquer un peu chaque jour change tout",
            "la motivation suit souvent l'action et pas l'inverse",
            "je transforme mes envies en plans concrets",
            "un environnement rangé aide l'esprit à se ranger",
            "je respire lentement quand le stress monte",
            "les bons moments méritent d'être savourés",
            "je dis merci plus souvent qu'avant",
            "chaque personne avance à son propre rythme",
            "comparer son chemin aux autres ne sert à rien",
            "je me concentre sur ce que je contrôle",
            "les grandes choses commencent par un premier pas",
            "je garde mes promesses envers moi-même",
            "la discipline douce vaut mieux que la force",
            "je termine la journée en préparant demain",
            "un esprit reposé trouve de meilleures idées",
            "les souvenirs se créent dans les moments simples",
            "je prends soin de mon corps chaque jour",
            "bouger un peu vaut mieux que rester assis",
            "je bois un verre d'eau avant de travailler",
            "la lumière du jour aide à rester éveillé",
            "je limite les écrans avant de dormir",
            "un carnet et un crayon suffisent pour commencer",
            "je transforme les corvées en petits défis",
            "gagner contre soi-même est la plus belle victoire",
            "je reste curieux de tout ce qui m'entoure",
            "poser des questions est le début du savoir",
            "je vérifie avant de croire une information",
            "les faits comptent plus que les impressions",
            "je préfère comprendre plutôt que réciter",
            "expliquer aux autres aide à vraiment apprendre",
            "je garde l'esprit ouvert aux idées nouvelles",
            "le doute honnête fait partie de l'intelligence",
            "je change d'avis quand les preuves changent",
            "la logique et l'imagination font bon ménage",
            "je dessine mes idées quand les mots bloquent",
            "une bonne question vaut parfois dix réponses",
            "je prends le temps de réfléchir avant d'agir",
            "les décisions importantes méritent une nuit de recul",
            "je pèse le pour et le contre calmement",
            "choisir c'est aussi renoncer à autre chose",
            "le résultat suit souvent l'effort régulier",
            "je note ce qui fonctionne pour le refaire",
            "analyser ses erreurs sans se juger fait grandir",
            "je reste bienveillant envers moi-même",
            "la perfection bloque plus qu'elle n'aide",
            "je publie puis j'améliore ensuite",
            "chaque version peut être meilleure que la précédente",
            "je demande des retours pour progresser plus vite",
            "écouter les critiques utiles demande du courage",
            "je sépare les faits des émotions quand je décide",
            "un plan simple exécuté bat un plan parfait abandonné",
            "je protège mes matinées pour l'essentiel",
            "les notifications peuvent attendre un moment",
            "je termine une chose avant d'en ouvrir trois autres",
            "je regroupe les petites corvées ensemble",
            "préparer la veille rend le matin plus doux",
            "je range au fur et à mesure sans y penser",
            "un espace propre invite à travailler",
            "je garde seulement ce qui me sert vraiment",
            "donner ce qui ne sert plus fait de la place",
            "je simplifie mes routines pour les tenir",
            "les rituels du matin donnent le ton de la journée",
            "je commence toujours par un verre d'eau",
            "je visualise la journée réussie avant de commencer",
            "l'énergie monte quand on bouge un peu",
            "je fais des pauses avant d'être épuisé",
            "le repos fait partie du travail sérieux",
            "je dors assez pour apprendre correctement",
            "les rêves de la nuit mélangent les idées du jour",
            "je me lève avec une intention claire",
            "je laisse le téléphone loin pendant le petit déjeuner",
            "manger lentement aide à apprécier le repas",
            "je cuisine des plats simples mais bons",
            "les légumes frais donnent de l'énergie durable",
            "un dessert de temps en temps fait plaisir",
            "je partage les bons moments autour d'une table",
            "les discussions en famille créent des souvenirs",
            "je téléphone aux gens que j'aime régulièrement",
            "un message gentil peut changer une journée",
            "je remercie ceux qui m'aident sans attendre",
            "la politesse ouvre beaucoup de portes",
            "sourire à quelqu'un est un petit cadeau gratuit",
            "je respecte le temps des autres comme le mien",
            "arriver à l'heure montre du respect",
            "tenir parole construit la confiance durablement",
            "je m'excuse sincèrement quand je me trompe",
            "pardonner libère plus celui qui pardonne",
            "les conflits se règlent mieux en parlant calmement",
            "écouter avant de répondre évite les malentendus",
            "je cherche à comprendre avant de juger",
            "chaque personne traverse des batailles invisibles",
            "la bienveillance rend le monde plus vivable",
            "je célèbre les réussites des autres sans jalousie",
            "apprendre des autres accélère la progression",
            "un mentor peut faire gagner des années",
            "je transmets ce que j'apprends quand je peux",
            "enseigner oblige à clarifier sa pensée",
            "les livres sont des conversations avec le passé",
            "je lis un peu chaque jour sans exception",
            "les histoires nourrissent l'imagination durablement",
            "un bon roman fait voyager sans bouger",
            "la poésie dit beaucoup en peu de mots",
            "je note les phrases qui me touchent vraiment",
            "écrire un journal aide à se connaître",
            "relire son journal montre le chemin parcouru",
            "je garde une trace de mes idées importantes",
            "les souvenirs écrits traversent le temps",
            "photographier les moments simples les rend précieux",
            "je regarde parfois le ciel sans raison précise",
            "les nuages dessinent des formes amusantes",
            "le vent frais réveille mieux qu'un café",
            "marcher dans la nature recharge les batteries",
            "les arbres racontent des histoires silencieuses",
            "protéger la planète commence par de petits gestes",
            "recycler devient vite une habitude naturelle",
            "je répare avant de jeter quand c'est possible",
            "acheter moins mais mieux change beaucoup",
            "l'argent bien géré apporte de la tranquillité",
            "épargner un peu chaque mois rassure vraiment",
            "je note mes dépenses pour y voir clair",
            "un budget simple évite les mauvaises surprises",
            "investir dans ses compétences rapporte toujours",
            "le temps est la ressource la plus précieuse",
            "je dépense mon attention avec autant de soin",
            "les écrans doivent rester des outils pas des maîtres",
            "je choisis mes applications au lieu de les subir",
            "coder apprend à découper les problèmes complexes",
            "un programme simple et fiable vaut de l'or",
            "tester souvent évite les gros bugs tardifs",
            "commenter son code aide le futur soi",
            "les noms clairs rendent le code lisible",
            "débugger patiemment fait partie du métier",
            "chaque bug corrigé apprend quelque chose",
            "je sauvegarde mon travail régulièrement sans faute",
            "les versions permettent de revenir en arrière",
            "automatiser les corvées libère du temps précieux",
            "un bon outil multiplie les capacités humaines",
            "la robotique avance à pas de géant",
            "les modèles locaux protègent la vie privée",
            "garder ses données chez soi rassure beaucoup",
            "la transparence rend la technologie plus acceptable",
            "comprendre comment ça marche change le regard",
            "je préfère les solutions simples et robustes",
            "la complexité doit toujours se justifier",
            "mesurer avant d'optimiser évite de deviner",
            "les chiffres racontent une histoire à interpréter",
            "une moyenne peut cacher de grandes différences",
            "les probabilités aident à décider sous incertitude",
            "le hasard fait partie du jeu et de la vie",
            "la résilience se construit dans les épreuves",
            "tomber n'est pas grave si on se relève",
            "chaque échec contient une leçon cachée",
            "je transforme les obstacles en entraînement",
            "la persévérance finit souvent par ouvrir des portes",
            "les champions s'entraînent quand personne ne regarde",
            "le talent sans travail reste un potentiel",
            "je répète les bases jusqu'à les maîtriser",
            "la technique libère la créativité ensuite",
            "improviser demande beaucoup de préparation cachée",
            "je joue pour le plaisir avant le score",
            "perdre une partie apprend à mieux gagner",
            "les jeux de société rassemblent les générations",
            "une devinette bien posée fait réfléchir tout le monde",
            "les échecs apprennent à penser plusieurs coups devant",
            "je garde mon calme quand la partie se complique",
            "un bon joueur respecte ses adversaires toujours",
            "s'entraîner ensemble rend tout le monde meilleur",
            "le sport enseigne la discipline et le respect",
            "courir le matin donne une énergie incroyable",
            "la musculation demande de la régularité patiente",
            "s'étirer évite bien des douleurs inutiles",
            "le corps envoie des signaux à écouter",
            "je dors mieux après une journée active",
            "l'équilibre entre effort et repos est essentiel",
            "je bois de l'eau pendant l'entraînement toujours",
            "les progrès sportifs se mesurent sur des mois",
            "je fête chaque record personnel même petit",
            "la santé est le premier des trésors",
            "prévenir vaut mieux que guérir dans presque tout",
            "je consulte quand quelque chose m'inquiète vraiment",
            "le mental influence le corps plus qu'on croit",
            "respirer profondément calme le système nerveux",
            "méditer quelques minutes recentre l'attention durablement",
            "le silence peut être très reposant parfois",
            "je savoure les moments sans rien faire",
            "ne rien faire est aussi une activité valable",
            "l'ennui fait naître des idées originales",
            "les enfants inventent des mondes entiers facilement",
            "garder son âme d'enfant rend la vie légère",
            "jouer n'est pas réservé aux petits",
            "la créativité se nourrit de curiosité quotidienne",
            "chanter sous la douche met de bonne humeur",
            "danser seul dans sa chambre fait un bien fou",
            "les concerts créent une énergie collective unique",
            "un refrain peut rester en tête toute la journée",
            "les instruments demandent patience et régularité",
            "pratiquer dix minutes vaut mieux que rien",
            "la musique classique aide certains à se concentrer",
            "les paroles d'une chanson peuvent consoler",
            "je découvre de nouveaux artistes chaque semaine",
            "partager une playlist est une forme d'amitié",
            "le cinéma raconte des vies entières en deux heures",
            "un bon scénario tient en haleine jusqu'au bout",
            "les effets spéciaux ne remplacent pas une histoire",
            "regarder un film en famille crée des rituels",
            "les séries se savourent mieux sans excès",
            "lire le livre avant le film change l'expérience",
            "les documentaires ouvrent des mondes inconnus",
            "apprendre en regardant reste apprendre quand même",
            "je note les films que je veux voir",
            "un classique mérite parfois une seconde chance",
            "les voyages en train ont un charme particulier",
            "préparer un sac léger rend le voyage agréable",
            "découvrir une ville à pied révèle ses secrets",
            "goûter la cuisine locale fait partie du voyage",
            "les langues étrangères ouvrent des conversations nouvelles",
            "un sourire traverse toutes les frontières facilement",
            "voyager lentement permet de vraiment voir",
            "les cartes papier ont encore leur utilité",
            "se perdre parfois mène aux plus belles découvertes",
            "rentrer chez soi après un voyage fait du bien",
            "les souvenirs de voyage durent plus que les objets",
            "je photographie les détails plutôt que les foules",
            "le lever du soleil vaut le réveil matinal",
            "les montagnes rappellent notre petite taille",
            "la mer apaise presque tout le monde",
            "écouter les vagues rend la respiration plus lente",
            "nager est un sport complet et doux",
            "le sable chaud entre les orteils fait sourire",
            "les forêts sentent bon après la pluie",
            "observer les oiseaux demande de la patience tranquille",
            "les saisons rythment la vie sans qu'on y pense",
            "l'automne colore les arbres en or",
            "l'hiver invite aux boissons chaudes et aux plaids",
            "le printemps redonne envie de tout recommencer",
            "l'été rallonge les soirées entre amis",
            "chaque saison a ses petits bonheurs propres",
            "la météo influence l'humeur plus qu'on l'admet",
            "un parapluie oublié garantit presque la pluie",
            "le brouillard transforme les rues familières",
            "la neige rend les bruits plus doux",
            "un orage d'été impressionne toujours un peu",
            "regarder les étoiles filantes fait rêver",
            "la lune change de visage chaque semaine",
            "les planètes tournent sans jamais se presser",
            "l'univers est immense et nous sommes curieux",
            "la science avance question après question",
            "chaque réponse ouvre trois nouvelles questions",
            "expérimenter vaut mieux que supposer longtemps",
            "les mesures précises évitent les débats stériles",
            "un graphique clair vaut un long discours",
            "les statistiques demandent toujours du contexte",
            "corrélation ne veut pas dire causalité",
            "je vérifie les sources avant de partager",
            "les rumeurs voyagent plus vite que les faits",
            "prendre du recul avant de réagir évite des regrets",
            "les réseaux sociaux montrent des vies retouchées",
            "comparer sa coulisse aux scènes des autres trompe",
            "je limite mon temps d'écran consciemment",
            "les vraies conversations valent mille notifications",
            "regarder quelqu'un dans les yeux crée du lien",
            "les silences partagés peuvent être confortables",
            "rire ensemble soude les amitiés durablement",
            "les souvenirs communs sont un ciment précieux",
            "je garde contact avec mes anciens amis",
            "les nouvelles rencontres élargissent le monde",
            "chaque personne peut nous apprendre quelque chose",
            "écouter une histoire de vie enrichit toujours",
            "les grands-parents racontent un monde disparu",
            "transmettre ses souvenirs est un devoir doux",
            "les traditions familiales créent des repères rassurants",
            "fêter les petites choses rend la vie festive",
            "un gâteau maison bat souvent la pâtisserie",
            "partager un repas crée plus que de la nourriture",
            "je remercie le cuisinier à chaque fois",
            "apprendre une recette par cœur rend fier",
            "les épices transforment les plats les plus simples",
            "un petit déjeuner tranquille lance bien la journée",
            "le goûter reste un plaisir d'enfant assumé",
            "boire un thé chaud apaise les soirées",
            "le chocolat a des pouvoirs presque magiques",
            "les fruits de saison ont le meilleur goût",
            "manger varié entretient le corps et l'esprit",
            "je cuisine plus souvent qu'avant et j'aime ça",
            "rater une recette apprend autant que réussir",
            "les restes bien utilisés évitent le gaspillage",
            "planifier les repas simplifie les courses",
            "je vais au marché quand je peux",
            "les produits frais changent tout en cuisine",
            "un couteau bien aiguisé rend la cuisine agréable",
            "ranger la cuisine au fur et à mesure aide",
            "la vaisselle faite tout de suite ne s'accumule pas",
            "une maison rangée apaise l'esprit fatigué",
            "je fais mon lit chaque matin sans réfléchir",
            "les petites routines créent de grands effets",
            "commencer la journée par une victoire simple motive",
            "je choisis mes vêtements la veille parfois",
            "préparer son sac évite les courses du matin",
            "arriver en avance permet de respirer un peu",
            "les trajets peuvent devenir des moments d'apprentissage",
            "écouter un podcast en marchant fait passer le temps",
            "je révise mes leçons dans les transports",
            "observer les gens inspire des histoires imaginaires",
            "chaque visage croisé cache une vie entière",
            "la ville regorge de détails invisibles pressés",
            "marcher lentement révèle ce que courir cache",
            "je prends parfois un chemin différent exprès",
            "changer de routine réveille le cerveau endormi",
            "essayer un nouveau plat chaque mois amuse",
            "apprendre un mot nouveau chaque jour enrichit",
            "les dictionnaires sont des trésors sous-estimés",
            "jouer avec les mots rend l'esprit plus vif",
            "les contrepèteries demandent une oreille attentive",
            "un bon jeu de mots fait rire ou soupirer",
            "l'humour désamorce beaucoup de tensions inutiles",
            "rire de soi-même est une grande force",
            "les blagues nulles ont leur charme particulier",
            "raconter une histoire demande du rythme et des silences",
            "les conteurs captivent sans aucun effet spécial",
            "imaginer la suite d'un film est un jeu amusant",
            "les fins ouvertes laissent l'esprit travailler",
            "je préfère les héros imparfaits et humains",
            "les méchants intéressants ont des raisons compréhensibles",
            "une bonne histoire parle toujours un peu de nous",
            "les mythes anciens expliquent les peurs éternelles",
            "chaque culture raconte le monde à sa façon",
            "apprendre l'histoire évite de répéter les erreurs",
            "les musées conservent la mémoire collective précieusement",
            "visiter une exposition change le regard durablement",
            "l'art provoque des émotions sans mode d'emploi",
            "créer quelque chose de ses mains rend fier",
            "le bricolage apprend la patience et la précision",
            "réparer un objet prolonge son histoire avec nous",
            "les outils bien rangés font gagner du temps",
            "mesurer deux fois couper une fois reste sage",
            "un plan dessiné évite bien des erreurs",
            "les projets manuels reposent l'esprit numérique",
            "jardiner apprend le rythme lent des saisons",
            "voir pousser ce qu'on a planté émerveille",
            "les plantes d'intérieur rendent une pièce vivante",
            "arroser ses plantes devient un rituel apaisant",
            "la terre sous les ongles connecte au réel",
            "les abeilles travaillent pour tout l'écosystème",
            "protéger les insectes protège notre nourriture",
            "chaque geste écologique compte même petit",
            "trier ses déchets devient vite automatique",
            "éviter le plastique inutile demande juste de l'attention",
            "une gourde remplace des centaines de bouteilles",
            "marcher plutôt que conduire fait double bénéfice",
            "le vélo rend les trajets quotidiens joyeux",
            "les transports en commun permettent de lire",
            "partager les trajets crée des conversations inattendues",
            "je laisse ma place quand quelqu'un en a besoin",
            "la courtoisie rend les lieux publics plus doux",
            "tenir une porte coûte deux secondes seulement",
            "dire bonjour change l'ambiance d'une pièce",
            "les petits gestes répétés construisent une réputation",
            "être fiable vaut plus qu'être brillant",
            "la constance impressionne plus que les éclats",
            "je termine ce que je promets aux autres",
            "prévenir quand on a du retard respecte autrui",
            "s'excuser vite désamorce la plupart des conflits",
            "reconnaître ses torts demande un vrai courage",
            "le pardon libère celui qui le donne",
            "garder rancune fatigue plus que pardonner",
            "les relations demandent de l'entretien régulier",
            "écouter sans interrompre est un art rare",
            "poser des questions montre un intérêt sincère",
            "se souvenir des détails touche les gens",
            "noter les anniversaires évite les oublis vexants",
            "un petit cadeau réfléchi bat un gros cadeau générique",
            "offrir du temps est souvent le plus beau cadeau",
            "les expériences partagées durent plus que les objets",
            "je collectionne les moments plutôt que les choses",
            "les photos anciennes font revivre les émotions",
            "classer ses souvenirs permet de les retrouver",
            "écrire à la main ralentit et clarifie la pensée",
            "une lettre reçue par la poste fait toujours plaisir",
            "les cartes postales voyagent lentement mais sûrement",
            "je garde les tickets des beaux moments vécus",
            "un carnet de voyage devient un trésor personnel",
            "relire ses notes anciennes montre l'évolution accomplie",
            "je mesure mes progrès par rapport à hier",
            "le seul concurrent valable est soi-même hier",
            "chaque jour offre une page blanche nouvelle",
            "écrire son histoire demande des choix quotidiens",
            "les décisions d'aujourd'hui sculptent demain lentement",
            "je plante des graines dont je verrai les fruits",
            "la patience transforme les efforts en résultats",
            "rien de grand ne se construit en un jour",
            "les cathédrales ont pris des générations entières",
            "je protège mon futur moi par mes choix présents",
            "remercier son passé soi pour ses efforts motive",
            "chaque version de nous mérite de la bienveillance",
            "grandir signifie aussi changer d'avis parfois",
            "les certitudes d'hier deviennent les questions d'aujourd'hui",
            "rester curieux garde l'esprit jeune longtemps",
            "apprendre n'a pas d'âge limite connu",
            "le cerveau aime les défis à sa mesure",
            "sortir de sa zone de confort fait grandir",
            "un peu d'inconfort signale souvent un progrès",
            "découper un défi le rend soudain faisable",
            "célébrer chaque étape entretient la motivation durablement",
            "les récompenses simples fonctionnent étonnamment bien",
            "je m'offre une pause après l'effort fourni",
            "associer plaisir et habitude aide à tenir",
            "la musique transforme les corvées en moments supportables",
            "travailler vingt-cinq minutes concentré change tout",
            "les pauses régulières protègent la concentration durablement",
            "regarder au loin repose les yeux fatigués",
            "cligner des yeux devant les écrans aide vraiment",
            "une bonne posture évite bien des douleurs",
            "régler sa chaise prend une minute utile",
            "la lumière naturelle reste la meilleure alliée",
            "aérer sa chambre améliore le sommeil nocturne",
            "une chambre fraîche favorise l'endormissement rapide",
            "les rituels du soir signalent au cerveau de ralentir",
            "lire avant de dormir vaut mieux que scroller",
            "noter ses soucis les sort de la tête",
            "préparer demain le soir libère l'esprit",
            "les rêves mélangent souvenirs et imagination librement",
            "se souvenir de ses rêves demande de les noter vite",
            "le réveil doux rend la matinée plus agréable",
            "étirer son corps au réveil fait un bien fou",
            "un grand verre d'eau relance la machine",
            "la lumière du matin règle l'horloge interne",
            "sortir marcher tôt donne le ton de la journée",
            "une journée réussie tient souvent à peu de choses",
            "dire non protège les oui importants",
            "les urgences des autres ne sont pas toujours les nôtres",
            "je réponds aux messages par lots réguliers",
            "couper les notifications rend l'esprit plus libre",
            "le mode avion temporaire est un vrai luxe",
            "les moments sans écran se savourent différemment",
            "regarder par la fenêtre repose le cerveau saturé",
            "le silence choisi n'a rien de vide",
            "je m'ennuie parfois volontairement pour créer",
            "les idées arrivent souvent sous la douche",
            "marcher sans écouteurs laisse l'esprit vagabonder",
            "observer les nuages est une méditation gratuite",
            "le temps libre non planifié a une grande valeur",
            "je garde des marges dans mon emploi du temps",
            "les imprévus font partie de toutes les journées",
            "un plan flexible survit mieux à la réalité",
            "la souplesse est une forme de force tranquille",
            "je révise mes plans chaque semaine calmement",
            "le dimanche soir prépare la semaine en douceur",
            "bilan honnête vaut mieux que culpabilité stérile",
            "noter ses victoires entretient la confiance durablement",
            "les échecs notés deviennent des leçons utilisables",
            "je demande feedback avant d'être bloqué longtemps",
            "un regard extérieur voit nos angles morts",
            "collaborer multiplie les idées et les énergies",
            "expliquer le pourquoi motive plus que l'ordre",
            "la confiance se prouve par la régularité",
            "tenir ses engagements construit une réputation solide",
            "la transparence évite les malentendus coûteux",
            "documenter ses décisions aide les futurs soi",
            "automatiser libère du temps pour l'humain",
            "les outils doivent servir les gens pas l'inverse",
            "je choisis la simplicité chaque fois que possible",
            "moins mais mieux reste un excellent principe",
            "l'essentiel se cache souvent dans peu de choses",
            "trier régulièrement évite l'accumulation silencieuse",
            "chaque objet gardé doit mériter sa place",
            "le vide visuel apaise l'esprit encombré",
            "je range cinq minutes chaque soir systématiquement",
            "les petites maintenances évitent les gros chantiers",
            "réparer tôt coûte moins cher que réparer tard",
            "entretenir ses affaires prolonge leur vie utile",
            "la qualité se paie une fois la médiocrité souvent",
            "acheter d'occasion peut être malin et écologique",
            "louer plutôt qu'acheter convient aux usages rares",
            "partager les outils entre voisins crée du lien",
            "les bibliothèques sont des trésors publics magnifiques",
            "emprunter avant d'acheter permet de tester",
            "les services publics rendent la vie collective possible",
            "respecter les espaces communs profite à tous",
            "laisser un endroit plus propre qu'on l'a trouvé",
            "les petits civismes construisent les grandes sociétés",
            "voter est un droit qui se protège en l'exerçant",
            "s'informer demande de croiser plusieurs sources fiables",
            "les titres seuls ne racontent jamais tout",
            "lire l'article entier change souvent l'opinion",
            "les émotions fortes signalent de ralentir avant de partager",
            "vérifier une image prend parfois dix secondes",
            "les fausses nouvelles exploitent nos biais connus",
            "le doute méthodique protège des manipulations grossières",
            "comprendre les biais aide à mieux décider",
            "notre cerveau prend des raccourcis parfois trompeurs",
            "les premières impressions méritent d'être révisées",
            "juger lentement laisse la place aux faits",
            "écouter l'autre camp enrichit la réflexion personnelle",
            "débattre des idées sans attaquer les personnes",
            "changer d'avis face aux preuves est une force",
            "l'humilité intellectuelle rend plus intelligent paradoxalement",
            "savoir qu'on ne sait pas ouvre l'apprentissage",
            "les experts aussi peuvent se tromper parfois",
            "la science se corrige elle-même avec le temps",
            "chaque génération hérite et transmet un savoir",
            "enseigner aux enfants prépare l'avenir collectif",
            "la patience avec les débutants fait grandir tout le monde",
            "encourager un effort vaut mieux que louer un talent",
            "les progrès visibles motivent plus que les discours",
            "décomposer une compétence la rend enseignable facilement",
            "la pratique délibérée cible précisément les faiblesses",
            "répéter sans réfléchir plafonne rapidement les progrès",
            "varier les exercices entretient l'attention et la mémoire",
            "dormir consolide ce qu'on a appris la veille",
            "réviser espacé bat le bachotage de dernière minute",
            "tester sa mémoire la renforce plus que relire",
            "expliquer à voix haute révèle les trous de compréhension",
            "les schémas aident à voir les relations complexes",
            "dessiner un problème le rend souvent plus simple",
            "les exemples concrets ancrent les idées abstraites",
            "une bonne analogie éclaire un sujet obscur",
            "les questions naïves révèlent parfois l'essentiel caché",
            "pourquoi cinq fois mène souvent à la racine",
            "définir le problème est la moitié de la solution",
            "les contraintes stimulent souvent la créativité réelle",
            "un cadre clair libère paradoxalement l'imagination",
            "les délais raisonnables forcent à finir enfin",
            "perfectionner indéfiniment empêche de livrer quoi que ce soit",
            "une première version imparfaite vaut mieux qu'aucune",
            "itérer vite apprend plus que planifier longtemps",
            "les retours réels valent toutes les hypothèses",
            "observer les utilisateurs révèle les vrais besoins",
            "simplifier demande plus de travail que compliquer",
            "retirer des fonctions peut améliorer un produit",
            "chaque option ajoutée coûte de l'attention utilisateur",
            "les défauts bien choisis aident la majorité silencieuse",
            "accessibilité profite finalement à tout le monde",
            "penser aux cas limites évite les surprises désagréables",
            "tester les erreurs autant que les succès",
            "les messages d'erreur clairs réduisent la frustration",
            "guider plutôt que punir rend les outils agréables",
            "la confiance des utilisateurs se perd très vite",
            "remercier publiquement motive plus qu'on ne croit",
            "reformuler montre qu'on a vraiment compris l'autre",
            "ne pas risquer ce qu'on ne peut pas perdre",
            "parler à un ami soulage plus qu'on l'imagine",
            "enseigner ce qu'on vient d'apprendre le consolide",
            "parler en je évite de braquer l'autre",
            "savoir ce qu'on veut avant de négocier aide",
            "les coachs voient ce qu'on ne voit plus",
            "hier ne décide pas de demain sauf si on le laisse",
            "chanter libère des tensions qu'on ignorait porter",
            "les abonnements oubliés coûtent plus qu'on imagine",
            "les enfants grandissent plus vite qu'on ne l'imagine",
            "on peut honorer son passé sans y rester prisonnier",
            "le flow signale les activités qui nous correspondent",
            "déléguer ce qu'on fait mal libère pour l'essentiel",
            "la madeleine de Proust existe pour chacun de nous",
            "on est souvent plus fort qu'on ne le croit",
            "les proches veulent aider quand on les laisse faire",
            "on ne sait jamais ce que traversent les autres",
            "un jardin se taille autant qu'il se plante",
            "savoir pourquoi on fait les choses guide les adaptations",
            "rester humble face à ce qu'on ignore encore",
            "les gens sentent quand on joue un rôle",
            "trouver les environnements où l'on peut être soi",
            "les relations saines amplifient qui nous sommes déjà",
            "savoir qu'on peut revenir donne des ailes",
            "on sous-estime l'impact de nos petites attentions",
            "dire je pense à toi coûte dix secondes",
            "bloquer du temps pour les gens qu'on aime",
            "souvent on continue bien au-delà des cinq minutes",
            "les étiquettes qu'on se colle limitent ou libèrent",
            "le code simple qu'on comprend bat le code malin opaque",
            "punir les erreurs avouées garantit qu'on les cachera",
            "on finit par croire ce que nos actes répètent",
            "demain on recommencera et c'est exactement le plan"
    };
    private static final String[] CURRENT_STARTS = {
            "je vais",
            "tu vas",
            "on va",
            "je veux",
            "je regarde",
            "tu regardes",
            "on regarde",
            "je joue",
            "tu joues",
            "je mange",
            "on mange",
            "je pars",
            "tu pars",
            "je reste",
            "on reste",
            "je préfère",
            "j'aime",
            "tu aimes"
    };
    private static final String[] CURRENT_MIDDLES = {
            "à la maison",
            "avec mes amis",
            "tranquillement",
            "ce soir",
            "demain matin",
            "sans me presser",
            "avec le sourire",
            "dans le calme",
            "près de la fenêtre",
            "sous le soleil"
    };
    private static final String[] CURRENT_ENDS = {
            "et ça me fait du bien",
            "comme toujours",
            "sans penser à rien",
            "et je suis content",
            "pour me reposer un peu",
            "avec toi si tu veux"
    };
    private static final String[] CLAUDE_OPENINGS = {
            "je pense que",
            "franchement je crois que",
            "pour moi",
            "aujourd'hui je sens que",
            "demain j'aimerais bien",
            "parfois je me dis que",
            "le plus important c'est que",
            "avec un peu de patience",
            "quand je suis motivé",
            "même quand c'est difficile"
    };
    private static final String[] CLAUDE_MIDDLES = {
            "chaque petit effort compte",
            "on avance mieux pas à pas",
            "une seule chose à la fois suffit",
            "le calme aide à réfléchir",
            "la régularité bat la motivation",
            "il faut aussi savoir se reposer",
            "les bonnes habitudes changent tout",
            "on apprend en essayant",
            "rien ne sert de tout faire d'un coup",
            "le début est souvent le plus dur"
    };
    private static final String[] CLAUDE_ENDINGS = {
            "et ça finit par payer",
            "sans se mettre la pression",
            "tranquillement mais sûrement",
            "et c'est déjà beaucoup",
            "même si ça prend du temps",
            "alors autant commencer maintenant",
            "avec le sourire si possible",
            "et demain on recommence"
    };
}
