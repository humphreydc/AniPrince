package com.example.aniprince;

import android.content.Intent;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.aniprince.data.Fs;
import com.example.aniprince.data.repo.AuthRepository;

/**
 * One login for everyone. The role comes from users/{uid}: customers go to the shop, and farmers,
 * whose accounts the co-op creates with the FARMER role already set, go to the farm dashboard.
 * The first field takes an email or a mobile number. Also offers "Forgot password?" (reset email) and "Continue with Google".
 */
public class LoginActivity extends BaseActivity {

    private final AuthRepository auth = new AuthRepository();
    private EditText etEmail;
    private EditText etPassword;
    private Button btnLogin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_login);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        etEmail = findViewById(R.id.etUsername);
        etPassword = findViewById(R.id.etPassword);
        btnLogin = findViewById(R.id.btnLogin);
        AuthForms.passwordToggle(etPassword, findViewById(R.id.tvTogglePassword));

        btnLogin.setOnClickListener(v -> login());
        etPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                login();
                return true;
            }
            return false;
        });
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.tvForgotPassword).setOnClickListener(v -> {
            Intent forgot = new Intent(this, ForgotPasswordActivity.class);
            String typed = AuthForms.text(etEmail);
            if (typed.contains("@")) {   // a mobile number isn't an email to send the link to
                forgot.putExtra(ForgotPasswordActivity.EXTRA_EMAIL, typed);
            }
            startActivity(forgot);
        });
        GoogleSignInButton.attach(this, findViewById(R.id.btnGoogle), auth);
        findViewById(R.id.tvRegister).setOnClickListener(v -> {
            startActivity(new Intent(this, RegisterActivity.class));
            finish();
        });
    }

    private void login() {
        if (!btnLogin.isEnabled() || !AuthForms.required(etEmail) || !AuthForms.required(etPassword)) {
            return;
        }
        setBusy(true);
        auth.signIn(AuthForms.text(etEmail), etPassword.getText().toString(),
                getString(R.string.hitpay_server_url)).addOnCompleteListener(this, t -> {
            setBusy(false);
            if (!t.isSuccessful()) {
                Toast.makeText(this, Fs.message(t.getException()), Toast.LENGTH_LONG).show();
                return;
            }
            // No profile yet (the app closed mid sign-up) goes to "Finish setting up".
            GoogleSignInButton.openAfterSignIn(this, t.getResult());
        });
    }

    private void setBusy(boolean busy) {
        Busy.set(btnLogin, busy);
    }
}
