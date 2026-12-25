package com.example.wacompanion;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mémoire locale de WA-Bot, adaptée du modèle TaskBot de Claude.
 *
 * Elle ne retient que ce que Vioue écrit directement à WA-Bot :
 * prénom, goûts, dégoûts, favoris, projets, humeur déclarée et
 * sujets récents. Jamais les conversations WhatsApp.
 * Tout est borné, corrigeable et oubliable sur demande.
 */
final class WaBotMemory {

    private static final int MAX_ITEMS = 24;
    private static final int MAX_RECENT_TOPICS = 8;

    static final class Result {
        final String reply;
        final boolean changed;
        final boolean learnedFact;

        Result(String reply, boolean changed, boolean learnedFact) {
            this.reply = reply;
            this.changed = changed;
            this.learnedFact = learnedFact;
        }
    }

    private String name = "";
    private String mood = "";
    private final ArrayList<String> likes = new ArrayList<String>();
    private final ArrayList<String> dislikes = new ArrayList<String>();
    private final ArrayList<String> favorites = new ArrayList<String>();
    private final ArrayList<String> projects = new ArrayList<String>();
    private final ArrayList<String> recentTopics =
            new ArrayList<String>();

    void load(JSONObject json) {
        name = "";
        mood = "";
        likes.clear();
        dislikes.clear();
        favorites.clear();
        projects.clear();
        recentTopics.clear();
        if (json == null) return;
        name = WaBotText.clean(json.optString("name", ""));
        mood = WaBotText.clean(json.optString("mood", ""));
        readList(json.optJSONArray("likes"), likes);
        readList(json.optJSONArray("dislikes"), dislikes);
        readList(json.optJSONArray("favorites"), favorites);
        readList(json.optJSONArray("projects"), projects);
        readList(json.optJSONArray("recentTopics"), recentTopics);
    }

    JSONObject exportJson() {
        JSONObject json = new JSONObject();
        try {
            json.put("name", name);
            json.put("mood", mood);
            json.put("likes", writeList(likes));
            json.put("dislikes", writeList(dislikes));
            json.put("favorites", writeList(favorites));
            json.put("projects", writeList(projects));
            json.put("recentTopics", writeList(recentTopics));
        } catch (JSONException ignored) {
            // Sauvegarde partielle plutôt qu'échec complet.
        }
        return json;
    }

    /**
     * Reprend les anciennes clés séparées de la 2.3 sans rien perdre.
     * Retourne true si quelque chose a été ajouté.
     */
    boolean mergeLegacy(String legacyName, String legacyLike,
                        String legacyDislike, String legacyFavorite,
                        String legacyMood, String legacyTopic) {
        boolean changed = false;
        if (name.isEmpty() && legacyName != null
                && !legacyName.trim().isEmpty()) {
            name = WaBotText.clean(legacyName);
            changed = true;
        }
        if (mood.isEmpty() && legacyMood != null
                && !legacyMood.trim().isEmpty()) {
            mood = WaBotText.clean(legacyMood);
            changed = true;
        }
        changed |= addIfMissing(likes, legacyLike);
        changed |= addIfMissing(dislikes, legacyDislike);
        changed |= addIfMissing(favorites, legacyFavorite);
        if (legacyTopic != null && !legacyTopic.trim().isEmpty()
                && !recentTopics.contains(legacyTopic.trim())) {
            addRecentTopic(legacyTopic.trim());
            changed = true;
        }
        return changed;
    }

    void clearAll() {
        name = "";
        mood = "";
        likes.clear();
        dislikes.clear();
        favorites.clear();
        projects.clear();
        recentTopics.clear();
    }

    boolean hasFacts() {
        return !name.isEmpty() || !mood.isEmpty() || !likes.isEmpty()
                || !dislikes.isEmpty() || !favorites.isEmpty()
                || !projects.isEmpty();
    }

    String getName() {
        return name;
    }

    String getMood() {
        return mood;
    }

    void setMood(String value) {
        mood = WaBotText.clean(value);
    }

    List<String> getLikes() {
        return new ArrayList<String>(likes);
    }

    List<String> getDislikes() {
        return new ArrayList<String>(dislikes);
    }

    List<String> getFavorites() {
        return new ArrayList<String>(favorites);
    }

    List<String> getProjects() {
        return new ArrayList<String>(projects);
    }

