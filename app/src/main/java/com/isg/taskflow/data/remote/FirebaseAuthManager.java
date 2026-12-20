package com.isg.taskflow.data.remote;

import android.os.Handler;
import android.os.Looper;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.model.User;

import java.util.HashMap;
import java.util.Map;

public class FirebaseAuthManager {

    private final FirebaseAuth firebaseAuth;
    private final FirebaseFirestore firestore;
    private final Handler mainHandler;

    public FirebaseAuthManager() {
        this.firebaseAuth = FirebaseAuth.getInstance();
        this.firestore = FirebaseFirestore.getInstance();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public FirebaseUser getCurrentFirebaseUser() {
        return firebaseAuth.getCurrentUser();
    }

    public boolean isUserSignedIn() {
        return firebaseAuth.getCurrentUser() != null;
    }

    public void signIn(String email, String password, Callback<User> cb) {
        if (email == null || email.trim().isEmpty() || password == null || password.isEmpty()) {
            notifyError(cb, "INVALID_INPUT", "Veuillez remplir tous les champs obligatoires.");
            return;
        }

        firebaseAuth.signInWithEmailAndPassword(email.trim(), password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser fbUser = authResult.getUser();
                    if (fbUser == null) {
                        notifyError(cb, "AUTH_REQUIRED", "Impossible de récupérer le compte connecté.");
                        return;
                    }
                    fetchOrCreateUserProfile(fbUser, null, cb);
                })
                .addOnFailureListener(e -> mapAuthExceptionAndNotify(e, cb));
    }

