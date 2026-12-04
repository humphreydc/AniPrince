package com.example.aniprince.data.repo;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.error.ErrorCode;
import com.example.aniprince.data.model.Address;
import com.example.aniprince.data.model.BusinessProfile;
import com.example.aniprince.data.model.FarmProfile;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.model.UserProfile;
import com.google.android.gms.tasks.Task;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.Transaction;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Sign-up, sign-in and account management. The role is stored in users/{uid}. People who sign up
 * in the app are always customers; the co-op creates farmer accounts with the role already set (see
 * FIREBASE_SETUP.md). firestore.rules forbid choosing any other role or changing it afterwards.
 */
public class AuthRepository {

    private static final Pattern PH_MOBILE = Pattern.compile("^(09\\d{9}|\\+639\\d{9})$");
    private static final int MAX_ADDRESSES = 10;
    private static final int BATCH_LIMIT = 400;

    private final FirebaseAuth auth;
    private final FirebaseFirestore db;

    public AuthRepository() {
        this(FirebaseAuth.getInstance(), FirebaseFirestore.getInstance());
    }

    public AuthRepository(FirebaseAuth auth, FirebaseFirestore db) {
        this.auth = auth;
        this.db = db;
    }

    /** Creates the Firebase account, then the profile. Validates the profile first so no half-made accounts. */
    public Task<AuthUser> signUp(String email, String password, Commands.Registration cmd) {
        return Fs.background(() -> {
            UserProfile profile = buildProfile(cmd);
            String cleanEmail = Fs.required(email, 120, "Email");
            if (password == null || password.length() < 8) {
                throw AppException.invalid("Use a password with at least 8 characters");
            }
            Fs.await(auth.createUserWithEmailAndPassword(cleanEmail, password));
            return saveProfile(profile);
        });
    }

    /**
     * Finishes sign-up for someone who is signed in but has no profile yet (for example, the app
     * closed between creating the account and saving the profile).
     */
    public Task<AuthUser> completeRegistration(Commands.Registration cmd) {
        return Fs.background(() -> saveProfile(buildProfile(cmd)));
    }

    public Task<AuthUser> signIn(String email, String password) {
        return Fs.background(() -> {
            String cleanEmail = Fs.required(email, 120, "Email");
            Fs.await(auth.signInWithEmailAndPassword(cleanEmail, Fs.required(password, 200, "Password")));
            linkPendingGoogle(cleanEmail);
            return loadCurrent();
        });
    }

    /**
     * Signs in with the ID token from "Continue with Google".
     *
     * <p>Firebase keeps one account per email, so a Google sign-in for an email that already has an
     * account (for example a farmer account the co-op created) lands on that same account and uid.
     * users/{uid} is then found as before and the FARMER role is kept. An email with no account gets
     * a new one with no profile; the caller sends that person to finish sign-up, which only ever
     * creates a CUSTOMER (and firestore.rules refuse anything else).
     *
     * <p>For a non-Gmail address that already has a password, Firebase refuses with a collision.
     * The Google credential is then kept, and linked the next time that person logs in with their
     * password, so Google works for them from then on.
     */
    public Task<AuthUser> signInWithGoogle(String idToken) {
        return Fs.background(() -> {
            if (idToken == null || idToken.isEmpty()) {
                throw AppException.invalid("Google sign-in didn't return an account. Try again.");
            }
            AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
            try {
                Fs.await(auth.signInWithCredential(credential));
            } catch (RuntimeException e) {
                FirebaseAuthUserCollisionException collision = collision(e);
                if (collision == null) {
                    throw e;
                }
                rememberPendingGoogle(collision.getEmail(), credential);
                throw AppException.invalid("This email already has an AniPrince account with a password. "
                        + "Log in with your email and password once. After that, Continue with Google works too.");
            }
            return loadCurrent();
        });
    }

