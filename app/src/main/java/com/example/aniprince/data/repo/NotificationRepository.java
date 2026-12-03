package com.example.aniprince.data.repo;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.model.Notification;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Reads the notifications the order repository writes, and marks them read. */
public class NotificationRepository {

    private final FirebaseFirestore db;

    public NotificationRepository() {
        this(FirebaseFirestore.getInstance());
    }

    public NotificationRepository(FirebaseFirestore db) {
        this.db = db;
    }

    public Task<List<Notification>> list(AuthUser user, boolean unreadOnly, int limit) {
        return Fs.background(() -> {
            Query q = db.collection(Fs.NOTIFICATIONS).whereEqualTo("userId", user.requireRegistered().uid());
            if (unreadOnly) {
                q = q.whereEqualTo("read", false);
            }
            List<Notification> list = Fs.await(q.get()).toObjects(Notification.class);
            list.sort((a, b) -> Objects.compare(b.getCreatedAt(), a.getCreatedAt(), Comparator.nullsLast(Comparator.naturalOrder())));
            int max = limit <= 0 ? 30 : Math.min(limit, 100);
            return list.size() > max ? list.subList(0, max) : list;
        });
    }

    public Task<Void> markRead(AuthUser user, String notificationId) {
        return Fs.background(() -> {
            DocumentReference ref = db.collection(Fs.NOTIFICATIONS).document(notificationId);
            Notification n = Fs.await(ref.get()).toObject(Notification.class);
            if (n == null) {
                throw AppException.notFound("Notification");
            }
            if (!user.requireRegistered().uid().equals(n.getUserId())) {
                throw AppException.forbidden("This notification is not yours");
            }
            Fs.await(ref.update("read", true));
            return null;
        });
    }
}
