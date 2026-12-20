package com.isg.taskflow.ui.main;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.isg.taskflow.R;
import com.isg.taskflow.service.sync.SyncScheduler;
import com.isg.taskflow.ui.calendar.CalendarFragment;
import com.isg.taskflow.ui.dashboard.DashboardFragment;
import com.isg.taskflow.ui.focus.FocusFragment;
import com.isg.taskflow.ui.statistics.StatisticsFragment;
import com.isg.taskflow.ui.tasks.TasksFragment;

public class MainActivity extends AppCompatActivity {

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                // L'application continue normalement même si l'autorisation est refusée.
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.main), (v, insets) -> {
                    Insets systemBars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                    );
                    v.setPadding(
                            systemBars.left,
                            systemBars.top,
                            systemBars.right,
                            systemBars.bottom
                    );
                    return insets;
                });

        BottomNavigationView bottomNavigation =
                findViewById(R.id.bottom_navigation);

        if (savedInstanceState == null) {
            bottomNavigation.getMenu()
                    .findItem(R.id.nav_home)
                    .setChecked(true);

            loadFragment(new DashboardFragment());

            requestNotificationPermissionIfNeeded();

            if (FirebaseAuth.getInstance().getCurrentUser() != null) {
                SyncScheduler.enqueueImmediateSync(this);
                SyncScheduler.schedulePeriodicSync(this);
            }
        }

        bottomNavigation.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();

            if (itemId == R.id.nav_home) {
                loadFragment(new DashboardFragment());
            } else if (itemId == R.id.nav_tasks) {
                loadFragment(new TasksFragment());
            } else if (itemId == R.id.nav_calendar) {
                loadFragment(new CalendarFragment());
            } else if (itemId == R.id.nav_focus) {
                loadFragment(new FocusFragment());
            } else if (itemId == R.id.nav_statistics) {
                loadFragment(new StatisticsFragment());
            } else {
                return false;
            }
            return true;
        });

        bottomNavigation.setOnItemReselectedListener(item -> {
        });
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    private void loadFragment(Fragment fragment) {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .commit();
    }
}