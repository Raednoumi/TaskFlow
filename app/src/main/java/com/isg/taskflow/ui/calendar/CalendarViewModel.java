package com.isg.taskflow.ui.calendar;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.di.AppContainer;
import com.isg.taskflow.core.model.Task;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class CalendarViewModel extends ViewModel {
    private final MutableLiveData<List<Task>> visible = new MutableLiveData<>();
    private final List<Task> all = new ArrayList<>();
    private LocalDate selected = LocalDate.now();
    private String error;
    private int request;
    private boolean loaded;

    LocalDate date() { return selected; }
    String error() { return error; }
    LiveData<List<Task>> items() { return visible; }

    void select(LocalDate date) {
        selected = date;
        publish();
    }

    void refresh() {
        int token = ++request;
        error = null;
        loaded = false;
        all.clear();
        publish();
        AppContainer.tasks().getAllTasks(new Callback<List<Task>>() {
            @Override public void onSuccess(List<Task> tasks) {
                if (token != request) return;
                all.addAll(tasks);
                loaded = true;
                publish();
            }

            @Override public void onError(String code, String message) {
                if (token != request) return;
                error = message == null ? code : message;
                publish();
            }
        });
    }

    private void publish() {
        if (!loaded) {
            visible.setValue(null);
            return;
        }
        // Local midnight to the next local midnight, even on clock changes.
        ZoneId zone = ZoneId.systemDefault();
        long start = selected.atStartOfDay(zone).toInstant().toEpochMilli();
        long end = selected.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        List<Task> day = new ArrayList<>();
        for (Task task : all) {
            if (!task.deleted && task.dueAt >= start && task.dueAt < end) day.add(task);
        }
        day.sort(Comparator.comparingLong((Task task) -> task.dueAt)
                .thenComparing(task -> task.title, String.CASE_INSENSITIVE_ORDER));
        visible.setValue(day);
    }
}
