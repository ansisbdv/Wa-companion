package com.example.wacompanion;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

/**
 * Mini classifieur d'intentions spécifique à WA Companion.
 *
 * Il remplace volontairement le model.json de Claude, entraîné
 * pour une application de tâches : ici les intentions sont celles
 * de WA Companion (résumé, à répondre, groupes, sauvegarde…).
 * Méthode : TF-IDF (mots + paires de mots) et centroïdes, 100 %
 * local, entraîné paresseusement au premier besoin.
 *
 * Sécurité d'usage : MainActivity n'exécute directement que les
 * intentions sûres et très confiantes. Les actions qui modifient
 * passent toujours par confirmation, et une confiance moyenne
 * donne une question de clarification, jamais une action.
 */
final class WaBotIntentModel {

    static final class Result {
        final String intent;
        final String label;
        final double confidence;
        final double margin;

        Result(String intent, String label, double confidence,
               double margin) {
            this.intent = intent;
            this.label = label;
            this.confidence = confidence;
            this.margin = margin;
        }
    }

    private static final class Intent {
        final String id;
        final String label;
        final String[] examples;
        final HashMap<String, Double> centroid =
                new HashMap<String, Double>();

        Intent(String id, String label, String[] examples) {
            this.id = id;
            this.label = label;
            this.examples = examples;
        }
    }

    private final ArrayList<Intent> intents = new ArrayList<Intent>();
    private final HashMap<String, Double> idf =
            new HashMap<String, Double>();
    private boolean trained = false;

