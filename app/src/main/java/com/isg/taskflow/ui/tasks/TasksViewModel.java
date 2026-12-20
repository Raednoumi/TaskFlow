package com.isg.taskflow.ui.tasks;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.contract.TaskRepository;
import com.isg.taskflow.core.di.AppContainer;
import com.isg.taskflow.core.model.Task;
import com.isg.taskflow.core.model.User;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class TasksViewModel extends ViewModel {
    private final TaskRepository repo = AppContainer.tasks();
    private final MutableLiveData<List<Task>> items = new MutableLiveData<>();
    private int request;

    LiveData<List<Task>> tasks() { return items; }

    void refresh(Callback<Void> result) {
        int current = ++request;
        repo.getAllTasks(new Callback<List<Task>>() {
            public void onSuccess(List<Task> list) {
                if (current == request) {
                    items.setValue(list);
                    result.onSuccess(null);
                }
            }
            public void onError(String code, String message) {
                if (current == request) {
                    items.setValue(Collections.emptyList());
                    result.onError(code, message);
                }
            }
        });
    }

    void save(Task task, boolean creating, Callback<Task> result) {
        if (!creating) {
            repo.updateTask(task, result);
            return;
        }
        AppContainer.users().getCurrentUser(new Callback<User>() {
            public void onSuccess(User user) {
                task.id = UUID.randomUUID().toString();
                task.userId = user.id;
                repo.addTask(task, result);
            }
            public void onError(String code, String message) { result.onError(code, message); }
        });
    }

    void delete(String id, Callback<Void> result) { repo.deleteTask(id, result); }

    void reminder(Task task, Callback<Void> result) {
        if (!"COMPLETED".equals(task.status) && task.reminderAt != null
                && task.reminderAt > System.currentTimeMillis()) {
            AppContainer.reminders().schedule(task, result);
        } else {
            AppContainer.reminders().cancel(task.id, result);
        }
    }
}
