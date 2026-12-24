package com.example.wacompanion;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.lang.reflect.Method;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class WhatsAppNotificationListener extends NotificationListenerService {

    // Ces clés doivent rester identiques à celles utilisées dans MainActivity.
    private static final String PREFS = "wa_companion";
    private static final String HISTORY = "notifications";

    // Clé séparée : elle ne modifie pas le format de l'historique.
    // Elle mémorise les notifications supprimées localement pour éviter
    // qu'une synchronisation les réenregistre tant qu'elles sont actives.
    private static final String DELETED = "deleted_notifications";
    private static final int MAX_NOTIFICATIONS = 2000;
    private static final int MAX_DELETED = 200;
    private static final long DELETED_RETENTION_MS = 7L * 24L * 60L * 60L * 1000L;

    // Verrou commun avec MainActivity pour éviter que le service et
    // l'interface réécrivent l'historique en même temps.
    public static final Object HISTORY_LOCK = new Object();

    private static final Map<String, ReplyAction> ACTIVE_REPLIES =
            new HashMap<String, ReplyAction>();
    // Action de réponse par conversation (package|contact), en
    // plus de la clé de notification : après un envoi, WhatsApp
    // met à jour ou remplace la notification et la clé peut
    // changer, mais le PendingIntent de réponse rapide reste
    // réutilisable, comme depuis la notification Android.
    // Mémoire uniquement, jamais stocké sur le disque.
    private static final Map<String, ReplyAction> CONVERSATION_REPLIES =
            new HashMap<String, ReplyAction>();
    // contentIntent par conversation, pour rouvrir directement la
    // bonne discussion dans WhatsApp (« Continuer dans WhatsApp »).
    // Mémoire uniquement, expiré et plafonné comme les réponses.
    private static final Map<String, PendingIntent> CONTENT_INTENTS =
            new HashMap<String, PendingIntent>();
    private static final Map<String, Long> CACHE_TIMES =
            new HashMap<String, Long>();
    private static final long CACHE_RETENTION_MS =
            7L * 24L * 60L * 60L * 1000L;
    private static final int MAX_CACHED_CONVERSATIONS = 100;
    private static volatile WhatsAppNotificationListener instance;
    // Révision des données visibles par l'interface (historique
    // et canaux de réponse) : MainActivity s'en sert comme
    // empreinte légère au lieu de reparcourir 2000 messages.
    private static volatile long dataRevision = 0L;

    public static long dataRevision() {
        return dataRevision;
    }

    private static void bumpDataRevision() {
        dataRevision++;
    }

    public static java.util.HashSet<String> activeReplyKeys() {
        synchronized (ACTIVE_REPLIES) {
            return new java.util.HashSet<String>(ACTIVE_REPLIES.keySet());
        }
    }

    private static class ReplyAction {
        final PendingIntent pendingIntent;
        final RemoteInput remoteInput;
        final String conversationKey;

        ReplyAction(PendingIntent pendingIntent, RemoteInput remoteInput,
                    String conversationKey) {
            this.pendingIntent = pendingIntent;
            this.remoteInput = remoteInput;
            this.conversationKey = conversationKey;
        }
    }

    // Même clé que MainActivity.conversationKey().
    public static String conversationKey(String packageName,
                                         String contact) {
        if (packageName == null) packageName = "com.whatsapp";
        if (contact == null) contact = "WhatsApp";
        return packageName + "|"
                + contact.trim().toLowerCase(Locale.ROOT);
    }

    private static void pruneCachesLocked() {
        long cutoff = System.currentTimeMillis() - CACHE_RETENTION_MS;
        Iterator<Map.Entry<String, Long>> iterator =
                CACHE_TIMES.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Long> entry = iterator.next();
            if (entry.getValue() == null
                    || entry.getValue().longValue() < cutoff) {
                CONVERSATION_REPLIES.remove(entry.getKey());
                CONTENT_INTENTS.remove(entry.getKey());
                iterator.remove();
                bumpDataRevision();
            }
        }
        while (CONVERSATION_REPLIES.size()
                > MAX_CACHED_CONVERSATIONS) {
            String oldestKey = null;
            long oldestTime = Long.MAX_VALUE;
            for (Map.Entry<String, Long> entry
                    : CACHE_TIMES.entrySet()) {
                if (entry.getValue() != null
                        && entry.getValue().longValue() < oldestTime) {
                    oldestTime = entry.getValue().longValue();
                    oldestKey = entry.getKey();
                }
            }
            if (oldestKey == null) break;
            CONVERSATION_REPLIES.remove(oldestKey);
            CONTENT_INTENTS.remove(oldestKey);
            CACHE_TIMES.remove(oldestKey);
            bumpDataRevision();
        }
    }

    public static void syncActiveNotifications() {
        WhatsAppNotificationListener service = instance;
        if (service == null) return;
        try {
            StatusBarNotification[] active = service.getActiveNotifications();
            if (active != null) {
                for (int i = 0; i < active.length; i++) {
                    service.saveNotification(active[i]);
                }
            }
        } catch (Exception e) {
            // Ignoré : le service réessaiera lors d'une prochaine synchronisation.
        }
    }

    public static boolean canReply(String notificationKey) {
        if (notificationKey == null || notificationKey.isEmpty()) return false;
        synchronized (ACTIVE_REPLIES) {
            return ACTIVE_REPLIES.containsKey(notificationKey);
        }
    }

    public static boolean canReplyConversation(String conversationKey) {
        if (conversationKey == null || conversationKey.isEmpty()) {
            return false;
        }
        synchronized (ACTIVE_REPLIES) {
            pruneCachesLocked();
            return CONVERSATION_REPLIES.containsKey(conversationKey);
        }
    }

    public static boolean sendReply(Context context, String notificationKey, String replyText) {
        ReplyAction action;
        synchronized (ACTIVE_REPLIES) {
            action = ACTIVE_REPLIES.get(notificationKey);
        }
        return sendWithAction(context, action, notificationKey, replyText);
    }

    // Enchaîner plusieurs réponses dans la même conversation,
    // comme depuis la notification : le PendingIntent est
    // réutilisé tant que WhatsApp le maintient. En cas d'échec
    // réel, l'action est retirée et l'appelant propose le secours
    // (« Continuer dans WhatsApp » / message en attente).
    public static boolean sendReplyConversation(Context context,
                                                String conversationKey,
                                                String replyText) {
        ReplyAction action;
        synchronized (ACTIVE_REPLIES) {
            pruneCachesLocked();
            action = CONVERSATION_REPLIES.get(conversationKey);
        }
        return sendWithAction(context, action, null, replyText);
    }

    private static boolean sendWithAction(Context context,
                                          ReplyAction action,
                                          String notificationKey,
                                          String replyText) {
        if (context == null || replyText == null
                || replyText.trim().isEmpty()) return false;
        if (action == null || action.pendingIntent == null
                || action.remoteInput == null) {
            return false;
        }
        try {
            Intent intent = new Intent();
            Bundle results = new Bundle();
            results.putCharSequence(action.remoteInput.getResultKey(),
                    replyText.trim());
            RemoteInput[] inputs = new RemoteInput[1];
            inputs[0] = action.remoteInput;
            RemoteInput.addResultsToIntent(inputs, intent, results);
            action.pendingIntent.send(context, 0, intent);
            // Succès : on GARDE l'action. Elle est réutilisable
            // pour le message suivant, exactement comme depuis
            // la notification WhatsApp.
            return true;
        } catch (Exception e) {
            synchronized (ACTIVE_REPLIES) {
                if (notificationKey != null) {
                    ACTIVE_REPLIES.remove(notificationKey);
                }
                if (action.conversationKey != null) {
                    CONVERSATION_REPLIES.remove(action.conversationKey);
                    CACHE_TIMES.remove(action.conversationKey);
                }
                bumpDataRevision();
            }
            return false;
        }
    }

    // Ouvre directement la conversation dans WhatsApp grâce au
    // contentIntent de sa notification, quand il est encore en
    // mémoire. Renvoie false si l'appelant doit ouvrir WhatsApp
    // normalement.
    public static boolean openConversation(Context context,
                                           String conversationKey) {
        if (context == null || conversationKey == null) return false;
        PendingIntent intent;
        synchronized (ACTIVE_REPLIES) {
            pruneCachesLocked();
            intent = CONTENT_INTENTS.get(conversationKey);
        }
        if (intent == null) return false;
        try {
            intent.send(context, 0, null);
            return true;
        } catch (Exception e) {
            synchronized (ACTIVE_REPLIES) {
                CONTENT_INTENTS.remove(conversationKey);
                bumpDataRevision();
            }
            return false;
        }
    }

    /**
     * Mémorise une suppression locale. La date permet de distinguer
     * l'ancienne notification supprimée d'un nouveau message qui
     * réutiliserait plus tard la même clé.
     */
    public static void markDeleted(Context context, String notificationKey, long notificationTime) {
        if (context == null || notificationKey == null || notificationKey.isEmpty()) return;

        synchronized (HISTORY_LOCK) {
            SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            JSONObject deleted = readDeleted(prefs);
            try {
                deleted.put(notificationKey, notificationTime);
            } catch (JSONException e) {
                return;
            }
            writeDeleted(prefs, deleted);
        }

        synchronized (ACTIVE_REPLIES) {
            ACTIVE_REPLIES.remove(notificationKey);
            bumpDataRevision();
        }
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        instance = this;
        syncActiveNotifications();
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        if (instance == this) {
            instance = null;
        }
        synchronized (ACTIVE_REPLIES) {
            ACTIVE_REPLIES.clear();
            CONVERSATION_REPLIES.clear();
            CONTENT_INTENTS.clear();
            CACHE_TIMES.clear();
            bumpDataRevision();
        }
    }

    @Override
    public void onDestroy() {
        if (instance == this) {
            instance = null;
        }
        synchronized (ACTIVE_REPLIES) {
            ACTIVE_REPLIES.clear();
            CONVERSATION_REPLIES.clear();
            CONTENT_INTENTS.clear();
            CACHE_TIMES.clear();
            bumpDataRevision();
        }
        super.onDestroy();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        instance = this;
        saveNotification(sbn);
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null || sbn.getKey() == null) return;

        String key = sbn.getKey();
        synchronized (ACTIVE_REPLIES) {
            // On retire la clé de notification, mais on garde le
            // canal de la conversation : WhatsApp remplace souvent
            // la notification après une réponse, et le
            // PendingIntent reste réutilisable pour enchaîner.
            // Il expirera tout seul ou sera retiré si un envoi
            // échoue vraiment.
            ACTIVE_REPLIES.remove(key);
            bumpDataRevision();
        }

        // La notification n'est plus active : la trace de suppression
        // n'est plus nécessaire et un futur message pourra être enregistré.
        synchronized (HISTORY_LOCK) {
            SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
            JSONObject deleted = readDeleted(prefs);
            if (deleted.has(key)) {
                deleted.remove(key);
                writeDeleted(prefs, deleted);
            }
        }
    }

    // Extrait et met en cache, dès l'arrivée de la notification
    // et AVANT les filtres de contenu : action de réponse rapide
    // (par clé et par conversation) et contentIntent. Une
    // notification filtrée ensuite (résumé, technique, message
    // vide, suppression locale) ne doit pas faire perdre le
    // canal de réponse alors qu'Android le propose toujours.
    private void cacheReplyAction(String key, String packageName,
                                  String contact,
                                  Notification notification) {
        if (notification == null) return;
        String convKey = conversationKey(packageName, contact);
        boolean usableContact = contact != null
                && !contact.trim().isEmpty()
                && !"WhatsApp".equals(contact.trim());
        synchronized (ACTIVE_REPLIES) {
            pruneCachesLocked();
            if (usableContact && notification.contentIntent != null) {
                CONTENT_INTENTS.put(convKey, notification.contentIntent);
                CACHE_TIMES.put(convKey, System.currentTimeMillis());
                bumpDataRevision();
            }
        }
        Notification.Action[] actions = notification.actions;
        if (actions != null) {
            for (int i = 0; i < actions.length; i++) {
                Notification.Action action = actions[i];
                if (action == null || action.actionIntent == null) continue;
                RemoteInput[] remoteInputs = action.getRemoteInputs();
                if (remoteInputs != null && remoteInputs.length > 0) {
                    for (int j = 0; j < remoteInputs.length; j++) {
                        RemoteInput input = remoteInputs[j];
                        if (input != null) {
                            ReplyAction replyAction = new ReplyAction(
                                    action.actionIntent, input,
                                    usableContact ? convKey : null);
                            synchronized (ACTIVE_REPLIES) {
                                if (key != null && !key.isEmpty()) {
                                    ACTIVE_REPLIES.put(key, replyAction);
                                }
                                if (usableContact) {
                                    CONVERSATION_REPLIES.put(convKey,
                                            replyAction);
                                    CACHE_TIMES.put(convKey,
                                            System.currentTimeMillis());
                                    pruneCachesLocked();
                                }
                                bumpDataRevision();
                            }
                            return;
                        }
                    }
                }
            }
        }
        // Cette notification ne propose pas de réponse : on retire
        // seulement sa clé. Le canal de la conversation, lui, est
        // conservé : une notification de remplacement peut arriver
        // et le PendingIntent précédent reste souvent valable.
        if (key != null && !key.isEmpty()) {
            synchronized (ACTIVE_REPLIES) {
                ACTIVE_REPLIES.remove(key);
                bumpDataRevision();
            }
        }
    }

    // Un message individuel extrait d'une notification, avant
    // stockage. Une notification cumulative WhatsApp contient
    // souvent plusieurs messages : chacun devient un élément
    // daté de l'historique, au lieu d'une grosse bulle.
    private static class ExtractedMessage {
        String sender = "";
        String text = "";
        long time = 0L;
        boolean own = false;
    }

    private void saveNotification(StatusBarNotification sbn) {
        if (sbn == null) return;
        String packageName = sbn.getPackageName();
        if (!"com.whatsapp".equals(packageName) && !"com.whatsapp.w4b".equals(packageName)) {
            return;
        }

        Notification notification = sbn.getNotification();
        if (notification == null || notification.extras == null) return;

        Bundle extras = notification.extras;
        String notificationKey = sbn.getKey();
        if (notificationKey == null) notificationKey = "";

        List<ExtractedMessage> extracted =
                extractMessages(notification, sbn.getPostTime());

        String contact = resolveContact(extras, extracted);

        // Canal de réponse mis en cache immédiatement, avant tout
        // filtre de contenu, dès qu'un contact est exploitable.
        // Jamais sous « Vous » : ce n'est pas une conversation.
        if (!isSelfLabel(contact)) {
            cacheReplyAction(notificationKey, packageName, contact,
                    notification);
        }

        // Ignore les résumés de groupe et les notifications techniques.
        if ((notification.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        if ((notification.flags & Notification.FLAG_ONGOING_EVENT) != 0) return;
        if ((notification.flags & Notification.FLAG_FOREGROUND_SERVICE) != 0) return;
        if (Notification.CATEGORY_CALL.equals(notification.category)) return;
        if (Notification.CATEGORY_SERVICE.equals(notification.category)) return;
        if (Notification.CATEGORY_PROGRESS.equals(notification.category)) return;
        if (extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0) return;

        if (extracted.isEmpty()) {
            if (extras.containsKey(Notification.EXTRA_PICTURE)) {
                ExtractedMessage photo = new ExtractedMessage();
                photo.text = "📷 Photo";
                photo.time = sbn.getPostTime();
                extracted.add(photo);
            } else {
                return;
            }
        }
        if (isSelfLabel(contact)) {
            // Impossible de savoir à quelle conversation ces
            // messages appartiennent : on ne crée pas de fausse
            // conversation « Vous ».
            return;
        }

        // Éléments à stocker, format inchangé :
        // key/contact/message/time/package.
        List<JSONObject> newItems = new ArrayList<JSONObject>();
        List<String> newSignatures = new ArrayList<String>();
        for (int i = 0; i < extracted.size(); i++) {
            ExtractedMessage message = extracted.get(i);
            String text = message.text == null
                    ? "" : message.text.trim();
            if (text.isEmpty()) continue;
            if (isTechnicalMessage(contact, text)) continue;
            String stored;
            if (message.own) {
                stored = "Moi : " + text;
            } else if (!message.sender.isEmpty()
                    && !message.sender.equalsIgnoreCase(contact)) {
                stored = message.sender + " : " + text;
            } else {
                stored = text;
            }
            long time = message.time > 0
                    ? message.time : sbn.getPostTime();
            String senderNorm = message.own
                    ? "moi"
                    : normalizeKeyPart(message.sender.isEmpty()
                            ? contact : message.sender);
            String key = "msg-" + stableHash(packageName + "|"
                    + normalizeKeyPart(contact) + "|" + senderNorm
                    + "|" + time + "|" + normalizeKeyPart(text));
            JSONObject item = new JSONObject();
            try {
                item.put("key", key);
                item.put("contact", contact);
                item.put("message", stored);
                item.put("time", time);
                item.put("package", packageName);
            } catch (JSONException e) {
                continue;
            }
            newItems.add(item);
            newSignatures.add(signature(packageName, contact,
                    senderNorm, text));
        }
        if (newItems.isEmpty()) return;

        synchronized (HISTORY_LOCK) {
            SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
            JSONObject deleted = readDeleted(prefs);

            if (!notificationKey.isEmpty()) {
                long deletedTime = deleted.optLong(notificationKey, -1L);
                if (deletedTime >= 0 && sbn.getPostTime() <= deletedTime) {
                    // Supprimée localement et toujours active :
                    // ne pas la réenregistrer.
                    synchronized (ACTIVE_REPLIES) {
                        ACTIVE_REPLIES.remove(notificationKey);
                        bumpDataRevision();
                    }
                    return;
                }
                if (deletedTime >= 0) {
                    // Nouveau message plus récent avec la même clé.
                    deleted.remove(notificationKey);
                    writeDeleted(prefs, deleted);
                }
            }

            JSONArray oldHistory;
            try {
                String data = prefs.getString(HISTORY, "[]");
                oldHistory = new JSONArray(data == null ? "[]" : data);
            } catch (JSONException e) {
                oldHistory = new JSONArray();
            }

            // Signatures des éléments déjà stockés, pour ne pas
            // dupliquer : réponse locale déjà présente dans la
            // notification, message importé, ou même message revu
            // à chaque mise à jour de la notification cumulative.
            List<JSONObject> keptOld = new ArrayList<JSONObject>();
            // Signatures seulement pour cette conversation, en
            // table de hachage : avant, chaque synchronisation
            // normalisait les 2000 messages stockés.
            Map<String, List<Long>> keptBySignature =
                    new HashMap<String, List<Long>>();
            java.util.HashSet<String> keptKeys =
                    new java.util.HashSet<String>();
            boolean historyDirty = false;
            for (int i = 0; i < oldHistory.length(); i++) {
                JSONObject oldItem = oldHistory.optJSONObject(i);
                if (oldItem == null) continue;
                String oldKey = oldItem.optString("key", "");
                String oldContact = oldItem.optString("contact", "");
                String oldMessage = oldItem.optString("message", "");
                long oldTime = oldItem.optLong("time", 0L);
                String oldPackage = oldItem.optString(
                        "package", "com.whatsapp");

                // Ancienne grosse bulle cumulative portant la clé
                // de cette notification : si son contenu est
                // couvert par les messages éclatés, elle est
                // remplacée par eux. Sinon on la garde renommée,
                // comme avant, pour ne rien perdre.
                if (!notificationKey.isEmpty()
                        && notificationKey.equals(oldKey)) {
                    if (coveredByNew(oldMessage, newItems)) {
                        historyDirty = true;
                        continue;
                    }
                    try {
                        oldItem.put("key", oldKey + "#" + oldTime);
                        oldKey = oldKey + "#" + oldTime;
                        historyDirty = true;
                    } catch (JSONException ignored) {
                    }
                }
                keptOld.add(oldItem);
                keptKeys.add(oldKey);
                if (packageName.equals(oldPackage)
                        && contact.equalsIgnoreCase(oldContact)) {
                    String signature = storedSignature(oldPackage,
                            oldContact, oldMessage);
                    List<Long> times = keptBySignature.get(signature);
                    if (times == null) {
                        times = new ArrayList<Long>();
                        keptBySignature.put(signature, times);
                    }
                    times.add(Long.valueOf(oldTime));
                }
            }

            List<JSONObject> items = new ArrayList<JSONObject>();
            for (int i = 0; i < newItems.size(); i++) {
                JSONObject item = newItems.get(i);
                String key = item.optString("key", "");
                long time = item.optLong("time", 0L);
                // Supprimé localement un par un : ne pas le
                // réenregistrer tant que la notification vit.
                if (deleted.has(key)
                        && time <= deleted.optLong(key, 0L)) {
                    continue;
                }
                if (keptKeys.contains(key)) {
                    continue;
                }
                // Même expéditeur, même texte, temps proche :
                // déjà connu (réponse locale, import, ancienne
                // bulle). Chaque élément stocké ne couvre qu'un
                // seul doublon, pour garder les vrais répétés.
                boolean duplicate = false;
                List<Long> times =
                        keptBySignature.get(newSignatures.get(i));
                if (times != null) {
                    for (int j = 0; j < times.size(); j++) {
                        if (Math.abs(times.get(j).longValue()
                                - time) <= 120000L) {
                            times.remove(j);
                            duplicate = true;
                            break;
                        }
                    }
                }
                if (!duplicate) {
                    items.add(item);
                }
            }
            if (items.isEmpty() && !historyDirty) {
                // Synchronisation sans nouveauté : ne pas trier
                // ni réécrire les 2000 éléments.
                return;
            }
            items.addAll(keptOld);

            Collections.sort(items, new Comparator<JSONObject>() {
                @Override
                public int compare(JSONObject left, JSONObject right) {
                    long leftTime = left.optLong("time", 0L);
                    long rightTime = right.optLong("time", 0L);
                    if (leftTime == rightTime) return 0;
                    return leftTime > rightTime ? -1 : 1;
                }
            });

            JSONArray newHistory = new JSONArray();
            for (int i = 0; i < items.size() && i < MAX_NOTIFICATIONS; i++) {
                newHistory.put(items.get(i));
            }
            prefs.edit().putString(HISTORY, newHistory.toString()).apply();
            bumpDataRevision();
        }
    }

    // Le vrai contact/groupe : titre de conversation, sinon
    // titre, sinon expéditeur entrant des messages. « Vous » /
    // « You » n'est jamais un contact.
    private String resolveContact(Bundle extras,
                                  List<ExtractedMessage> extracted) {
        CharSequence conversationTitle =
                extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE);
        CharSequence title =
                extras.getCharSequence(Notification.EXTRA_TITLE);
        String contact = cleanContact(firstNonEmpty(
                conversationTitle, title, "WhatsApp"));
        if (!isSelfLabel(contact)) {
            return contact;
        }
        String onlySender = null;
        for (int i = 0; i < extracted.size(); i++) {
            ExtractedMessage message = extracted.get(i);
            if (!message.own && !message.sender.isEmpty()
                    && !isSelfLabel(message.sender)) {
                if (onlySender == null) {
                    onlySender = message.sender;
                } else if (!onlySender.equalsIgnoreCase(
                        message.sender)) {
                    return "Groupe WhatsApp";
                }
            }
        }
        return onlySender == null ? contact : onlySender;
    }

    private boolean isSelfLabel(String name) {
        if (name == null) return false;
        String lower = name.trim().toLowerCase(Locale.ROOT);
        return lower.equals("vous") || lower.equals("you")
                || lower.equals("moi");
    }

    private String normalizeKeyPart(String value) {
        if (value == null) return "";
        return value.trim().toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ");
    }

    private String signature(String packageName, String contact,
                             String senderNorm, String text) {
        return packageName + "|" + normalizeKeyPart(contact)
                + "|" + senderNorm + "|" + normalizeKeyPart(text);
    }

    // Signature d'un élément déjà stocké, dans le même format
    // que signature() : on retire les préfixes « Moi : » et
    // « Expéditeur : » du texte stocké.
    private String storedSignature(String packageName, String contact,
                                   String storedMessage) {
        String message = storedMessage == null
                ? "" : storedMessage.trim();
        if (message.startsWith("Moi : ")) {
            return signature(packageName, contact, "moi",
                    message.substring("Moi : ".length()));
        }
        int colon = message.indexOf(" : ");
        if (colon > 0 && colon <= 80) {
            String sender = message.substring(0, colon).trim();
            if (!sender.equalsIgnoreCase(contact)
                    && sender.indexOf('\n') < 0) {
                return signature(packageName, contact,
                        normalizeKeyPart(sender),
                        message.substring(colon + 3));
            }
        }
        return signature(packageName, contact,
                normalizeKeyPart(contact), message);
    }

    // L'ancienne bulle cumulative est-elle entièrement contenue
    // dans les nouveaux messages éclatés ?
    private boolean coveredByNew(String oldMessage,
                                 List<JSONObject> newItems) {
        if (oldMessage == null || oldMessage.trim().isEmpty()) {
            return true;
        }
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < newItems.size(); i++) {
            joined.append('\n').append(
                    newItems.get(i).optString("message", ""));
        }
        String haystack = normalizeKeyPart(joined.toString());
        String[] lines = oldMessage.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = normalizeKeyPart(lines[i]);
            if (!line.isEmpty() && haystack.indexOf(line) < 0) {
                return false;
            }
        }
        return true;
    }

    private String stableHash(String value) {
        try {
            MessageDigest digest =
                    MessageDigest.getInstance("SHA-1");
            byte[] bytes = digest.digest(
                    value.getBytes("UTF-8"));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < bytes.length && i < 10; i++) {
                hex.append(String.format(Locale.ROOT,
                        "%02x", Byte.valueOf(bytes[i])));
            }
            return hex.toString();
        } catch (Exception e) {
            return String.valueOf(Math.abs(value.hashCode()));
        }
    }

    // Extraction des messages individuels. Voie principale :
    // les bundles MessagingStyle de EXTRA_MESSAGES, lus par
    // Message.getMessagesFromBundleArray (framework Android,
    // sans AndroidX : extractMessagingStyleFromNotification
    // n'existe que dans NotificationCompat). Chaque message
    // donne son heure et son expéditeur (Person).
    // Repli : les extras bruts.
    private List<ExtractedMessage> extractMessages(
            Notification notification, long postTime) {
        List<ExtractedMessage> result =
                new ArrayList<ExtractedMessage>();
        try {
            Parcelable[] bundles = notification.extras
                    .getParcelableArray(Notification.EXTRA_MESSAGES);
            if (bundles != null && bundles.length > 0) {
                Object user = messagingUser(notification);
                List<Notification.MessagingStyle.Message> messages =
                        Notification.MessagingStyle.Message
                                .getMessagesFromBundleArray(bundles);
                for (int i = 0; messages != null
                        && i < messages.size(); i++) {
                    Notification.MessagingStyle.Message message =
                            messages.get(i);
                    if (message == null || message.getText() == null) {
                        continue;
                    }
                    String text = message.getText().toString().trim();
                    if (text.isEmpty()) continue;
                    ExtractedMessage extracted = new ExtractedMessage();
                    extracted.text = text;
                    extracted.time = message.getTimestamp() > 0
                            ? message.getTimestamp() : postTime;
                    Object senderPerson = senderPerson(message);
                    String senderName = senderName(message);
                    if (senderName.isEmpty()) {
                        senderName = personName(senderPerson);
                    }
                    extracted.sender = senderName;
                    extracted.own = isOwnMessage(senderPerson, user,
                            senderName);
                    result.add(extracted);
                }
                if (!result.isEmpty()) {
                    return result;
                }
            }
        } catch (Exception e) {
            // Repli sur les extras bruts ci-dessous.
        }
        return extractFromExtras(notification.extras, postTime);
    }

    // L'utilisateur du MessagingStyle (Vioue), lu dans les
    // extras de la notification. Person n'existe qu'à partir
    // d'Android 9 (API 28) et l'app vise aussi Android 8 :
    // on le manipule donc comme un Object, par réflexion.
    private Object messagingUser(Notification notification) {
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                return notification.extras
                        .getParcelable("android.messagingUser");
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    // Nom d'expéditeur du message, via réflexion :
    // getSender() est déprécié depuis Android 9.
    private String senderName(
            Notification.MessagingStyle.Message message) {
        try {
            Method getSender = message.getClass()
                    .getMethod("getSender");
            Object sender = getSender.invoke(message);
            return sender == null ? "" : sender.toString().trim();
        } catch (Exception e) {
            return "";
        }
    }

    private Object senderPerson(
            Notification.MessagingStyle.Message message) {
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                Method getSenderPerson = message.getClass()
                        .getMethod("getSenderPerson");
                return getSenderPerson.invoke(message);
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private String personName(Object person) {
        if (person == null) return "";
        try {
            Method getName = person.getClass().getMethod("getName");
            Object name = getName.invoke(person);
            return name == null ? "" : name.toString().trim();
        } catch (Exception e) {
            return "";
        }
    }

    private String personKey(Object person) {
        if (person == null) return "";
        try {
            Method getKey = person.getClass().getMethod("getKey");
            Object key = getKey.invoke(person);
            return key == null ? "" : key.toString();
        } catch (Exception e) {
            return "";
        }
    }

    // Message de Vioue ? D'abord la comparaison Person avec
    // l'utilisateur du style (fiable), puis le libellé
    // « Vous »/« You », et seulement en dernier recours
    // l'expéditeur vide des anciennes notifications. Si un
    // Person différent de l'utilisateur est présent, le
    // message est reçu, même sans nom affichable : on
    // n'étiquette plus des messages reçus « Moi ».
    private boolean isOwnMessage(Object senderPerson, Object user,
                                 String senderName) {
        if (senderPerson != null && user != null) {
            String senderKey = personKey(senderPerson);
            String userKey = personKey(user);
            if (!senderKey.isEmpty() && !userKey.isEmpty()) {
                return senderKey.equals(userKey);
            }
            String userName = personName(user);
            if (!userName.isEmpty() && !senderName.isEmpty()) {
                return userName.equalsIgnoreCase(senderName);
            }
            return senderPerson.equals(user);
        }
        if (isSelfLabel(senderName)) {
            return true;
        }
        if (senderPerson != null) {
            // Expéditeur identifié mais pas d'utilisateur de
            // référence : reçu, sauf libellé « Vous » ci-dessus.
            return false;
        }
        return senderName.isEmpty();
    }

    // Repli sans MessagingStyle : EXTRA_MESSAGES brut, puis
    // texte long / lignes / texte simple, en éclatant les
    // lignes « Expéditeur : message » et « Vous : message ».
    private List<ExtractedMessage> extractFromExtras(
            Bundle extras, long postTime) {
        List<ExtractedMessage> result =
                new ArrayList<ExtractedMessage>();
        Parcelable[] messages =
                extras.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (messages != null) {
            Object user = null;
            if (Build.VERSION.SDK_INT >= 28) {
                try {
                    user = extras.getParcelable(
                            "android.messagingUser");
                } catch (Exception ignored) {
                }
            }
            for (int i = 0; i < messages.length; i++) {
                if (!(messages[i] instanceof Bundle)) continue;
                Bundle bundle = (Bundle) messages[i];
                CharSequence text = bundle.getCharSequence("text");
                if (text == null
                        || text.toString().trim().isEmpty()) {
                    continue;
                }
                CharSequence sender =
                        bundle.getCharSequence("sender");
                String senderName = sender == null
                        ? "" : sender.toString().trim();
                Object senderPerson = null;
                if (Build.VERSION.SDK_INT >= 28) {
                    try {
                        senderPerson = bundle.getParcelable(
                                "sender_person");
                    } catch (Exception ignored) {
                    }
                }
                if (senderName.isEmpty()) {
                    senderName = personName(senderPerson);
                }
                ExtractedMessage extracted = new ExtractedMessage();
                extracted.text = text.toString().trim();
                long time = bundle.getLong("time", 0L);
                extracted.time = time > 0 ? time : postTime;
                extracted.sender = senderName;
                extracted.own = isOwnMessage(senderPerson, user,
                        senderName);
                result.add(extracted);
            }
            if (!result.isEmpty()) {
                return result;
            }
        }

        String body = "";
        CharSequence bigText =
                extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (bigText != null
                && bigText.toString().trim().length() > 0) {
            body = bigText.toString();
        } else {
            CharSequence[] textLines = extras.getCharSequenceArray(
                    Notification.EXTRA_TEXT_LINES);
            if (textLines != null) {
                StringBuilder joined = new StringBuilder();
                for (int i = 0; i < textLines.length; i++) {
                    if (textLines[i] != null
                            && textLines[i].toString()
                                    .trim().length() > 0) {
                        if (joined.length() > 0) joined.append("\n");
                        joined.append(textLines[i].toString().trim());
                    }
                }
                body = joined.toString();
            }
            if (body.trim().isEmpty()) {
                CharSequence text =
                        extras.getCharSequence(Notification.EXTRA_TEXT);
                if (text != null) body = text.toString();
            }
        }
        body = body.trim();
        if (body.isEmpty()) {
            return result;
        }

        String[] lines = body.split("\n");
        // Éclatement seulement si la plupart des lignes ont la
        // forme « Nom : message » ; sinon c'est un seul message
        // multi-lignes, gardé entier.
        int prefixed = 0;
        for (int i = 0; i < lines.length; i++) {
            if (senderPrefix(lines[i]) != null) prefixed++;
        }
        if (lines.length > 1 && prefixed >= lines.length - 1
                && prefixed >= 2) {
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i].trim();
                if (line.isEmpty()) continue;
                String[] parts = senderPrefix(line);
                ExtractedMessage extracted = new ExtractedMessage();
                // Ordre conservé, heures approchées à la seconde.
                extracted.time = postTime
                        - (lines.length - 1 - i) * 1000L;
                if (parts != null) {
                    extracted.sender = parts[0];
                    extracted.text = parts[1];
                    extracted.own = isSelfLabel(parts[0]);
                } else {
                    extracted.text = line;
                }
                result.add(extracted);
            }
            return result;
        }

        ExtractedMessage single = new ExtractedMessage();
        single.time = postTime;
        String[] parts = senderPrefix(body);
        if (parts != null && isSelfLabel(parts[0])) {
            single.own = true;
            single.sender = parts[0];
            single.text = parts[1];
        } else {
            single.text = body;
        }
        result.add(single);
        return result;
    }

    // « Nom : message » -> {Nom, message}, sinon null.
    private String[] senderPrefix(String line) {
        if (line == null) return null;
        String trimmed = line.trim();
        int colon = trimmed.indexOf(" : ");
        int separatorLength = 3;
        if (colon < 0) {
            colon = trimmed.indexOf(": ");
            separatorLength = 2;
        }
        if (colon <= 0 || colon > 80) return null;
        String sender = trimmed.substring(0, colon).trim();
        String text = trimmed.substring(
                colon + separatorLength).trim();
        if (sender.isEmpty() || text.isEmpty()
                || sender.indexOf('\n') >= 0) {
            return null;
        }
        return new String[]{sender, text};
    }

    private String firstNonEmpty(CharSequence first, CharSequence second, String fallback) {
        if (first != null && first.toString().trim().length() > 0) {
            return first.toString().trim();
        }
        if (second != null && second.toString().trim().length() > 0) {
            return second.toString().trim();
        }
        return fallback;
    }

    private boolean isTechnicalMessage(String contact, String message) {

        String lower = message.toLowerCase(Locale.ROOT);
        String lowerContact = contact.toLowerCase(Locale.ROOT);
        if ((lowerContact.startsWith("suppression de la discussion")
                || lowerContact.startsWith("deleting chat"))
                && lower.trim().matches("\\d+\\s*%")) {
            return true;
        }
        return (lower.startsWith("recherche de nouveaux")
                || lower.startsWith("checking for new messages")
                || lower.startsWith("buscando mensajes nuevos")
                || lower.contains("whatsapp web is currently active")
                || lower.contains("whatsapp web est actuellement actif"))
                && "WhatsApp".equals(contact);
    }

    private String cleanContact(String contact) {
        if (contact == null || contact.trim().isEmpty()) return "WhatsApp";
        String cleaned = contact.trim();
        cleaned = cleaned.replaceFirst(
                "\\s*\\(\\d+ messages?\\)\\s*:.*$", "");
        cleaned = cleaned.replaceFirst(
                "\\s*\\(\\d+ messages?\\)\\s*$", "");
        return cleaned.trim().isEmpty() ? "WhatsApp" : cleaned.trim();
    }

    private static JSONObject readDeleted(SharedPreferences prefs) {
        try {
            String data = prefs.getString(DELETED, "{}");
            return new JSONObject(data == null ? "{}" : data);
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private static void writeDeleted(SharedPreferences prefs, JSONObject deleted) {
        long cutoff = System.currentTimeMillis() - DELETED_RETENTION_MS;
        List<String> keys = new ArrayList<String>();
        Iterator<String> iterator = deleted.keys();
        while (iterator.hasNext()) {
            keys.add(iterator.next());
        }

        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            if (deleted.optLong(key, 0L) < cutoff) {
                deleted.remove(key);
            }
        }

        // Évite une croissance sans limite si beaucoup de suppressions
        // sont effectuées sans que les notifications soient fermées.
        while (deleted.length() > MAX_DELETED && !keys.isEmpty()) {
            String oldestKey = null;
            long oldestTime = Long.MAX_VALUE;
            Iterator<String> remaining = deleted.keys();
            while (remaining.hasNext()) {
                String key = remaining.next();
                long time = deleted.optLong(key, 0L);
                if (time < oldestTime) {
                    oldestTime = time;
                    oldestKey = key;
                }
            }
            if (oldestKey == null) break;
            deleted.remove(oldestKey);
        }

        prefs.edit().putString(DELETED, deleted.toString()).apply();
    }
}