    WaBotIntentModel() {
        add("summary", "faire un résumé de tes conversations",
                "fais moi le point sur mes messages",
                "dis moi ou en sont mes discussions",
                "quoi de nouveau dans mes conversations",
                "bilan de mes messages recus",
                "resume moi la situation des conversations",
                "des nouvelles de mes discussions",
                "point complet sur mon historique local",
                "comment se passent mes conversations");
        add("todo", "montrer les conversations à répondre",
                "qui attend encore une reponse de moi",
                "montre les discussions sans reponse",
                "quelles conversations je dois traiter",
                "liste des personnes en attente",
                "je dois repondre a qui",
                "messages en attente de reponse",
                "qui n a pas encore eu de reponse",
                "conversations a traiter en priorite");
        add("oldest", "dire qui attend depuis le plus longtemps",
                "quelle reponse est la plus en retard",
                "qui patiente depuis le plus longtemps",
                "la conversation oubliee la plus ancienne",
                "je suis en retard sur qui",
                "plus vieux message sans reponse",
                "qui attend depuis des jours",
                "reponse la plus urgente en retard");
        add("health", "donner la santé de l'application",
                "tout va bien dans l application",
                "etat general de wa companion",
                "diagnostic de mon historique",
                "score de proprete des conversations",
                "l application est en forme",
                "verifie si tout fonctionne bien",
                "bilan de sante du stockage local");
        add("duplicates", "compter les doublons",
                "y a t il des messages en double",
                "combien de copies identiques",
                "des elements repetes dans l historique",
                "verifie les doublons de messages",
                "messages dupliques a nettoyer",
                "copies en trop dans la memoire");
        add("groups", "montrer les groupes",
                "affiche mes discussions de groupe",
                "combien de groupes je suis",
                "liste des conversations collectives",
                "voir uniquement les groupes",
                "mes groupes whatsapp locaux",
                "discussions avec plusieurs personnes");
        add("archived", "montrer les conversations archivées",
                "affiche ce que j ai archive",
                "voir les discussions mises de cote",
                "combien de conversations rangees",
                "liste des archives locales",
                "retrouver une conversation archivee");
        add("pinned", "montrer les conversations épinglées",
                "affiche mes discussions favorites epinglees",
                "voir les conversations gardees en haut",
                "combien d epinglees j ai",
                "liste de mes favoris epingles",
                "conversations importantes en haut");
        add("advice", "donner un conseil basé sur tes données",
                "donne moi une astuce utile",
                "que me conseilles tu pour trier",
                "un conseil pour mieux gerer mes messages",
                "astuce pour mon historique local",
                "recommandation pour mes conversations",
                "comment mieux organiser mes discussions");
        add("idea", "proposer une idée d'amélioration",
                "idee pour ameliorer l application",
                "nouvelle fonction a ajouter",
                "quoi de neuf pour la prochaine version",
                "propose une amelioration de wa companion",
                "fonctionnalite interessante a creer",
                "comment rendre l application meilleure");
        add("joke", "raconter une blague",
                "fais moi rire un coup",
                "raconte quelque chose de drole",
                "une petite blague pour detendre",
                "humour de robot stp",
                "dis un truc marrant");
        add("fact", "donner un fait amusant",
                "apprends moi un truc",
                "fait interessant a connaitre",
                "le savais tu quelque chose",
                "culture generale rapide",
                "anecdote surprenante");
        add("new_conversation", "ouvrir Nouvelle conversation",
                "ecrire a quelqu un de nouveau",
                "demarrer un echange avec un contact",
                "contacter un numero whatsapp",
                "envoyer un premier message",
                "commencer une discussion sans notification",
                "nouveau contact a joindre");
        add("open_whatsapp", "ouvrir WhatsApp",
                "lance whatsapp pour moi",
                "va dans l application whatsapp",
                "ouvre la vraie messagerie",
                "je veux aller sur whatsapp",
                "bascule vers whatsapp");
        add("settings", "ouvrir les Paramètres",
                "va dans les reglages de l application",
                "affiche les options wa companion",
                "ouvre l ecran de configuration",
                "je veux changer les parametres",
                "montre les reglages du stockage");
        add("messages", "ouvrir la liste des messages",
                "retourne a la liste des conversations",
                "affiche l accueil des discussions",
                "voir toutes mes conversations",
                "montre l historique complet",
                "revenir aux messages recus");
        add("search", "chercher dans les messages",
                "retrouve un mot dans mes messages",
                "recherche dans l historique local",
                "trouve une conversation par mot cle",
                "chercher un texte precis",
                "localise ce message dans la memoire");
        add("update", "vérifier les mises à jour",
                "y a t il une nouvelle version",
                "verifie si l application est a jour",
                "derniere version disponible",
                "mettre wa companion a jour",
                "controle les mises a jour");
        add("backup", "faire une sauvegarde locale",
                "sauvegarde ma memoire locale",
                "fais une copie de secours",
                "protege mes conversations locales",
                "enregistre une sauvegarde maintenant",
                "backup de l historique");
        add("export", "exporter ta mémoire locale",
                "exporte mes donnees locales",
                "partage la sauvegarde dans mes notes",
                "sors une copie exportable",
                "envoie l export de memoire",
                "copie de secours a partager");
        add("discreet", "basculer le mode discret",
                "masque les apercu de messages",
                "cache le contenu des conversations",
                "mode discret pour les transports",
                "affiche a nouveau les apercu",
                "enleve le masquage des messages");
        add("clean", "nettoyer les doublons",
                "supprime les messages en double",
                "enleve les copies identiques",
                "fais le menage dans les doublons",
                "retire les elements repetes",
                "nettoyage de l historique local");
        add("read_all", "tout marquer comme lu",
                "marque toutes les conversations lues",
                "remets le compteur a zero",
                "tout est lu dans la liste",
                "efface les badges a repondre",
                "plus aucune attente affichee");
        add("archive_old", "archiver les anciennes conversations lues",
                "range les vieilles conversations lues",
                "archive ce qui est ancien et lu",
                "menage des anciennes discussions",
                "mets de cote les conversations inactives",
                "archive les discussions terminees");
        add("memory", "dire ce que je retiens de toi",
                "que sais tu de moi",
                "ce que tu as retenu sur moi",
                "ma memoire personnelle chez toi",
                "mes gouts notes par wa bot",
                "tu te souviens de quoi sur moi",
                "que retiens tu de moi",
                "tu retiens quoi sur moi");
        add("learning", "dire où en est mon apprentissage",
                "ton niveau d apprentissage",
                "combien de phrases tu as apprises",
                "tu connais combien de mots",
                "etat de ton mini modele",
                "comment tu apprends mes phrases",
                "ton cerveau a grandi comment");
        add("help", "expliquer ce que je sais faire",
                "que sais tu faire exactement",
                "tes capacites completes",
                "liste de tes commandes",
                "comment je peux te parler",
                "aide pour utiliser wa bot",
                "tes fonctions disponibles");
    }

    private void add(String id, String label, String... examples) {
        intents.add(new Intent(id, label, examples));
    }

    int intentCount() {
        return intents.size();
    }

    int exampleCount() {
        int total = 0;
        for (int i = 0; i < intents.size(); i++) {
            total += intents.get(i).examples.length;
        }
        return total;
    }

    /** Classe une phrase normalisée. Jamais d'action ici. */
    Result classify(String normalized) {
        if (normalized == null || normalized.trim().isEmpty()) {
            return null;
        }
        ensureTrained();
        HashMap<String, Double> vector = vectorize(normalized);
        if (vector.isEmpty()) return null;
        Intent best = null;
        double bestScore = -1.0;
        double secondScore = -1.0;
        for (int i = 0; i < intents.size(); i++) {
            Intent intent = intents.get(i);
            double score = cosine(vector, intent.centroid);
            if (score > bestScore) {
                secondScore = bestScore;
                bestScore = score;
                best = intent;
            } else if (score > secondScore) {
                secondScore = score;
            }
        }
        if (best == null) return null;
        return new Result(best.id, best.label, bestScore,
                bestScore - Math.max(0.0, secondScore));
    }

