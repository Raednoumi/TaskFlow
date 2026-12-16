package com.isg.taskflow.core.di;

import androidx.fragment.app.Fragment;

import com.isg.taskflow.core.contract.FocusRepository;
import com.isg.taskflow.core.contract.MediaService;
import com.isg.taskflow.core.contract.ReminderService;
import com.isg.taskflow.core.contract.TaskRepository;
import com.isg.taskflow.core.contract.UserRepository;

import com.isg.taskflow.mock.FakeFocusRepository;
import com.isg.taskflow.mock.FakeMediaService;
import com.isg.taskflow.mock.FakeReminderService;
import com.isg.taskflow.mock.FakeTaskRepository;
import com.isg.taskflow.mock.FakeUserRepository;

public final class AppContainer {

    private static final FakeUserRepository USERS =
            new FakeUserRepository();

    private static final FakeTaskRepository TASKS =
            new FakeTaskRepository(USERS);

    private static final FakeFocusRepository FOCUS =
            new FakeFocusRepository(TASKS);

    private static final FakeReminderService REMINDERS =
            new FakeReminderService(TASKS);

    private AppContainer() {
    }

    public static TaskRepository tasks() {
        return TASKS;
    }

    public static FocusRepository focus() {
        return FOCUS;
    }

    public static UserRepository users() {
        return USERS;
    }

    public static ReminderService reminders() {
        return REMINDERS;
    }

    public static MediaService media(Fragment fragment) {
        return new FakeMediaService();
    }
}