package com.isg.taskflow.ui.admin;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.isg.taskflow.databinding.S2ItemAdminCategoryBinding;

import java.util.ArrayList;
import java.util.List;

public class AdminCategoryAdapter extends RecyclerView.Adapter<AdminCategoryAdapter.CategoryViewHolder> {

    public interface OnCategoryDeleteListener {
        void onDeleteCategory(String categoryId, String categoryName);
    }

    private final List<String> rawCategories = new ArrayList<>();
    private final OnCategoryDeleteListener listener;

    public AdminCategoryAdapter(OnCategoryDeleteListener listener) {
        this.listener = listener;
    }

    public void submitList(List<String> newCategories) {
        rawCategories.clear();
        if (newCategories != null) {
            rawCategories.addAll(newCategories);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public CategoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        S2ItemAdminCategoryBinding binding = S2ItemAdminCategoryBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new CategoryViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull CategoryViewHolder holder, int position) {
        String raw = rawCategories.get(position);
        String[] parts = raw.split("::", 2);
        String id = parts.length > 0 ? parts[0] : "";
        String name = parts.length > 1 ? parts[1] : raw;

        holder.binding.s2ItemCategoryName.setText(name);
        holder.binding.s2ItemCategoryBtnDelete.setOnClickListener(v -> {
            if (listener != null) {
                listener.onDeleteCategory(id, name);
            }
        });
    }

    @Override
    public int getItemCount() {
        return rawCategories.size();
    }

    static class CategoryViewHolder extends RecyclerView.ViewHolder {
        final S2ItemAdminCategoryBinding binding;

        CategoryViewHolder(S2ItemAdminCategoryBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}