    String firstLike() {
        return likes.isEmpty() ? "" : likes.get(0);
    }

    String firstDislike() {
        return dislikes.isEmpty() ? "" : dislikes.get(0);
    }

    String firstFavorite() {
        return favorites.isEmpty() ? "" : favorites.get(0);
    }

    String latestTopic() {
        return recentTopics.isEmpty() ? "" : recentTopics.get(0);
    }

    void addRecentTopic(String topic) {
        if (topic == null || topic.trim().isEmpty()) return;
        String clean = topic.trim();
        recentTopics.remove(clean);
        recentTopics.add(0, clean);
        while (recentTopics.size() > MAX_RECENT_TOPICS) {
            recentTopics.remove(recentTopics.size() - 1);
        }
    }

    /** Score local d'une option pour l'aide au choix. */
    int affinityScore(String optionNormalized) {
        int score = 0;
        for (int i = 0; i < likes.size(); i++) {
            if (WaBotText.overlaps(optionNormalized,
                    WaBotText.normalize(likes.get(i)))) score += 3;
        }
        for (int i = 0; i < favorites.size(); i++) {
            if (WaBotText.overlaps(optionNormalized,
                    WaBotText.normalize(favorites.get(i)))) score += 4;
        }
        for (int i = 0; i < dislikes.size(); i++) {
            if (WaBotText.overlaps(optionNormalized,
                    WaBotText.normalize(dislikes.get(i)))) score -= 4;
        }
        for (int i = 0; i < projects.size(); i++) {
            if (WaBotText.overlaps(optionNormalized,
                    WaBotText.normalize(projects.get(i)))) score += 2;
        }
        return score;
    }

    List<String> affinityReasons(String optionNormalized) {
        ArrayList<String> reasons = new ArrayList<String>();
        for (int i = 0; i < likes.size(); i++) {
            if (WaBotText.overlaps(optionNormalized,
                    WaBotText.normalize(likes.get(i)))) {
                reasons.add("tu aimes « " + likes.get(i) + " »");
            }
        }
        for (int i = 0; i < favorites.size(); i++) {
            if (WaBotText.overlaps(optionNormalized,
                    WaBotText.normalize(favorites.get(i)))) {
                reasons.add("c'est un de tes favoris : « "
                        + favorites.get(i) + " »");
            }
        }
        for (int i = 0; i < dislikes.size(); i++) {
            if (WaBotText.overlaps(optionNormalized,
                    WaBotText.normalize(dislikes.get(i)))) {
                reasons.add("tu n'aimes pas « " + dislikes.get(i) + " »");
            }
        }
        for (int i = 0; i < projects.size(); i++) {
            if (WaBotText.overlaps(optionNormalized,
                    WaBotText.normalize(projects.get(i)))) {
                reasons.add("ça rejoint ton projet « "
                        + projects.get(i) + " »");
            }
        }
        return reasons;
    }

