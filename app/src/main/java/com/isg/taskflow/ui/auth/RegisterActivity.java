package com.isg.taskflow.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.isg.taskflow.R;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.model.User;
import com.isg.taskflow.data.remote.FirebaseAuthManager;
import com.isg.taskflow.databinding.S2ActivityRegisterBinding;
import com.isg.taskflow.ui.main.MainActivity;

public class RegisterActivity extends AppCompatActivity {

    private S2ActivityRegisterBinding binding;
    private FirebaseAuthManager authManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = S2ActivityRegisterBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.s2RegisterRoot, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        authManager = new FirebaseAuthManager();

        binding.s2RegisterBtnSubmit.setOnClickListener(v -> attemptRegister());
        binding.s2RegisterBtnGoLogin.setOnClickListener(v -> finish());
    }

    private void attemptRegister() {
        clearErrors();

        String fullName = binding.s2RegisterEtName.getText() != null
                ? binding.s2RegisterEtName.getText().toString().trim() : "";
        String email = binding.s2RegisterEtEmail.getText() != null
                ? binding.s2RegisterEtEmail.getText().toString().trim() : "";
        String password = binding.s2RegisterEtPassword.getText() != null
                ? binding.s2RegisterEtPassword.getText().toString() : "";
        String confirmPassword = binding.s2RegisterEtConfirm.getText() != null
                ? binding.s2RegisterEtConfirm.getText().toString() : "";

        if (fullName.isEmpty()) {
            binding.s2RegisterTilName.setError(getString(R.string.s2_err_name_required));
            return;
        }
        if (email.isEmpty()) {
            binding.s2RegisterTilEmail.setError(getString(R.string.s2_err_email_required));
            return;
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.s2RegisterTilEmail.setError(getString(R.string.s2_err_email_invalid));
            return;
        }
        if (password.isEmpty()) {
            binding.s2RegisterTilPassword.setError(getString(R.string.s2_err_password_required));
            return;
        }
        if (password.length() < 6) {
            binding.s2RegisterTilPassword.setError(getString(R.string.s2_err_password_short));
            return;
        }
        if (!password.equals(confirmPassword)) {
            binding.s2RegisterTilConfirm.setError(getString(R.string.s2_err_password_mismatch));
            return;
        }

        setLoading(true);
        authManager.register(fullName, email, password, new Callback<User>() {
            @Override
            public void onSuccess(User user) {
                setLoading(false);
                Toast.makeText(RegisterActivity.this,
                        "Compte créé avec succès : " + user.fullName,
                        Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(RegisterActivity.this, MainActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            }

            @Override
            public void onError(String code, String message) {
                setLoading(false);
                showError(message);
            }
        });
    }

    private void setLoading(boolean loading) {
        binding.s2RegisterProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.s2RegisterBtnSubmit.setEnabled(!loading);
        binding.s2RegisterBtnGoLogin.setEnabled(!loading);
    }

    private void clearErrors() {
        binding.s2RegisterTilName.setError(null);
        binding.s2RegisterTilEmail.setError(null);
        binding.s2RegisterTilPassword.setError(null);
        binding.s2RegisterTilConfirm.setError(null);
        binding.s2RegisterTvError.setVisibility(View.GONE);
    }

    private void showError(String message) {
        binding.s2RegisterTvError.setText(message);
        binding.s2RegisterTvError.setVisibility(View.VISIBLE);
    }
}