package com.isg.taskflow.ui.dashboard;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.di.AppContainer;
import com.isg.taskflow.core.model.FocusSession;
import com.isg.taskflow.core.model.Task;
import com.isg.taskflow.core.model.User;
import com.isg.taskflow.util.productivity.TaskRecommender;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class DashboardViewModel extends ViewModel {
    static final class Day {
        final ZoneId zone = ZoneId.systemDefault();
        final LocalDate date = LocalDate.now(zone);
        final long start = date.atStartOfDay(zone).toInstant().toEpochMilli();
        final long end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        final long now = System.currentTimeMillis();
        String name, error;
        int due, completed, late, total;
        long minutes;
        boolean ready;
        Task next;
        final List<Task> agenda = new ArrayList<>();

        void collect(List<Task> tasks, String owner) {
            List<Task> owned = new ArrayList<>();
            for (Task task : tasks) {
                if (task.deleted || !owner.equals(task.userId)) continue;
                owned.add(task);
                total++;
                boolean done = "COMPLETED".equals(task.status);
                if (!done && task.dueAt < now) late++;
                if (task.dueAt < start || task.dueAt >= end) continue;
                due++;
                if (done) completed++;
                else agenda.add(task);
            }
            agenda.sort(Comparator.comparingLong(t -> t.dueAt));
            next = TaskRecommender.recommend(owned, now, end);
        }
    }

    private final MutableLiveData<Day> data = new MutableLiveData<>();
    private int version;
    LiveData<Day> data() { return data; }

    private abstract class Reply<T> implements Callback<T> {
        final int token;
        Reply(int token) { this.token = token; }
        @Override public final void onSuccess(T value) {
            if (token == version) receive(value);
        }
        abstract void receive(T value);
        @Override public void onError(String code, String message) {
            if (token != version) return;
            Day empty = new Day();
            empty.error = message == null ? code : message;
            data.setValue(empty);
        }
    }

    void refresh() {
        final int request = ++version;
        final Day day = new Day();
        data.setValue(day);
        AppContainer.users().getCurrentUser(new Reply<User>(request) {
            @Override void receive(User user) {
                if (user == null || user.id == null || user.id.isEmpty()) {
                    onError("AUTH_REQUIRED", null);
                    return;
                }
                day.name = user.fullName;
                loadTasks(day, user.id, request);
            }
        });
    }

    private void loadTasks(Day day, String owner, int request) {
        AppContainer.tasks().getAllTasks(new Reply<List<Task>>(request) {
            @Override void receive(List<Task> tasks) {
                day.collect(tasks, owner);
                loadFocus(day, owner, request);
            }
        });
    }

    private void loadFocus(Day day, String owner, int request) {
        AppContainer.focus().getSessions(day.start, day.end, new Reply<List<FocusSession>>(request) {
            @Override void receive(List<FocusSession> sessions) {
                Set<String> seen = new HashSet<>();
                for (FocusSession session : sessions) {
                    if (!owner.equals(session.userId) || session.startedAt < day.start ||
                            session.startedAt >= day.end || !seen.add(session.id)) continue;
                    day.minutes += Math.max(0, session.durationMinutes);
                }
                day.ready = true;
                data.setValue(day);
            }
        });
    }

    @Override protected void onCleared() {
        version++;
        super.onCleared();
    }
}