    /**
     * Comprend un fait, une question de mémoire, une correction ou
     * un oubli ciblé. L'oubli total passe par confirmation dans
     * MainActivity, jamais ici en silence.
     */
    Result handle(String message, String normalized) {
        String raw = message == null ? "" : message;
        String n = " " + (normalized == null ? "" : normalized) + " ";
        boolean question = isQuestion(raw, normalized);

        if (WaBotText.containsAny(n, " comment je m appelle ",
                " quel est mon prenom ", " tu connais mon nom ",
                " c est quoi mon nom ", " mon prenom c est quoi ")) {
            return reply(name.isEmpty()
                    ? "Tu ne me l'as pas dit. « Je m'appelle… » et je retiens."
                    : name + ", évidemment.");
        }
        if (WaBotText.containsAny(n, " qu est ce que j aime ",
                " tu sais ce que j aime ", " mes gouts ",
                " qu est ce que je kiffe ")) {
            if (likes.isEmpty() && favorites.isEmpty()
                    && dislikes.isEmpty()) {
                return reply("Rien encore. Dis-moi « j'aime… ».");
            }
            StringBuilder text = new StringBuilder();
            if (!likes.isEmpty()) {
                text.append("Tu aimes : ")
                        .append(WaBotText.join(likes)).append(".");
            }
            if (!favorites.isEmpty()) {
                if (text.length() > 0) text.append(" ");
                text.append("Favoris : ")
                        .append(WaBotText.join(favorites)).append(".");
            }
            if (!dislikes.isEmpty()) {
                if (text.length() > 0) text.append(" ");
                text.append("Pas fan de : ")
                        .append(WaBotText.join(dislikes)).append(".");
            }
            return reply(text.toString());
        }
        if (WaBotText.containsAny(n, " qu est ce que je deteste ",
                " ce que je n aime pas ", " mes degouts ")) {
            return reply(dislikes.isEmpty()
                    ? "Aucun dégoût noté."
                    : "Tu n'aimes pas : "
                            + WaBotText.join(dislikes) + ".");
        }
        if (WaBotText.containsAny(n, " mes projets ",
                " qu est ce que je prepare ",
                " mon projet c est quoi ", " mes projets en cours ")) {
            return reply(projects.isEmpty()
                    ? "Aucun projet noté. « Mon projet c'est… » si tu veux."
                    : "Projets notés : "
                            + WaBotText.join(projects) + ".");
        }
        if (WaBotText.containsAny(n,
                " qu est ce que tu sais sur moi ",
                " tu sais quoi sur moi ",
                " ce que tu retiens de moi ",
                " ta memoire sur moi ", " tu te souviens de quoi ")) {
            return reply(summary());
        }

        // Oublis ciblés.
        if (WaBotText.containsAny(n, " oublie mon prenom ",
                " oublie mon nom ")) {
            if (name.isEmpty()) {
                return reply("Je n'avais pas ton prénom.");
            }
            name = "";
            return changed("Oublié, je ne retiens plus ton prénom.");
        }
        if (WaBotText.containsAny(n, " oublie mes gouts ",
                " oublie ce que j aime ")) {
            likes.clear();
            favorites.clear();
            return changed("Oublié : tes goûts et favoris.");
        }
        if (WaBotText.containsAny(n, " oublie mes projets ")) {
            projects.clear();
            return changed("Oublié : tes projets notés.");
        }
        if (WaBotText.containsAny(n, " oublie mon humeur ")) {
            mood = "";
            return changed("Oublié : ton humeur notée.");
        }
        String forgetLike = capture(raw,
                "(?i)oublie\\s+que\\s+j['’]aime\\s+(.+)$");
        if (forgetLike != null) {
            String item = WaBotText.cleanItem(forgetLike);
            boolean removed = removeFrom(likes, item)
                    | removeFrom(favorites, item);
            return removed
                    ? changed("Oublié : tu aimes « " + item + " ».")
                    : reply("Je n'avais pas noté ça.");
        }
        String forgetThing = capture(raw,
                "(?i)^\\s*oublie\\s+(?:le|la|les|l['’])?\\s*(.+)$");
        if (forgetThing != null && normalized != null
                && normalized.startsWith("oublie")
                && !normalized.contains("appris")
                && !normalized.contains("tout")
                && !normalized.contains("memoire")) {
            String target = WaBotText.cleanItem(forgetThing);
            boolean removed = removeFrom(likes, target)
                    | removeFrom(dislikes, target)
                    | removeFrom(favorites, target)
                    | removeFrom(projects, target);
            // Pas dans ma mémoire : ce n'est peut-être pas un
            // oubli de fait, mais une commande de l'application
            // (« oublie les doublons »). Je laisse passer.
            return removed
                    ? changed("Oublié : « " + target + " ».")
                    : null;
        }

        // Prénom, déclaration ou correction.
        String declaredName = capture(raw,
                "(?i)(?:je\\s+m['’]appelle|mon\\s+pr[ée]nom\\s+"
                        + "(?:c['’]est|est)|appelle[- ]moi|"
                        + "moi\\s+c['’]est)\\s+"
                        + "([A-Za-zÀ-ÖØ-öø-ÿ'\\-]{2,30})");
        if (declaredName != null && !question
                && !isNameStopword(WaBotText.normalize(declaredName))) {
            String newName = WaBotText.capitalize(
                    WaBotText.clean(declaredName));
            boolean correction = !name.isEmpty()
                    && !name.equalsIgnoreCase(newName);
            name = newName;
            return learned(correction
                    ? "Corrigé : " + name + "."
                    : "Enchanté, " + name + " ! Noté.");
        }

        // « Je n'aime plus X » : correction, pas nouveau dégoût.
        String noLonger = capture(raw,
                "(?i)je\\s+n['’]aime\\s+plus\\s+(.+)$");
        if (noLonger != null && !question) {
            String item = WaBotText.cleanItem(noLonger);
            removeFrom(likes, item);
            removeFrom(favorites, item);
            return learned("Noté : tu n'aimes plus « " + item + " ».");
        }

        // Dégoûts avant goûts.
        String dislike = capture(raw,
                "(?i)(?:je\\s+d[ée]teste|je\\s+n['’]aime\\s+pas|"
                        + "j['’]aime\\s+pas|je\\s+supporte\\s+pas|"
                        + "je\\s+ne\\s+supporte\\s+pas)\\s+(.+)$");
        if (dislike != null && !question) {
            String item = WaBotText.cleanItem(dislike);
            if (!item.isEmpty() && item.length() <= 60) {
                removeFrom(likes, item);
                removeFrom(favorites, item);
                addBounded(dislikes, item);
                return learned("Noté : pas fan de « " + item + " ».");
            }
        }

        // Favoris : « mon plat préféré c'est… », « ma favorite c'est… ».
        String favorite = capture(raw,
                "(?i)(?:mon|ma)\\s+(?:.+?\\s+)?"
                        + "(?:pr[ée]f[ée]r[ée]e?|favori(?:te)?)\\s+"
                        + "(?:c['’]est|est)\\s+(.+)$");
        if (favorite != null && !question) {
            String item = WaBotText.cleanItem(favorite);
            if (!item.isEmpty() && item.length() <= 60) {
                removeFrom(dislikes, item);
                addBounded(favorites, item);
                return learned("Noté dans tes favoris : « "
                        + item + " ».");
            }
        }

        // Projets.
        String project = capture(raw,
                "(?i)(?:mon\\s+projet\\s+(?:c['’]est|est)|"
                        + "je\\s+pr[ée]pare|je\\s+veux\\s+devenir|"
                        + "je\\s+compte|je\\s+vais\\s+me\\s+lancer\\s+dans)"
                        + "\\s+(.+)$");
        if (project != null && !question) {
            String item = WaBotText.cleanItem(project);
            if (!item.isEmpty() && item.length() <= 80) {
                addBounded(projects, item);
                return learned("Beau projet : « " + item + " ». Noté.");
            }
        }

        // Goûts.
        String like = capture(raw,
                "(?i)(?:j['’]aime|j['’]adore|je\\s+kiffe|"
                        + "je\\s+suis\\s+fan\\s+de|j['’]appr[ée]cie)"
                        + "\\s+(.+)$");
        if (like != null && !question) {
            String item = WaBotText.cleanItem(like);
            if (!item.isEmpty() && item.length() <= 60) {
                removeFrom(dislikes, item);
                addBounded(likes, item);
                return learned(likeAck(item));
            }
        }

        // Humeur déclarée : retenue, mais la réponse vient du
        // cerveau conversationnel (émotions, fatigue…).
        String declaredMood = detectMood(normalized);
        if (declaredMood != null && !declaredMood.equals(mood)) {
            mood = declaredMood;
            return new Result(null, true, false);
        }
        return null;
    }

