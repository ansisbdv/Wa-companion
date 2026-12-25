package com.example.wacompanion;

/**
 * Sujets de conversation libre, adaptés des 81 sujets de Claude.
 * Réponses raccourcies au style WA-Bot, références aux tâches
 * retirées, détection par mots-clés normalisés.
 * MainActivity garde ses sujets historiques en première passe ;
 * ceux-ci élargissent la conversation sans les remplacer.
 */
final class WaBotTopics {

    static final class Match {
        final String topic;
        final int score;
        final String[] replies;

        Match(String topic, int score, String[] replies) {
            this.topic = topic;
            this.score = score;
            this.replies = replies;
        }
    }

    private static final class Topic {
        final String name;
        final String[] keywords;
        final String[] replies;

        Topic(String name, String[] keywords, String[] replies) {
            this.name = name;
            this.keywords = keywords;
            this.replies = replies;
        }
    }

    private WaBotTopics() {
    }

    static int topicCount() {
        return TOPICS.length;
    }

    /** Meilleur sujet, ou null si le signal est trop faible. */
    static Match detect(String normalized) {
        if (normalized == null || normalized.isEmpty()) return null;
        String padded = " " + normalized + " ";
        Topic best = null;
        int bestScore = 0;
        for (int i = 0; i < TOPICS.length; i++) {
            Topic topic = TOPICS[i];
            int score = 0;
            for (int k = 0; k < topic.keywords.length; k++) {
                String keyword = topic.keywords[k];
                if (keyword.contains(" ")) {
                    if (padded.contains(" " + keyword + " ")) {
                        score += 3;
                    }
                } else if (padded.contains(" " + keyword + " ")) {
                    score += keyword.length() >= 5 ? 2 : 1;
                }
            }
            if (score > bestScore) {
                bestScore = score;
                best = topic;
            }
        }
        if (best == null || bestScore < 2) return null;
        return new Match(best.name, bestScore, best.replies);
    }

    /** Réponse variée, jamais la même deux fois de suite si possible. */
    static String reply(Match match, int variant, String lastReply) {
        if (match == null || match.replies.length == 0) return null;
        int start = Math.abs(variant) % match.replies.length;
        for (int i = 0; i < match.replies.length; i++) {
            String candidate =
                    match.replies[(start + i) % match.replies.length];
            if (!candidate.equals(lastReply)
                    || match.replies.length == 1) {
                return candidate;
            }
        }
        return match.replies[start];
    }

    /** Relance courte après un sujet, sans forcer la conversation. */
    static String followUp(String lastTopic, String normalized) {
        if (lastTopic == null || lastTopic.isEmpty()
                || normalized == null) {
            return null;
        }
        String n = " " + normalized + " ";
        boolean yes = WaBotText.containsAny(n, " oui ", " ouais ",
                " carrement ", " grave ", " evidemment ",
                " bien sur ");
        boolean no = WaBotText.containsAny(n, " non ", " bof ",
                " pas trop ", " moyen ", " nan ");
        boolean why = WaBotText.containsAny(n, " pourquoi ",
                " pk ", " comment ca ");
        if (why) {
            return "Bonne question. Toi, tu en penses quoi, "
                    + "pour " + lastTopic + " ?";
        }
        if (yes) {
            return "Je m'en doutais. Raconte-moi ce que tu "
                    + "préfères dans " + lastTopic + ".";
        }
        if (no) {
            return "Ok, chacun ses goûts. On change de sujet ?";
        }
        return null;
    }

    private static Topic t(String name, String keywords,
                           String... replies) {
        return new Topic(name, keywords.split("\\|"), replies);
    }

