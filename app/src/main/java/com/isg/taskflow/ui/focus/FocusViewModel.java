package com.isg.taskflow.ui.focus;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.di.AppContainer;
import com.isg.taskflow.core.model.FocusSession;
import com.isg.taskflow.core.model.Task;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Owned by MainActivity so replacing a tab does not discard the clock. */
public class FocusViewModel extends ViewModel {
    enum Phase { READY, RUNNING, PAUSED, SAVING, FAILED, SAVED, REST }
    private static final int[] MINUTES = {1, 15, 25, 45};
    private static final long REST_MS = 5 * 60_000L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::pulse;
    final MutableLiveData<Long> remaining = new MutableLiveData<>(25 * 60_000L);
    final MutableLiveData<Phase> phase = new MutableLiveData<>(Phase.READY);
    final List<Task> choices = new ArrayList<>();
    Task selected;
    int durationIndex = 2;
    boolean loading;
    String error, alertError;
    private FocusSession session;
    private long deadline, left = 25 * 60_000L;
    private int generation;
    private boolean cleared;

    Phase state() { return phase.getValue(); }
    int savedMinutes() { return session == null ? 0 : session.durationMinutes; }
    long total() { return state() == Phase.REST ? REST_MS : MINUTES[durationIndex] * 60_000L; }
    private void show(Phase next) {
        phase.setValue(next);
        remaining.setValue(left);
    }

    void refresh() {
        if (state() != Phase.READY) return;
        int token = ++generation;
        String id = selected == null ? null : selected.id;
        loading = true;
        error = null;
        selected = null;
        choices.clear();
        show(Phase.READY);
        AppContainer.tasks().getAllTasks(new Callback<List<Task>>() {
            @Override public void onSuccess(List<Task> tasks) {
                if (cleared || token != generation) return;
                for (Task task : tasks) {
                    if (task.deleted || "COMPLETED".equals(task.status)) continue;
                    choices.add(task);
                    if (id != null && id.equals(task.id)) selected = task;
                }
                choices.sort(Comparator.comparingLong(t -> t.dueAt));
                if (selected == null && !choices.isEmpty()) selected = choices.get(0);
                loading = false;
                show(Phase.READY);
            }
            @Override public void onError(String code, String text) {
                if (cleared || token != generation) return;
                loading = false;
                error = text;
                show(Phase.READY);
            }
        });
    }

    void choose(Task task) {
        if (state() != Phase.READY || !choices.contains(task)) return;
        selected = task;
        show(Phase.READY);
    }

    void duration(int index) {
        if (state() != Phase.READY || index < 0 || index >= MINUTES.length) return;
        durationIndex = index;
        left = total();
        show(Phase.READY);
    }

    void start() {
        if (state() == Phase.READY) {
            if (loading || selected == null) return;
            session = new FocusSession();
            session.id = UUID.randomUUID().toString();
            session.taskId = selected.id;
            session.userId = selected.userId;
            session.startedAt = System.currentTimeMillis();
            left = total();
        } else if (state() != Phase.PAUSED) return;
        deadline = SystemClock.elapsedRealtime() + left;
        show(Phase.RUNNING);
        pulse();
    }

    // The deadline is monotonic. A slow UI cannot add extra time to a session.
    void pulse() {
        handler.removeCallbacks(tick);
        if (state() != Phase.RUNNING && state() != Phase.REST) return;
        left = Math.max(0L, deadline - SystemClock.elapsedRealtime());
        remaining.setValue(left);
        if (left == 0) {
            if (state() == Phase.REST) reset();
            else finish();
        } else {
            handler.postDelayed(tick, Math.min(1000L, left));
        }
    }

    void pause() {
        if (state() != Phase.RUNNING) return;
        handler.removeCallbacks(tick);
        left = Math.max(0L, deadline - SystemClock.elapsedRealtime());
        if (left == 0) finish();
        else show(Phase.PAUSED);
    }

    void finish() {
        if (state() != Phase.RUNNING && state() != Phase.PAUSED) return;
        handler.removeCallbacks(tick);
        if (state() == Phase.RUNNING) left = Math.max(0L, deadline - SystemClock.elapsedRealtime());
        long active = total() - left;
        session.durationMinutes = (int) (active / 60_000L);
        long delay = Math.max(0L, SystemClock.elapsedRealtime() - deadline);
        session.endedAt = Math.max(session.startedAt + active,
                System.currentTimeMillis() - (state() == Phase.RUNNING ? delay : 0));
        persist();
    }

    void retry() {
        // Keep exactly the same ID, timestamps and minutes on a retry.
        if (state() == Phase.FAILED) persist();
    }

    private void persist() {
        final FocusSession pending = session;
        error = null;
        show(Phase.SAVING);
        AppContainer.focus().saveSession(pending, new Callback<FocusSession>() {
            @Override public void onSuccess(FocusSession saved) {
                if (cleared || session != pending || state() != Phase.SAVING) return;
                show(Phase.SAVED);
                AppContainer.reminders().notifyFocusEnd(pending.taskId, new Callback<Void>() {
                    @Override public void onSuccess(Void ignored) {}
                    @Override public void onError(String code, String text) {
                        if (cleared || pending != session) return;
                        alertError = text;
                        phase.setValue(state());
                    }
                });
            }
            @Override public void onError(String code, String text) {
                if (cleared || session != pending || state() != Phase.SAVING) return;
                error = text;
                show(Phase.FAILED);
            }
        });
    }

    void rest() {
        if (state() != Phase.SAVED) return;
        left = REST_MS;
        deadline = SystemClock.elapsedRealtime() + left;
        show(Phase.REST);
        pulse();
    }

    void reset() {
        if (state() == Phase.SAVING) return;
        handler.removeCallbacks(tick);
        session = null;
        alertError = null;
        error = null;
        left = MINUTES[durationIndex] * 60_000L;
        show(Phase.READY);
        refresh();
    }

    @Override protected void onCleared() {
        cleared = true;
        handler.removeCallbacks(tick);
        super.onCleared();
    }
}
