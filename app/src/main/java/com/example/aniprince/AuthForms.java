package com.example.aniprince;

import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.widget.EditText;
import android.widget.TextView;

/** Small helpers shared by the login and register forms. */
final class AuthForms {

    private AuthForms() {
    }

    /** Makes {@code toggle} switch {@code field} between hidden and visible text. */
    static void passwordToggle(EditText field, TextView toggle) {
        toggle.setOnClickListener(v -> {
            boolean hidden = field.getTransformationMethod() instanceof PasswordTransformationMethod;
            field.setTransformationMethod(hidden
                    ? HideReturnsTransformationMethod.getInstance()
                    : PasswordTransformationMethod.getInstance());
            toggle.setText(hidden ? R.string.auth_hide : R.string.auth_show);
            field.setSelection(field.getText().length());
        });
    }

    static String text(EditText field) {
        return field.getText().toString().trim();
    }

    /** Shows "Required" on the field and focuses it when it is empty. Returns true when filled. */
    static boolean required(EditText field) {
        if (text(field).isEmpty()) {
            field.setError(field.getContext().getString(R.string.auth_required));
            field.requestFocus();
            return false;
        }
        return true;
    }
}
