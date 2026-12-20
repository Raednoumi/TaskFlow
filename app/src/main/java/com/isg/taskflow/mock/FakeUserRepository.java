package com.isg.taskflow.mock;

import android.os.Handler;
import android.os.Looper;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.contract.UserRepository;
import com.isg.taskflow.core.model.User;
import java.util.HashMap;
import java.util.Map;

public final class FakeUserRepository implements UserRepository {
    private final Handler main = new Handler(Looper.getMainLooper());
    private User current = new User();
    // Only future reminders, indexed by task ID for the demo account.
    final Map<String, Long> reminders = new HashMap<>();

    public FakeUserRepository() {
        current.id = "demo-user";
        current.fullName = "Utilisateur de démonstration";
        current.email = "demo@example.com";
        current.role = "USER";
        current.notificationsEnabled = true;
    }

    // Each operation runs in one turn on the main thread.
    void run(Callback<?> cb, Runnable action) {
        main.post(() -> {
            if (current == null) {
                cb.onError("AUTH_REQUIRED", "Connectez-vous pour continuer.");
                return;
            }
            action.run();
        });
    }

    String userId() { return current.id; }
    boolean notificationsEnabled() { return current.notificationsEnabled; }

    private User copyUser() {
        User copy = new User();
        copy.id = current.id;
        copy.fullName = current.fullName;
        copy.email = current.email;
        copy.role = current.role;
        copy.profilePhotoUri = current.profilePhotoUri;
        copy.notificationsEnabled = current.notificationsEnabled;
        return copy;
    }

    @Override
    public void getCurrentUser(Callback<User> cb) {
        run(cb, () -> cb.onSuccess(copyUser()));
    }

    @Override
    public void updateProfile(String fullName, String profilePhotoUri,
                              boolean notificationsEnabled, Callback<User> cb) {
        run(cb, () -> {
            if (fullName == null || fullName.trim().isEmpty()) {
                cb.onError("INVALID_INPUT", "Saisissez votre nom.");
                return;
            }
            current.fullName = fullName.trim();
            current.profilePhotoUri = profilePhotoUri == null || profilePhotoUri.trim().isEmpty()
                    ? null : profilePhotoUri;
            current.notificationsEnabled = notificationsEnabled;
            if (!notificationsEnabled) reminders.clear();
            cb.onSuccess(copyUser());
        });
    }

    @Override
    public void signOut(Callback<Void> cb) {
        run(cb, () -> {
            reminders.clear();
            current = null;
            cb.onSuccess(null);
        });
    }
}
