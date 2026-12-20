package com.isg.taskflow.core.di;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;

import com.isg.taskflow.core.contract.FocusRepository;
import com.isg.taskflow.core.contract.MediaService;
import com.isg.taskflow.core.contract.ReminderService;
import com.isg.taskflow.core.contract.TaskRepository;
import com.isg.taskflow.core.contract.UserRepository;
import com.isg.taskflow.data.repository.RealFocusRepository;
import com.isg.taskflow.data.repository.RealTaskRepository;
import com.isg.taskflow.data.repository.RealUserRepository;
import com.isg.taskflow.service.media.AndroidMediaService;
import com.isg.taskflow.service.notification.AndroidReminderService;

/**
 * Conteneur de dépendances partagé reliant l'interface (Student 1)
 * aux implémentations réelles Room / Firestore / Android (Student 2).
 */
public final class AppContainer {

    private static volatile boolean initialized = false;
    private static UserRepository users;
    private static TaskRepository tasks;
    private static FocusRepository focus;
    private static ReminderService reminders;

    private AppContainer() {
    }

    public static synchronized void init(@NonNull Context context) {
        if (initialized) {
            return;
        }
        Context appContext = context.getApplicationContext();
        users = new RealUserRepository(appContext);
        tasks = new RealTaskRepository(appContext);
        focus = new RealFocusRepository(appContext);
        reminders = new AndroidReminderService(appContext);
        initialized = true;
    }

    private static void ensureInitialized() {
        if (!initialized) {
            throw new IllegalStateException(
                    "AppContainer n'est pas initialisé. Vérifiez android:name=\"com.isg.taskflow.TaskFlowApp\" dans AndroidManifest.xml."
            );
        }
    }

    public static TaskRepository tasks() {
        ensureInitialized();
        return tasks;
    }

    public static FocusRepository focus() {
        ensureInitialized();
        return focus;
    }

    public static UserRepository users() {
        ensureInitialized();
        return users;
    }

    public static ReminderService reminders() {
        ensureInitialized();
        return reminders;
    }

    /**
     * À appeler avant l'état STARTED du Fragment (ex. dans onCreate).
     */
    public static MediaService media(@NonNull Fragment fragment) {
        return new AndroidMediaService(fragment);
    }
}