package com.isg.taskflow.debug.student2;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.contract.TaskRepository;
import com.isg.taskflow.core.contract.UserRepository;
import com.isg.taskflow.core.model.Task;
import com.isg.taskflow.data.local.AppDatabase;
import com.isg.taskflow.data.local.DatabaseProvider;
import com.isg.taskflow.data.local.EntityMapper;
import com.isg.taskflow.data.local.entity.PendingSyncEntity;
import com.isg.taskflow.data.local.entity.TaskEntity;
import com.isg.taskflow.data.repository.RealTaskRepository;
import com.isg.taskflow.data.repository.RealUserRepository;
import com.isg.taskflow.databinding.S2ActivityTestSyncBinding;
import com.isg.taskflow.service.sync.SyncEngine;
import com.isg.taskflow.service.sync.SyncScheduler;
import com.isg.taskflow.service.sync.SyncWorker;
import com.isg.taskflow.ui.auth.LoginActivity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class TestSyncActivity extends AppCompatActivity {

    private S2ActivityTestSyncBinding binding;
    private AppDatabase db;
    private TaskRepository taskRepo;
    private UserRepository userRepo;
    private SyncEngine syncEngine;
    private Handler mainHandler;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = S2ActivityTestSyncBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.s2TestsyncRoot, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        db = DatabaseProvider.getDatabase(this);
        taskRepo = new RealTaskRepository(this);
        userRepo = new RealUserRepository(this);
        syncEngine = new SyncEngine(this);
        mainHandler = new Handler(Looper.getMainLooper());

        binding.s2TestsyncBtnLogin.setOnClickListener(v ->
                startActivity(new Intent(this, LoginActivity.class)));
        binding.s2TestsyncBtnRefresh.setOnClickListener(v -> refreshLocalState());
        binding.s2TestsyncBtnAddTask.setOnClickListener(v -> addTestTask());
        binding.s2TestsyncBtnUpdateTask.setOnClickListener(v -> updateFirstActiveTask());
        binding.s2TestsyncBtnDeleteTask.setOnClickListener(v -> deleteLastActiveTask());
        binding.s2TestsyncBtnSyncEngine.setOnClickListener(v -> runSyncEngine());
        binding.s2TestsyncBtnWorkManager.setOnClickListener(v -> runWorkManagerSync());
        binding.s2TestsyncBtnSignout.setOnClickListener(v -> signOut());

        observeWorkManager();
        refreshLocalState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshLocalState();
    }

    private void observeWorkManager() {
        WorkManager.getInstance(this)
                .getWorkInfosForUniqueWorkLiveData(SyncScheduler.UNIQUE_ONE_TIME_WORK)
                .observe(this, workInfos -> {
                    if (workInfos == null || workInfos.isEmpty()) {
                        binding.s2TestsyncTvWorkStatus.setText("WorkManager : aucun travail planifié.");
                        return;
                    }
                    WorkInfo info = workInfos.get(0);
                    String summary = info.getOutputData().getString(SyncWorker.KEY_SUMMARY);
                    StringBuilder sb = new StringBuilder();
                    sb.append("WorkManager : ").append(info.getState().name())
                            .append(" (essais : ").append(info.getRunAttemptCount()).append(")");
                    if (summary != null && !summary.isEmpty()) {
                        sb.append("\n").append(summary);
                    }
                    binding.s2TestsyncTvWorkStatus.setText(sb.toString());
                    if (info.getState() == WorkInfo.State.SUCCEEDED
                            || info.getState() == WorkInfo.State.FAILED) {
                        refreshLocalState();
                    }
                });
    }

    private void addTestTask() {
        String timeTag = formatTime(System.currentTimeMillis());
        Task task = new Task();
        task.id = UUID.randomUUID().toString();
        task.title = "Réviser Java EE (" + timeTag + ")";
        task.description = "Tâche créée depuis TestSyncActivity.";
        task.category = "Études";
        task.priority = "HIGH";
        task.status = "TODO";
        task.dueAt = System.currentTimeMillis() + (24L * 60L * 60L * 1000L);
        task.estimatedMinutes = 45;

        taskRepo.addTask(task, new Callback<Task>() {
            @Override
            public void onSuccess(Task saved) {
                log("[OK] Tâche ajoutée localement : " + saved.title + "\nID : " + saved.id);
                refreshLocalState();
            }

            @Override
            public void onError(String code, String message) {
                log("[ERREUR] addTask (" + code + ") : " + message);
            }
        });
    }

    private void updateFirstActiveTask() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            log("[ERREUR] AUTH_REQUIRED : connectez-vous d'abord.");
            return;
        }
        String uid = user.getUid();

        DatabaseProvider.getExecutor().execute(() -> {
            List<TaskEntity> active = db.taskDao().getActiveTasksByUser(uid);
            if (active.isEmpty()) {
                mainHandler.post(() -> toast("Aucune tâche active à modifier."));
                return;
            }
            TaskEntity first = active.get(0);
            Task model = EntityMapper.toDomain(first);
            String baseTitle = model.title.replaceAll(" \\[Modifiée.*\\]$", "");
            model.title = baseTitle + " [Modifiée " + formatTime(System.currentTimeMillis()) + "]";
            model.priority = "HIGH".equals(model.priority) ? "LOW" : "HIGH";
            model.status = "COMPLETED".equals(model.status) ? "IN_PROGRESS" : "COMPLETED";

            mainHandler.post(() -> taskRepo.updateTask(model, new Callback<Task>() {
                @Override
                public void onSuccess(Task updated) {
                    log("[OK] Tâche modifiée localement :\n" + updated.title
                            + "\nPriorité : " + updated.priority + " | Statut : " + updated.status);
                    refreshLocalState();
                }

                @Override
                public void onError(String code, String message) {
                    log("[ERREUR] updateTask (" + code + ") : " + message);
                }
            }));
        });
    }

    private void deleteLastActiveTask() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            log("[ERREUR] AUTH_REQUIRED : connectez-vous d'abord.");
            return;
        }
        String uid = user.getUid();

        DatabaseProvider.getExecutor().execute(() -> {
            List<TaskEntity> active = db.taskDao().getActiveTasksByUser(uid);
            if (active.isEmpty()) {
                mainHandler.post(() -> toast("Aucune tâche active à supprimer."));
                return;
            }
            TaskEntity last = active.get(active.size() - 1);

            mainHandler.post(() -> taskRepo.deleteTask(last.id, new Callback<Void>() {
                @Override
                public void onSuccess(Void result) {
                    log("[OK] Suppression logique (deleted=true) :\n"
                            + last.title + "\nID : " + last.id);
                    refreshLocalState();
                }

                @Override
                public void onError(String code, String message) {
                    log("[ERREUR] deleteTask (" + code + ") : " + message);
                }
            }));
        });
    }

    private void runSyncEngine() {
        log("Synchronisation SyncEngine en cours...");
        syncEngine.syncAsync(new Callback<SyncEngine.SyncResult>() {
            @Override
            public void onSuccess(SyncEngine.SyncResult result) {
                log("[OK] SyncEngine terminé\n" + result.message);
                refreshLocalState();
            }

            @Override
            public void onError(String code, String message) {
                log("[ERREUR] SyncEngine (" + code + ") : " + message);
                refreshLocalState();
            }
        });
    }

    private void runWorkManagerSync() {
        SyncScheduler.enqueueImmediateSync(this);
        log("[OK] Synchronisation demandée via WorkManager (contrainte : CONNECTED).");
    }

    private void signOut() {
        userRepo.signOut(new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                log("[OK] Déconnexion effectuée (travaux WorkManager annulés).");
                refreshLocalState();
            }

            @Override
            public void onError(String code, String message) {
                log("[ERREUR] signOut (" + code + ") : " + message);
            }
        });
    }

    private void refreshLocalState() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            binding.s2TestsyncTvLocalState.setText(
                    "Aucun utilisateur connecté.\nAppuyez sur « 1. Login » pour ouvrir LoginActivity.");
            return;
        }
        String uid = user.getUid();
        String email = user.getEmail() != null ? user.getEmail() : "";

        DatabaseProvider.getExecutor().execute(() -> {
            List<TaskEntity> activeTasks = db.taskDao().getActiveTasksByUser(uid);
            List<TaskEntity> rawTasks = db.taskDao().getAllTasksRawByUser(uid);
            List<PendingSyncEntity> pendingEntries = db.pendingSyncDao().getAllByUser(uid);
            int softDeletedCount = rawTasks.size() - activeTasks.size();

            StringBuilder sb = new StringBuilder();
            sb.append("Compte : ").append(email).append("\n");
            sb.append("UID : ").append(uid).append("\n");
            sb.append("Actives : ").append(activeTasks.size())
                    .append(" | Masquées (deleted=1) : ").append(softDeletedCount)
                    .append(" | File pending_sync : ").append(pendingEntries.size()).append("\n");

            if (!pendingEntries.isEmpty()) {
                sb.append("En attente : ");
                for (int i = 0; i < pendingEntries.size(); i++) {
                    PendingSyncEntity p = pendingEntries.get(i);
                    if (i > 0) sb.append(", ");
                    sb.append(p.entityType).append(":").append(p.operation);
                }
                sb.append("\n");
            }
            sb.append("----------------------------\n");

            if (activeTasks.isEmpty()) {
                sb.append("Aucune tâche active dans Room.");
            } else {
                for (int i = 0; i < activeTasks.size(); i++) {
                    TaskEntity t = activeTasks.get(i);
                    sb.append(i + 1).append(". ").append(t.title).append("\n")
                            .append("   [").append(t.priority).append(" | ").append(t.status)
                            .append(" | ").append(t.syncStatus).append("]\n")
                            .append("   updatedAt : ").append(t.updatedAt)
                            .append(" (").append(formatTime(t.updatedAt)).append(")\n")
                            .append("   ID : ").append(t.id).append("\n");
                }
            }

            final String text = sb.toString();
            mainHandler.post(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    binding.s2TestsyncTvLocalState.setText(text);
                }
            });
        });
    }

    private String formatTime(long millis) {
        return new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date(millis));
    }

    private void log(String message) {
        if (!isFinishing() && !isDestroyed()) {
            binding.s2TestsyncTvLog.setText("Journal :\n" + message);
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}