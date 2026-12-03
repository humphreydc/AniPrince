package com.example.aniprince;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.model.BusinessType;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.repo.AuthRepository;
import com.google.android.gms.tasks.Task;

import java.util.ArrayList;
import java.util.List;

/**
 * Sign-up for customers, farmers and business buyers. Farmers give their farm, the categories they
 * grow and confirm they are not resellers; business buyers give their business details.
 */
public class RegisterActivity extends AppCompatActivity {

    /** Set when a signed-in person has no profile yet (the app closed mid sign-up). */
    public static final String EXTRA_FINISH = "finish_registration";

    private final AuthRepository auth = new AuthRepository();
    private Role selected = Role.CUSTOMER;
    private View roleBuyer;
    private View roleFarmer;
    private View roleBusiness;
    private View farmSection;
    private View businessSection;
    private Button btnRegister;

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

        roleBuyer = findViewById(R.id.roleBuyer);
        roleFarmer = findViewById(R.id.roleFarmer);
        roleBusiness = findViewById(R.id.roleBusiness);
        farmSection = findViewById(R.id.farmSection);
        businessSection = findViewById(R.id.businessSection);
        btnRegister = findViewById(R.id.btnRegister);

        roleBuyer.setOnClickListener(v -> select(Role.CUSTOMER));
        roleFarmer.setOnClickListener(v -> select(Role.FARMER));
        roleBusiness.setOnClickListener(v -> select(Role.BUSINESS_BUYER));
        select(Role.CUSTOMER);

        boolean finishing = getIntent().getBooleanExtra(EXTRA_FINISH, false) && auth.isSignedIn();
        if (finishing) {
            findViewById(R.id.etEmail).setVisibility(View.GONE);
            findViewById(R.id.etPassword).setVisibility(View.GONE);
            findViewById(R.id.etConfirmPassword).setVisibility(View.GONE);
            Toast.makeText(this, R.string.finish_registration, Toast.LENGTH_LONG).show();
        }
        btnRegister.setOnClickListener(v -> register(finishing));

        findViewById(R.id.tvLogin).setOnClickListener(v -> {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });
    }

    private void select(Role role) {
        selected = role;
        roleBuyer.setSelected(role == Role.CUSTOMER);
        roleFarmer.setSelected(role == Role.FARMER);
        roleBusiness.setSelected(role == Role.BUSINESS_BUYER);
        farmSection.setVisibility(role == Role.FARMER ? View.VISIBLE : View.GONE);
        businessSection.setVisibility(role == Role.BUSINESS_BUYER ? View.VISIBLE : View.GONE);
    }

    private void register(boolean finishing) {
        Commands.FarmDetails farm = null;
        if (selected == Role.FARMER) {
            farm = new Commands.FarmDetails(text(R.id.etFarmName), text(R.id.etFarmBarangay),
                    text(R.id.etFarmMunicipality), text(R.id.etFarmProvince), text(R.id.etRsbsa), null,
                    categories(), ((CheckBox) findViewById(R.id.cbAttest)).isChecked());
        }
        Commands.BusinessDetails business = null;
        if (selected == Role.BUSINESS_BUYER) {
            business = new Commands.BusinessDetails(text(R.id.etBusinessName), businessType(),
                    text(R.id.etBusinessReg), text(R.id.etFullName));
        }
        Commands.Registration registration = new Commands.Registration(selected, text(R.id.etFullName),
                text(R.id.etPhone), farm, business);

        Task<AuthUser> task;
        if (finishing) {
            task = auth.completeRegistration(registration);
        } else {
            String password = text(R.id.etPassword);
            if (!password.equals(text(R.id.etConfirmPassword))) {
                Toast.makeText(this, R.string.passwords_do_not_match, Toast.LENGTH_SHORT).show();
                return;
            }
            task = auth.signUp(text(R.id.etEmail), password, registration);
        }
        btnRegister.setEnabled(false);
        task.addOnCompleteListener(this, t -> {
            btnRegister.setEnabled(true);
            if (t.isSuccessful()) {
                Navigation.openHome(this, t.getResult());
            } else {
                Toast.makeText(this, Fs.message(t.getException()), Toast.LENGTH_LONG).show();
            }
        });
    }

    private List<Category> categories() {
        List<Category> out = new ArrayList<>();
        if (((CheckBox) findViewById(R.id.cbVegetables)).isChecked()) {
            out.add(Category.VEGETABLES);
        }
        if (((CheckBox) findViewById(R.id.cbFruits)).isChecked()) {
            out.add(Category.FRUITS);
        }
        if (((CheckBox) findViewById(R.id.cbGrains)).isChecked()) {
            out.add(Category.GRAINS);
        }
        if (((CheckBox) findViewById(R.id.cbRootCrops)).isChecked()) {
            out.add(Category.ROOT_CROPS);
        }
        return out;
    }

    private BusinessType businessType() {
        int checked = ((RadioGroup) findViewById(R.id.rgBusinessType)).getCheckedRadioButtonId();
        if (checked == R.id.rbRetailer) {
            return BusinessType.RETAILER;
        }
        if (checked == R.id.rbBulk) {
            return BusinessType.BULK_BUYER;
        }
        if (checked == R.id.rbOther) {
            return BusinessType.OTHER;
        }
        return BusinessType.RESTAURANT;
    }

    private String text(int id) {
        return ((EditText) findViewById(id)).getText().toString();
    }
}
