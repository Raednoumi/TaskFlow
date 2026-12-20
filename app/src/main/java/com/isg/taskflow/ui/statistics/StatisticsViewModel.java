package com.isg.taskflow.ui.statistics;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.di.AppContainer;
import com.isg.taskflow.core.model.FocusSession;
import com.isg.taskflow.core.model.Task;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class StatisticsViewModel extends ViewModel {
    static final class Summary {
        int total, completed, inProgress, late, sessions;
        long minutes;

        int percentage() {
            return total == 0 ? 0 : (int) Math.round(100.0 * completed / total);
        }

        void countTask(Task task, long now) {
            total++;
            if ("COMPLETED".equals(task.status)) {
                completed++;
                return;
            }
            if ("IN_PROGRESS".equals(task.status)) inProgress++;
            if (task.dueAt < now) late++;
        }

        void countSession(int duration) {
            sessions++;
            minutes += duration;
        }
    }

    static final class Snapshot {
        final ZoneId zone = ZoneId.systemDefault();
        final LocalDate today = LocalDate.now(zone);
        final LocalDate firstDay = today.minusDays(6);
        final long from = firstDay.atStartOfDay(zone).toInstant().toEpochMilli();
        final long midnight = today.atStartOfDay(zone).toInstant().toEpochMilli();
        final long until = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        final Summary daily = new Summary();
        final Summary weekly = new Summary();
        final long[] history = new long[7];
        String error;
        boolean ready;

        void readTasks(List<Task> tasks) {
            long now = System.currentTimeMillis();
            for (Task t : tasks) {
                if (t.deleted || t.dueAt < from || t.dueAt >= until) continue;
                weekly.countTask(t, now);
                if (t.dueAt >= midnight) daily.countTask(t, now);
            }
        }

        void readSessions(List<FocusSession> sessions) {
            // Use saved minutes only. Task.focusedMinutes already contains these sessions.
            Set<String> seen = new HashSet<>();
            for (FocusSession s : sessions) {
                if (s.startedAt < from || s.startedAt >= until || s.durationMinutes < 0) continue;
                if (s.id != null && !seen.add(s.id)) continue;
                LocalDate day = Instant.ofEpochMilli(s.startedAt).atZone(zone).toLocalDate();
                int index = (int) ChronoUnit.DAYS.between(firstDay, day);
                if (index < 0 || index >= history.length) continue;
                history[index] += s.durationMinutes;
                weekly.countSession(s.durationMinutes);
                if (day.equals(today)) daily.countSession(s.durationMinutes);
            }
        }
    }

    private final MutableLiveData<Snapshot> data = new MutableLiveData<>();
    private int generation;
    boolean week;

    LiveData<Snapshot> data() { return data; }

    void refresh() {
        final int request = ++generation;
        Snapshot snapshot = new Snapshot();
        data.setValue(snapshot);
        AppContainer.tasks().getAllTasks(new Callback<List<Task>>() {
            @Override public void onSuccess(List<Task> tasks) {
                if (request != generation) return;
                snapshot.readTasks(tasks);
                AppContainer.focus().getSessions(snapshot.from, snapshot.until,
                        new Callback<List<FocusSession>>() {
                    @Override public void onSuccess(List<FocusSession> sessions) {
                        if (request != generation) return;
                        snapshot.readSessions(sessions);
                        snapshot.ready = true;
                        data.setValue(snapshot);
                    }
                    @Override public void onError(String code, String message) {
                        fail(request, snapshot, code, message);
                    }
                });
            }
            @Override public void onError(String code, String message) {
                fail(request, snapshot, code, message);
            }
        });
    }

    private void fail(int request, Snapshot snapshot, String code, String message) {
        if (request != generation) return;
        snapshot.error = message == null || message.trim().isEmpty() ? code : message;
        data.setValue(snapshot);
    }

    @Override protected void onCleared() {
        generation++;
        super.onCleared();
    }
}
