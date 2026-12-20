package com.isg.taskflow.debug.student2;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.contract.FocusRepository;
import com.isg.taskflow.core.contract.TaskRepository;
import com.isg.taskflow.core.contract.UserRepository;
import com.isg.taskflow.core.model.FocusSession;
import com.isg.taskflow.core.model.Task;
import com.isg.taskflow.core.model.User;
import com.isg.taskflow.data.repository.RealFocusRepository;
import com.isg.taskflow.data.repository.RealTaskRepository;
import com.isg.taskflow.data.repository.RealUserRepository;
import com.isg.taskflow.databinding.S2ActivityTestRepositoriesBinding;
import com.isg.taskflow.ui.auth.LoginActivity;

import java.util.List;
import java.util.UUID;

public class TestRepositoriesActivity extends AppCompatActivity {

    private S2ActivityTestRepositoriesBinding binding;
    private TaskRepository taskRepo;
    private FocusRepository focusRepo;
    private UserRepository userRepo;

    private User lastUser;
    private Task lastTask;
    private String lastTaskId;
    private String lastSessionId;
    private long lastSessionStart;
    private long lastSessionEnd;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = S2ActivityTestRepositoriesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.s2TestrepoRoot, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        taskRepo = new RealTaskRepository(this);
        focusRepo = new RealFocusRepository(this);
        userRepo = new RealUserRepository(this);

