package com.gpstracker.app.push;

import androidx.annotation.NonNull;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

/**
 * Reçoit les messages Firebase, même app fermée (message "data" de priorité haute envoyé par
 * le serveur) et affiche la notification avec ses boutons.
 */
public class GuardMessagingService extends FirebaseMessagingService {

    @Override
    public void onNewToken(@NonNull String token) {
        PushSetup.send(getApplicationContext(), token);
    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage message) {
        if (!message.getData().isEmpty()) {
            GuardNotifier.show(getApplicationContext(), message.getData());
        }
    }
}
