package com.isg.taskflow.debug.student2;

import android.Manifest;
import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.contract.ReminderService;
import com.isg.taskflow.core.model.Task;
import com.isg.taskflow.databinding.S2ActivityTestNotificationBinding;
import com.isg.taskflow.service.notification.AndroidReminderService;
import com.isg.taskflow.service.notification.NotificationHelper;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class TestNotificationActivity extends AppCompatActivity {

    // Même identifiant pour vérifier que le déplacement remplace bien l'ancien rappel
    private static final String TEST_TASK_ID = "debug-reminder-task-1";

    private S2ActivityTestNotificationBinding binding;
    private ReminderService reminderService;

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                refreshStatus();
                if (isGranted) {
                    log("[OK] Permission POST_NOTIFICATIONS accordée.");
                } else {
                    log("[REFUS] Permission POST_NOTIFICATIONS refusée.\n"
                            + "Les boutons de rappel doivent retourner PERMISSION_DENIED sans crash.");
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = S2ActivityTestNotificationBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.s2TestnotifRoot, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        reminderService = new AndroidReminderService(this);

        binding.s2TestnotifBtnPermission.setOnClickListener(v -> requestNotificationPermission());
        binding.s2TestnotifBtnSettings.setOnClickListener(v -> openRelevantSettings());
        binding.s2TestnotifBtnSchedule10s.setOnClickListener(v ->
                scheduleTestReminder(10, "Rappel initial (+10 s) pour « Réviser Java EE »."));
        binding.s2TestnotifBtnMove25s.setOnClickListener(v ->
                scheduleTestReminder(25, "Rappel déplacé (+25 s) — l'ancien est remplacé."));
        binding.s2TestnotifBtnCancel.setOnClickListener(v -> cancelTestReminder());
        binding.s2TestnotifBtnFocusEnd.setOnClickListener(v -> triggerFocusEndNotification());

        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (NotificationHelper.hasRuntimePermission(this)) {
                log("[OK] Permission POST_NOTIFICATIONS déjà accordée.");
                refreshStatus();
                return;
            }
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        } else {
            log("[INFO] Android < 13 (API " + Build.VERSION.SDK_INT
                    + ") : aucune permission runtime requise.");
            refreshStatus();
        }
    }

    private void openRelevantSettings() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
                if (am != null && !am.canScheduleExactAlarms()) {
                    Intent exactIntent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                    exactIntent.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(exactIntent);
                    return;
                }
            }

            Intent notifIntent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            notifIntent.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(notifIntent);
        } catch (Exception e) {
            toast("Impossible d'ouvrir les paramètres automatiquement.");
        }
    }

    private void scheduleTestReminder(int delaySeconds, String description) {
        long triggerAt = System.currentTimeMillis() + (delaySeconds * 1000L);

        Task task = new Task();
        task.id = TEST_TASK_ID;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        task.userId = user != null ? user.getUid() : null;
        task.title = "Réviser Java EE";
        task.description = description;
        task.status = "TODO";
        task.deleted = false;
        task.reminderAt = triggerAt;

        reminderService.schedule(task, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                log("[OK] Rappel programmé pour " + formatTime(triggerAt)
                        + " (dans " + delaySeconds + " s).\n"
                        + "ID : " + TEST_TASK_ID + "\n"
                        + "Note : " + description);
            }

            @Override
            public void onError(String code, String message) {
                log("[ERREUR] schedule\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void cancelTestReminder() {
        reminderService.cancel(TEST_TASK_ID, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                log("[OK] Rappel annulé pour ID : " + TEST_TASK_ID
                        + ".\nAucune notification ne doit se déclencher.");
            }

            @Override
            public void onError(String code, String message) {
                log("[ERREUR] cancel\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void triggerFocusEndNotification() {
        reminderService.notifyFocusEnd(TEST_TASK_ID, new Callback<Void>() {
            @Override
            public void onSuccess(Void result) {
                log("[OK] Notification fin Pomodoro envoyée.");
            }

            @Override
            public void onError(String code, String message) {
                log("[ERREUR] notifyFocusEnd\nCode : " + code + "\nMessage : " + message);
            }
        });
    }

    private void refreshStatus() {
        boolean runtimeOk = NotificationHelper.hasRuntimePermission(this);
        boolean systemEnabled = NotificationHelper.areSystemNotificationsEnabled(this);
        boolean exactAllowed = true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            exactAllowed = (am != null && am.canScheduleExactAlarms());
        }
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        String accountInfo = user != null ? user.getEmail() : "Déconnecté (mode test local)";

        String statusText = "Android API : " + Build.VERSION.SDK_INT + "\n"
                + "Permission POST_NOTIFICATIONS : " + (runtimeOk ? "OK" : "REFUSÉE / À DEMANDER") + "\n"
                + "Notifications système : " + (systemEnabled ? "ACTIVÉES" : "DÉSACTIVÉES") + "\n"
                + "Alarmes exactes : " + (exactAllowed ? "AUTORISÉES" : "NON AUTORISÉES (mode approché)") + "\n"
                + "Compte : " + accountInfo;

        binding.s2TestnotifTvStatus.setText(statusText);
    }

    private String formatTime(long millis) {
        return new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date(millis));
    }

    private void log(String message) {
        if (!isFinishing() && !isDestroyed()) {
            binding.s2TestnotifTvLog.setText("Journal :\n" + message);
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}