    private void ensureTrained() {
        if (trained) return;
        trained = true;
        int documents = 0;
        HashMap<String, Integer> documentFrequency =
                new HashMap<String, Integer>();
        for (int i = 0; i < intents.size(); i++) {
            String[] examples = intents.get(i).examples;
            for (int j = 0; j < examples.length; j++) {
                documents++;
                HashSet<String> seen = new HashSet<String>(
                        features(examples[j]));
                for (String feature : seen) {
                    Integer count = documentFrequency.get(feature);
                    documentFrequency.put(feature,
                            Integer.valueOf(count == null
                                    ? 1 : count.intValue() + 1));
                }
            }
        }
        for (Map.Entry<String, Integer> entry
                : documentFrequency.entrySet()) {
            double value = Math.log((documents + 1.0)
                    / (entry.getValue().intValue() + 1.0)) + 1.0;
            idf.put(entry.getKey(), Double.valueOf(value));
        }
        for (int i = 0; i < intents.size(); i++) {
            Intent intent = intents.get(i);
            for (int j = 0; j < intent.examples.length; j++) {
                HashMap<String, Double> vector =
                        vectorize(intent.examples[j]);
                for (Map.Entry<String, Double> entry
                        : vector.entrySet()) {
                    Double current = intent.centroid.get(entry.getKey());
                    intent.centroid.put(entry.getKey(), Double.valueOf(
                            (current == null ? 0.0 : current.doubleValue())
                                    + entry.getValue().doubleValue()
                                    / intent.examples.length));
                }
            }
            normalizeVector(intent.centroid);
        }
    }

    private HashMap<String, Double> vectorize(String text) {
        ArrayList<String> features = features(text);
        HashMap<String, Integer> counts =
                new HashMap<String, Integer>();
        for (int i = 0; i < features.size(); i++) {
            Integer count = counts.get(features.get(i));
            counts.put(features.get(i), Integer.valueOf(
                    count == null ? 1 : count.intValue() + 1));
        }
        HashMap<String, Double> vector =
                new HashMap<String, Double>();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            Double weight = idf.get(entry.getKey());
            if (weight == null) continue;
            double tf = 1.0 + Math.log(entry.getValue().intValue());
            vector.put(entry.getKey(),
                    Double.valueOf(tf * weight.doubleValue()));
        }
        normalizeVector(vector);
        return vector;
    }

    private ArrayList<String> features(String text) {
        String normalized = WaBotText.normalize(text);
        ArrayList<String> out = new ArrayList<String>();
        if (normalized.isEmpty()) return out;
        String[] words = normalized.split(" ");
        for (int i = 0; i < words.length; i++) {
            if (words[i].length() < 2 || isStopword(words[i])) {
                continue;
            }
            out.add(words[i]);
            if (i + 1 < words.length && words[i + 1].length() >= 2
                    && !isStopword(words[i + 1])) {
                out.add(words[i] + " " + words[i + 1]);
            }
        }
        return out;
    }

    private boolean isStopword(String word) {
        return "le".equals(word) || "la".equals(word)
                || "les".equals(word) || "de".equals(word)
                || "des".equals(word) || "du".equals(word)
                || "un".equals(word) || "une".equals(word)
                || "je".equals(word) || "tu".equals(word)
                || "me".equals(word) || "te".equals(word)
                || "moi".equals(word) || "toi".equals(word)
                || "mon".equals(word) || "ma".equals(word)
                || "mes".equals(word) || "ton".equals(word)
                || "ta".equals(word) || "tes".equals(word)
                || "est".equals(word) || "sont".equals(word)
                || "a".equals(word) || "au".equals(word)
                || "aux".equals(word) || "en".equals(word)
                || "dans".equals(word) || "sur".equals(word)
                || "pour".equals(word) || "par".equals(word)
                || "que".equals(word) || "qui".equals(word)
                || "quoi".equals(word) || "comment".equals(word)
                || "stp".equals(word) || "merci".equals(word);
    }

    private void normalizeVector(HashMap<String, Double> vector) {
        double norm = 0.0;
        for (Double value : vector.values()) {
            norm += value.doubleValue() * value.doubleValue();
        }
        norm = Math.sqrt(norm);
        if (norm <= 0.0) return;
        for (Map.Entry<String, Double> entry : vector.entrySet()) {
            entry.setValue(Double.valueOf(
                    entry.getValue().doubleValue() / norm));
        }
    }

    private double cosine(HashMap<String, Double> a,
                          HashMap<String, Double> b) {
        double score = 0.0;
        HashMap<String, Double> smaller =
                a.size() <= b.size() ? a : b;
        HashMap<String, Double> larger =
                a.size() <= b.size() ? b : a;
        for (Map.Entry<String, Double> entry : smaller.entrySet()) {
            Double other = larger.get(entry.getKey());
            if (other != null) {
                score += entry.getValue().doubleValue()
                        * other.doubleValue();
            }
        }
        return score;
    }
}
