package com.isg.taskflow.data.repository;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseUser;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.contract.UserRepository;
import com.isg.taskflow.core.model.User;
import com.isg.taskflow.data.local.AppDatabase;
import com.isg.taskflow.data.local.DatabaseProvider;
import com.isg.taskflow.data.local.EntityMapper;
import com.isg.taskflow.data.local.entity.UserEntity;
import com.isg.taskflow.data.remote.FirebaseAuthManager;
import com.isg.taskflow.data.remote.FirestoreUserRemoteSource;
import com.isg.taskflow.service.sync.SyncScheduler;

public class RealUserRepository implements UserRepository {

    private static final String SYNC_PENDING = "PENDING";
    private static final String SYNC_SYNCED = "SYNCED";
    private static final String ENTITY_USER = "USER";

    private final Context appContext;
    private final AppDatabase db;
    private final FirebaseAuthManager authManager;
    private final FirestoreUserRemoteSource userRemoteSource;
    private final Handler mainHandler;

    public RealUserRepository(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.db = DatabaseProvider.getDatabase(this.appContext);
        this.authManager = new FirebaseAuthManager();
        this.userRemoteSource = new FirestoreUserRemoteSource();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    @Override
    public void getCurrentUser(Callback<User> cb) {
        FirebaseUser fbUser = authManager.getCurrentFirebaseUser();
        if (fbUser == null) {
            notifyError(cb, "AUTH_REQUIRED", "Aucun utilisateur connecté.");
            return;
        }

        final String uid = fbUser.getUid();

        DatabaseProvider.getExecutor().execute(() -> {
            UserEntity local = db.userDao().getUserById(uid);

            // Ne pas écraser une modification locale en attente de synchronisation
            if (local != null && SYNC_PENDING.equals(local.syncStatus)) {
                notifySuccess(cb, EntityMapper.toDomain(local));
                return;
            }

            if (!isNetworkAvailable()) {
                if (local != null) {
                    notifySuccess(cb, EntityMapper.toDomain(local));
                } else {
                    notifyError(cb, "NETWORK_ERROR",
                            "Connexion Internet indisponible et profil absent en local.");
                }
                return;
            }

            authManager.fetchOrCreateUserProfile(fbUser, null, new Callback<User>() {
                @Override
                public void onSuccess(User remoteUser) {
                    DatabaseProvider.getExecutor().execute(() -> {
                        UserEntity latestLocal = db.userDao().getUserById(uid);
                        if (latestLocal != null && SYNC_PENDING.equals(latestLocal.syncStatus)) {
                            notifySuccess(cb, EntityMapper.toDomain(latestLocal));
                            return;
                        }
                        long now = System.currentTimeMillis();
                        db.userDao().upsertUser(EntityMapper.toEntity(remoteUser, now, SYNC_SYNCED));
                        notifySuccess(cb, copyUser(remoteUser));
                    });
                }

                @Override
                public void onError(String code, String message) {
                    if (local != null) {
                        notifySuccess(cb, EntityMapper.toDomain(local));
                    } else {
                        notifyError(cb, code, message);
                    }
                }
            });
        });
    }

    @Override
    public void updateProfile(String fullName, String profilePhotoUri,
                              boolean notificationsEnabled, Callback<User> cb) {
        FirebaseUser fbUser = authManager.getCurrentFirebaseUser();
        if (fbUser == null) {
            notifyError(cb, "AUTH_REQUIRED", "Aucun utilisateur connecté.");
            return;
        }

        String cleanName = trimToNull(fullName);
        if (cleanName == null) {
            notifyError(cb, "INVALID_INPUT", "Le nom complet est obligatoire.");
            return;
        }

        final String cleanPhoto = trimToNull(profilePhotoUri);
        final String uid = fbUser.getUid();

        DatabaseProvider.getExecutor().execute(() -> {
            UserEntity local = db.userDao().getUserById(uid);

            if (local != null) {
                final long writeTimestamp = System.currentTimeMillis();
                final UserEntity[] updatedHolder = new UserEntity[1];

                try {
                    // Met à jour Room sans jamais modifier ni id ni role
                    db.runInTransaction(() -> {
                        db.userDao().updateProfile(
                                uid, cleanName, cleanPhoto, notificationsEnabled,
                                writeTimestamp, SYNC_PENDING);
                        DatabaseProvider.enqueuePendingSync(db, ENTITY_USER, uid, uid, "UPSERT");
                        updatedHolder[0] = db.userDao().getUserById(uid);
                    });
                    notifySuccess(cb, EntityMapper.toDomain(updatedHolder[0]));

                    if (isNetworkAvailable()) {
                        pushProfileToRemoteSilently(uid, cleanName, cleanPhoto,
                                notificationsEnabled, writeTimestamp);
                    } else {
                        SyncScheduler.enqueuePendingSync(appContext);
                    }
                } catch (Exception e) {
                    notifyError(cb, "IO_ERROR", "Erreur lors de la mise à jour locale du profil.");
                }
            } else {
                // Si absent en local, passe par Firestore pour récupérer le vrai rôle serveur
                userRemoteSource.updateUserProfile(cleanName, cleanPhoto, notificationsEnabled,
                        new Callback<User>() {
                            @Override
                            public void onSuccess(User remoteUser) {
                                DatabaseProvider.getExecutor().execute(() -> {
                                    long now = System.currentTimeMillis();
                                    db.userDao().upsertUser(
                                            EntityMapper.toEntity(remoteUser, now, SYNC_SYNCED));
                                    notifySuccess(cb, copyUser(remoteUser));
                                });
                            }

                            @Override
                            public void onError(String code, String message) {
                                notifyError(cb, code, message);
                            }
                        });
            }
        });
    }

    @Override
    public void signOut(Callback<Void> cb) {
        SyncScheduler.cancelAllSyncWork(appContext);
        authManager.signOut();
        notifySuccess(cb, null);
    }

    private void pushProfileToRemoteSilently(String uid, String fullName, String profilePhotoUri,
                                             boolean notificationsEnabled, long writeTimestamp) {
        userRemoteSource.updateUserProfile(fullName, profilePhotoUri, notificationsEnabled,
                new Callback<User>() {
                    @Override
                    public void onSuccess(User remoteUser) {
                        DatabaseProvider.getExecutor().execute(() -> {
                            UserEntity current = db.userDao().getUserById(uid);
                            if (current != null && current.updatedAt == writeTimestamp) {
                                current.role = remoteUser.role;
                                current.syncStatus = SYNC_SYNCED;
                                db.runInTransaction(() -> {
                                    db.userDao().upsertUser(current);
                                    db.pendingSyncDao().deleteByEntity(ENTITY_USER, uid);
                                });
                            }
                        });
                    }

                    @Override
                    public void onError(String code, String message) {
                        // La modification reste en attente (PENDING) et WorkManager reprend la main
                        SyncScheduler.enqueuePendingSync(appContext);
                    }
                });
    }

    private boolean isNetworkAvailable() {
        ConnectivityManager cm =
                (ConnectivityManager) appContext.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        Network active = cm.getActiveNetwork();
        if (active == null) return false;
        NetworkCapabilities caps = cm.getNetworkCapabilities(active);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private User copyUser(User source) {
        if (source == null) return null;
        User copy = new User();
        copy.id = source.id;
        copy.fullName = source.fullName;
        copy.email = source.email;
        copy.role = source.role;
        copy.profilePhotoUri = source.profilePhotoUri;
        copy.notificationsEnabled = source.notificationsEnabled;
        return copy;
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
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