    /**
     * Emails a Firebase password reset link. With email enumeration protection on (the default for
     * new Firebase projects), this succeeds even when no account uses the email, so the screen never
     * reveals who has an account.
     */
    public Task<Void> sendPasswordReset(String email) {
        return Fs.background(() -> {
            String cleanEmail = Fs.required(email, 120, "Email");
            if (!cleanEmail.contains("@") || cleanEmail.startsWith("@") || cleanEmail.endsWith("@")) {
                throw AppException.invalid("Enter an email like you@example.com");
            }
            auth.useAppLanguage();
            Fs.await(auth.sendPasswordResetEmail(cleanEmail));
            return null;
        });
    }

    /** The name Firebase has for the signed-in person (from Google), to prefill finish sign-up. */
    public String currentDisplayName() {
        FirebaseUser fu = auth.getCurrentUser();
        return fu == null ? null : fu.getDisplayName();
    }

    /** The signed-in person with their role, or null when signed out. Role is null if the profile is missing. */
    public Task<AuthUser> currentUser() {
        return Fs.background(this::loadCurrent);
    }

    /** True when someone is signed in to Firebase, even if their profile is not saved yet. */
    public boolean isSignedIn() {
        return auth.getCurrentUser() != null;
    }

    public void signOut() {
        auth.signOut();
    }

    public Task<UserProfile> me(AuthUser user) {
        return Fs.background(() -> {
            UserProfile p = Fs.await(users().document(user.requireRegistered().uid()).get()).toObject(UserProfile.class);
            if (p == null) {
                throw AppException.notFound("Profile");
            }
            return p;
        });
    }

    /**
     * Updates the profile. For farmers, the name and farm details copied onto their active products
     * are refreshed too, so buyers never see an old farm name.
     */
    public Task<UserProfile> updateProfile(AuthUser user, Commands.ProfileUpdate cmd) {
        return Fs.background(() -> {
            AuthUser u = user.requireRegistered();
            if (cmd == null) {
                throw AppException.invalid("Nothing to update");
            }
            DocumentReference ref = users().document(u.uid());
            UserProfile updated = Fs.await(db.runTransaction((Transaction.Function<UserProfile>) tx -> {
                UserProfile p = tx.get(ref).toObject(UserProfile.class);
                if (p == null) {
                    throw AppException.notFound("Profile");
                }
                if (cmd.fullName() != null) {
                    p.setFullName(Fs.required(cmd.fullName(), 100, "Full name"));
                }
                if (cmd.phone() != null) {
                    p.setPhone(phone(cmd.phone()));
                }
                if (cmd.photoUrl() != null) {
                    String url = Fs.clean(cmd.photoUrl(), 500);
                    if (url != null && !url.startsWith("https://")) {
                        throw AppException.invalid("Photo link must be an https:// URL");
                    }
                    p.setPhotoUrl(url);
                }
                if (cmd.farm() != null) {
                    if (p.getRole() != Role.FARMER) {
                        throw AppException.forbidden("Only farmers have a farm profile");
                    }
                    p.setFarmProfile(farm(cmd.farm()));
                }
                if (cmd.business() != null) {
                    if (p.getRole() != Role.BUSINESS_BUYER) {
                        throw AppException.forbidden("Only business buyers have a business profile");
                    }
                    p.setBusinessProfile(business(cmd.business()));
                }
                p.setUpdatedAt(null);
                tx.set(ref, p);
                return p;
            }));
            if (updated.getRole() == Role.FARMER) {
                refreshFarmerOnProducts(u.uid(), updated);
            }
            return updated;
        });
    }

    public Task<List<Address>> addresses(AuthUser user) {
        return Fs.background(() -> Fs.await(addressCollection(user.requireRegistered().uid())
                .orderBy("createdAt", Query.Direction.ASCENDING).get()).toObjects(Address.class));
    }

