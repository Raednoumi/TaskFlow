package com.isg.taskflow.ui.profile;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.auth.FirebaseUser;
import com.isg.taskflow.R;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.model.User;
import com.isg.taskflow.data.remote.FirebaseAuthManager;
import com.isg.taskflow.data.remote.FirestoreUserRemoteSource;
import com.isg.taskflow.databinding.S2ActivityProfileBinding;
import com.isg.taskflow.ui.admin.AdminActivity;
import com.isg.taskflow.ui.auth.LoginActivity;
import com.isg.taskflow.core.di.AppContainer;
import com.isg.taskflow.service.notification.AndroidReminderService;
import com.isg.taskflow.service.sync.SyncScheduler;

public class ProfileActivity extends AppCompatActivity {

    private S2ActivityProfileBinding binding;
    private FirebaseAuthManager authManager;
    private FirestoreUserRemoteSource userRemoteSource;
    private User currentUser;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = S2ActivityProfileBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.s2ProfileRoot, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        authManager = new FirebaseAuthManager();
        userRemoteSource = new FirestoreUserRemoteSource();

        binding.s2ProfileBtnSave.setOnClickListener(v -> saveProfile());
        binding.s2ProfileBtnAdmin.setOnClickListener(v -> {
            Intent intent = new Intent(ProfileActivity.this, AdminActivity.class);
            startActivity(intent);
        });
        binding.s2ProfileBtnLogout.setOnClickListener(v -> confirmLogout());
    }

    @Override
    protected void onStart() {
        super.onStart();
        FirebaseUser fbUser = authManager.getCurrentFirebaseUser();
        if (fbUser == null) {
            redirectToLogin();
            return;
        }
        loadUserProfile(fbUser);
    }

    private void loadUserProfile(FirebaseUser fbUser) {
        setLoading(true);
        authManager.fetchOrCreateUserProfile(fbUser, null, new Callback<User>() {
            @Override
            public void onSuccess(User user) {
                setLoading(false);
                currentUser = user;
                bindUserToUi(user);
            }

            @Override
            public void onError(String code, String message) {
                setLoading(false);
                showStatus(message, true);
            }
        });
    }

    private void bindUserToUi(User user) {
        binding.s2ProfileTvEmail.setText(user.email);
        binding.s2ProfileTvRole.setText(user.role);
        binding.s2ProfileEtName.setText(user.fullName);
        binding.s2ProfileSwitchNotifications.setChecked(user.notificationsEnabled);

        if ("ADMIN".equals(user.role)) {
            binding.s2ProfileBtnAdmin.setVisibility(View.VISIBLE);
        } else {
            binding.s2ProfileBtnAdmin.setVisibility(View.GONE);
        }
    }

    private void saveProfile() {
        binding.s2ProfileTilName.setError(null);
        binding.s2ProfileTvStatus.setVisibility(View.GONE);

        String newName = binding.s2ProfileEtName.getText() != null
                ? binding.s2ProfileEtName.getText().toString().trim() : "";
        boolean notifEnabled = binding.s2ProfileSwitchNotifications.isChecked();

        if (newName.isEmpty()) {
            binding.s2ProfileTilName.setError(getString(R.string.s2_err_name_required));
            return;
        }

        String photoUri = currentUser != null ? currentUser.profilePhotoUri : null;
        setLoading(true);
        userRemoteSource.updateUserProfile(newName, photoUri, notifEnabled, new Callback<User>() {
            @Override
            public void onSuccess(User updatedUser) {
                setLoading(false);
                currentUser = updatedUser;
                bindUserToUi(updatedUser);
                showStatus(getString(R.string.s2_profile_saved), false);
            }

            @Override
            public void onError(String code, String message) {
                setLoading(false);
                showStatus(message, true);
            }
        });
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.s2_logout_confirm_title)
                .setMessage(R.string.s2_logout_confirm_msg)
                .setPositiveButton(R.string.s2_btn_logout, (dialog, which) -> {
                    String uid = null;
                    if (currentUser != null && currentUser.id != null) {
                        uid = currentUser.id;
                    } else if (authManager.getCurrentFirebaseUser() != null) {
                        uid = authManager.getCurrentFirebaseUser().getUid();
                    }
                    SyncScheduler.cancelAllSyncWork(this);
                    if (uid != null && AppContainer.reminders() instanceof AndroidReminderService) {
                        ((AndroidReminderService) AppContainer.reminders()).cancelAllForUser(uid);
                    }
                    authManager.signOut();
                    Toast.makeText(this, "Déconnexion réussie.", Toast.LENGTH_SHORT).show();
                    redirectToLogin();
                })
                .setNegativeButton(R.string.s2_btn_cancel, null)
                .show();
    }

    private void redirectToLogin() {
        Intent intent = new Intent(ProfileActivity.this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void setLoading(boolean loading) {
        binding.s2ProfileProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.s2ProfileBtnSave.setEnabled(!loading);
        binding.s2ProfileBtnLogout.setEnabled(!loading);
    }

    private void showStatus(String message, boolean isError) {
        binding.s2ProfileTvStatus.setText(message);
        int colorRes = isError ? R.color.s2_error : R.color.s2_success;
        binding.s2ProfileTvStatus.setTextColor(ContextCompat.getColor(this, colorRes));
        binding.s2ProfileTvStatus.setVisibility(View.VISIBLE);
    }
}