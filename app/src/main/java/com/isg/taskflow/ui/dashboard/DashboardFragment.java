package com.isg.taskflow.ui.dashboard;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.isg.taskflow.R;
import com.isg.taskflow.core.model.Task;
import com.isg.taskflow.databinding.S1FragmentDashboardBinding;
import com.isg.taskflow.ui.dashboard.DashboardViewModel.Day;
import com.isg.taskflow.ui.focus.FocusSelection;
import com.isg.taskflow.util.productivity.TaskRecommender;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import android.content.Intent;
import com.isg.taskflow.ui.profile.ProfileActivity;

public class DashboardFragment extends Fragment {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE);
    private static final DateTimeFormatter DUE = DateTimeFormatter.ofPattern("d MMM yyyy • HH:mm", Locale.FRANCE);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE);
    private S1FragmentDashboardBinding ui;
    private DashboardViewModel model;

    public DashboardFragment() { super(R.layout.s1_fragment_dashboard); }

    @Override public void onViewCreated(View view, Bundle state) {
        super.onViewCreated(view, state);
        ui = S1FragmentDashboardBinding.bind(view);
        model = new ViewModelProvider(this).get(DashboardViewModel.class);
        ui.s1Reload.setOnClickListener(v -> model.refresh());
        ui.s2BtnOpenProfile.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), ProfileActivity.class)));
        ui.s1Tasks.setOnClickListener(v -> navigate(R.id.nav_tasks));
        ui.s1Stats.setOnClickListener(v -> navigate(R.id.nav_statistics));
        ui.s1Calendar.setOnClickListener(v -> navigate(R.id.nav_calendar));
        ui.s1Prepare.setOnClickListener(v -> {
            Day day = model.data().getValue();
            if (day == null || !day.ready) return;
            if (day.next == null) {
                navigate(R.id.nav_tasks);
                return;
            }
            if (!FocusSelection.prepare(requireActivity(), day.next)) {
                Toast.makeText(requireContext(), R.string.s1_home_busy, Toast.LENGTH_LONG).show();
            }
            navigate(R.id.nav_focus);
        });
        model.data().observe(getViewLifecycleOwner(), this::render);
    }

    private void navigate(int item) {
        BottomNavigationView menu = requireActivity().findViewById(R.id.bottom_navigation);
        menu.setSelectedItemId(item);
    }

    @Override public void onResume() {
        super.onResume();
        model.refresh();
    }

    private void render(Day day) {
        ui.s1Date.setText(DATE.format(day.date));
        ui.s1Content.setVisibility(day.ready ? View.VISIBLE : View.GONE);
        ui.s1Notice.setVisibility(day.ready ? View.GONE : View.VISIBLE);
        ui.tvDashboardTitle.setText(R.string.s1_home_default);
        if (!day.ready) {
            if (day.error == null) ui.s1Notice.setText(R.string.s1_home_loading);
            else if ("AUTH_REQUIRED".equals(day.error)) ui.s1Notice.setText(R.string.s1_home_signin);
            else ui.s1Notice.setText(getString(R.string.s1_home_error, day.error));
            return;
        }
        if (day.name != null && !day.name.trim().isEmpty()) {
            ui.tvDashboardTitle.setText(getString(R.string.s1_home_greeting, day.name.trim()));
        }
        int percent = day.due == 0 ? 0 : (int) Math.round(100.0 * day.completed / day.due);
        ui.s1Percent.setText(getString(R.string.s1_home_percent, percent));
        ui.s1Progress.setProgress(percent);
        ui.s1Done.setText(day.due == 0 ? getString(R.string.s1_home_empty)
                : getString(R.string.s1_home_done, day.completed, day.due));
        ui.s1Minutes.setText(getString(R.string.s1_home_minutes, day.minutes));
        ui.s1Late.setVisibility(day.late == 0 ? View.GONE : View.VISIBLE);
        ui.s1Late.setText(getString(R.string.s1_home_late, day.late));
        recommendation(day);
        StringBuilder agenda = new StringBuilder();
        for (int i = 0; i < Math.min(day.agenda.size(), 3); i++) {
            Task task = day.agenda.get(i);
            if (i > 0) agenda.append('\n');
            String time = TIME.format(Instant.ofEpochMilli(task.dueAt).atZone(day.zone));
            agenda.append(getString(R.string.s1_home_row, time, task.title));
        }
        if (agenda.length() == 0) {
            ui.s1AgendaText.setText(day.due == 0 ? R.string.s1_home_empty : R.string.s1_home_finished);
        } else ui.s1AgendaText.setText(agenda.toString());
    }

    private void recommendation(Day day) {
        Task task = day.next;
        if (task == null) {
            ui.s1Recommendation.setText(day.total == 0 ? R.string.s1_home_first : R.string.s1_home_clear);
            ui.s1Reason.setText(R.string.s1_home_no_action);
            ui.s1Prepare.setText(R.string.s1_home_tasks);
            return;
        }
        int priority = "HIGH".equals(task.priority) ? R.string.s1_home_high
                : "LOW".equals(task.priority) ? R.string.s1_home_low : R.string.s1_home_medium;
        int urgency;
        switch (TaskRecommender.urgency(task, day.now, day.end)) {
            case 6: urgency = R.string.s1_home_overdue; break;
            case 4: urgency = R.string.s1_home_soon; break;
            case 2: urgency = R.string.s1_home_due; break;
            default: urgency = R.string.s1_home_future;
        }
        ui.s1Recommendation.setText(task.title);
        String due = DUE.format(Instant.ofEpochMilli(task.dueAt).atZone(day.zone));
        ui.s1Reason.setText(getString(R.string.s1_home_why, getString(priority), getString(urgency), due));
        ui.s1Prepare.setText(R.string.s1_home_prepare);
    }

    @Override public void onDestroyView() {
        ui = null;
        super.onDestroyView();
    }
}
