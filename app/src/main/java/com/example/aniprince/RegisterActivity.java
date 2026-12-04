package com.example.aniprince;

import android.content.Intent;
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

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.repo.AuthRepository;
import com.google.android.gms.tasks.Task;

/**
 * Sign-up. Only customer accounts are created here. Farmer accounts are created by the co-op with
 * the FARMER role already set (see FIREBASE_SETUP.md), and firestore.rules refuse any other role
 * from the app.
 */
public class RegisterActivity extends AppCompatActivity {

    /** Set when a signed-in person has no profile yet (the app closed mid sign-up). */
    public static final String EXTRA_FINISH = "finish_registration";

    private static final int MIN_PASSWORD = 8;

    private final AuthRepository auth = new AuthRepository();
    private EditText etFullName;
    private EditText etEmail;
    private EditText etPhone;
    private EditText etPassword;
    private EditText etConfirm;
    private Button btnRegister;
    private boolean finishing;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_register);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        etFullName = findViewById(R.id.etFullName);
        etEmail = findViewById(R.id.etEmail);
        etPhone = findViewById(R.id.etPhone);
        etPassword = findViewById(R.id.etPassword);
        etConfirm = findViewById(R.id.etConfirmPassword);
        btnRegister = findViewById(R.id.btnRegister);

        finishing = getIntent().getBooleanExtra(EXTRA_FINISH, false) && auth.isSignedIn();
        if (finishing) {
            findViewById(R.id.groupEmail).setVisibility(View.GONE);
            findViewById(R.id.groupPassword).setVisibility(View.GONE);
            findViewById(R.id.rowLogin).setVisibility(View.GONE);
            ((TextView) findViewById(R.id.tvRegisterTitle)).setText(R.string.register_finish_title);
            ((TextView) findViewById(R.id.tvRegisterSubtitle)).setText(R.string.finish_registration);
            ((TextView) findViewById(R.id.tvFarmerTip)).setText(R.string.register_finish_tip);
            btnRegister.setText(R.string.register_finish_button);
            etPhone.setImeOptions(EditorInfo.IME_ACTION_DONE);
            findViewById(R.id.groupGoogle).setVisibility(View.GONE);
            // Coming from Google: start with the name on the Google account.
            String name = auth.currentDisplayName();
            if (name != null && AuthForms.text(etFullName).isEmpty()) {
                etFullName.setText(name);
            }
        } else {
            GoogleSignInButton.attach(this, findViewById(R.id.btnGoogle), auth);
        }

        btnRegister.setOnClickListener(v -> register());
        (finishing ? etPhone : etConfirm).setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                register();
                return true;
            }
            return false;
        });
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.tvLogin).setOnClickListener(v -> {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });
    }

    private void register() {
        if (!btnRegister.isEnabled() || !AuthForms.required(etFullName)) {
            return;
        }
        if (!finishing && !AuthForms.required(etEmail)) {
            return;
        }
        if (!AuthForms.required(etPhone)) {
            return;
        }
        Commands.Registration registration = new Commands.Registration(
                AuthForms.text(etFullName), AuthForms.text(etPhone));

        Task<AuthUser> task;
        if (finishing) {
            task = auth.completeRegistration(registration);
        } else {
            String password = etPassword.getText().toString();
            if (password.length() < MIN_PASSWORD) {
                etPassword.setError(getString(R.string.auth_password_too_short));
                etPassword.requestFocus();
                return;
            }
            if (!password.equals(etConfirm.getText().toString())) {
                etConfirm.setError(getString(R.string.passwords_do_not_match));
                etConfirm.requestFocus();
                return;
            }
            task = auth.signUp(AuthForms.text(etEmail), password, registration);
        }
        setBusy(true);
        task.addOnCompleteListener(this, t -> {
            setBusy(false);
            if (t.isSuccessful()) {
                Navigation.openHome(this, t.getResult());
            } else {
                Toast.makeText(this, Fs.message(t.getException()), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void setBusy(boolean busy) {
        btnRegister.setEnabled(!busy);
        btnRegister.setText(busy ? R.string.register_creating
                : finishing ? R.string.register_finish_button : R.string.register_button);
    }
}
