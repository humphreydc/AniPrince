package com.example.aniprince;

import android.app.Activity;
import android.content.Intent;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.model.Role;

/** Sends a signed-in person to the home screen for their role. */
final class Navigation {

    private Navigation() {
    }

    static void openHome(Activity from, AuthUser user) {
        Session.set(user);
        BaseActivity.setTagalog(from, user.role() == Role.FARMER);
        Class<?> target = user.role() == Role.FARMER ? FarmerHomeActivity.class
                : user.role() == Role.COURIER ? CourierActivity.class
                : user.role().isStaff() ? PickupActivity.class : BuyerHomeActivity.class;
        Intent intent = new Intent(from, target);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        from.startActivity(intent);
        from.finish();
        Transitions.fade(from);
    }
}
