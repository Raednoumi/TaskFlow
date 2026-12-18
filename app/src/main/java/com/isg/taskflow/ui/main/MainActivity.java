package com.isg.taskflow.ui.main;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import com.isg.taskflow.R;
import com.isg.taskflow.ui.dashboard.DashboardFragment;
import com.isg.taskflow.ui.tasks.TasksFragment;
import com.isg.taskflow.ui.calendar.CalendarFragment;
import com.isg.taskflow.ui.focus.FocusFragment;
import com.isg.taskflow.ui.statistics.StatisticsFragment;

public class MainActivity extends AppCompatActivity {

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

        // Initialize bottom navigation
        BottomNavigationView bottomNavigation =
                findViewById(R.id.bottom_navigation);

        // Display dashboard on first launch
        if (savedInstanceState == null) {
            bottomNavigation.getMenu()
                    .findItem(R.id.nav_home)
                    .setChecked(true);

            loadFragment(new DashboardFragment());
        }

        // Handle navigation between fragments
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

        // Avoid reloading the selected page
        bottomNavigation.setOnItemReselectedListener(item -> {
        });
    }

    // Display the selected fragment
    private void loadFragment(Fragment fragment) {

        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .commit();
    }
}