    String summary() {
        if (!hasFacts()) {
            return "Presque rien encore. Je n'apprends que ce que "
                    + "tu m'écris ici : prénom, goûts, projet…";
        }
        StringBuilder text = new StringBuilder(
                "Ce que je retiens de toi, d'après tes messages ici :");
        if (!name.isEmpty()) {
            text.append("\n• Prénom : ").append(name);
        }
        if (!likes.isEmpty()) {
            text.append("\n• Tu aimes : ")
                    .append(WaBotText.join(likes));
        }
        if (!favorites.isEmpty()) {
            text.append("\n• Favoris : ")
                    .append(WaBotText.join(favorites));
        }
        if (!dislikes.isEmpty()) {
            text.append("\n• Tu n'aimes pas : ")
                    .append(WaBotText.join(dislikes));
        }
        if (!projects.isEmpty()) {
            text.append("\n• Projets : ")
                    .append(WaBotText.join(projects));
        }
        if (!mood.isEmpty()) {
            text.append("\n• Dernière humeur dite : ").append(mood);
        }
        text.append("\nCorrige-moi ou dis « oublie… » quand tu veux.");
        return text.toString();
    }

    private Result reply(String text) {
        return new Result(text, false, false);
    }

    private Result changed(String text) {
        return new Result(text, true, false);
    }

