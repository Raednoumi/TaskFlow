package com.isg.taskflow.ui.location;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.fragment.app.Fragment;
import com.isg.taskflow.R;
import com.isg.taskflow.core.model.Task;
import com.isg.taskflow.databinding.S1CrudEditorBinding;
import java.util.Locale;

/** One foreground request per tap. Draft coordinates are never written on cancel. */
public final class TaskLocation {
    private static final String FINE = Manifest.permission.ACCESS_FINE_LOCATION;
    private static final String COARSE = Manifest.permission.ACCESS_COARSE_LOCATION;
    private final Fragment host;
    private final ActivityResultLauncher<String[]> permission;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable timeout = () -> finish(R.string.s1_loc_unavailable);
    private S1CrudEditorBinding form;
    private LocationListener listener;
    private LocationManager manager;
    private Double latitude, longitude;
    private boolean awaiting;

    public TaskLocation(Fragment fragment) {
        host = fragment;
        permission = fragment.registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                    if (!awaiting || form == null) return;
                    awaiting = false;
                    if (allowed(COARSE) || allowed(FINE)) locate();
                    else finish(R.string.s1_loc_denied);
                });
    }

    private boolean allowed(String name) {
        return host.requireContext().checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED;
    }

    public void attach(S1CrudEditorBinding editor, Task task) {
        detach();
        form = editor;
        latitude = task.latitude;
        longitude = task.longitude;
        form.s1Place.setText(task.locationName);
        form.s1Locate.setOnClickListener(v -> {
            if (listener != null) { finish(0); return; }
            if (awaiting) return;
            if (allowed(FINE) || allowed(COARSE)) locate();
            else {
                awaiting = true;
                permission.launch(new String[]{COARSE, FINE});
            }
        });
        form.s1ClearLocation.setOnClickListener(v -> {
            latitude = null;
            longitude = null;
            finish(0);
        });
        form.s1PreviewMap.setOnClickListener(v -> open(latitude, longitude, label()));
        render(0);
    }

    private String label() { return form.s1Place.getText().toString().trim(); }

    private void render(int message) {
        if (form == null) return;
        boolean has = latitude != null && longitude != null;
        String value = host.getString(R.string.s1_loc_none);
        if (has) value = host.getString(R.string.s1_loc_saved,
                String.format(Locale.ROOT, "%.5f, %.5f", latitude, longitude));
        if (message != 0) value = host.getString(message) + (has ? "\n" + value : "");
        form.s1Position.setText(value);
        form.s1ClearLocation.setVisibility(has ? View.VISIBLE : View.GONE);
        form.s1Locate.setText(listener == null ? R.string.s1_loc_attach : R.string.s1_loc_stop);
    }

    @android.annotation.SuppressLint("MissingPermission")
    private void locate() {
        manager = host.requireContext().getSystemService(LocationManager.class);
        if (manager == null) { finish(R.string.s1_loc_unavailable); return; }
        listener = new LocationListener() {
            @Override public void onLocationChanged(Location fix) {
                if (listener != this || form == null) return;
                latitude = fix.getLatitude();
                longitude = fix.getLongitude();
                finish(0);
            }
            @Override public void onProviderDisabled(String provider) {}
            @Override public void onProviderEnabled(String provider) {}
            @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
        };
        boolean requested = false;
        for (String provider : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
            if (LocationManager.GPS_PROVIDER.equals(provider) && !allowed(FINE)) continue;
            if (!allowed(FINE) && !allowed(COARSE)) break;
            try {
                if (!manager.isProviderEnabled(provider)) continue;
                manager.requestLocationUpdates(provider, 1000L, 0f, listener, Looper.getMainLooper());
                requested = true;
            } catch (IllegalArgumentException | SecurityException ignored) {
                // Try the other provider if the device lacks this one.
            }
        }
        if (!requested) { finish(R.string.s1_loc_unavailable); return; }
        render(R.string.s1_loc_search);
        main.postDelayed(timeout, 20000L);
    }

    private void finish(int message) {
        main.removeCallbacks(timeout);
        if (manager != null && listener != null) {
            try { manager.removeUpdates(listener); }
            catch (SecurityException ignored) { /* Permission was revoked. */ }
        }
        manager = null;
        listener = null;
        render(message);
    }

    public void stop() {
        if (listener != null) finish(0);
    }

    public void detach() {
        awaiting = false;
        form = null;
        finish(0);
        latitude = null;
        longitude = null;
    }

    public boolean apply(Task task) {
        if (listener != null || awaiting) {
            toast(R.string.s1_loc_wait);
            return false;
        }
        boolean has = latitude != null && longitude != null;
        task.latitude = has ? latitude : null;
        task.longitude = has ? longitude : null;
        String name = label();
        task.locationName = name.isEmpty() ? null : name;
        return true;
    }

    public boolean present(Task task) {
        return (task.latitude != null && task.longitude != null)
                || (task.locationName != null && !task.locationName.trim().isEmpty());
    }

    public void showMap(Task task) { open(task.latitude, task.longitude, task.locationName); }

    private void open(Double lat, Double lon, String name) {
        String query = lat != null && lon != null ? lat + "," + lon : name;
        if (query == null || query.trim().isEmpty()) { toast(R.string.s1_loc_missing); return; }
        Uri url = Uri.parse("https://www.google.com/maps/search/").buildUpon()
                .appendQueryParameter("api", "1").appendQueryParameter("query", query).build();
        try {
            host.startActivity(new Intent(Intent.ACTION_VIEW, url));
        } catch (ActivityNotFoundException | SecurityException ex) {
            try {
                host.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(query))));
            } catch (ActivityNotFoundException | SecurityException missing) {
                toast(R.string.s1_loc_no_app);
            }
        }
    }

    private void toast(int id) {
        Toast.makeText(host.requireContext(), id, Toast.LENGTH_LONG).show();
    }
}
