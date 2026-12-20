package com.isg.taskflow.ui.tasks;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.isg.taskflow.R;
import com.isg.taskflow.ui.location.TaskLocation;
import com.isg.taskflow.core.contract.Callback;
import com.isg.taskflow.core.di.AppContainer;
import com.isg.taskflow.core.model.Task;
import com.isg.taskflow.databinding.S1CrudEditorBinding;
import com.isg.taskflow.databinding.S1CrudRowBinding;
import com.isg.taskflow.databinding.S1FragmentTasksBinding;
import java.text.SimpleDateFormat;
import java.util.*;

public class TasksFragment extends Fragment {
    private static final String[] STATES = {"TODO", "IN_PROGRESS", "COMPLETED"};
    private static final String[] PRIORITIES = {"HIGH", "MEDIUM", "LOW"};
    private final SimpleDateFormat date = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE);
    private S1FragmentTasksBinding screen;
    private TasksViewModel model;
    private TaskLocation location;
    private TaskAttachments attachments;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        location = new TaskLocation(this);
        attachments = new TaskAttachments(AppContainer.media(this));
    }

    @Override public void onStop() {
        attachments.stopAudio();
        location.stop();
        super.onStop();
    }
    private AlertDialog dialog;
    private android.app.Dialog picker;
    private final Rows rows = new Rows();
    private String[] priorities, states;

    public TasksFragment() { super(R.layout.s1_fragment_tasks); }

    @Override public void onViewCreated(View view, Bundle state) {
        super.onViewCreated(view, state);
        screen = S1FragmentTasksBinding.bind(view);
        model = new ViewModelProvider(this).get(TasksViewModel.class);
        priorities = getResources().getStringArray(R.array.s1_crud_priorities);
        states = getResources().getStringArray(R.array.s1_crud_states);
        screen.s1List.setLayoutManager(new LinearLayoutManager(requireContext()));
        screen.s1List.setAdapter(rows);
        screen.s1Add.setOnClickListener(v -> edit(new Task(), true));
        screen.s1Query.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable text) { render(); }
        });
        AdapterView.OnItemSelectedListener listener = new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View v, int i, long id) { render(); }
            public void onNothingSelected(AdapterView<?> parent) {}
        };
        screen.s1Filter.setOnItemSelectedListener(listener);
        screen.s1Sort.setOnItemSelectedListener(listener);
        model.tasks().observe(getViewLifecycleOwner(), list -> render());
    }

    @Override public void onResume() { super.onResume(); refresh(); }
    @Override public void onDestroyView() {
        attachments.detach();
        location.detach();
        if (picker != null) picker.dismiss();
        if (dialog != null) dialog.dismiss();
        picker = null;
        dialog = null;
        screen.s1List.setAdapter(null);
        screen = null;
        super.onDestroyView();
    }

    @Override public void onDestroy() {
        attachments.release();
        super.onDestroy();
    }

    private void message(String text) {
        if (screen != null) Toast.makeText(requireContext(), text, Toast.LENGTH_LONG).show();
    }
    private abstract class Result<T> implements Callback<T> {
        public void onError(String code, String text) {
            message(text);
        }
    }
    private void refresh() {
        model.refresh(new Result<Void>() {
            public void onSuccess(Void ignored) {}
            @Override public void onError(String code, String text) {
                if (screen != null) screen.s1Empty.setText(text);
            }
        });
    }
    private int index(String[] codes, String value, int fallback) {
        int pos = Arrays.asList(codes).indexOf(value);
        return pos < 0 ? fallback : pos;
    }
    private boolean done(Task t) { return "COMPLETED".equals(t.status); }
    private boolean late(Task t) { return !done(t) && t.dueAt < System.currentTimeMillis(); }
    private int rank(Task t) { return index(PRIORITIES, t.priority, 1); }

    private void render() {
        if (screen == null || model.tasks().getValue() == null) return;
        String query = screen.s1Query.getText().toString().trim().toLowerCase(Locale.ROOT);
        int filter = screen.s1Filter.getSelectedItemPosition();
        int sort = screen.s1Sort.getSelectedItemPosition();
        rows.data.clear();
        for (Task t : model.tasks().getValue()) {
            String text = t.title + " " + t.category + " " + t.description;
            if (t.deleted || !text.toLowerCase(Locale.ROOT).contains(query)) continue;
            if (filter >= 1 && filter <= 3 && !STATES[filter-1].equals(t.status)) continue;
            if (filter == 4 && !late(t)) continue;
            if (filter == 5 && !android.text.format.DateUtils.isToday(t.dueAt)) continue;
            rows.data.add(t);
        }
        Comparator<Task> byDate = Comparator.comparingLong(t -> t.dueAt);
        if (sort == 1) rows.data.sort(Comparator.comparingInt(this::rank).thenComparing(byDate));
        else if (sort == 2) rows.data.sort((a,b) -> a.title.compareToIgnoreCase(b.title));
        else rows.data.sort(byDate);
        rows.notifyDataSetChanged();
        screen.s1Empty.setVisibility(rows.data.isEmpty() ? View.VISIBLE : View.GONE);
        screen.s1Empty.setText(model.tasks().getValue().isEmpty()
                ? R.string.s1_crud_empty : R.string.s1_crud_none);
    }

    private String details(Task t) {
        return t.category + " • " + priorities[rank(t)] + " • " + states[index(STATES,t.status,0)]
                + "\n" + date.format(new Date(t.dueAt))
                + (late(t) ? " • " + getString(R.string.s1_crud_late) : "")
                + (t.estimatedMinutes > 0 ? " • " + t.estimatedMinutes + " min" : "");
    }
    private static class Holder extends RecyclerView.ViewHolder {
        final S1CrudRowBinding row;
        Holder(S1CrudRowBinding binding) { super(binding.getRoot()); row = binding; }
    }
    private class Rows extends RecyclerView.Adapter<Holder> {
        final List<Task> data = new ArrayList<>();
        @Override public int getItemCount() { return data.size(); }
        @Override public Holder onCreateViewHolder(ViewGroup parent, int type) {
            return new Holder(S1CrudRowBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        }
        @Override public void onBindViewHolder(Holder holder, int position) {
            Task t = data.get(position);
            holder.row.s1Name.setText(t.title);
            String summary = details(t);
            if (t.photoUri != null) summary += " • " + getString(R.string.s1_media_photo);
            if (t.audioUri != null) summary += " • " + getString(R.string.s1_media_audio);
            holder.row.s1Details.setText(summary);
            holder.itemView.setOnClickListener(v -> actions(t));
        }
    }

    private void actions(Task t) {
        String[] actions = {getString(R.string.s1_crud_edit),
                getString(done(t) ? R.string.s1_crud_reopen : R.string.s1_crud_done),
                getString(R.string.s1_crud_share), getString(R.string.s1_crud_remove)};
        String[] labels = actions;
        if (location.present(t)) {
            labels = Arrays.copyOf(actions, actions.length + 1);
            labels[4] = getString(R.string.s1_loc_map);
        }
        dialog = new AlertDialog.Builder(requireContext()).setTitle(t.title)
                .setItems(labels, (d,i) -> {
                    if (i == 4) { location.showMap(t); return; }
                    if (i == 2) { share(t); return; }
                    if (i == 3) { confirmDelete(t); return; }
                    // Always work on a fresh copy. Cancel leaves the list intact.
                    AppContainer.tasks().getTaskById(t.id, new Result<Task>() {
                        public void onSuccess(Task fresh) {
                            if (screen == null) return;
                            if (i == 0) edit(fresh, false);
                            else {
                                fresh.status = done(fresh) ? "TODO" : "COMPLETED";
                                fresh.reminderAt = null;
                                save(fresh, false, null);
                            }
                        }
                    });
                }).show();
    }

    private void share(Task t) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, t.title + "\n" + details(t));
        try { startActivity(Intent.createChooser(send, getString(R.string.s1_crud_share))); }
        catch (ActivityNotFoundException e) { message(getString(R.string.s1_crud_no_share)); }
    }

    private void confirmDelete(Task t) {
        dialog = new AlertDialog.Builder(requireContext())
                .setMessage(getString(R.string.s1_crud_delete, t.title))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.s1_crud_remove, (d,i) -> model.delete(t.id, new Result<Void>() {
                    public void onSuccess(Void ignored) {
                        AppContainer.reminders().cancel(t.id, new Result<Void>() {
                            public void onSuccess(Void unused) {}
                        });
                        if (screen != null) refresh();
                    }
                })).show();
    }

    private void edit(Task t, boolean creating) {
        S1CrudEditorBinding form = S1CrudEditorBinding.inflate(getLayoutInflater());
        location.attach(form, t);
        attachments.attach(form, t);
        form.s1Name.setText(t.title);
        form.s1Description.setText(t.description);
        form.s1Category.setText(t.category);
        if (t.estimatedMinutes > 0) form.s1Duration.setText(String.valueOf(t.estimatedMinutes));
        form.s1Priority.setSelection(rank(t));
        form.s1State.setSelection(index(STATES, t.status, 0));
        form.s1Alert.setChecked(t.reminderAt != null && !done(t));
        Calendar due = Calendar.getInstance();
        if (creating) {
            due.add(Calendar.HOUR_OF_DAY, 1);
            due.set(Calendar.SECOND, 0);
            due.set(Calendar.MILLISECOND, 0);
        } else due.setTimeInMillis(t.dueAt);
        Runnable display = () -> form.s1Due.setText(getString(R.string.s1_crud_due, date.format(due.getTime())));
        display.run();
        form.s1Due.setOnClickListener(v -> {
            picker = new DatePickerDialog(requireContext(), (p,year,month,day) -> {
                picker = new TimePickerDialog(requireContext(), (clock,hour,minute) -> {
                    due.set(year, month, day, hour, minute, 0);
                    due.set(Calendar.MILLISECOND, 0);
                    display.run();
                }, due.get(Calendar.HOUR_OF_DAY), due.get(Calendar.MINUTE), true);
                picker.show();
            }, due.get(Calendar.YEAR), due.get(Calendar.MONTH), due.get(Calendar.DAY_OF_MONTH));
            picker.show();
        });
        AlertDialog editor = new AlertDialog.Builder(requireContext())
                .setTitle(creating ? R.string.s1_crud_new : R.string.s1_crud_edit)
                .setView(form.getRoot()).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.s1_crud_save, null).create();
        editor.setOnDismissListener(d -> {
            if (dialog == editor) {
                attachments.detach();
                location.detach();
            }
        });
        dialog = editor;
        editor.show();
        editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String title = form.s1Name.getText().toString().trim();
            if (title.isEmpty()) {
                form.s1Name.setError(getString(R.string.s1_crud_name));
                form.s1Name.requestFocus();
                return;
            }
            int minutes;
            try {
                String value = form.s1Duration.getText().toString().trim();
                minutes = value.isEmpty() ? 0 : Integer.parseInt(value);
                if (minutes < 0) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                form.s1Duration.setError(getString(R.string.s1_crud_invalid));
                return;
            }
            if (!location.apply(t) || !attachments.apply(t)) return;
            t.status = STATES[form.s1State.getSelectedItemPosition()];
            long deadline = due.getTimeInMillis();
            if (form.s1Alert.isChecked() && !done(t)) {
                if (t.reminderAt == null || deadline != t.dueAt) {
                    long alertAt = deadline - 15 * 60_000L;
                    if (alertAt <= System.currentTimeMillis()) {
                        message(getString(R.string.s1_crud_future));
                        return;
                    }
                    t.reminderAt = alertAt;
                }
            } else t.reminderAt = null;
            t.title = title;
            t.description = form.s1Description.getText().toString().trim();
            t.category = form.s1Category.getText().toString().trim();
            if (t.category.isEmpty()) t.category = getString(R.string.s1_crud_general);
            t.estimatedMinutes = minutes;
            t.priority = PRIORITIES[form.s1Priority.getSelectedItemPosition()];
            t.dueAt = deadline;
            attachments.lock(true);
            v.setEnabled(false);
            editor.setCancelable(false);
            editor.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
            save(t, creating, editor);
        });
    }

    private void save(Task task, boolean creating, AlertDialog editor) {
        model.save(task, creating, new Result<Task>() {
            public void onSuccess(Task stored) {
                if (editor != null && editor.isShowing()) editor.dismiss();
                model.reminder(stored, new Result<Void>() {
                    public void onSuccess(Void ignored) {}
                    @Override public void onError(String code, String text) {
                        if (screen != null) message(getString(R.string.s1_crud_warning, text));
                    }
                });
                if (screen == null) return;
                if (creating) {
                    screen.s1Query.setText("");
                    screen.s1Filter.setSelection(0);
                }
                refresh();
            }

            @Override public void onError(String code, String text) {
                if (editor != null && editor.isShowing()) {
                    attachments.lock(false);
                    editor.setCancelable(true);
                    editor.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    editor.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);
                }
                message(text);
            }
        });
    }
}