        binding.s2TestrepoBtnLogin.setOnClickListener(v ->
                startActivity(new Intent(this, LoginActivity.class)));
        binding.s2TestrepoBtnGetUser.setOnClickListener(v -> readCurrentUser());
        binding.s2TestrepoBtnToggleNotif.setOnClickListener(v -> toggleNotifications());
        binding.s2TestrepoBtnAddTask.setOnClickListener(v -> addSampleTask());
        binding.s2TestrepoBtnConflict.setOnClickListener(v -> testDuplicateIdConflict());
        binding.s2TestrepoBtnListTasks.setOnClickListener(v -> listTasks());
        binding.s2TestrepoBtnUpdateTask.setOnClickListener(v -> testUpdatePreservingFields());
        binding.s2TestrepoBtnAddFocus.setOnClickListener(v -> addFocusSession());
        binding.s2TestrepoBtnReplayFocus.setOnClickListener(v -> replayLastFocusSession());
        binding.s2TestrepoBtnGetSessions.setOnClickListener(v -> listFocusSessions());
        binding.s2TestrepoBtnDeleteTask.setOnClickListener(v -> deleteLastTask());
        binding.s2TestrepoBtnGetDeleted.setOnClickListener(v -> testGetDeletedTask());
        binding.s2TestrepoBtnSignout.setOnClickListener(v -> signOutUser());
    }

    private void readCurrentUser() {
        userRepo.getCurrentUser(new Callback<User>() {
            @Override
            public void onSuccess(User user) {
                lastUser = user;
                showLog("[OK] getCurrentUser\n"
                        + "UID : " + user.id + "\n"
                        + "Nom : " + user.fullName + "\n"
                        + "E-mail : " + user.email + "\n"
                        + "Rôle : " + user.role + "\n"
                        + "Notifications : " + user.notificationsEnabled);
            }

            @Override
            public void onError(String code, String message) {
                showLog("[ERREUR] getCurrentUser\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void toggleNotifications() {
        if (lastUser == null) {
            toast("Cliquez d'abord sur « Lire profil ».");
            return;
        }
        boolean nextState = !lastUser.notificationsEnabled;
        userRepo.updateProfile(lastUser.fullName, lastUser.profilePhotoUri, nextState,
                new Callback<User>() {
                    @Override
                    public void onSuccess(User updated) {
                        lastUser = updated;
                        showLog("[OK] updateProfile\n"
                                + "Nom : " + updated.fullName + "\n"
                                + "Rôle inchangé : " + updated.role + "\n"
                                + "Notifications : " + updated.notificationsEnabled);
                    }

                    @Override
                    public void onError(String code, String message) {
                        showLog("[ERREUR] updateProfile\nCode : " + code + "\nMessage : " + message);
                    }
                });
    }

    private void addSampleTask() {
        Task task = new Task();
        task.id = UUID.randomUUID().toString();
        task.title = "  Réviser Java EE  ";
        task.description = "Test via RealTaskRepository";
        task.category = "";
        task.priority = "HIGH";
        task.status = "TODO";
        task.dueAt = System.currentTimeMillis() + (24L * 60L * 60L * 1000L);
        task.estimatedMinutes = 60;

        taskRepo.addTask(task, new Callback<Task>() {
            @Override
            public void onSuccess(Task saved) {
                lastTask = saved;
                lastTaskId = saved.id;
                showLog("[OK] addTask\n"
                        + "ID : " + saved.id + "\n"
                        + "Titre nettoyé : « " + saved.title + " »\n"
                        + "Catégorie par défaut : " + saved.category + "\n"
                        + "Priorité : " + saved.priority + " | Statut : " + saved.status + "\n"
                        + "createdAt : " + saved.createdAt + "\n"
                        + "focusedMinutes : " + saved.focusedMinutes);
            }

            @Override
            public void onError(String code, String message) {
                showLog("[ERREUR] addTask\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void testDuplicateIdConflict() {
        if (lastTaskId == null) {
            toast("Ajoutez d'abord une tâche.");
            return;
        }
        Task duplicate = new Task();
        duplicate.id = lastTaskId;
        duplicate.title = "Doublon interdit";
        duplicate.dueAt = System.currentTimeMillis() + 3600_000L;

        taskRepo.addTask(duplicate, new Callback<Task>() {
            @Override
            public void onSuccess(Task result) {
                showLog("[INATTENDU] Le doublon a été accepté !");
            }

            @Override
            public void onError(String code, String message) {
                showLog("[OK - ATTENDU] Doublon refusé\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void listTasks() {
        taskRepo.getAllTasks(new Callback<List<Task>>() {
            @Override
            public void onSuccess(List<Task> tasks) {
                StringBuilder sb = new StringBuilder();
                sb.append("[OK] getAllTasks : ").append(tasks.size()).append(" tâche(s)\n");
                sb.append("----------------------------\n");
                for (int i = 0; i < tasks.size(); i++) {
                    Task t = tasks.get(i);
                    sb.append(i + 1).append(". ").append(t.title)
                            .append(" [").append(t.priority).append(" | ").append(t.status).append("]\n")
                            .append("   Focus : ").append(t.focusedMinutes).append(" min")
                            .append(" | createdAt : ").append(t.createdAt).append("\n");
                }
                showLog(sb.toString());
            }

            @Override
            public void onError(String code, String message) {
                showLog("[ERREUR] getAllTasks\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void testUpdatePreservingFields() {
        if (lastTask == null || lastTaskId == null) {
            toast("Ajoutez d'abord une tâche.");
            return;
        }
        final long originalCreatedAt = lastTask.createdAt;
        final int originalFocusedMinutes = lastTask.focusedMinutes;

        Task modified = new Task();
        modified.id = lastTaskId;
        modified.title = "Réviser Java EE (modifiée)";
        modified.description = "Priorité abaissée, statut EN COURS";
        modified.category = "Études";
        modified.priority = "LOW";
        modified.status = "IN_PROGRESS";
        modified.dueAt = lastTask.dueAt;
        modified.estimatedMinutes = 90;
        // Valeurs piégées : le Repository doit les ignorer
        modified.createdAt = 12345L;
        modified.focusedMinutes = 999;

        taskRepo.updateTask(modified, new Callback<Task>() {
            @Override
            public void onSuccess(Task updated) {
                lastTask = updated;
                boolean createdPreserved = (updated.createdAt == originalCreatedAt);
                boolean focusPreserved = (updated.focusedMinutes == originalFocusedMinutes);
                showLog("[OK] updateTask\n"
                        + "Titre : " + updated.title + "\n"
                        + "Priorité : " + updated.priority + " | Statut : " + updated.status + "\n"
                        + "createdAt conservé : " + createdPreserved + "\n"
                        + "focusedMinutes conservé : " + focusPreserved
                        + " (" + updated.focusedMinutes + " min)");
            }

            @Override
            public void onError(String code, String message) {
                showLog("[ERREUR] updateTask\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void addFocusSession() {
        if (lastTaskId == null) {
            toast("Ajoutez d'abord une tâche.");
            return;
        }
        lastSessionId = UUID.randomUUID().toString();
        lastSessionEnd = System.currentTimeMillis();
        lastSessionStart = lastSessionEnd - (25L * 60L * 1000L);

        sendSession(lastSessionId, lastSessionStart, lastSessionEnd, "saveSession (nouvelle)");
    }

    private void replayLastFocusSession() {
        if (lastSessionId == null || lastTaskId == null) {
            toast("Enregistrez d'abord une session Focus.");
            return;
        }
        sendSession(lastSessionId, lastSessionStart, lastSessionEnd, "saveSession (rejeu même ID)");
    }

    private void sendSession(String sessionId, long start, long end, String label) {
        FocusSession session = new FocusSession();
        session.id = sessionId;
        session.taskId = lastTaskId;
        session.startedAt = start;
        session.endedAt = end;
        session.durationMinutes = 25;

        focusRepo.saveSession(session, new Callback<FocusSession>() {
            @Override
            public void onSuccess(FocusSession saved) {
                taskRepo.getTaskById(lastTaskId, new Callback<Task>() {
                    @Override
                    public void onSuccess(Task refreshed) {
                        lastTask = refreshed;
                        showLog("[OK] " + label + "\n"
                                + "Session ID : " + saved.id + "\n"
                                + "Durée : " + saved.durationMinutes + " min\n"
                                + "focusedMinutes sur la tâche : " + refreshed.focusedMinutes + " min");
                    }

                    @Override
                    public void onError(String code, String message) {
                        showLog("[OK session / ERREUR tâche] " + code + " : " + message);
                    }
                });
            }

            @Override
            public void onError(String code, String message) {
                showLog("[ERREUR] " + label + "\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void listFocusSessions() {
        long now = System.currentTimeMillis();
        long from = now - (24L * 60L * 60L * 1000L);
        long to = now + (60L * 60L * 1000L);

        focusRepo.getSessions(from, to, new Callback<List<FocusSession>>() {
            @Override
            public void onSuccess(List<FocusSession> sessions) {
                int total = 0;
                for (FocusSession s : sessions) {
                    total += s.durationMinutes;
                }
                showLog("[OK] getSessions (24h)\n"
                        + "Nombre de sessions : " + sessions.size() + "\n"
                        + "Total concentré : " + total + " min");
            }

            @Override
            public void onError(String code, String message) {
                showLog("[ERREUR] getSessions\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void deleteLastTask() {
        if (lastTaskId == null) {
            toast("Ajoutez d'abord une tâche.");
            return;
        }
        taskRepo.deleteTask(lastTaskId, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                showLog("[OK] deleteTask (suppression logique)\n"
                        + "Tâche masquée : " + lastTaskId);
            }

            @Override
            public void onError(String code, String message) {
                showLog("[ERREUR] deleteTask\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void testGetDeletedTask() {
        if (lastTaskId == null) {
            toast("Ajoutez et supprimez d'abord une tâche.");
            return;
        }
        taskRepo.getTaskById(lastTaskId, new Callback<Task>() {
            @Override
            public void onSuccess(Task task) {
                showLog("[INATTENDU] La tâche supprimée est encore visible !");
            }

            @Override
            public void onError(String code, String message) {
                showLog("[OK - ATTENDU] Tâche introuvable\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void signOutUser() {
        userRepo.signOut(new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                lastUser = null;
                showLog("[OK] signOut effectué.\n"
                        + "Cliquez maintenant sur « Lister tâches » pour vérifier AUTH_REQUIRED.");
            }

            @Override
            public void onError(String code, String message) {
                showLog("[ERREUR] signOut\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void showLog(String text) {
        if (!isFinishing() && !isDestroyed()) {
            binding.s2TestrepoTvLog.setText(text);
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}