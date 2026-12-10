package com.example.aniprince;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Opened by aniprince://payment-return, the link on the server's page that HitPay shows after
 * paying. It brings the buyer back to where they were (the order or donation screen, which then
 * checks the payment itself) and closes. If the app was not open any more, it starts the app.
 * It never marks anything paid.
 */
public class PaymentReturnActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isTaskRoot()) {
            // Nothing of ours underneath: start the app normally.
            Intent start = getPackageManager().getLaunchIntentForPackage(getPackageName());
            if (start != null) {
                start.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(start);
            }
        }
        finish();
    }
}
