package com.isg.taskflow.debug.student2;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.isg.taskflow.data.local.AppDatabase;
import com.isg.taskflow.data.local.DatabaseProvider;
import com.isg.taskflow.data.local.entity.FocusSessionEntity;
import com.isg.taskflow.data.local.entity.TaskEntity;
import com.isg.taskflow.data.local.entity.UserEntity;
import com.isg.taskflow.databinding.S2ActivityTestDatabaseBinding;

import java.util.List;
import java.util.UUID;

public class TestDatabaseActivity extends AppCompatActivity {

    private S2ActivityTestDatabaseBinding binding;
    private AppDatabase db;
    private Handler mainHandler;

    private String activeUserId = "demo-user-1";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = S2ActivityTestDatabaseBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.s2TestdbRoot, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        db = DatabaseProvider.getDatabase(this);
        mainHandler = new Handler(Looper.getMainLooper());

        binding.s2TestdbBtnUser1.setOnClickListener(v -> switchUser("demo-user-1"));
        binding.s2TestdbBtnUser2.setOnClickListener(v -> switchUser("demo-user-2"));
        binding.s2TestdbBtnAddTask.setOnClickListener(v -> addSampleTask());
        binding.s2TestdbBtnAddFocus.setOnClickListener(v -> addFocusSessionToFirstTask());
        binding.s2TestdbBtnSoftDelete.setOnClickListener(v -> softDeleteFirstTask());
        binding.s2TestdbBtnRefresh.setOnClickListener(v -> refreshOutput());
        binding.s2TestdbBtnClearUser.setOnClickListener(v -> clearCurrentUserTasks());

