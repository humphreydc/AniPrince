package com.example.aniprince;

import android.os.Bundle;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

// UI preview only: static sample data, nothing here is functional yet.
public class FarmerHomeActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_farmer_home);

        View header = findViewById(R.id.headerSection);
        View bottomNav = findViewById(R.id.bottomNav);
        int headerTop = header.getPaddingTop();
        int navBottom = bottomNav.getPaddingBottom();

        // Keep the green header under the status bar and the nav bar above the gesture bar.
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, 0, systemBars.right, 0);
            header.setPadding(header.getPaddingLeft(), headerTop + systemBars.top,
                    header.getPaddingRight(), header.getPaddingBottom());
            bottomNav.setPadding(bottomNav.getPaddingLeft(), bottomNav.getPaddingTop(),
                    bottomNav.getPaddingRight(), navBottom + systemBars.bottom);
            return insets;
        });
    }
}
