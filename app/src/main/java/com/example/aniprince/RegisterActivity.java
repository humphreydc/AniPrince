package com.example.aniprince;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class RegisterActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_register);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        View roleBuyer = findViewById(R.id.roleBuyer);
        View roleFarmer = findViewById(R.id.roleFarmer);
        roleBuyer.setSelected(true);
        roleBuyer.setOnClickListener(v -> {
            roleBuyer.setSelected(true);
            roleFarmer.setSelected(false);
        });
        roleFarmer.setOnClickListener(v -> {
            roleFarmer.setSelected(true);
            roleBuyer.setSelected(false);
        });

        // UI preview only: no validation or saving yet.
        // The Register button just opens the home page for the selected role
        // so you can look at both designs. Replace this when the real logic is added.
        findViewById(R.id.btnRegister).setOnClickListener(v -> {
            Class<?> target = roleBuyer.isSelected()
                    ? BuyerHomeActivity.class
                    : FarmerHomeActivity.class;
            startActivity(new Intent(this, target));
        });

        findViewById(R.id.tvLogin).setOnClickListener(v -> {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });
    }
}
