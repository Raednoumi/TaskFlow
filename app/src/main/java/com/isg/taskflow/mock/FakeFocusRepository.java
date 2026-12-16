package com.isg.taskflow.mock;

import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.contract.FocusRepository;
import com.isg.taskflow.core.model.FocusSession;
import com.isg.taskflow.core.model.Task;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class FakeFocusRepository implements FocusRepository {
    private final FakeTaskRepository tasks;
    private final Map<String, FocusSession> sessions = new LinkedHashMap<>();

    public FakeFocusRepository(FakeTaskRepository tasks) {
        this.tasks = tasks;
    }

    @Override
    public void saveSession(FocusSession session, Callback<FocusSession> cb) {
        FocusSession next = session == null ? null : copySession(session);
        tasks.users.run(cb, () -> {
            if (next == null || next.id == null || next.id.trim().isEmpty()
                    || next.taskId == null || next.taskId.trim().isEmpty()
                    || next.startedAt < 0 || next.endedAt < next.startedAt
                    || next.durationMinutes < 0
                    || next.durationMinutes * 60000L > next.endedAt - next.startedAt) {
                cb.onError("INVALID_INPUT", "Vérifiez la tâche, les dates et la durée.");
                return;
            }
            String owner = tasks.users.userId();
            if (next.userId != null && !owner.equals(next.userId)) {
                cb.onError("FORBIDDEN", "Cette session appartient à un autre compte.");
                return;
            }
            next.userId = owner;
            Task task = tasks.findTaskById(next.taskId);
            if (task == null) {
                cb.onError("NOT_FOUND", "Tâche introuvable.");
                return;
            }
            FocusSession previous = sessions.get(next.id);
            if (previous != null) {
                if (previous.taskId.equals(next.taskId) && previous.userId.equals(owner)
                        && previous.startedAt == next.startedAt && previous.endedAt == next.endedAt
                        && previous.durationMinutes == next.durationMinutes) {
                    cb.onSuccess(copySession(previous));
                } else {
                    cb.onError("CONFLICT", "Cet identifiant de session est déjà utilisé.");
                }
                return;
            }
            if (next.durationMinutes > Integer.MAX_VALUE - task.focusedMinutes) {
                cb.onError("INVALID_INPUT", "La durée totale est trop grande.");
                return;
            }
            // The timer supplies whole active minutes, excluding pauses.
            // No asynchronous call between these in-memory writes.
            sessions.put(next.id, next);
            task.focusedMinutes += next.durationMinutes;
            task.updatedAt = System.currentTimeMillis();
            cb.onSuccess(copySession(next));
        });
    }

    @Override
    public void getSessions(long fromInclusive, long toExclusive, Callback<List<FocusSession>> cb) {
        tasks.users.run(cb, () -> {
            if (toExclusive < fromInclusive) {
                cb.onError("INVALID_INPUT", "La période est inversée.");
                return;
            }
            List<FocusSession> result = new ArrayList<>();
            for (FocusSession session : sessions.values()) {
                if (tasks.users.userId().equals(session.userId)
                        && session.startedAt >= fromInclusive && session.startedAt < toExclusive
                        && tasks.findTaskById(session.taskId) != null) {
                    result.add(copySession(session));
                }
            }
            cb.onSuccess(result);
        });
    }

    private FocusSession copySession(FocusSession source) {
        FocusSession copy = new FocusSession();
        copy.id = source.id;
        copy.taskId = source.taskId;
        copy.userId = source.userId;
        copy.startedAt = source.startedAt;
        copy.endedAt = source.endedAt;
        copy.durationMinutes = source.durationMinutes;
        return copy;
    }
}