    private Result learned(String text) {
        return new Result(text, true, true);
    }

    private boolean isQuestion(String raw, String normalized) {
        if (raw != null && raw.contains("?")) return true;
        if (normalized == null) return false;
        return normalized.startsWith("est ce que")
                || normalized.startsWith("tu ")
                || normalized.startsWith("quoi")
                || normalized.startsWith("comment")
                || normalized.startsWith("pourquoi")
                || normalized.contains(" ou pas");
    }

    private boolean isNameStopword(String normalizedName) {
        return WaBotText.containsAny(" " + normalizedName + " ",
                " un ", " une ", " le ", " la ", " demain ",
                " plus ", " tard ", " quand ", " si ", " pas ",
                " rien ", " moi ", " toi ");
    }

    private String detectMood(String normalized) {
        String n = " " + (normalized == null ? "" : normalized) + " ";
        if (WaBotText.containsAny(n, " je suis fatigue ",
                " je suis creve ", " je suis epuise ")) {
            return "fatigué";
        }
        if (WaBotText.containsAny(n, " je suis triste ",
                " je vais mal ", " ca va mal ",
                " je suis deprime ")) {
            return "triste";
        }
        if (WaBotText.containsAny(n, " je suis stresse ",
                " je suis anxieux ", " je stresse ")) {
            return "stressé";
        }
        if (WaBotText.containsAny(n, " je suis content ",
                " je suis heureux ", " ca va tres bien ",
                " je vais tres bien ",
                " je suis de bonne humeur ")) {
            return "de bonne humeur";
        }
        if (WaBotText.containsAny(n, " je suis enerve ",
                " je suis en colere ", " ca m enerve ")) {
            return "énervé";
        }
        if (WaBotText.containsAny(n, " je m ennuie ",
                " je suis ennuye ")) {
            return "ennuyé";
        }
        if (WaBotText.containsAny(n, " je suis motive ",
                " je suis a fond ")) {
            return "motivé";
        }
        return null;
    }

    private String likeAck(String item) {
        int hash = Math.abs(item.hashCode()) % 3;
        if (hash == 0) return "Noté : tu aimes « " + item + " ».";
        if (hash == 1) {
            return "« " + WaBotText.capitalize(item)
                    + " », bon goût. Noté.";
        }
        return "Compris, « " + item + " » rejoint tes goûts.";
    }

    private void readList(JSONArray array, ArrayList<String> target) {
        if (array == null) return;
        for (int i = 0; i < array.length()
                && target.size() < MAX_ITEMS; i++) {
            String value = WaBotText.clean(array.optString(i, ""));
            if (!value.isEmpty()
                    && !WaBotText.containsNormalized(target, value)) {
                target.add(value);
            }
        }
    }

    private JSONArray writeList(List<String> values) {
        JSONArray array = new JSONArray();
        for (int i = 0; i < values.size(); i++) {
            array.put(values.get(i));
        }
        return array;
    }

    private boolean addIfMissing(ArrayList<String> list, String value) {
        if (value == null || value.trim().isEmpty()) return false;
        String item = WaBotText.clean(value);
        if (item.isEmpty()
                || WaBotText.containsNormalized(list, item)) {
            return false;
        }
        addBounded(list, item);
        return true;
    }

    private void addBounded(ArrayList<String> list, String value) {
        String item = WaBotText.clean(value);
        if (item.isEmpty()
                || WaBotText.containsNormalized(list, item)) {
            return;
        }
        list.add(item);
        while (list.size() > MAX_ITEMS) {
            list.remove(0);
        }
    }

    private boolean removeFrom(ArrayList<String> list, String value) {
        String target = WaBotText.normalize(WaBotText.clean(value));
        if (target.length() < 3) return false;
        for (int i = 0; i < list.size(); i++) {
            String current = WaBotText.normalize(list.get(i));
            if (current.equals(target)
                    || WaBotText.overlaps(current, target)) {
                list.remove(i);
                return true;
            }
        }
        return false;
    }

    /** Capture le dernier groupe du motif, ou null. */
    private String capture(String message, String regex) {
        Matcher matcher = Pattern.compile(regex).matcher(message);
        if (!matcher.find()) return null;
        return matcher.group(matcher.groupCount());
    }
}
