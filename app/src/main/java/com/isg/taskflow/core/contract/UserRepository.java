package com.isg.taskflow.core.contract;

import com.isg.taskflow.core.model.User;

public interface UserRepository {
    void getCurrentUser(Callback<User> cb);
    void updateProfile(String fullName, String profilePhotoUri, boolean notificationsEnabled, Callback<User> cb);
    void signOut(Callback<Void> cb);
}