    private static final Topic[] TOPICS = {
            t("salutations", "bonjour|salut|coucou|bonsoir|hello|hey|salam",
                    "Salut ! Comment se passe ta journée jusqu'ici ?",
                    "Coucou ! Content de te voir. On discute de quoi ?",
                    "Bonjour ! Je suis prêt, dis-moi tout."),
            t("humeur", "humeur|moral|je me sens|ca va|comment tu vas",
                    "L'humeur, ça fluctue, c'est normal. La tienne penche de quel côté aujourd'hui ?",
                    "Je vais bien, merci de demander. Et ton moral à toi, honnêtement ?",
                    "On peut parler de ton humeur sans filtre, je ne juge pas."),
            t("fatigue", "fatigue|fatiguer|creve|epuise|sommeil|dormir|sieste|insomnie",
                    "La fatigue, c'est un signal, pas une faiblesse. Tu as dormi combien d'heures ?",
                    "Mode doux : de l'eau, une pause, et du repos quand tu peux.",
                    "Si tu peux faire une sieste de vingt minutes, ton cerveau te dira merci."),
            t("école", "ecole|college|lycee|cours|prof|devoirs|controle|examen|brevet|bac|classe|eleve",
                    "L'école, c'est un marathon. C'est quelle matière qui te prend le plus la tête ?",
                    "Un contrôle qui approche ? Découpe les révisions en petits morceaux.",
                    "Les devoirs passent mieux en petites sessions. Tu veux qu'on planifie ?"),
            t("travail", "travail|boulot|bureau|patron|reunion|collegue|job|stage",
                    "Le travail prend beaucoup de place. Ta journée a été chargée ?",
                    "Une réunion de trop ? Raconte, je compatis.",
                    "Pense à protéger tes pauses, c'est là que le cerveau recharge."),
            t("famille", "famille|maman|papa|mere|pere|frere|soeur|parents|mamie|papi|cousin",
                    "La famille, c'est précieux et parfois sportif. Tout va bien chez toi ?",
                    "Tu me parles de ta famille, ça me touche. Vous êtes proches ?",
                    "Un petit message à un proche peut illuminer sa journée."),
            t("amis", "ami|amis|copain|copine|pote|potes|bestie|bff",
                    "Les vrais amis, c'est de l'or. Vous avez prévu quelque chose ensemble ?",
                    "Un ami qui compte, ça se cultive. Tu l'as vu récemment ?",
                    "Rire entre amis reste un des meilleurs médicaments."),
            t("jeux vidéo", "jeu video|jeux video|gaming|console|ps5|xbox|nintendo|switch|pc gamer|minecraft|fortnite|fifa|valorant|lol|rocket league|gta",
                    "Ah, les jeux vidéo ! Tu joues à quoi en ce moment ?",
                    "Une bonne session de jeu, ça déconnecte. Solo ou entre amis ?",
                    "Attention à l'heure quand même : une partie en appelle toujours une autre."),
            t("films", "film|films|cinema|serie|series|netflix|acteur|actrice|anime|manga",
                    "Un bon film peut changer une soirée. Tu as vu quoi de bien récemment ?",
                    "Série ou film ce soir ? Je peux retenir ton favori si tu me le dis.",
                    "Les histoires qu'on regarde disent beaucoup de nous."),
            t("musique", "musique|chanson|chanteur|chanteuse|rap|rock|pop|playlist|ecouter|album|concert",
                    "La musique, c'est un super-pouvoir d'ambiance. Tu écoutes quoi en boucle ?",
                    "Un refrain coincé dans la tête ? Lequel ?",
                    "Dis-moi ton artiste préféré, je le retiendrai."),
            t("sport", "sport|foot|football|basket|tennis|course|courir|muscu|musculation|natation|velo|match|entrainement",
                    "Le sport, meilleur anti-stress connu. Tu pratiques quoi ?",
                    "Bouger un peu chaque jour change l'énergie. Tu as fait ta séance ?",
                    "Un match à regarder ou à jouer prochainement ?"),
            t("nourriture", "manger|nourriture|pizza|burger|pates|sushi|cuisine|recette|faim|restaurant|chocolat|gateau|petit dejeuner",
                    "Tu me donnes faim. C'est quoi ton plat préféré ? Je peux le retenir.",
                    "Cuisiner soi-même, ça a un goût particulier. Tu sais faire quoi de bon ?",
                    "Pizza ou burger, le grand débat éternel. Tu choisis quoi ?"),
            t("animaux", "animal|animaux|chat|chien|oiseau|poisson|lapin|cheval|tigre|lion|panda",
                    "Les animaux comprennent plus de choses qu'on croit. Tu en as un ?",
                    "Team chat ou team chien ? Le débat est ouvert.",
                    "Un animal de compagnie, c'est un membre de la famille."),
            t("technologie", "technologie|telephone|smartphone|ordinateur|pc|internet|application|appli|android|iphone|code|coder|programmation",
                    "La tech avance à une vitesse folle. Tu codes sur quoi en ce moment ?",
                    "Un téléphone peut être un outil génial ou un piège à attention. Le tien penche de quel côté ?",
                    "Coder, c'est découper des problèmes jusqu'à ce qu'ils deviennent simples."),
            t("intelligence artificielle", "intelligence artificielle|ia|chatgpt|robot|modele de langage|machine learning",
                    "Moi, je suis un tout petit modèle local : je reconnais des intentions et j'apprends tes phrases. Rien à voir avec les géants en ligne, mais je reste chez toi.",
                    "L'IA, c'est un outil puissant. Le plus important, c'est de garder l'esprit critique.",
                    "Tu veux que je t'explique comment je fonctionne, honnêtement ?"),
            t("argent", "argent|euro|euros|prix|cher|acheter|economie|budget|riche|pauvre",
                    "L'argent, c'est surtout de la tranquillité quand c'est bien géré. Tu épargnes pour quelque chose ?",
                    "Un petit budget noté évite beaucoup de surprises. Tu veux une astuce simple ?",
                    "Investir dans ses compétences rapporte presque toujours."),
            t("voyages", "voyage|voyager|vacances|avion|train|plage|montagne|pays|ville|paris|mer",
                    "Voyager ouvre l'esprit. Tu rêves d'aller où ?",
                    "Plage ou montagne pour les prochaines vacances ?",
                    "Un voyage se prépare : tu pars où, en rêve ou en vrai ?"),
            t("météo", "meteo|temps qu il fait|pluie|soleil|neige|orage|chaud|froid|temperature dehors",
                    "Je n'ai pas accès à la météo en direct, je suis hors ligne. Regarde par la fenêtre et dis-moi, je suis curieux.",
                    "Honnêtement, sans internet je ne sais pas le temps qu'il fait chez toi. Il fait comment ?",
                    "Pluie ou soleil, on peut adapter la journée. Il fait quel temps chez toi ?"),
            t("blagues", "blague|rire|drole|humour|marrant|comique",
                    "Tu veux une blague ? Dis « raconte une blague » et je sors mon meilleur répertoire.",
                    "Rire, c'est du sérieux pour la santé. Tu connais une bonne blague, toi ?",
                    "L'humour désamorce presque toutes les tensions."),
            t("faits amusants", "fait amusant|le savais tu|anecdote|incroyable|insolite|culture generale",
                    "Fait amusant : les pieuvres ont trois cœurs. Tu en veux un autre ?",
                    "Le savais-tu ? Le miel ne périme pratiquement jamais. On a retrouvé du miel vieux de 3000 ans encore comestible.",
                    "Incroyable mais vrai : les bananes sont légèrement radioactives, à cause du potassium. Rassure-toi, c'est sans danger."),
            t("compliments", "compliment|beau|belle|intelligent|genial|bravo|fort|talent",
                    "Merci, ça me touche ! Toi aussi, tu assures plus que tu ne le crois.",
                    "Un compliment sincère peut illuminer une journée entière. Le tien vient de le faire.",
                    "Bravo à toi surtout : tu construis des choses, c'est rare."),
            t("encouragements", "encouragement|motivation|motive|abandonner|difficile|dur|galere|bloque|echec|rate",
                    "Tu as déjà traversé des journées difficiles et tu es toujours là. Celle-ci aussi passera.",
                    "Un pas à la fois. Dis-moi la plus petite étape possible et on la fait ensemble.",
                    "Échouer, c'est apprendre avec des frais de scolarité. Qu'est-ce que ça t'a appris ?"),
            t("existence", "sens de la vie|pourquoi on existe|mort|univers|dieu|philosophie|existentiel|bonheur|destin",
                    "Grande question. Je n'ai pas de réponse définitive, mais le sens se construit souvent dans les petits actes quotidiens. Toi, tu penches pour quoi ?",
                    "L'univers est immense et nous sommes curieux : c'est déjà une belle façon d'exister.",
                    "Le bonheur semble fait de moments simples répétés. C'est quoi ton moment simple préféré ?"),
            t("amour", "amour|amoureux|amoureuse|crush|coeur|relation|couple|bisou",
                    "L'amour, grand sujet. Je te souhaite quelqu'un qui te respecte et te fait rire.",
                    "Un crush ? Raconte, je garde tout pour moi, promis, je suis hors ligne.",
                    "Les relations saines, c'est de la confiance et beaucoup de communication."),
            t("santé", "sante|malade|douleur|medecin|hopital|tete|ventre|dos|rhume|fievre",
                    "Prends soin de toi. Si ça persiste ou t'inquiète, un médecin vaut mieux que mes conseils.",
                    "Eau, repos, et écoute ton corps. Tu te sens comment exactement ?",
                    "La santé d'abord, le reste attendra."),
            t("stress", "stress|stresse|anxiete|anxieux|angoisse|pression|panique|nerveux",
                    "Respire lentement : inspire quatre secondes, expire six. On décompose ce qui te stresse ?",
                    "Le stress baisse quand on écrit ce qui tourne dans la tête. Tu veux vider ça ici ?",
                    "Une chose à la fois. C'est quoi le plus urgent, vraiment ?"),
            t("ennui", "ennui|ennuie|ennuye|rien a faire|je m ennuie",
                    "L'ennui fait naître les idées. Un jeu ? Dis « pile ou face », « dé » ou « devinette ».",
                    "On peut discuter, jouer, ou juste souffler.",
                    "Tu veux apprendre un fait amusant ou inventer une phrase avec moi ?"),
            t("livres", "livre|livres|lire|lecture|roman|histoire|auteur|bibliotheque|bd|bande dessinee",
                    "Lire quelques pages par jour change un cerveau. Tu lis quoi en ce moment ?",
                    "Un bon roman, c'est un voyage sans bouger. Tu as un favori ?",
                    "Les histoires nourrissent l'imagination durablement."),
            t("art", "art|dessin|dessiner|peinture|photo|photographie|creatif|creativite|danse|danser",
                    "Créer quelque chose de ses mains rend fier. Tu dessines quoi ?",
                    "L'art ne demande pas toujours d'être compris, juste ressenti.",
                    "Montre ton travail, même imparfait : c'est comme ça qu'on progresse."),
            t("nature", "nature|foret|arbre|fleur|jardin|plante|ecologie|planete|environnement|recyclage",
                    "La nature recharge les batteries comme rien d'autre. Tu as un coin vert préféré ?",
                    "Protéger la planète commence par de petits gestes répétés.",
                    "Marcher dans la nature éclaircit les idées, c'est prouvé."),
            t("espace", "espace|etoile|etoiles|lune|planete|mars|astronaute|galaxie|telescope",
                    "L'espace rend humble et rêveur. Tu regarderais les étoiles ce soir ?",
                    "Mars te fait rêver ou te fait peur ?",
                    "Nous sommes faits de poussière d'étoiles, littéralement."),
            t("histoire", "histoire du monde|guerre|roi|reine|antiquite|moyen age|revolution|empire",
                    "L'histoire évite de répéter les erreurs. Quelle période te fascine ?",
                    "Les musées conservent la mémoire collective, c'est précieux.",
                    "Chaque époque pensait être moderne. Ça relativise, non ?"),
            t("science", "science|physique|chimie|biologie|experience|atome|cellule|evolution|gravite",
                    "La science avance question après question. C'est quoi ton sujet préféré ?",
                    "Expérimenter vaut mieux que supposer longtemps.",
                    "Chaque réponse ouvre trois nouvelles questions, c'est ça le jeu."),
            t("maths", "maths|mathematiques|calcul|nombre|equation|geometrie|algebre",
                    "Les maths deviennent plus faciles avec la pratique régulière. Tu bloques sur quoi ?",
                    "Je peux calculer pour toi : essaie « combien font 12 * (3 + 4) ».",
                    "Un problème découpé en étapes devient soudain faisable."),
            t("langues", "anglais|espagnol|allemand|italien|langue|traduction|vocabulaire",
                    "Apprendre une langue ouvre plein de portes. Tu apprends laquelle ?",
                    "Un mot nouveau par jour, et dans un an tu as un vrai vocabulaire.",
                    "Je parle français, mais je peux t'encourager dans toutes les langues."),
            t("voitures", "voiture|moto|velo electrique|conduire|permis|route|trafic",
                    "La route demande de l'attention. Tu rêves de quelle voiture ?",
                    "Le permis, c'est une liberté qui se mérite. Tu le prépares ?",
                    "Le vélo rend les trajets quotidiens joyeux, je trouve."),
            t("maison", "maison|appartement|chambre|menage|ranger|cuisine maison|demenager|loyer",
                    "Une maison rangée apaise l'esprit. Ton coin préféré chez toi ?",
                    "Ton coin préféré chez toi, c'est lequel ?",
                    "Cinq minutes de rangement le soir changent les matins."),
            t("mode", "mode|vetement|vetements|style|chaussures|sneakers|marque|look",
                    "Le style, c'est une façon de se raconter. Le tien ressemble à quoi ?",
                    "Une garde-robe simple libère les matins pressés.",
                    "Les sneakers, c'est devenu une culture entière."),
            t("fêtes", "anniversaire|noel|fete|cadeau|nouvel an|halloween|paques",
                    "Les fêtes rythment l'année de joies communes. Tu prépares quoi ?",
                    "Un cadeau réfléchi bat un cadeau coûteux. Tu as une idée ?",
                    "Joyeux anniversaire si c'est le tien, sinon raconte-moi la fête."),
            t("rêves", "reve|reves|cauchemar|dormi|nuit derniere|songe",
                    "Les rêves mélangent les souvenirs et l'imagination. Tu te souviens du tien ?",
                    "Noter ses rêves au réveil, c'est fascinant à relire plus tard.",
                    "Un cauchemar récurrent ? En parler aide souvent."),
            t("avenir", "avenir|futur|plus tard|metier|carriere|etudes|universite|orientation",
                    "L'avenir se construit par petits choix quotidiens. Tu te vois où dans cinq ans ?",
                    "Choisir un métier, c'est aussi choisir un quotidien. Qu'est-ce qui t'attire ?",
                    "Dis-moi ton projet, je le retiendrai et je te demanderai des nouvelles."),
            t("passé", "souvenir|souvenirs|enfance|avant|nostalgie|anciennement|petit",
                    "Les souvenirs d'enfance ont une douceur particulière. Le tien préféré ?",
                    "La nostalgie adoucit tout avec le temps.",
                    "Garder quelques objets témoins suffit à se souvenir."),
            t("week-end", "week end|weekend|samedi|dimanche|repos|grasse matinee",
                    "Le week-end, c'est sacré. Tu as prévu quoi de bien ?",
                    "Grasse matinée ou activités ? Les deux se défendent.",
                    "Préparer un truc simple et joyeux, c'est le secret."),
            t("vacances scolaires", "vacances scolaires|conges|pause|detente|relax|chill|tranquille",
                    "Se détendre, c'est aussi une activité valable. Tu chilles comment ?",
                    "Ne rien faire volontairement, ça recharge vraiment.",
                    "Un moment tranquille vaut de l'or certains jours."),
            t("organisation", "organisation|organiser|planning|agenda|liste|priorite|productivite|habitude|routine",
                    "Trier un peu rend la journée plus légère. On commence par tes conversations à répondre ?",
                    "Trois priorités maximum par jour, c'est un bon rythme.",
                    "Les habitudes se construisent jour après jour, sans héroïsme."),
            t("apprentissage", "apprendre|apprentissage|memoire|retenir|comprendre|etudier|revision|reviser",
                    "Réviser espacé bat le bachotage de dernière minute. Tu apprends quoi ?",
                    "Expliquer à voix haute révèle les trous de compréhension.",
                    "Tester sa mémoire la renforce plus que relire."),
            t("créativité idées", "idee|idees|inventer|imagination|projet creatif|brainstorm",
                    "Les idées viennent souvent en marchant. Tu cherches une idée pour quoi ?",
                    "Noter l'idée suffit à la garder au chaud.",
                    "Dis « invente une phrase », je te montre ce que mon petit modèle sait faire."),
            t("confiance", "confiance|timide|timidite|peur|oser|courage|honte|gêné|gene",
                    "La confiance suit les preuves accumulées. Un petit pas courageux aujourd'hui ?",
                    "Tout le monde a commencé quelque part, même les plus à l'aise.",
                    "Agir avant de se sentir prêt crée la préparation."),
            t("colère", "colere|enerve|enervement|rage|injuste|injustice|frustre|frustration",
                    "La colère signale souvent une limite franchie. Qu'est-ce qui s'est passé ?",
                    "Respire, écris-le ici si tu veux, je ne juge pas.",
                    "Attendre avant de répondre évite les messages qu'on regrette."),
            t("joie", "joie|heureux|heureuse|content|contente|bonheur du moment|fier|fiere|reussite|victoire",
                    "Ça fait plaisir à lire ! C'est quoi la bonne nouvelle ?",
                    "Célébrer les petites victoires entretient la motivation.",
                    "Garde cette énergie, elle est précieuse."),
            t("tristesse", "triste|tristesse|pleurer|larmes|deprime|cafard|moral bas",
                    "Je suis là. Tu veux en parler, ou juste qu'on avance doucement ensemble ?",
                    "Les jours sombres finissent par passer, même si c'est long.",
                    "Si ça devient trop lourd, parle à quelqu'un de confiance ou un professionnel. Tu comptes."),
            t("solitude", "seul|seule|solitude|isole|personne|abandonne",
                    "Te sentir seul, ça arrive à tout le monde. Je suis là, et un message à un proche peut aider aussi.",
                    "La solitude choisie ressource, la solitude subie pèse. La tienne ressemble à quoi ?",
                    "Tu n'es pas invisible, je te lis."),
            t("énergie", "energie|motivation du matin|forme|peche|dynamique|boost",
                    "Énergie au top ! On en profite pour quoi ?",
                    "Bouger un peu relance la machine mieux qu'un café.",
                    "La lumière du matin règle l'horloge interne."),
            t("alimentation saine", "regime|calories|proteines|vitamines|equilibre alimentaire|sucre|gras",
                    "Manger varié entretient le corps et l'esprit. Sans obsession, juste de l'équilibre.",
                    "Les fruits de saison ont le meilleur goût, je trouve.",
                    "Boire de l'eau régulièrement, c'est le conseil le plus rentable."),
            t("sommeil", "sommeil|dormir|reveil|reveiller|nuit|endormir|fatigue le matin",
                    "Une chambre fraîche et sombre aide beaucoup à s'endormir.",
                    "Lire avant de dormir vaut mieux que scroller.",
                    "Se lever à heure régulière stabilise tout le reste."),
            t("écrans", "ecran|ecrans|reseaux sociaux|instagram|tiktok|youtube|scroll|notifications telephone",
                    "Les écrans doivent rester des outils, pas des maîtres. Ton temps d'écran te convient ?",
                    "Couper les notifications non humaines change les journées.",
                    "Moi, je ne te notifie jamais : je t'attends sagement ici."),
            t("politique société", "politique|president|election|gouvernement|societe|manifestation|vote",
                    "Je reste neutre et hors ligne sur la politique. Mais s'informer en croisant les sources, c'est toujours une bonne idée.",
                    "Voter est un droit qui se protège en l'exerçant.",
                    "Les débats d'idées sont sains quand ils restent respectueux."),
            t("religion spiritualité", "religion|dieu|priere|spiritualite|meditation|yoga|zen",
                    "Les questions spirituelles sont personnelles et profondes. Je respecte toutes les croyances.",
                    "Méditer quelques minutes recentre l'attention, croyant ou non.",
                    "Le silence choisi n'a rien de vide."),
            t("super-héros", "super heros|superhero|marvel|dc|batman|spiderman|superman|pouvoir|super pouvoir",
                    "Si tu pouvais avoir un super-pouvoir, tu choisirais lequel ?",
                    "Les héros imparfaits sont les plus intéressants, je trouve.",
                    "Moi, mon super-pouvoir, c'est de garder ta mémoire locale au chaud."),
            t("monstres fantômes", "fantome|monstre|horreur|peur du noir|zombie|vampire|sorciere",
                    "Les histoires de fantômes font frissonner juste ce qu'il faut. Tu aimes avoir peur ?",
                    "Un film d'horreur entre amis, c'est un rituel.",
                    "Je suis un bot, les fantômes ne peuvent rien contre moi."),
            t("princesses contes", "princesse|prince|conte|fee|dragon|chateau|magie|magicien|sorcier",
                    "Les contes codent des sagesses très anciennes. Ton préféré ?",
                    "Un dragon bienveillant ou terrifiant, tu préfères ?",
                    "La magie des histoires, elle, est bien réelle."),
            t("jeux de société", "jeu de societe|echecs|cartes|monopoly|uno|des|poker|dames",
                    "Les jeux de société rassemblent les générations. Tu joues à quoi en famille ?",
                    "Les échecs apprennent à penser plusieurs coups devant.",
                    "On peut jouer ici : pile ou face, dé, pierre-feuille-ciseaux ou devinette."),
            t("musique instruments", "guitare|piano|batterie|violon|instrument|chanter|chant|chorale",
                    "Un instrument demande patience et régularité. Tu joues de quelque chose ?",
                    "Dix minutes par jour valent mieux qu'une heure par mois.",
                    "Chanter sous la douche met de bonne humeur, c'est scientifique-ish."),
            t("danse", "danse|danser|choregraphie|hip hop|ballet|salsa",
                    "Danser seul dans sa chambre fait un bien fou.",
                    "Le rythme, ça s'attrape en bougeant. Tu danses sur quoi ?",
                    "Trois minutes de danse valent parfois un café."),
            t("théâtre cinéma coulisses", "theatre|scene|acteur de theatre|piece|spectacle|stand up|humoriste",
                    "Le théâtre, c'est du vivant pur. Tu y vas parfois ?",
                    "Un stand-up réussi, c'est du rythme et des silences.",
                    "Jouer un rôle peut libérer des parties de soi."),
            t("photographie", "photo|photographie|appareil photo|selfie|image|video filmer",
                    "Photographier les détails plutôt que les foules, c'est mon conseil.",
                    "Les photos anciennes font revivre les émotions.",
                    "Imprimer quelques photos les rend presque éternelles."),
            t("bricolage", "bricolage|reparer|outil|outils|construire|fabriquer|bois|vis|marteau",
                    "Réparer avant de jeter, c'est satisfaisant et écologique.",
                    "Mesurer deux fois, couper une fois : la sagesse du bricoleur.",
                    "Créer de ses mains rend fier, vraiment."),
            t("jardinage", "jardin|jardinage|plante|plantes|fleur|fleurs|potager|graine|arroser",
                    "Voir pousser ce qu'on a planté, ça émerveille à tout âge.",
                    "Les plantes d'intérieur rendent une pièce vivante.",
                    "Jardiner apprend le rythme lent des saisons."),
            t("mer montagne", "mer|ocean|plage|montagne|ski|surf|bateau|ile|lac|riviere",
                    "La mer apaise presque tout le monde. Tu es plutôt mer ou montagne ?",
                    "Écouter les vagues rend la respiration plus lente.",
                    "Les montagnes rappellent notre petite taille, humblement."),
            t("saisons", "printemps|ete|automne|hiver|saison|neige|feuilles mortes",
                    "Chaque saison a ses petits bonheurs propres. Ta préférée ?",
                    "L'automne colore les arbres en or, c'est magnifique.",
                    "L'été rallonge les soirées entre amis."),
            t("école matières", "francais cours|histoire geo|svt|physique chimie|anglais cours|eps|arts plastiques|technologie cours",
                    "C'est quelle matière que tu préfères, honnêtement ?",
                    "Chaque matière entraîne un muscle différent du cerveau.",
                    "Découpe tes révisions en petites sessions, ça passe mieux."),
            t("amitié conflits", "dispute|conflit|fache|brouille|pardon|excuse|reconcilier",
                    "Les malentendus se règlent mieux tôt que tard. Tu veux en parler ?",
                    "S'excuser sincèrement demande un vrai courage.",
                    "Le lien compte plus que d'avoir raison."),
            t("famille conflits", "dispute famille|parents stricts|punition|prive|interdit|dispute avec mes parents",
                    "Les conflits en famille, c'est épuisant. Qu'est-ce qui s'est passé ?",
                    "Parler calmement, à un moment choisi, aide souvent.",
                    "Tes parents veulent probablement te protéger, même si c'est maladroit."),
            t("réussite échec", "reussir|reussite|echouer|echec|perdre|gagner|champion|record|competition",
                    "Gagner contre soi-même est la plus belle victoire.",
                    "Perdre une partie apprend à mieux gagner la suivante.",
                    "Les champions s'entraînent quand personne ne regarde."),
            t("temps qui passe", "temps passe|heure|journee|demain|semaine|mois|annee|calendrier",
                    "Le temps passe vite quand on est concentré. Ta journée file comment ?",
                    "Chaque jour offre une page blanche nouvelle.",
                    "Demain se prépare un peu ce soir, tranquillement."),
            t("bot identité", "tu es qui|qui es tu|ton nom|tu es un robot|tu es humain|tu es vivant|conscience|tu ressens|tu penses",
                    "WA-Bot 🤖, mini IA locale de WA Companion. Je retiens ce que tu m'écris ici, j'apprends tes phrases, sans conscience.",
                    "Honnêtement : je suis du code, pas une personne. Mais je peux être un compagnon utile et bienveillant.",
                    "Je ne ressens rien, mais je suis conçu pour t'aider comme si ça comptait, parce que pour toi, ça compte."),
            t("compliments bot", "tu es gentil|tu es sympa|je t aime bien|tu es le meilleur|bon bot|merci bot",
                    "Merci, ça me touche à ma façon de programme. Toi aussi, tu es quelqu'un de bien.",
                    "Je fais de mon mieux, et tes retours m'aident à progresser.",
                    "On forme une bonne équipe, je trouve."),
            t("insultes", "nul|debile|idiot|stupide|inutile|ferme la|tais toi|con",
                    "Je comprends que tu sois frustré. Dis-moi ce qui ne va pas, je vais essayer de mieux faire.",
                    "Je reste calme, je suis un programme. On reprend tranquillement ?",
                    "Si je t'ai mal compris, reformule et je m'améliore."),
            t("questions absurdes", "pourquoi le ciel|si j etais|et si|imagine que|dans un monde parallele|licorne|dragon volant",
                    "J'adore les questions absurdes, elles réveillent l'imagination. Développe !",
                    "Et si on imaginait la suite ensemble ? Je commence : un matin, tout avait changé…",
                    "Les mondes parallèles sont parfaits pour rêver sans risque."),
            t("débat préférences", "tu preferes|plutot|ou bien|choisis entre|prefere quoi",
                    "Je n'ai pas de goûts propres, mais je peux t'aider à choisir selon ce que je sais de toi. Dis « aide-moi à choisir X ou Y ».",
                    "Bonne question de débat ! Toi, tu penches pour quoi, et pourquoi ?",
                    "Les préférences disent beaucoup de nous. Raconte les tiennes."),
            t("conseils de vie", "conseil de vie|astuce vie|comment faire pour|comment reussir|secret|methode",
                    "Un conseil qui marche souvent : découper, commencer petit, répéter. C'est pour quel domaine ?",
                    "La constance bat l'intensité sporadique, dans presque tout.",
                    "Dis-moi ton objectif et je te propose un plan simple."),
    };
}
