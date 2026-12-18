package com.isg.taskflow.ui.focus;

import android.os.Bundle;
import android.view.View;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.isg.taskflow.R;
import com.isg.taskflow.core.model.Task;
import com.isg.taskflow.databinding.S1FragmentFocusBinding;
import com.isg.taskflow.ui.focus.FocusViewModel.Phase;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class FocusFragment extends Fragment {
    private S1FragmentFocusBinding ui;
    private FocusViewModel model;
    private AlertDialog dialog;
    private String[] options;

    public FocusFragment() { super(R.layout.s1_fragment_focus); }

    @Override public void onViewCreated(View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        ui = S1FragmentFocusBinding.bind(view);
        model = new ViewModelProvider(requireActivity()).get(FocusViewModel.class);
        options = getResources().getStringArray(R.array.s1_pomo_options);
        ui.s1Pick.setOnClickListener(v -> chooseTask());
        ui.s1Duration.setOnClickListener(v -> {
            dialog = new AlertDialog.Builder(requireContext())
                    .setTitle(R.string.s1_pomo_choose_length)
                    .setItems(options, (d, i) -> model.duration(i)).show();
        });
        ui.btnStart.setOnClickListener(v -> {
            switch (model.state()) {
                case READY:
                case PAUSED: model.start(); break;
                case FAILED: model.retry(); break;
                case SAVED: model.rest(); break;
                default: break;
            }
        });
        ui.btnPause.setOnClickListener(v -> model.pause());
        ui.s1Finish.setOnClickListener(v -> model.finish());
        ui.btnReset.setOnClickListener(v -> resetOrConfirm());
        model.phase.observe(getViewLifecycleOwner(), this::render);
        model.remaining.observe(getViewLifecycleOwner(), this::clock);
    }

    @Override public void onResume() {
        super.onResume();
        if (model.state() == Phase.READY) model.refresh();
        else model.pulse();
    }

    private String label(Task task) {
        String due = new SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(new Date(task.dueAt));
        return getString(R.string.s1_pomo_line, task.title, due);
    }

    private void chooseTask() {
        if (model.state() != Phase.READY) return;
        if (model.choices.isEmpty()) {
            model.refresh();
            return;
        }
        List<Task> tasks = new ArrayList<>(model.choices);
        String[] labels = new String[tasks.size()];
        for (int i = 0; i < tasks.size(); i++) labels[i] = label(tasks.get(i));
        dialog = new AlertDialog.Builder(requireContext()).setTitle(R.string.s1_pomo_pick)
                .setItems(labels, (d, i) -> model.choose(tasks.get(i))).show();
    }

    private void resetOrConfirm() {
        Phase state = model.state();
        if (state == Phase.SAVED || state == Phase.REST) {
            model.reset();
            return;
        }
        dialog = new AlertDialog.Builder(requireContext())
                .setMessage(R.string.s1_pomo_discard)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.s1_pomo_drop, (d,i) -> {
                    if (model.state() == state) model.reset();
                }).show();
    }

    private void clock(long left) {
        long seconds = (left + 999L) / 1000L;
        ui.tvTimer.setText(String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60));
        long total = model.total();
        ui.s1Elapsed.setProgress((int) ((total - left) * 1000L / total));
    }

    private void render(Phase state) {
        boolean ready = state == Phase.READY;
        boolean active = state == Phase.RUNNING || state == Phase.PAUSED;
        boolean finished = state == Phase.SAVED || state == Phase.REST;
        if ((state == Phase.SAVING || state == Phase.SAVED) && dialog != null) dialog.dismiss();
        ui.s1Pick.setEnabled(ready && !model.loading);
        if (model.selected != null) ui.s1Pick.setText(label(model.selected));
        else ui.s1Pick.setText(model.loading ? R.string.s1_pomo_loading : R.string.s1_pomo_reload);
        ui.s1Duration.setVisibility(ready ? View.VISIBLE : View.GONE);
        ui.s1Duration.setText(getString(R.string.s1_pomo_duration, options[model.durationIndex]));
        ui.btnStart.setVisibility(ready || state == Phase.PAUSED || state == Phase.SAVED
                || state == Phase.FAILED ? View.VISIBLE : View.GONE);
        ui.btnStart.setEnabled(!ready || (model.selected != null && !model.loading));
        ui.btnStart.setText(state == Phase.PAUSED ? R.string.s1_pomo_resume
                : state == Phase.SAVED ? R.string.s1_pomo_break
                : state == Phase.FAILED ? R.string.s1_pomo_retry : R.string.s1_pomo_start);
        ui.btnPause.setVisibility(state == Phase.RUNNING ? View.VISIBLE : View.GONE);
        ui.s1Finish.setVisibility(active ? View.VISIBLE : View.GONE);
        ui.btnReset.setVisibility(active || finished || state == Phase.FAILED ? View.VISIBLE : View.GONE);
        ui.btnReset.setText(finished ? R.string.s1_pomo_next : R.string.s1_pomo_reset);
        String note = null;
        if (ready && !model.loading && model.selected == null) {
            note = model.error == null ? getString(R.string.s1_pomo_empty) : model.error;
        } else if (finished && model.alertError != null) {
            note = getString(R.string.s1_pomo_alarm_error, model.alertError);
        }
        ui.s1Notice.setVisibility(note == null ? View.GONE : View.VISIBLE);
        ui.s1Notice.setText(note);
        switch (state) {
            case READY: ui.s1Phase.setText(R.string.s1_pomo_ready); break;
            case RUNNING: ui.s1Phase.setText(R.string.s1_pomo_work); break;
            case PAUSED: ui.s1Phase.setText(R.string.s1_pomo_paused); break;
            case SAVING: ui.s1Phase.setText(R.string.s1_pomo_saving); break;
            case FAILED: ui.s1Phase.setText(getString(R.string.s1_pomo_failed, model.error)); break;
            case SAVED: ui.s1Phase.setText(getString(R.string.s1_pomo_saved, model.savedMinutes())); break;
            case REST: ui.s1Phase.setText(R.string.s1_pomo_resting); break;
        }
    }

    @Override public void onDestroyView() {
        if (dialog != null) dialog.dismiss();
        dialog = null;
        ui = null;
        super.onDestroyView();
    }
}
