package com.isg.taskflow.ui.statistics;

import android.os.Bundle;
import android.view.View;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.isg.taskflow.R;
import com.isg.taskflow.databinding.S1FragmentStatisticsBinding;
import com.isg.taskflow.databinding.S1StatsDayBinding;
import com.isg.taskflow.ui.statistics.StatisticsViewModel.Snapshot;
import com.isg.taskflow.ui.statistics.StatisticsViewModel.Summary;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class StatisticsFragment extends Fragment {
    private static final String WEEK_KEY = "s1_stats_week";
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRANCE);
    private static final DateTimeFormatter DAY =
            DateTimeFormatter.ofPattern("EEE d", Locale.FRANCE);
    private S1FragmentStatisticsBinding ui;
    private StatisticsViewModel model;

    public StatisticsFragment() { super(R.layout.s1_fragment_statistics); }

    @Override public void onViewCreated(View view, Bundle state) {
        super.onViewCreated(view, state);
        ui = S1FragmentStatisticsBinding.bind(view);
        model = new ViewModelProvider(this).get(StatisticsViewModel.class);
        if (state != null) model.week = state.getBoolean(WEEK_KEY, model.week);
        ui.s1Range.check(model.week ? R.id.s1_week : R.id.s1_day_only);
        ui.s1Range.setOnCheckedChangeListener((group, id) -> {
            model.week = id == R.id.s1_week;
            render(model.data().getValue());
        });
        ui.s1Reload.setOnClickListener(v -> model.refresh());
        model.data().observe(getViewLifecycleOwner(), this::render);
    }

    @Override public void onResume() {
        super.onResume();
        model.refresh();
    }

    @Override public void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (model != null) out.putBoolean(WEEK_KEY, model.week);
    }

    private String duration(long minutes) {
        if (minutes < 60) return getString(R.string.s1_stats_minutes, minutes);
        return getString(R.string.s1_stats_hours, minutes / 60, minutes % 60);
    }

    private void render(Snapshot snapshot) {
        boolean changed = snapshot != null && (!snapshot.zone.equals(ZoneId.systemDefault())
                || !snapshot.today.equals(LocalDate.now()));
        boolean visible = snapshot != null && snapshot.ready && !changed;
        ui.s1TasksPanel.setVisibility(visible ? View.VISIBLE : View.GONE);
        ui.s1FocusPanel.setVisibility(visible ? View.VISIBLE : View.GONE);
        ui.s1History.setVisibility(visible ? View.VISIBLE : View.GONE);
        ui.s1Days.removeAllViews();
        if (!visible) {
            if (changed) ui.s1Period.setText(R.string.s1_stats_changed);
            else if (snapshot != null && snapshot.error != null) {
                ui.s1Period.setText(getString(R.string.s1_stats_failure, snapshot.error));
            } else ui.s1Period.setText(R.string.s1_stats_load);
            return;
        }
        Summary summary = model.week ? snapshot.weekly : snapshot.daily;
        String end = DATE.format(snapshot.today);
        ui.s1Period.setText(model.week
                ? getString(R.string.s1_stats_period, DATE.format(snapshot.firstDay), end) : end);
        int percentage = summary.percentage();
        ui.tvProgressPercentage.setText(getString(R.string.s1_stats_percent, percentage));
        ui.progressTasks.setProgress(percentage);
        if (summary.total == 0) {
            ui.tvCompletedTasks.setText(model.week ? R.string.s1_stats_empty_week : R.string.s1_stats_empty_today);
        } else {
            ui.tvCompletedTasks.setText(getString(R.string.s1_stats_ratio, summary.completed, summary.total));
        }
        ui.s1Status.setVisibility(summary.total > 0 ? View.VISIBLE : View.GONE);
        ui.s1Status.setText(getString(R.string.s1_stats_status,
                summary.total - summary.completed - summary.inProgress, summary.inProgress));
        ui.s1Late.setVisibility(summary.late > 0 ? View.VISIBLE : View.GONE);
        ui.s1Late.setText(getString(R.string.s1_stats_overdue, summary.late));
        ui.tvFocusTime.setText(duration(summary.minutes));
        ui.s1Count.setText(summary.sessions == 0 ? getString(R.string.s1_stats_none)
                : getString(R.string.s1_stats_count, summary.sessions));
        ui.s1Short.setVisibility(summary.sessions > 0 && summary.minutes == 0 ? View.VISIBLE : View.GONE);
        long max = 1;
        for (long minutes : snapshot.history) max = Math.max(max, minutes);
        for (int i = 0; i < snapshot.history.length; i++) {
            S1StatsDayBinding row = S1StatsDayBinding.inflate(getLayoutInflater(), ui.s1Days, false);
            long minutes = snapshot.history[i];
            row.s1Day.setText(DAY.format(snapshot.firstDay.plusDays(i)));
            row.s1Minutes.setText(duration(minutes));
            row.s1Bar.setProgress((int) Math.round(1000.0 * minutes / max));
            ui.s1Days.addView(row.getRoot());
        }
    }

    @Override public void onDestroyView() {
        ui.s1Range.setOnCheckedChangeListener(null);
        ui = null;
        super.onDestroyView();
    }
}
