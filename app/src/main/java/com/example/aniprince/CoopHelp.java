package com.example.aniprince;

import android.app.Activity;
import android.app.Dialog;
import android.text.SpannableString;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.example.aniprince.data.model.Settings;
import com.example.aniprince.data.repo.OrderRepository;

/** Where and when to reach the co-op, from the association's settings. Used by Profile and the farmer home. */
final class CoopHelp {

    private CoopHelp() {
    }

    static void show(Activity a) {
        Dialog spinner = Busy.screen(a);
        new OrderRepository().settings().addOnCompleteListener(a, t -> {
            spinner.dismiss();
            StringBuilder b = new StringBuilder(a.getString(R.string.settings_help_intro));
            b.append("\n\n").append(a.getString(R.string.settings_help_phone));
            if (t.isSuccessful() && t.getResult() != null) {
                Settings st = t.getResult();
                if (st.pickupAddress() != null) b.append("\n").append(a.getString(R.string.settings_help_address, st.pickupAddress()));
                if (st.pickupHours() != null) b.append("\n").append(a.getString(R.string.settings_help_hours, st.pickupHours()));
            }
            SpannableString text = new SpannableString(b.toString());
            Linkify.addLinks(text, Linkify.PHONE_NUMBERS);
            AlertDialog dialog = new AlertDialog.Builder(a)
                    .setTitle(R.string.settings_help)
                    .setMessage(text)
                    .setPositiveButton(R.string.common_ok, null)
                    .show();
            // Let the number be tapped to call.
            TextView msg = dialog.findViewById(android.R.id.message);
            if (msg != null) msg.setMovementMethod(LinkMovementMethod.getInstance());
        });
    }
}
