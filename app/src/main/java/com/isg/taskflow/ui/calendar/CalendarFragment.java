package com.isg.taskflow.ui.calendar;

import android.os.Bundle;
import android.view.View;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.isg.taskflow.R;
import com.isg.taskflow.core.model.Task;
import com.isg.taskflow.databinding.S1AgendaItemBinding;
import com.isg.taskflow.databinding.S1FragmentCalendarBinding;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public class CalendarFragment extends Fragment {
    private static final String KEY = "s1_calendar_day";
    private static final DateTimeFormatter DAY =
            DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRANCE);
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE);
    private S1FragmentCalendarBinding binding;
    private CalendarViewModel model;

    public CalendarFragment() { super(R.layout.s1_fragment_calendar); }

    @Override public void onViewCreated(View view, Bundle state) {
        super.onViewCreated(view, state);
        binding = S1FragmentCalendarBinding.bind(view);
        model = new ViewModelProvider(this).get(CalendarViewModel.class);
        if (state != null && state.containsKey(KEY)) {
            model.select(LocalDate.ofEpochDay(state.getLong(KEY)));
        }
        moveCalendar(model.date());
        binding.calendarView.setOnDateChangeListener((calendar, year, month, day) ->
                model.select(LocalDate.of(year, month + 1, day)));
        binding.s1Today.setOnClickListener(v -> {
            LocalDate today = LocalDate.now();
            moveCalendar(today);
            model.select(today);
        });
        binding.s1Retry.setOnClickListener(v -> model.refresh());
        model.items().observe(getViewLifecycleOwner(), this::render);
    }

    private void moveCalendar(LocalDate date) {
        long noon = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        binding.calendarView.setDate(noon, false, true);
    }

    @Override public void onResume() {
        super.onResume();
        model.refresh();
    }

    @Override public void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (model != null) out.putLong(KEY, model.date().toEpochDay());
    }

    private void render(List<Task> tasks) {
        binding.s1Date.setText(DAY.format(model.date()));
        binding.s1Agenda.removeAllViews();
        binding.s1Retry.setVisibility(model.error() == null ? View.GONE : View.VISIBLE);
        if (model.error() != null) {
            binding.s1Summary.setText(model.error());
            return;
        }
        if (tasks == null || tasks.isEmpty()) {
            binding.s1Summary.setText(tasks == null ? R.string.s1_agenda_loading : R.string.s1_agenda_empty);
            return;
        }
        int completed = 0;
        long now = System.currentTimeMillis();
        for (Task task : tasks) {
            S1AgendaItemBinding row = S1AgendaItemBinding.inflate(getLayoutInflater(), binding.s1Agenda, false);
            row.s1Time.setText(TIME.format(Instant.ofEpochMilli(task.dueAt).atZone(ZoneId.systemDefault())));
            row.s1Title.setText(task.title);
            boolean done = "COMPLETED".equals(task.status);
            if (done) completed++;
            int status = done ? R.string.s1_agenda_completed
                    : "IN_PROGRESS".equals(task.status) ? R.string.s1_agenda_started : R.string.s1_agenda_pending;
            int priority = "HIGH".equals(task.priority) ? R.string.s1_agenda_high
                    : "LOW".equals(task.priority) ? R.string.s1_agenda_low : R.string.s1_agenda_medium;
            String category = task.category == null || task.category.trim().isEmpty()
                    ? getString(R.string.s1_agenda_general) : task.category;
            String meta = getString(R.string.s1_agenda_details, category, getString(priority), getString(status));
            if (!done && task.dueAt < now) meta += " • " + getString(R.string.s1_agenda_late);
            if (task.estimatedMinutes > 0) meta += " • " + getString(R.string.s1_agenda_minutes, task.estimatedMinutes);
            row.s1Meta.setText(meta);
            String note = task.description == null ? "" : task.description.trim();
            row.s1Note.setVisibility(note.isEmpty() ? View.GONE : View.VISIBLE);
            row.s1Note.setText(note);
            binding.s1Agenda.addView(row.getRoot());
        }
        binding.s1Summary.setText(getString(R.string.s1_agenda_summary, completed, tasks.size()));
    }

    @Override public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