    public void register(String fullName, String email, String password, Callback<User> cb) {
        if (fullName == null || fullName.trim().isEmpty()
                || email == null || email.trim().isEmpty()
                || password == null || password.length() < 6) {
            notifyError(cb, "INVALID_INPUT", "Veuillez vérifier les informations saisies.");
            return;
        }

        final String cleanName = fullName.trim();
        final String cleanEmail = email.trim();

        firebaseAuth.createUserWithEmailAndPassword(cleanEmail, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser fbUser = authResult.getUser();
                    if (fbUser == null) {
                        notifyError(cb, "AUTH_REQUIRED", "Erreur lors de la création du compte.");
                        return;
                    }

                    UserProfileChangeRequest profileUpdates = new UserProfileChangeRequest.Builder()
                            .setDisplayName(cleanName)
                            .build();
                    fbUser.updateProfile(profileUpdates);

                    createDefaultFirestoreProfile(fbUser, cleanName, cb);
                })
                .addOnFailureListener(e -> mapAuthExceptionAndNotify(e, cb));
    }

    public void sendPasswordReset(String email, Callback<Void> cb) {
        if (email == null || email.trim().isEmpty()) {
            notifyError(cb, "INVALID_INPUT", "Veuillez saisir votre adresse e-mail.");
            return;
        }

        firebaseAuth.sendPasswordResetEmail(email.trim())
                .addOnSuccessListener(unused -> notifySuccess(cb, null))
                .addOnFailureListener(e -> mapAuthExceptionAndNotify(e, cb));
    }

    public void signOut() {
        firebaseAuth.signOut();
    }

    public void fetchOrCreateUserProfile(FirebaseUser fbUser, String fallbackName, Callback<User> cb) {
        String uid = fbUser.getUid();
        firestore.collection("users").document(uid).get()
                .addOnSuccessListener(snapshot -> {
                    if (snapshot.exists()) {
                        User user = mapDocumentToUser(snapshot, fbUser);
                        notifySuccess(cb, user);
                    } else {
                        String name = fallbackName;
                        if (name == null || name.trim().isEmpty()) {
                            name = fbUser.getDisplayName() != null && !fbUser.getDisplayName().trim().isEmpty()
                                    ? fbUser.getDisplayName().trim()
                                    : "Utilisateur TaskFlow";
                        }
                        createDefaultFirestoreProfile(fbUser, name, cb);
                    }
                })
                .addOnFailureListener(e -> {
                    if (e instanceof FirebaseNetworkException) {
                        notifyError(cb, "NETWORK_ERROR", "Connexion Internet indisponible.");
                    } else {
                        notifyError(cb, "IO_ERROR", "Erreur lors du chargement du profil utilisateur.");
                    }
                });
    }

    private void createDefaultFirestoreProfile(FirebaseUser fbUser, String fullName, Callback<User> cb) {
        String uid = fbUser.getUid();
        String email = fbUser.getEmail() != null ? fbUser.getEmail() : "";

        Map<String, Object> userData = new HashMap<>();
        userData.put("id", uid);
        userData.put("fullName", fullName);
        userData.put("email", email);
        userData.put("role", "USER");
        userData.put("profilePhotoUri", null);
        userData.put("notificationsEnabled", true);

        firestore.collection("users").document(uid).set(userData)
                .addOnSuccessListener(unused -> {
                    User user = new User();
                    user.id = uid;
                    user.fullName = fullName;
                    user.email = email;
                    user.role = "USER";
                    user.profilePhotoUri = null;
                    user.notificationsEnabled = true;
                    notifySuccess(cb, user);
                })
                .addOnFailureListener(e -> {
                    if (e instanceof FirebaseNetworkException) {
                        notifyError(cb, "NETWORK_ERROR", "Connexion Internet indisponible.");
                    } else {
                        notifyError(cb, "FORBIDDEN", "Impossible d'enregistrer le profil sur le serveur.");
                    }
                });
    }

    private User mapDocumentToUser(DocumentSnapshot snapshot, FirebaseUser fbUser) {
        User user = new User();
        user.id = snapshot.getId();
        user.fullName = snapshot.getString("fullName");
        if (user.fullName == null || user.fullName.trim().isEmpty()) {
            user.fullName = fbUser.getDisplayName() != null ? fbUser.getDisplayName() : "Utilisateur";
        }
        user.email = snapshot.getString("email");
        if (user.email == null) {
            user.email = fbUser.getEmail() != null ? fbUser.getEmail() : "";
        }
        String role = snapshot.getString("role");
        user.role = ("ADMIN".equals(role)) ? "ADMIN" : "USER";
        user.profilePhotoUri = snapshot.getString("profilePhotoUri");
        Boolean notif = snapshot.getBoolean("notificationsEnabled");
        user.notificationsEnabled = (notif == null) || notif;
        return user;
    }

    private <T> void mapAuthExceptionAndNotify(Exception e, Callback<T> cb) {
        if (e instanceof FirebaseNetworkException) {
            notifyError(cb, "NETWORK_ERROR", "Vérifiez votre connexion Internet et réessayez.");
            return;
        }
        if (e instanceof FirebaseAuthException) {
            String errorCode = ((FirebaseAuthException) e).getErrorCode();
            switch (errorCode) {
                case "ERROR_INVALID_EMAIL":
                    notifyError(cb, "INVALID_INPUT", "Adresse e-mail invalide.");
                    return;
                case "ERROR_WRONG_PASSWORD":
                case "ERROR_INVALID_CREDENTIAL":
                    notifyError(cb, "AUTH_REQUIRED", "E-mail ou mot de passe incorrect.");
                    return;
                case "ERROR_USER_NOT_FOUND":
                    notifyError(cb, "NOT_FOUND", "Aucun compte trouvé avec cette adresse e-mail.");
                    return;
                case "ERROR_EMAIL_ALREADY_IN_USE":
                    notifyError(cb, "CONFLICT", "Cette adresse e-mail est déjà utilisée.");
                    return;
                case "ERROR_WEAK_PASSWORD":
                    notifyError(cb, "INVALID_INPUT", "Le mot de passe est trop faible (6 caractères minimum).");
                    return;
                case "ERROR_TOO_MANY_REQUESTS":
                    notifyError(cb, "FORBIDDEN", "Trop de tentatives. Réessayez plus tard.");
                    return;
                default:
                    notifyError(cb, "AUTH_REQUIRED", "Échec de l'authentification : " + e.getLocalizedMessage());
                    return;
            }
        }
        notifyError(cb, "IO_ERROR", "Une erreur inattendue est survenue.");
    }

    private <T> void notifySuccess(Callback<T> cb, T data) {
        if (cb == null) return;
        mainHandler.post(() -> cb.onSuccess(data));
    }

    private <T> void notifyError(Callback<T> cb, String code, String message) {
        if (cb == null) return;
        mainHandler.post(() -> cb.onError(code, message));
    }
}