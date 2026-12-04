package com.example.aniprince;

import android.app.Activity;
import android.content.Intent;
import android.os.CancellationSignal;
import android.widget.Button;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.NoCredentialException;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.repo.AuthRepository;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

/**
 * "Continue with Google" on the login and register screens. Uses Credential Manager to get a Google
 * ID token, signs in to Firebase with it, then opens the right home screen:
 * <ul>
 *   <li>an existing account (customer, or a farmer the co-op created with that email) opens its home
 *   with the role it already has;</li>
 *   <li>a brand-new Google account goes to "Finish setting up", which only creates a customer.</li>
 * </ul>
 */
final class GoogleSignInButton {

    private final Activity activity;
    private final Button button;
    private final AuthRepository auth;
    private final CharSequence label;

    private GoogleSignInButton(Activity activity, Button button, AuthRepository auth) {
        this.activity = activity;
        this.button = button;
        this.auth = auth;
        this.label = button.getText();
    }

    static void attach(Activity activity, Button button, AuthRepository auth) {
        GoogleSignInButton g = new GoogleSignInButton(activity, button, auth);
        button.setOnClickListener(v -> g.start());
    }

    /**
     * The web client ID that the google-services plugin generates from google-services.json once the
     * Google provider is on in Firebase. Looked up by name so the app still builds before that.
     */
    private String webClientId() {
        int id = activity.getResources().getIdentifier("default_web_client_id", "string", activity.getPackageName());
        return id == 0 ? null : activity.getString(id);
    }

    private void start() {
        if (!button.isEnabled()) {
            return;
        }
        String clientId = webClientId();
        if (clientId == null || clientId.isEmpty()) {
            toast(activity.getString(R.string.auth_google_not_set_up));
            return;
        }
        setBusy(true);
        GetSignInWithGoogleOption option = new GetSignInWithGoogleOption.Builder(clientId).build();
        GetCredentialRequest request = new GetCredentialRequest.Builder().addCredentialOption(option).build();
        CredentialManager.create(activity).getCredentialAsync(activity, request, new CancellationSignal(),
                ContextCompat.getMainExecutor(activity),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse response) {
                        onCredential(response.getCredential());
                    }

                    @Override
                    public void onError(GetCredentialException e) {
                        setBusy(false);
                        if (e instanceof GetCredentialCancellationException) {
                            return; // They closed the Google sheet; nothing to say.
                        }
                        toast(activity.getString(e instanceof NoCredentialException
                                ? R.string.auth_google_no_account : R.string.auth_google_failed));
                    }
                });
    }

    private void onCredential(Credential credential) {
        String idToken = null;
        if (credential instanceof CustomCredential
                && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())) {
            try {
                idToken = GoogleIdTokenCredential.createFrom(credential.getData()).getIdToken();
            } catch (Exception e) {
                idToken = null;
            }
        }
        if (idToken == null) {
            setBusy(false);
            toast(activity.getString(R.string.auth_google_failed));
            return;
        }
        auth.signInWithGoogle(idToken).addOnCompleteListener(activity, t -> {
            setBusy(false);
            if (!t.isSuccessful()) {
                toast(Fs.message(t.getException()));
                return;
            }
            openAfterSignIn(activity, t.getResult());
        });
    }

    /** Opens home for someone with a profile, or "Finish setting up" (customer only) for someone without. */
    static void openAfterSignIn(Activity from, AuthUser user) {
        if (user.role() == null) {
            Intent finish = new Intent(from, RegisterActivity.class);
            finish.putExtra(RegisterActivity.EXTRA_FINISH, true);
            from.startActivity(finish);
            from.finish();
        } else {
            Navigation.openHome(from, user);
        }
    }

    private void setBusy(boolean busy) {
        button.setEnabled(!busy);
        if (busy) {
            button.setText(R.string.auth_google_busy);
        } else {
            button.setText(label);
        }
    }

    private void toast(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }
}
