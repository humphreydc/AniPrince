package com.example.aniprince;

import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;

import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.google.firebase.firestore.FirebaseFirestore;

/**
 * A farmer's profile photo, set by co-op staff on the admin website and stored in
 * farmerPhotos/{uid} as a small data URL (no Firebase Storage). The same photo shows on the
 * customer website. When staff haven't uploaded one, the photo bundled with the customer website
 * (img/farmers/{uid}.jpg, the first few the co-op chose) is tried. Until a photo loads the image
 * stays invisible, so the initials underneath show.
 */
final class FarmerPhotos {

    /** Photos bundled with the customer website on GitHub Pages. */
    private static final String WEBSITE_PHOTO = "https://humphreydc.github.io/AniPrince/img/farmers/%s.jpg";

    private FarmerPhotos() {
    }

    static void show(Activity a, String farmerId, ImageView image) {
        // INVISIBLE, not GONE: Glide needs the view's size to load.
        image.setVisibility(View.INVISIBLE);
        if (farmerId == null) return;
        FirebaseFirestore.getInstance().collection("farmerPhotos").document(farmerId).get()
                .addOnCompleteListener(a, t -> {
                    if (a.isFinishing() || a.isDestroyed()) return;
                    String dataUrl = t.isSuccessful() && t.getResult() != null && t.getResult().exists()
                            ? t.getResult().getString("dataUrl") : null;
                    Object model = dataUrl != null && dataUrl.startsWith("data:image/")
                            ? dataUrl : String.format(WEBSITE_PHOTO, farmerId);
                    Glide.with(a).load(model).circleCrop()
                            .listener(new RequestListener<Drawable>() {
                                @Override
                                public boolean onLoadFailed(@Nullable GlideException e, Object m,
                                                            Target<Drawable> target, boolean first) {
                                    image.setVisibility(View.INVISIBLE);
                                    return true;
                                }

                                @Override
                                public boolean onResourceReady(Drawable resource, Object m, Target<Drawable> target,
                                                               DataSource source, boolean first) {
                                    image.setVisibility(View.VISIBLE);
                                    return false;
                                }
                            })
                            .into(image);
                });
    }
}
