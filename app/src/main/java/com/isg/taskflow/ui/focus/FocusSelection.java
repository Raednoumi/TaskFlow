package com.isg.taskflow.ui.focus;

import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModelProvider;
import com.isg.taskflow.core.model.Task;

/** FocusViewModel.refresh() revalidates this selection against the active account. */
public final class FocusSelection {
    private FocusSelection() {}

    public static boolean prepare(FragmentActivity activity, Task task) {
        FocusViewModel timer = new ViewModelProvider(activity).get(FocusViewModel.class);
        if (timer.state() != FocusViewModel.Phase.READY) return false;
        timer.selected = task;
        timer.refresh();
        return true;
    }
}
