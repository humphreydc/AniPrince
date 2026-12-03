package com.example.aniprince;

import android.content.Intent;
import android.os.Bundle;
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

public class LoginActivity extends AppCompatActivity {

    private final AuthRepository auth = new AuthRepository();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_login);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        Button btnLogin = findViewById(R.id.btnLogin);
        btnLogin.setOnClickListener(v -> {
            String email = ((EditText) findViewById(R.id.etUsername)).getText().toString();
            String password = ((EditText) findViewById(R.id.etPassword)).getText().toString();
            btnLogin.setEnabled(false);
            auth.signIn(email, password).addOnCompleteListener(this, t -> {
                btnLogin.setEnabled(true);
                if (!t.isSuccessful()) {
                    Toast.makeText(this, Fs.message(t.getException()), Toast.LENGTH_LONG).show();
                    return;
                }
                AuthUser user = t.getResult();
                if (user.role() == null) {
                    Intent finish = new Intent(this, RegisterActivity.class);
                    finish.putExtra(RegisterActivity.EXTRA_FINISH, true);
                    startActivity(finish);
                } else {
                    Navigation.openHome(this, user);
                }
            });
        });

        findViewById(R.id.tvRegister).setOnClickListener(v ->
                startActivity(new Intent(this, RegisterActivity.class)));
    }
}
