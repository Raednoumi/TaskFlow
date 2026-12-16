package com.isg.taskflow.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.util.Patterns;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.auth.FirebaseUser;
import com.isg.taskflow.R;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.model.User;
import com.isg.taskflow.data.remote.FirebaseAuthManager;
import com.isg.taskflow.databinding.S2ActivityLoginBinding;
import com.isg.taskflow.ui.main.MainActivity;

public class LoginActivity extends AppCompatActivity {

    private S2ActivityLoginBinding binding;
    private FirebaseAuthManager authManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = S2ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.s2LoginRoot, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        authManager = new FirebaseAuthManager();

        binding.s2LoginBtnSubmit.setOnClickListener(v -> attemptLogin());
        binding.s2LoginBtnForgot.setOnClickListener(v -> showForgotPasswordDialog());
        binding.s2LoginBtnGoRegister.setOnClickListener(v -> {
            Intent intent = new Intent(LoginActivity.this, RegisterActivity.class);
            startActivity(intent);
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        FirebaseUser current = authManager.getCurrentFirebaseUser();
        if (current != null) {
            setLoading(true);
            authManager.fetchOrCreateUserProfile(current, null, new Callback<User>() {
                @Override
                public void onSuccess(User user) {
                    setLoading(false);
                    navigateAfterAuth(user);
                }

                @Override
                public void onError(String code, String message) {
                    setLoading(false);
                    showError(message);
                }
            });
        }
    }

    private void attemptLogin() {
        clearErrors();

        String email = binding.s2LoginEtEmail.getText() != null
                ? binding.s2LoginEtEmail.getText().toString().trim() : "";
        String password = binding.s2LoginEtPassword.getText() != null
                ? binding.s2LoginEtPassword.getText().toString() : "";

        if (email.isEmpty()) {
            binding.s2LoginTilEmail.setError(getString(R.string.s2_err_email_required));
            return;
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.s2LoginTilEmail.setError(getString(R.string.s2_err_email_invalid));
            return;
        }
        if (password.isEmpty()) {
            binding.s2LoginTilPassword.setError(getString(R.string.s2_err_password_required));
            return;
        }

        setLoading(true);
        authManager.signIn(email, password, new Callback<User>() {
            @Override
            public void onSuccess(User user) {
                setLoading(false);
                navigateAfterAuth(user);
            }

            @Override
            public void onError(String code, String message) {
                setLoading(false);
                showError(message);
            }
        });
    }

    private void showForgotPasswordDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        input.setHint(getString(R.string.s2_hint_email));
        if (binding.s2LoginEtEmail.getText() != null) {
            input.setText(binding.s2LoginEtEmail.getText().toString().trim());
        }

        FrameLayout container = new FrameLayout(this);
        int margin = (int) (20 * getResources().getDisplayMetrics().density);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
        );
        params.leftMargin = margin;
        params.rightMargin = margin;
        input.setLayoutParams(params);
        container.addView(input);

        new AlertDialog.Builder(this)
                .setTitle(R.string.s2_reset_dialog_title)
                .setMessage(R.string.s2_reset_dialog_message)
                .setView(container)
                .setPositiveButton(R.string.s2_btn_send, (dialog, which) -> {
                    String resetEmail = input.getText().toString().trim();
                    if (resetEmail.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(resetEmail).matches()) {
                        Toast.makeText(this, R.string.s2_err_email_invalid, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    setLoading(true);
                    authManager.sendPasswordReset(resetEmail, new Callback<Void>() {
                        @Override
                        public void onSuccess(Void result) {
                            setLoading(false);
                            Toast.makeText(LoginActivity.this, R.string.s2_reset_email_sent, Toast.LENGTH_LONG).show();
                        }

                        @Override
                        public void onError(String code, String message) {
                            setLoading(false);
                            showError(message);
                        }
                    });
                })
                .setNegativeButton(R.string.s2_btn_cancel, null)
                .show();
    }

    private void navigateAfterAuth(User user) {
        Toast.makeText(this,
                "Bienvenue " + user.fullName + " (" + user.role + ")",
                Toast.LENGTH_SHORT).show();
        Intent intent = new Intent(LoginActivity.this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void setLoading(boolean loading) {
        binding.s2LoginProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.s2LoginBtnSubmit.setEnabled(!loading);
        binding.s2LoginBtnGoRegister.setEnabled(!loading);
    }

    private void clearErrors() {
        binding.s2LoginTilEmail.setError(null);
        binding.s2LoginTilPassword.setError(null);
        binding.s2LoginTvError.setVisibility(View.GONE);
    }

    private void showError(String message) {
        binding.s2LoginTvError.setText(message);
        binding.s2LoginTvError.setVisibility(View.VISIBLE);
    }
}