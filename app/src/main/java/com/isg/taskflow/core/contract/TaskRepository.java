package com.isg.taskflow.core.contract;

import com.isg.taskflow.core.model.Task;
import java.util.List;

public interface TaskRepository {
    void getAllTasks(Callback<List<Task>> cb);
    void getTaskById(String taskId, Callback<Task> cb);
    void addTask(Task task, Callback<Task> cb);
    void updateTask(Task task, Callback<Task> cb);
    void deleteTask(String taskId, Callback<Void> cb);
}