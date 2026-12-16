package com.isg.taskflow.ui.admin;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.isg.taskflow.core.model.User;
import com.isg.taskflow.databinding.S2ItemAdminUserBinding;

import java.util.ArrayList;
import java.util.List;

public class AdminUserAdapter extends RecyclerView.Adapter<AdminUserAdapter.UserViewHolder> {

    public interface OnRoleToggleListener {
        void onToggleRole(User user);
    }

    private final List<User> users = new ArrayList<>();
    private final String currentAdminId;
    private final OnRoleToggleListener listener;

    public AdminUserAdapter(String currentAdminId, OnRoleToggleListener listener) {
        this.currentAdminId = currentAdminId;
        this.listener = listener;
    }

    public void submitList(List<User> newUsers) {
        users.clear();
        if (newUsers != null) {
            users.addAll(newUsers);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public UserViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        S2ItemAdminUserBinding binding = S2ItemAdminUserBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new UserViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull UserViewHolder holder, int position) {
        User user = users.get(position);
        holder.binding.s2ItemUserName.setText(user.fullName);
        holder.binding.s2ItemUserEmail.setText(user.email);
        holder.binding.s2ItemUserRole.setText("Rôle : " + user.role);

        boolean isSelf = currentAdminId != null && currentAdminId.equals(user.id);
        holder.binding.s2ItemUserBtnRole.setEnabled(!isSelf);
        holder.binding.s2ItemUserBtnRole.setText(isSelf ? "Compte actif" : "Changer rôle");
        holder.binding.s2ItemUserBtnRole.setOnClickListener(v -> {
            if (!isSelf && listener != null) {
                listener.onToggleRole(user);
            }
        });
    }

    @Override
    public int getItemCount() {
        return users.size();
    }

    static class UserViewHolder extends RecyclerView.ViewHolder {
        final S2ItemAdminUserBinding binding;

        UserViewHolder(S2ItemAdminUserBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}