        ensureDemoUsersAndRefresh();
    }

    private void switchUser(String userId) {
        activeUserId = userId;
        binding.s2TestdbTvActiveUser.setText("Compte actif : " + activeUserId);
        refreshOutput();
    }

    private void ensureDemoUsersAndRefresh() {
        DatabaseProvider.getExecutor().execute(() -> {
            long now = System.currentTimeMillis();
            if (db.userDao().getUserById("demo-user-1") == null) {
                UserEntity u1 = new UserEntity();
                u1.id = "demo-user-1";
                u1.fullName = "Étudiant Test 1";
                u1.email = "demo1@taskflow.tn";
                u1.role = "USER";
                u1.notificationsEnabled = true;
                u1.updatedAt = now;
                u1.syncStatus = "SYNCED";
                db.userDao().upsertUser(u1);
            }
            if (db.userDao().getUserById("demo-user-2") == null) {
                UserEntity u2 = new UserEntity();
                u2.id = "demo-user-2";
                u2.fullName = "Étudiant Test 2";
                u2.email = "demo2@taskflow.tn";
                u2.role = "USER";
                u2.notificationsEnabled = true;
                u2.updatedAt = now;
                u2.syncStatus = "SYNCED";
                db.userDao().upsertUser(u2);
            }
            loadAndDisplayData();
        });
    }

    private void addSampleTask() {
        final String currentUid = activeUserId;
        DatabaseProvider.getExecutor().execute(() -> {
            long now = System.currentTimeMillis();
            String taskId = UUID.randomUUID().toString();

            TaskEntity task = new TaskEntity();
            task.id = taskId;
            task.userId = currentUid;
            task.title = "Réviser Java EE";
            task.description = "Tâche de test enregistrée dans SQLite (Room).";
            task.category = "Général";
            task.priority = "HIGH";
            task.status = "TODO";
            task.createdAt = now;
            task.updatedAt = now;
            task.dueAt = now + (24L * 60L * 60L * 1000L);
            task.estimatedMinutes = 60;
            task.focusedMinutes = 0;
            task.deleted = false;
            task.syncStatus = "PENDING";

            db.runInTransaction(() -> {
                db.taskDao().insertTask(task);
                DatabaseProvider.enqueuePendingSync(db, "TASK", taskId, currentUid, "UPSERT");
            });

            postToast("Tâche « Réviser Java EE » ajoutée dans Room !");
            loadAndDisplayData();
        });
    }

    private void addFocusSessionToFirstTask() {
        final String currentUid = activeUserId;
        DatabaseProvider.getExecutor().execute(() -> {
            List<TaskEntity> tasks = db.taskDao().getActiveTasksByUser(currentUid);
            if (tasks.isEmpty()) {
                postToast("Aucune tâche active pour ce compte.");
                return;
            }

            TaskEntity target = tasks.get(0);
            long now = System.currentTimeMillis();
            String sessionId = UUID.randomUUID().toString();

            FocusSessionEntity session = new FocusSessionEntity();
            session.id = sessionId;
            session.taskId = target.id;
            session.userId = currentUid;
            session.startedAt = now - (25L * 60L * 1000L);
            session.endedAt = now;
            session.durationMinutes = 25;
            session.syncStatus = "PENDING";

            db.runInTransaction(() -> {
                long inserted = db.focusSessionDao().insertSessionIgnore(session);
                if (inserted != -1L) {
                    db.taskDao().incrementFocusedMinutes(target.id, currentUid, 25, now, "PENDING");
                    DatabaseProvider.enqueuePendingSync(db, "SESSION", sessionId, currentUid, "UPSERT");
                    DatabaseProvider.enqueuePendingSync(db, "TASK", target.id, currentUid, "UPSERT");
                }
            });

            postToast("+25 min Focus ajoutées (transaction Room).");
            loadAndDisplayData();
        });
    }

    private void softDeleteFirstTask() {
        final String currentUid = activeUserId;
        DatabaseProvider.getExecutor().execute(() -> {
            List<TaskEntity> tasks = db.taskDao().getActiveTasksByUser(currentUid);
            if (tasks.isEmpty()) {
                postToast("Aucune tâche active à supprimer.");
                return;
            }

            TaskEntity target = tasks.get(0);
            long now = System.currentTimeMillis();

            db.runInTransaction(() -> {
                db.taskDao().softDeleteTask(target.id, currentUid, now, "PENDING");
                DatabaseProvider.enqueuePendingSync(db, "TASK", target.id, currentUid, "DELETE");
            });

            postToast("Suppression logique effectuée (deleted = true).");
            loadAndDisplayData();
        });
    }

    private void clearCurrentUserTasks() {
        final String currentUid = activeUserId;
        DatabaseProvider.getExecutor().execute(() -> {
            db.runInTransaction(() -> {
                List<TaskEntity> rawTasks = db.taskDao().getAllTasksRawByUser(currentUid);
                for (TaskEntity t : rawTasks) {
                    db.pendingSyncDao().deleteByEntity("TASK", t.id);
                    db.taskDao().hardDeleteTask(t.id, currentUid);
                }
            });
            postToast("Données de test purgées pour " + currentUid + ".");
            loadAndDisplayData();
        });
    }

    private void refreshOutput() {
        DatabaseProvider.getExecutor().execute(this::loadAndDisplayData);
    }

    private void loadAndDisplayData() {
        final String currentUid = activeUserId;
        List<TaskEntity> activeTasks = db.taskDao().getActiveTasksByUser(currentUid);
        List<TaskEntity> rawTasks = db.taskDao().getAllTasksRawByUser(currentUid);
        int softDeletedCount = rawTasks.size() - activeTasks.size();
        int pendingCount = db.pendingSyncDao().countByUser(currentUid);

        StringBuilder sb = new StringBuilder();
        sb.append("Compte : ").append(currentUid).append("\n");
        sb.append("Tâches actives (deleted=0) : ").append(activeTasks.size()).append("\n");
        sb.append("Tâches masquées (deleted=1) : ").append(softDeletedCount).append("\n");
        sb.append("Opérations en attente (pending_sync) : ").append(pendingCount).append("\n");
        sb.append("----------------------------\n");

        if (activeTasks.isEmpty()) {
            sb.append("Aucune tâche visible pour ce compte.");
        } else {
            for (int i = 0; i < activeTasks.size(); i++) {
                TaskEntity t = activeTasks.get(i);
                int totalFocusFromSessions = db.focusSessionDao().getTotalFocusedMinutesForTask(t.id, currentUid);
                sb.append(i + 1).append(". ").append(t.title)
                        .append(" [").append(t.priority).append(" | ").append(t.status).append("]\n")
                        .append("   Focus tâche : ").append(t.focusedMinutes).append(" min")
                        .append(" (Sessions : ").append(totalFocusFromSessions).append(" min)\n")
                        .append("   Sync : ").append(t.syncStatus).append("\n");
            }
        }

        final String text = sb.toString();
        mainHandler.post(() -> {
            if (!isFinishing() && !isDestroyed()) {
                binding.s2TestdbTvOutput.setText(text);
            }
        });
    }

    private void postToast(String msg) {
        mainHandler.post(() -> {
            if (!isFinishing() && !isDestroyed()) {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            }
        });
    }
}