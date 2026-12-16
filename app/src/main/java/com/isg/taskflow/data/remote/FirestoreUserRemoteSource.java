package com.isg.taskflow.data.remote;

import android.os.Handler;
import android.os.Looper;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.model.User;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class FirestoreUserRemoteSource {

    private final FirebaseAuth firebaseAuth;
    private final FirebaseFirestore firestore;
    private final Handler mainHandler;

    public FirestoreUserRemoteSource() {
        this.firebaseAuth = FirebaseAuth.getInstance();
        this.firestore = FirebaseFirestore.getInstance();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public void updateUserProfile(String fullName, String profilePhotoUri, boolean notificationsEnabled, Callback<User> cb) {
        FirebaseUser fbUser = firebaseAuth.getCurrentUser();
        if (fbUser == null) {
            notifyError(cb, "AUTH_REQUIRED", "Aucun utilisateur connecté.");
            return;
        }
        if (fullName == null || fullName.trim().isEmpty()) {
            notifyError(cb, "INVALID_INPUT", "Le nom complet est obligatoire.");
            return;
        }

        final String cleanName = fullName.trim();
        final String uid = fbUser.getUid();

        UserProfileChangeRequest authUpdate = new UserProfileChangeRequest.Builder()
                .setDisplayName(cleanName)
                .build();
        fbUser.updateProfile(authUpdate);

        Map<String, Object> updates = new HashMap<>();
        updates.put("fullName", cleanName);
        updates.put("profilePhotoUri", profilePhotoUri);
        updates.put("notificationsEnabled", notificationsEnabled);

        firestore.collection("users").document(uid).update(updates)
                .addOnSuccessListener(unused -> {
                    firestore.collection("users").document(uid).get()
                            .addOnSuccessListener(snapshot -> {
                                User updated = mapSnapshotToUser(snapshot);
                                notifySuccess(cb, updated);
                            })
                            .addOnFailureListener(e -> mapFirestoreException(e, cb));
                })
                .addOnFailureListener(e -> mapFirestoreException(e, cb));
    }

    public void getAllUsersForAdmin(Callback<List<User>> cb) {
        FirebaseUser fbUser = firebaseAuth.getCurrentUser();
        if (fbUser == null) {
            notifyError(cb, "AUTH_REQUIRED", "Authentification requise.");
            return;
        }

        firestore.collection("users").get()
                .addOnSuccessListener(querySnapshot -> {
                    List<User> users = new ArrayList<>();
                    for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                        users.add(mapSnapshotToUser(doc));
                    }
                    notifySuccess(cb, users);
                })
                .addOnFailureListener(e -> mapFirestoreException(e, cb));
    }

    public void updateUserRoleByAdmin(String targetUserId, String newRole, Callback<Void> cb) {
        if (targetUserId == null || targetUserId.trim().isEmpty()) {
            notifyError(cb, "INVALID_INPUT", "Identifiant utilisateur invalide.");
            return;
        }
        if (!"USER".equals(newRole) && !"ADMIN".equals(newRole)) {
            notifyError(cb, "INVALID_INPUT", "Rôle invalide.");
            return;
        }

        firestore.collection("users").document(targetUserId)
                .update("role", newRole)
                .addOnSuccessListener(unused -> notifySuccess(cb, null))
                .addOnFailureListener(e -> mapFirestoreException(e, cb));
    }

    public void getCommonCategories(Callback<List<String>> cb) {
        FirebaseUser fbUser = firebaseAuth.getCurrentUser();
        if (fbUser == null) {
            notifyError(cb, "AUTH_REQUIRED", "Authentification requise.");
            return;
        }

        firestore.collection("categories").get()
                .addOnSuccessListener(querySnapshot -> {
                    List<String> categories = new ArrayList<>();
                    for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                        String name = doc.getString("name");
                        if (name != null && !name.trim().isEmpty()) {
                            categories.add(doc.getId() + "::" + name.trim());
                        }
                    }
                    notifySuccess(cb, categories);
                })
                .addOnFailureListener(e -> mapFirestoreException(e, cb));
    }

    public void addCommonCategory(String categoryName, Callback<Void> cb) {
        FirebaseUser fbUser = firebaseAuth.getCurrentUser();
        if (fbUser == null) {
            notifyError(cb, "AUTH_REQUIRED", "Authentification requise.");
            return;
        }
        if (categoryName == null || categoryName.trim().isEmpty()) {
            notifyError(cb, "INVALID_INPUT", "Veuillez saisir un nom de catégorie.");
            return;
        }

        String id = UUID.randomUUID().toString();
        Map<String, Object> data = new HashMap<>();
        data.put("id", id);
        data.put("name", categoryName.trim());
        data.put("createdBy", fbUser.getUid());
        data.put("updatedAt", System.currentTimeMillis());

        firestore.collection("categories").document(id).set(data)
                .addOnSuccessListener(unused -> notifySuccess(cb, null))
                .addOnFailureListener(e -> mapFirestoreException(e, cb));
    }

    public void deleteCommonCategory(String categoryId, Callback<Void> cb) {
        if (categoryId == null || categoryId.trim().isEmpty()) {
            notifyError(cb, "INVALID_INPUT", "Identifiant de catégorie invalide.");
            return;
        }
        firestore.collection("categories").document(categoryId).delete()
                .addOnSuccessListener(unused -> notifySuccess(cb, null))
                .addOnFailureListener(e -> mapFirestoreException(e, cb));
    }

    private User mapSnapshotToUser(DocumentSnapshot doc) {
        User user = new User();
        user.id = doc.getId();
        user.fullName = doc.getString("fullName") != null ? doc.getString("fullName") : "Utilisateur";
        user.email = doc.getString("email") != null ? doc.getString("email") : "";
        String role = doc.getString("role");
        user.role = "ADMIN".equals(role) ? "ADMIN" : "USER";
        user.profilePhotoUri = doc.getString("profilePhotoUri");
        Boolean notif = doc.getBoolean("notificationsEnabled");
        user.notificationsEnabled = (notif == null) || notif;
        return user;
    }

    private <T> void mapFirestoreException(Exception e, Callback<T> cb) {
        if (e instanceof FirebaseNetworkException) {
            notifyError(cb, "NETWORK_ERROR", "Connexion Internet indisponible.");
            return;
        }
        if (e instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException.Code code = ((FirebaseFirestoreException) e).getCode();
            if (code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                notifyError(cb, "FORBIDDEN", "Accès refusé par les règles de sécurité.");
                return;
            }
            if (code == FirebaseFirestoreException.Code.NOT_FOUND) {
                notifyError(cb, "NOT_FOUND", "Document introuvable sur le serveur.");
                return;
            }
            if (code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                notifyError(cb, "NETWORK_ERROR", "Serveur temporairement indisponible.");
                return;
            }
        }
        notifyError(cb, "IO_ERROR", "Erreur serveur : " + e.getLocalizedMessage());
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