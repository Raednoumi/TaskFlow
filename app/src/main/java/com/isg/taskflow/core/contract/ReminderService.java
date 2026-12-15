package com.isg.taskflow.core.contract;

import com.isg.taskflow.core.model.Task;

public interface ReminderService {
    void schedule(Task task, Callback<Void> cb);
    void cancel(String taskId, Callback<Void> cb);
    void notifyFocusEnd(String taskId, Callback<Void> cb);
}