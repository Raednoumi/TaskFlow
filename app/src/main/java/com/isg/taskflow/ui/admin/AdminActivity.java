package com.isg.taskflow.ui.admin;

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
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.firebase.auth.FirebaseUser;
import com.isg.taskflow.R;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.model.User;
import com.isg.taskflow.data.remote.FirebaseAuthManager;
import com.isg.taskflow.data.remote.FirestoreUserRemoteSource;
import com.isg.taskflow.databinding.S2ActivityAdminBinding;
import com.isg.taskflow.ui.auth.LoginActivity;

import java.util.ArrayList;
import java.util.List;

public class AdminActivity extends AppCompatActivity {

    private S2ActivityAdminBinding binding;
    private FirebaseAuthManager authManager;
    private FirestoreUserRemoteSource userRemoteSource;
    private AdminUserAdapter userAdapter;
    private AdminCategoryAdapter categoryAdapter;

    private List<User> cachedUsers = new ArrayList<>();
    private List<String> cachedCategories = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = S2ActivityAdminBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.s2AdminRoot, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        authManager = new FirebaseAuthManager();
        userRemoteSource = new FirestoreUserRemoteSource();

        FirebaseUser fbUser = authManager.getCurrentFirebaseUser();
        String uid = fbUser != null ? fbUser.getUid() : "";

        userAdapter = new AdminUserAdapter(uid, this::confirmRoleChange);
        binding.s2AdminRvUsers.setLayoutManager(new LinearLayoutManager(this));
        binding.s2AdminRvUsers.setAdapter(userAdapter);

        categoryAdapter = new AdminCategoryAdapter(this::confirmDeleteCategory);
        binding.s2AdminRvCategories.setLayoutManager(new LinearLayoutManager(this));
        binding.s2AdminRvCategories.setAdapter(categoryAdapter);

        binding.s2AdminBtnAddCategory.setOnClickListener(v -> addCategory());
        binding.s2AdminBtnLogout.setOnClickListener(v -> {
            authManager.signOut();
            redirectToLogin();
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        FirebaseUser fbUser = authManager.getCurrentFirebaseUser();
        if (fbUser == null) {
            redirectToLogin();
            return;
        }
        verifyAdminAccess(fbUser);
    }

    private void verifyAdminAccess(FirebaseUser fbUser) {
        setLoading(true);
        authManager.fetchOrCreateUserProfile(fbUser, null, new Callback<User>() {
            @Override
            public void onSuccess(User user) {
                if (!"ADMIN".equals(user.role)) {
                    setLoading(false);
                    Toast.makeText(AdminActivity.this,
                            R.string.s2_admin_access_denied, Toast.LENGTH_LONG).show();
                    finish();
                    return;
                }
                loadDashboardData();
            }

            @Override
            public void onError(String code, String message) {
                setLoading(false);
                showStatus(message, true);
            }
        });
    }

    private void loadDashboardData() {
        setLoading(true);
        userRemoteSource.getAllUsersForAdmin(new Callback<List<User>>() {
            @Override
            public void onSuccess(List<User> users) {
                cachedUsers = users;
                userAdapter.submitList(users);
                updateAnonymizedStats();
                loadCategories();
            }

            @Override
            public void onError(String code, String message) {
                setLoading(false);
                showStatus(message, true);
            }
        });
    }

    private void loadCategories() {
        userRemoteSource.getCommonCategories(new Callback<List<String>>() {
            @Override
            public void onSuccess(List<String> categories) {
                setLoading(false);
                cachedCategories = categories;
                categoryAdapter.submitList(categories);
                updateAnonymizedStats();
            }

            @Override
            public void onError(String code, String message) {
                setLoading(false);
                showStatus(message, true);
            }
        });
    }

    private void updateAnonymizedStats() {
        int totalUsers = cachedUsers.size();
        int adminCount = 0;
        int standardCount = 0;
        for (User u : cachedUsers) {
            if ("ADMIN".equals(u.role)) {
                adminCount++;
            } else {
                standardCount++;
            }
        }
        String statsText = "• Total des comptes inscrits : " + totalUsers
                + "\n• Utilisateurs standard (USER) : " + standardCount
                + "\n• Administrateurs (ADMIN) : " + adminCount
                + "\n• Catégories communes actives : " + cachedCategories.size();
        binding.s2AdminTvStats.setText(statsText);
    }

    private void addCategory() {
        String name = binding.s2AdminEtCategory.getText() != null
                ? binding.s2AdminEtCategory.getText().toString().trim() : "";
        if (name.isEmpty()) {
            showStatus("Veuillez saisir un nom de catégorie.", true);
            return;
        }
        setLoading(true);
        userRemoteSource.addCommonCategory(name, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                binding.s2AdminEtCategory.setText("");
                showStatus(getString(R.string.s2_admin_category_added), false);
                loadCategories();
            }

            @Override
            public void onError(String code, String message) {
                setLoading(false);
                showStatus(message, true);
            }
        });
    }

    private void confirmDeleteCategory(String categoryId, String categoryName) {
        new AlertDialog.Builder(this)
                .setTitle("Supprimer la catégorie")
                .setMessage("Voulez-vous supprimer la catégorie « " + categoryName + " » ?")
                .setPositiveButton(R.string.s2_btn_delete, (dialog, which) -> {
                    setLoading(true);
                    userRemoteSource.deleteCommonCategory(categoryId, new Callback<Void>() {
                        @Override
                        public void onSuccess(Void result) {
                            showStatus(getString(R.string.s2_admin_category_deleted), false);
                            loadCategories();
                        }

                        @Override
                        public void onError(String code, String message) {
                            setLoading(false);
                            showStatus(message, true);
                        }
                    });
                })
                .setNegativeButton(R.string.s2_btn_cancel, null)
                .show();
    }

    private void confirmRoleChange(User targetUser) {
        String nextRole = "ADMIN".equals(targetUser.role) ? "USER" : "ADMIN";
        new AlertDialog.Builder(this)
                .setTitle("Modifier le rôle")
                .setMessage("Attribuer le rôle " + nextRole + " à " + targetUser.fullName + " ?")
                .setPositiveButton(R.string.s2_btn_change_role, (dialog, which) -> {
                    setLoading(true);
                    userRemoteSource.updateUserRoleByAdmin(targetUser.id, nextRole, new Callback<Void>() {
                        @Override
                        public void onSuccess(Void result) {
                            showStatus(getString(R.string.s2_admin_role_updated), false);
                            loadDashboardData();
                        }

                        @Override
                        public void onError(String code, String message) {
                            setLoading(false);
                            showStatus(message, true);
                        }
                    });
                })
                .setNegativeButton(R.string.s2_btn_cancel, null)
                .show();
    }

    private void redirectToLogin() {
        Intent intent = new Intent(AdminActivity.this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void setLoading(boolean loading) {
        binding.s2AdminProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.s2AdminBtnAddCategory.setEnabled(!loading);
    }

    private void showStatus(String message, boolean isError) {
        binding.s2AdminTvStatus.setText(message);
        int colorRes = isError ? R.color.s2_error : R.color.s2_success;
        binding.s2AdminTvStatus.setTextColor(ContextCompat.getColor(this, colorRes));
        binding.s2AdminTvStatus.setVisibility(View.VISIBLE);
    }
}