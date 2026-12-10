package com.example.aniprince;

import android.app.Activity;
import androidx.appcompat.app.AlertDialog;
import android.app.Dialog;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.model.Review;
import com.example.aniprince.data.repo.ReviewRepository;

/** Star rows and the write / edit review dialog, shared by the product and order screens. */
final class ReviewUi {

    private ReviewUi() {
    }

    /** Five gold stars, filled up to the rating (rounded to the nearest whole star). */
    static void stars(LinearLayout row, double rating, int sizeDp) {
        row.removeAllViews();
        long filled = Math.round(rating);
        int size = Ui.dp(row.getContext(), sizeDp);
        for (int i = 0; i < 5; i++) {
            ImageView star = new ImageView(row.getContext());
            star.setImageResource(i < filled ? R.drawable.ic_star : R.drawable.ic_star_outline);
            star.setImageTintList(android.content.res.ColorStateList.valueOf(row.getContext().getColor(R.color.gold)));
            star.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(star, new LinearLayout.LayoutParams(size, size));
        }
        row.setContentDescription(row.getContext().getString(R.string.review_star, filled));
    }

    /** Opens the review dialog; calls {@code done} after a save or delete. */
    static void edit(Activity a, AuthUser user, String productId, String productName, String orderId,
                     Review existing, Runnable done) {
        View v = LayoutInflater.from(a).inflate(R.layout.dialog_review, null, false);
        Ui.set(v, R.id.tvReviewProduct, productName == null ? "" : productName);
        LinearLayout picker = v.findViewById(R.id.llStarPicker);
        TextView word = v.findViewById(R.id.tvRatingWord);
        EditText comment = v.findViewById(R.id.etReviewComment);
        String[] words = a.getResources().getStringArray(R.array.review_words);
        int[] rating = {existing == null ? 0 : (int) existing.getRating()};
        if (existing != null) {
            comment.setText(existing.getComment());
        }
        Runnable paint = () -> {
            for (int i = 0; i < picker.getChildCount(); i++) {
                ((ImageView) picker.getChildAt(i)).setImageResource(
                        i < rating[0] ? R.drawable.ic_star : R.drawable.ic_star_outline);
            }
            word.setText(rating[0] == 0 ? a.getString(R.string.review_tap_stars) : words[rating[0] - 1]);
        };
        int size = Ui.dp(a, 44);
        int pad = Ui.dp(a, 6);
        for (int i = 1; i <= 5; i++) {
            int value = i;
            ImageView star = new ImageView(a);
            star.setPadding(pad, pad, pad, pad);
            star.setImageTintList(android.content.res.ColorStateList.valueOf(a.getColor(R.color.gold)));
            star.setContentDescription(a.getString(R.string.review_star, i));
            star.setBackgroundResource(android.R.color.transparent);
            star.setOnClickListener(x -> {
                rating[0] = value;
                paint.run();
            });
            picker.addView(star, new LinearLayout.LayoutParams(size, size));
        }
        paint.run();

        ReviewRepository reviews = new ReviewRepository();
        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle(existing == null ? R.string.review_write : R.string.review_edit)
                .setView(v)
                .setPositiveButton(R.string.common_save, null)
                .setNegativeButton(R.string.common_cancel, null);
        if (existing != null) {
            b.setNeutralButton(R.string.review_delete, (d, w) -> {
                Dialog spinner = Busy.screen(a);
                reviews.delete(user, productId).addOnCompleteListener(a, t -> {
                    spinner.dismiss();
                    if (t.isSuccessful()) {
                        Ui.toast(a, a.getString(R.string.review_deleted));
                        done.run();
                    } else {
                        Ui.error(a, t.getException());
                    }
                });
            });
        }
        AlertDialog dialog = b.create();
        dialog.setOnShowListener(x -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(y -> {
            if (rating[0] == 0) {
                Ui.toast(a, a.getString(R.string.review_pick_rating));
                return;
            }
            dialog.dismiss();
            Dialog spinner = Busy.screen(a);
            reviews.save(user, productId, orderId, user.displayName(), rating[0], comment.getText().toString())
                    .addOnCompleteListener(a, t -> {
                        spinner.dismiss();
                        if (t.isSuccessful()) {
                            Ui.toast(a, a.getString(R.string.review_saved));
                            done.run();
                        } else {
                            Ui.error(a, t.getException());
                        }
                    });
        }));
        dialog.show();
    }
}
