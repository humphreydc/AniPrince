package com.example.aniprince.data.repo;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.model.Donation;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Reads the signed-in customer's donations. Starting and recording a donation goes through the
 * payment server ({@link HitPayRepository}); the app never writes donations itself.
 */
public class DonationRepository {

    private final FirebaseFirestore db;

    public DonationRepository() {
        this(FirebaseFirestore.getInstance());
    }

    public DonationRepository(FirebaseFirestore db) {
        this.db = db;
    }

    /** The donor's donations, newest first. One equality filter, so no index is needed. */
    public Task<List<Donation>> mine(AuthUser user) {
        return Fs.background(() -> {
            List<Donation> list = Fs.await(db.collection(Fs.DONATIONS)
                    .whereEqualTo("donorId", user.requireRegistered().uid()).limit(200).get()).toObjects(Donation.class);
            list.sort((a, b) -> Objects.compare(b.getCreatedAt(), a.getCreatedAt(), Comparator.nullsLast(Comparator.naturalOrder())));
            return list;
        });
    }
}