    public Task<Address> addAddress(AuthUser user, Commands.NewAddress cmd) {
        return Fs.background(() -> {
            AuthUser u = user.requireRegistered();
            if (cmd == null) {
                throw AppException.invalid("Enter the address");
            }
            CollectionReference col = addressCollection(u.uid());
            if (Fs.await(col.get()).size() >= MAX_ADDRESSES) {
                throw AppException.invalid("You can save up to " + MAX_ADDRESSES + " addresses");
            }
            Address a = new Address();
            a.setLabel(Fs.clean(cmd.label(), 40));
            a.setRecipientName(Fs.required(cmd.recipientName(), 100, "Recipient name"));
            a.setPhone(phone(cmd.phone()));
            a.setStreet(Fs.required(cmd.street(), 150, "Street"));
            a.setBarangay(Fs.clean(cmd.barangay(), 80));
            a.setMunicipality(Fs.required(cmd.municipality(), 80, "City or municipality"));
            a.setProvince(Fs.required(cmd.province(), 80, "Province"));
            a.setPostalCode(Fs.clean(cmd.postalCode(), 10));
            a.setNotes(Fs.clean(cmd.notes(), 200));
            DocumentReference ref = col.document();
            Fs.await(ref.set(a));
            a.setId(ref.getId());
            return a;
        });
    }

    /** Past orders keep their own copy of the address, so deleting one is always safe. */
    public Task<Void> deleteAddress(AuthUser user, String addressId) {
        return Fs.background(() -> {
            Fs.await(addressCollection(user.requireRegistered().uid()).document(addressId).delete());
            return null;
        });
    }

    // --------------------------------------------------------------------------------- helpers

    /** Google credential waiting to be linked after a password login (see signInWithGoogle). */
    private static AuthCredential pendingGoogle;
    private static String pendingGoogleEmail;

    private static synchronized void rememberPendingGoogle(String email, AuthCredential credential) {
        pendingGoogle = credential;
        pendingGoogleEmail = email == null ? null : email.toLowerCase(Locale.ROOT);
    }

    /** Best effort: a failed link never blocks the password login itself. */
    private void linkPendingGoogle(String email) {
        AuthCredential credential;
        synchronized (AuthRepository.class) {
            credential = pendingGoogle;
            boolean sameEmail = pendingGoogleEmail == null
                    || pendingGoogleEmail.equals(email.toLowerCase(Locale.ROOT));
            if (credential == null || !sameEmail) {
                return;
            }
            pendingGoogle = null;
            pendingGoogleEmail = null;
        }
        FirebaseUser fu = auth.getCurrentUser();
        if (fu == null) {
            return;
        }
        try {
            Fs.await(fu.linkWithCredential(credential));
        } catch (RuntimeException ignored) {
            // Already linked, or the Google token expired: they can link again next time.
        }
    }

    private static FirebaseAuthUserCollisionException collision(Throwable e) {
        for (Throwable c = e; c != null; c = c.getCause()) {
            if (c instanceof FirebaseAuthUserCollisionException fc) {
                return fc;
            }
        }
        return null;
    }

    private AuthUser loadCurrent() {
        FirebaseUser fu = auth.getCurrentUser();
        if (fu == null) {
            return null;
        }
        UserProfile p = Fs.await(users().document(fu.getUid()).get()).toObject(UserProfile.class);
        return new AuthUser(fu.getUid(), p == null ? null : p.getRole(), fu.getEmail(),
                p == null ? fu.getDisplayName() : p.getFullName());
    }

    /** Creates users/{uid} once. If the profile already exists it is returned unchanged. */
    private AuthUser saveProfile(UserProfile profile) {
        FirebaseUser fu = auth.getCurrentUser();
        if (fu == null) {
            throw new AppException(ErrorCode.UNAUTHENTICATED, "Sign in first");
        }
        profile.setEmail(fu.getEmail());
        DocumentReference ref = users().document(fu.getUid());
        UserProfile saved = Fs.await(db.runTransaction((Transaction.Function<UserProfile>) tx -> {
            UserProfile current = tx.get(ref).toObject(UserProfile.class);
            if (current != null) {
                // Already set up (for example a farmer account the co-op created): keep it as it is.
                return current;
            }
            tx.set(ref, profile);
            return profile;
        }));
        return new AuthUser(fu.getUid(), saved.getRole(), fu.getEmail(), saved.getFullName());
    }

