package com.isg.taskflow.core.contract;

public interface Callback<T> {
    void onSuccess(T result);
    void onError(String code, String message);
}
