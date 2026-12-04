package com.example.aniprince;

import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.aniprince.data.Fs;
import com.example.aniprince.data.repo.AuthRepository;

/**
 * "Forgot password?": sends Firebase's password reset email. The link in the email opens Firebase's
 * reset page, where the person picks a new password, then they log in here as usual. Works for
 * farmer accounts the co-op created too, since those are ordinary email/password accounts.
 */
public class ForgotPasswordActivity extends AppCompatActivity {

    /** Optional email to prefill (whatever was typed on the login screen). */
    public static final String EXTRA_EMAIL = "email";

    /** Firebase limits reset emails, so "Send again" waits a little between tries. */
    private static final long RESEND_WAIT_MS = 30_000;

    private final AuthRepository auth = new AuthRepository();
    private EditText etEmail;
    private Button btnSend;
    private Button btnResend;
    private View groupForm;
    private View groupSent;
    private TextView tvSentBody;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_forgot_password);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        etEmail = findViewById(R.id.etEmail);
        btnSend = findViewById(R.id.btnSend);
        btnResend = findViewById(R.id.btnResend);
        groupForm = findViewById(R.id.groupForm);
        groupSent = findViewById(R.id.groupSent);
        tvSentBody = findViewById(R.id.tvSentBody);

        String prefill = getIntent().getStringExtra(EXTRA_EMAIL);
        if (prefill != null) {
            etEmail.setText(prefill.trim());
        }

        btnSend.setOnClickListener(v -> send(false));
        etEmail.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                send(false);
                return true;
            }
            return false;
        });
        btnResend.setOnClickListener(v -> send(true));
        findViewById(R.id.btnBackToLogin).setOnClickListener(v -> finish());
        findViewById(R.id.btnBack).setOnClickListener(v -> {
            if (groupSent.getVisibility() == View.VISIBLE) {
                showForm();
            } else {
                finish();
            }
        });
    }

    private void send(boolean again) {
        Button button = again ? btnResend : btnSend;
        if (!button.isEnabled() || !AuthForms.required(etEmail)) {
            return;
        }
        String email = AuthForms.text(etEmail);
        setBusy(button, true);
        auth.sendPasswordReset(email).addOnCompleteListener(this, t -> {
            setBusy(button, false);
            if (!t.isSuccessful()) {
                Toast.makeText(this, Fs.message(t.getException()), Toast.LENGTH_LONG).show();
                if (!again) {
                    etEmail.requestFocus();
                }
                return;
            }
            showSent(email);
            if (again) {
                Toast.makeText(this, R.string.forgot_sent_title, Toast.LENGTH_SHORT).show();
            }
            btnResend.setEnabled(false);
            btnResend.postDelayed(() -> btnResend.setEnabled(true), RESEND_WAIT_MS);
        });
    }

    private void showSent(String email) {
        tvSentBody.setText(getString(R.string.forgot_sent_body, email));
        groupForm.setVisibility(View.GONE);
        groupSent.setVisibility(View.VISIBLE);
    }

    private void showForm() {
        groupSent.setVisibility(View.GONE);
        groupForm.setVisibility(View.VISIBLE);
    }

    private void setBusy(Button button, boolean busy) {
        button.setEnabled(!busy);
        if (button == btnSend) {
            button.setText(busy ? R.string.forgot_sending : R.string.forgot_send);
        } else {
            button.setText(busy ? R.string.forgot_sending : R.string.forgot_resend);
        }
    }
}
