package com.isg.taskflow.util.productivity;

import com.isg.taskflow.core.model.Task;
import java.util.List;

/** A local, deterministic recommendation. Dates are epoch milliseconds. */
public final class TaskRecommender {
    private TaskRecommender() {}

    public static int urgency(Task task, long now, long tomorrow) {
        if (task.dueAt < now) return 6;
        if (task.dueAt <= now + 2 * 60 * 60_000L) return 4;
        if (task.dueAt < tomorrow) return 2;
        return 0;
    }

    private static int score(Task t, long now, long tomorrow) {
        int priority = "HIGH".equals(t.priority) ? 3 : "LOW".equals(t.priority) ? 0 : 1;
        return priority + urgency(t, now, tomorrow);
    }

    public static Task recommend(List<Task> tasks, long now, long tomorrow) {
        Task best = null;
        int bestScore = -1;
        for (Task task : tasks) {
            if (task.deleted || "COMPLETED".equals(task.status)) continue;
            int points = score(task, now, tomorrow);
            if (best == null || points > bestScore ||
                    (points == bestScore && task.dueAt < best.dueAt)) {
                best = task;
                bestScore = points;
            }
        }
        return best;
    }
}
