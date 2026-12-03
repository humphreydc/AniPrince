package com.example.aniprince;

import android.content.Intent;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.repo.AuthRepository;

/**
 * One login for everyone. The role comes from users/{uid}: customers go to the shop, and farmers,
 * whose accounts the co-op creates with the FARMER role already set, go to the farm dashboard.
 */
public class LoginActivity extends AppCompatActivity {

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
        auth.signIn(AuthForms.text(etEmail), etPassword.getText().toString()).addOnCompleteListener(this, t -> {
            setBusy(false);
            if (!t.isSuccessful()) {
                Toast.makeText(this, Fs.message(t.getException()), Toast.LENGTH_LONG).show();
                return;
            }
            AuthUser user = t.getResult();
            if (user.role() == null) {
                // Signed in but no profile yet (the app closed mid sign-up).
                Intent finish = new Intent(this, RegisterActivity.class);
                finish.putExtra(RegisterActivity.EXTRA_FINISH, true);
                startActivity(finish);
                finish();
            } else {
                Navigation.openHome(this, user);
            }
        });
    }

    private void setBusy(boolean busy) {
        btnLogin.setEnabled(!busy);
        btnLogin.setText(busy ? R.string.login_signing_in : R.string.login_button);
    }
}
