package com.example.aniprince.data.repo;

import android.net.Uri;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.error.AppException;
import com.google.android.gms.tasks.Task;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageMetadata;
import com.google.firebase.storage.StorageReference;

/** Uploads product photos to Firebase Storage (products/{farmerUid}/...) and returns the https link. */
public class StorageRepository {

    private final FirebaseStorage storage;

    public StorageRepository() {
        this(FirebaseStorage.getInstance());
    }

    public StorageRepository(FirebaseStorage storage) {
        this.storage = storage;
    }

    public Task<String> uploadProductPhoto(AuthUser user, Uri photo, String contentType) {
        return Fs.background(() -> {
            String uid = user.requireFarmer().uid();
            if (contentType == null || !contentType.matches("image/(jpeg|png|webp)")) {
                throw AppException.invalid("Choose a JPG, PNG or WebP photo");
            }
            String ext = contentType.substring("image/".length()).replace("jpeg", "jpg");
            StorageReference ref = storage.getReference()
                    .child("products/" + uid + "/" + System.currentTimeMillis() + "." + ext);
            Fs.await(ref.putFile(photo, new StorageMetadata.Builder().setContentType(contentType).build()));
            return Fs.await(ref.getDownloadUrl()).toString();
        });
    }
}