    /** Self sign-up only ever creates a customer; firestore.rules enforce the same. */
    private static UserProfile buildProfile(Commands.Registration cmd) {
        if (cmd == null) {
            throw AppException.invalid("Enter your name and mobile number");
        }
        UserProfile profile = new UserProfile();
        profile.setRole(Role.CUSTOMER);
        profile.setFullName(Fs.required(cmd.fullName(), 100, "Full name"));
        profile.setPhone(phone(cmd.phone()));
        return profile;
    }

    private void refreshFarmerOnProducts(String farmerId, UserProfile farmer) {
        List<QueryDocumentSnapshot> docs = new ArrayList<>();
        for (QueryDocumentSnapshot d : Fs.await(db.collection(Fs.PRODUCTS).whereEqualTo("farmerId", farmerId).get())) {
            if (ProductStatus.ACTIVE.name().equals(d.getString("status"))) {
                docs.add(d);
            }
        }
        FarmProfile farm = farmer.getFarmProfile();
        Map<String, Object> fields = new HashMap<>();
        fields.put("farmerName", farmer.getFullName());
        fields.put("farmName", farm == null ? null : farm.getFarmName());
        fields.put("farmMunicipality", farm == null ? null : farm.getMunicipality());
        fields.put("farmProvince", farm == null ? null : farm.getProvince());
        fields.put("updatedAt", FieldValue.serverTimestamp());
        for (int i = 0; i < docs.size(); i += BATCH_LIMIT) {
            WriteBatch batch = db.batch();
            for (QueryDocumentSnapshot d : docs.subList(i, Math.min(i + BATCH_LIMIT, docs.size()))) {
                batch.update(d.getReference(), fields);
            }
            Fs.await(batch.commit());
        }
    }

    private static FarmProfile farm(Commands.FarmDetails d) {
        if (d == null) {
            throw AppException.invalid("Farmers must fill in their farm details");
        }
        if (!d.producerAttestation()) {
            throw AppException.invalid("Confirm that you grow what you will sell; resellers cannot register as farmers");
        }
        if (d.producedCategories() == null || d.producedCategories().isEmpty()) {
            throw AppException.invalid("Choose at least one category you produce");
        }
        if (d.farmSizeHectares() != null && (d.farmSizeHectares() <= 0 || d.farmSizeHectares() > 10_000)) {
            throw AppException.invalid("Farm size must be between 0 and 10,000 hectares");
        }
        FarmProfile f = new FarmProfile();
        f.setFarmName(Fs.required(d.farmName(), 120, "Farm name"));
        f.setBarangay(Fs.clean(d.barangay(), 80));
        f.setMunicipality(Fs.required(d.municipality(), 80, "City or municipality"));
        f.setProvince(Fs.required(d.province(), 80, "Province"));
        f.setRsbsaNumber(Fs.clean(d.rsbsaNumber(), 30));
        f.setFarmSizeHectares(d.farmSizeHectares());
        f.setProducedCategories(new ArrayList<>(new LinkedHashSet<>(d.producedCategories())));
        f.setProducerAttestation(true);
        f.setAttestedAt(Timestamp.now());
        return f;
    }

    private static BusinessProfile business(Commands.BusinessDetails d) {
        if (d == null) {
            throw AppException.invalid("Business buyers must fill in their business details");
        }
        if (d.businessType() == null) {
            throw AppException.invalid("Choose the type of business");
        }
        BusinessProfile b = new BusinessProfile();
        b.setBusinessName(Fs.required(d.businessName(), 150, "Business name"));
        b.setBusinessType(d.businessType());
        b.setRegistrationNumber(Fs.clean(d.registrationNumber(), 40));
        b.setContactPerson(Fs.clean(d.contactPerson(), 100));
        return b;
    }

    private static String phone(String raw) {
        String p = Fs.required(raw, 20, "Mobile number").replaceAll("[\\s-]", "");
        if (!PH_MOBILE.matcher(p).matches()) {
            throw AppException.invalid("Enter a mobile number like 09171234567");
        }
        return p;
    }

    private CollectionReference users() {
        return db.collection(Fs.USERS);
    }

    private CollectionReference addressCollection(String uid) {
        return users().document(uid).collection(Fs.ADDRESSES);
    }
}
