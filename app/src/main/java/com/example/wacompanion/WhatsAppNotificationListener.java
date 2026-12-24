package com.example.wacompanion;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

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
    private static final int MAX_NOTIFICATIONS = 500;
    private static final int MAX_DELETED = 200;
    private static final long DELETED_RETENTION_MS = 7L * 24L * 60L * 60L * 1000L;

    // Verrou commun avec MainActivity pour éviter que le service et
    // l'interface réécrivent l'historique en même temps.
    public static final Object HISTORY_LOCK = new Object();

    private static final Map<String, ReplyAction> ACTIVE_REPLIES =
            new HashMap<String, ReplyAction>();
    private static volatile WhatsAppNotificationListener instance;

    private static class ReplyAction {
        final PendingIntent pendingIntent;
        final RemoteInput remoteInput;

        ReplyAction(PendingIntent pendingIntent, RemoteInput remoteInput) {
            this.pendingIntent = pendingIntent;
            this.remoteInput = remoteInput;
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

    public static boolean sendReply(Context context, String notificationKey, String replyText) {
        if (context == null || notificationKey == null || notificationKey.isEmpty()
                || replyText == null || replyText.trim().isEmpty()) return false;

        ReplyAction action;
        synchronized (ACTIVE_REPLIES) {
            action = ACTIVE_REPLIES.get(notificationKey);
        }
        if (action == null || action.pendingIntent == null || action.remoteInput == null) {
            return false;
        }

        try {
            Intent intent = new Intent();
            Bundle results = new Bundle();
            results.putCharSequence(action.remoteInput.getResultKey(), replyText.trim());
            RemoteInput[] inputs = new RemoteInput[1];
            inputs[0] = action.remoteInput;
            RemoteInput.addResultsToIntent(inputs, intent, results);
            action.pendingIntent.send(context, 0, intent);
            return true;
        } catch (Exception e) {
            synchronized (ACTIVE_REPLIES) {
                ACTIVE_REPLIES.remove(notificationKey);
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
        }
    }

    @Override
    public void onDestroy() {
        if (instance == this) {
            instance = null;
        }
        synchronized (ACTIVE_REPLIES) {
            ACTIVE_REPLIES.clear();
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
            ACTIVE_REPLIES.remove(key);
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

    private void cacheReplyAction(String key, Notification notification) {
        if (key == null || key.isEmpty() || notification == null) return;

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
                            synchronized (ACTIVE_REPLIES) {
                                ACTIVE_REPLIES.put(key,
                                        new ReplyAction(action.actionIntent, input));
                            }
                            return;
                        }
                    }
                }
            }
        }

        // La notification mise à jour ne propose plus de réponse :
        // on retire l'ancienne action pour ne pas afficher un faux badge.
        synchronized (ACTIVE_REPLIES) {
            ACTIVE_REPLIES.remove(key);
        }
    }

    private void saveNotification(StatusBarNotification sbn) {
        if (sbn == null) return;
        String packageName = sbn.getPackageName();
        if (!"com.whatsapp".equals(packageName) && !"com.whatsapp.w4b".equals(packageName)) {
            return;
        }

        Notification notification = sbn.getNotification();
        if (notification == null || notification.extras == null) return;

        // Ignore les résumés de groupe et les notifications techniques.
        if ((notification.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        if ((notification.flags & Notification.FLAG_ONGOING_EVENT) != 0) return;
        if ((notification.flags & Notification.FLAG_FOREGROUND_SERVICE) != 0) return;
        if (Notification.CATEGORY_CALL.equals(notification.category)) return;
        if (Notification.CATEGORY_SERVICE.equals(notification.category)) return;
        if (Notification.CATEGORY_PROGRESS.equals(notification.category)) return;

        Bundle extras = notification.extras;
        if (extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0) return;

        String notificationKey = sbn.getKey();
        if (notificationKey == null) notificationKey = "";

        CharSequence conversationTitle =
                extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE);
        CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
        String contact = cleanContact(firstNonEmpty(conversationTitle, title, "WhatsApp"));

        String message = extractMessage(extras, contact).trim();
        if (message.isEmpty()) {
            if (extras.containsKey(Notification.EXTRA_PICTURE)) {
                message = "📷 Photo";
            } else {
                return;
            }
        }

        if (isTechnicalMessage(contact, message)) return;

        JSONObject item = new JSONObject();
        try {
            item.put("key", notificationKey);
            item.put("contact", contact);
            item.put("message", message);
            item.put("time", sbn.getPostTime());
            item.put("package", packageName);
        } catch (JSONException e) {
            return;
        }

        synchronized (HISTORY_LOCK) {
            SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

            if (!notificationKey.isEmpty()) {
                JSONObject deleted = readDeleted(prefs);
                long deletedTime = deleted.optLong(notificationKey, -1L);
                if (deletedTime >= 0 && sbn.getPostTime() <= deletedTime) {
                    // Supprimée localement et toujours active : ne pas la réenregistrer.
                    synchronized (ACTIVE_REPLIES) {
                        ACTIVE_REPLIES.remove(notificationKey);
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

            List<JSONObject> items = new ArrayList<JSONObject>();
            items.add(item);
            for (int i = 0; i < oldHistory.length(); i++) {
                JSONObject oldItem = oldHistory.optJSONObject(i);
                if (oldItem == null) continue;
                String oldKey = oldItem.optString("key", "");
                String oldMessage = oldItem.optString("message", "");
                long oldTime = oldItem.optLong("time", 0L);
                boolean localReplyAlreadyInNotification =
                        oldKey.startsWith("reply-")
                                && message.contains(oldMessage);
                if (localReplyAlreadyInNotification) {
                    continue;
                }
                if (notificationKey.isEmpty()
                        || !notificationKey.equals(oldKey)) {
                    items.add(oldItem);
                } else if (!message.equals(oldMessage)
                        && !message.contains(oldMessage)) {
                    // WhatsApp réutilise souvent la même clé de
                    // notification pour un nouveau message. On garde
                    // l'ancien comme historique au lieu de l'écraser.
                    try {
                        oldItem.put("key", oldKey + "#" + oldTime);
                    } catch (JSONException ignored) {
                    }
                    items.add(oldItem);
                }
            }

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
        }

        cacheReplyAction(notificationKey, notification);
    }

    private String extractMessage(Bundle extras, String contact) {
        StringBuilder result = new StringBuilder();
        Parcelable[] messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES);

        if (messages != null) {
            for (int i = 0; i < messages.length; i++) {
                Parcelable parcelable = messages[i];
                if (!(parcelable instanceof Bundle)) continue;
                Bundle messageBundle = (Bundle) parcelable;
                CharSequence sender = messageBundle.getCharSequence("sender");
                CharSequence text = messageBundle.getCharSequence("text");

                if (text != null && text.toString().trim().length() > 0) {
                    if (result.length() > 0) result.append("\n");
                    String senderText = sender == null ? "" : sender.toString().trim();
                    if (senderText.isEmpty()) {
                        // Dans MessagingStyle, un expéditeur vide
                        // correspond à un message envoyé par l'utilisateur.
                        result.append("Moi : ");
                    } else if (!senderText.equalsIgnoreCase(contact)) {
                        result.append(senderText).append(" : ");
                    }
                    result.append(text.toString().trim());
                }
            }
        }

        if (result.length() > 0) return result.toString();

        CharSequence bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (bigText != null && bigText.toString().trim().length() > 0) {
            return bigText.toString();
        }

        CharSequence[] textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if (textLines != null) {
            for (int i = 0; i < textLines.length; i++) {
                if (textLines[i] != null && textLines[i].toString().trim().length() > 0) {
                    if (result.length() > 0) result.append("\n");
                    result.append(textLines[i].toString().trim());
                }
            }
            if (result.length() > 0) return result.toString();
        }

        CharSequence text = extras.getCharSequence(Notification.EXTRA_TEXT);
        if (text != null && text.toString().trim().length() > 0) return text.toString();

        return "";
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
