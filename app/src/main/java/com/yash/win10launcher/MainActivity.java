package com.yash.win10launcher;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MainActivity extends Activity {

    private GridView desktopGrid;
    private ListView startAppList;
    private LinearLayout startMenu;
    private RelativeLayout rootLayout;
    private TextView txtRamStatus;

    private final List<AppInfo> installedApps = new ArrayList<>();
    private boolean focusMode = false;

    static class AppInfo {
        String label;
        String packageName;
        Drawable icon;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        rootLayout = findViewById(R.id.rootLayout);
        desktopGrid = findViewById(R.id.desktopGrid);
        startAppList = findViewById(R.id.startAppList);
        startMenu = findViewById(R.id.startMenu);
        txtRamStatus = findViewById(R.id.txtRamStatus);

        Button btnStart = findViewById(R.id.btnStart);
        Button btnBoostRam = findViewById(R.id.btnBoostRam);
        Button btnGameMode = findViewById(R.id.btnGameMode);
        Button btnRunDialog = findViewById(R.id.btnRunDialog);
        Button btnTaskMgr = findViewById(R.id.btnTaskMgr);

        loadInstalledApps();
        updateRamDisplay();

        btnStart.setOnClickListener(v -> {
            startMenu.setVisibility(
                startMenu.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE
            );
        });

        desktopGrid.setOnItemClickListener((parent, view, position, id) -> {
            startMenu.setVisibility(View.GONE);
            launchApp(installedApps.get(position).packageName, false);
        });

        desktopGrid.setOnItemLongClickListener((parent, view, position, id) -> {
            startMenu.setVisibility(View.GONE);
            launchApp(installedApps.get(position).packageName, true);
            return true;
        });

        startAppList.setOnItemClickListener((parent, view, position, id) -> {
            startMenu.setVisibility(View.GONE);
            launchApp(installedApps.get(position).packageName, false);
        });

        btnBoostRam.setOnClickListener(v -> refreshBackgroundApps());

        btnGameMode.setOnClickListener(v -> {
            focusMode = !focusMode;
            if (focusMode) {
                rootLayout.setBackgroundColor(Color.BLACK);
                btnGameMode.setText("Focus: ON");
            } else {
                rootLayout.setBackgroundColor(Color.parseColor("#004275"));
                btnGameMode.setText("Focus View");
            }
        });

        btnRunDialog.setOnClickListener(v -> {
            startMenu.setVisibility(View.GONE);
            showRunCommandDialog();
        });

        btnTaskMgr.setOnClickListener(v -> {
            startMenu.setVisibility(View.GONE);
            showTaskManager();
        });
    }

    private void loadInstalledApps() {
        PackageManager pm = getPackageManager();
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);

        List<ResolveInfo> results = pm.queryIntentActivities(intent, 0);
        installedApps.clear();

        for (ResolveInfo ri : results) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName())) {
                continue;
            }
            AppInfo app = new AppInfo();
            app.label = ri.loadLabel(pm).toString();
            app.packageName = pkg;
            app.icon = ri.loadIcon(pm);
            installedApps.add(app);
        }

        Collections.sort(installedApps, (a, b) -> a.label.compareToIgnoreCase(b.label));

        desktopGrid.setAdapter(new DesktopAdapter());
        startAppList.setAdapter(new StartListAdapter());
    }

    private void launchApp(String packageName, boolean multiWindow) {
        try {
            Intent launchIntent = getPackageManager().getLaunchIntentForPackage(packageName);
            if (launchIntent == null) {
                Toast.makeText(this, "App cannot be opened", Toast.LENGTH_SHORT).show();
                return;
            }
            if (multiWindow) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT);
            }
            startActivity(launchIntent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Cannot open this app", Toast.LENGTH_SHORT).show();
        }
    }

    private void refreshBackgroundApps() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        int attempted = 0;

        for (AppInfo app : installedApps) {
            if (app.packageName.equals(getPackageName())) {
                continue;
            }
            try {
                am.killBackgroundProcesses(app.packageName);
                attempted++;
            } catch (Exception ignored) {
            }
        }

        System.gc();
        updateRamDisplay();
        Toast.makeText(this, "Background refresh requested: " + attempted, Toast.LENGTH_SHORT).show();
    }

    private void updateRamDisplay() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(info);

        long available = info.availMem / (1024 * 1024);
        long total = info.totalMem / (1024 * 1024);
        txtRamStatus.setText("RAM: " + available + " / " + total + " MB");
    }

    private void showRunCommandDialog() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("Type app name or command (e.g. settings, wifi, dev)");

        new AlertDialog.Builder(this)
            .setTitle("Run (Win + R)")
            .setView(input)
            .setPositiveButton("OK", (dialog, which) -> {
                String cmd = input.getText().toString().trim().toLowerCase();
                executeRunCommand(cmd);
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void executeRunCommand(String cmd) {
        if (cmd.isEmpty()) {
            Toast.makeText(this, "Please enter a command", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            if (cmd.equals("settings") || cmd.equals("control")) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
                return;
            }
            if (cmd.equals("wifi")) {
                startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
                return;
            }
            if (cmd.equals("dev") || cmd.equals("developer")) {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
                return;
            }
            if (cmd.equals("apps")) {
                startActivity(new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS));
                return;
            }
            if (cmd.equals("boost") || cmd.equals("clean")) {
                refreshBackgroundApps();
                return;
            }

            for (AppInfo app : installedApps) {
                if (app.label.toLowerCase().contains(cmd) || app.packageName.toLowerCase().contains(cmd)) {
                    launchApp(app.packageName, false);
                    return;
                }
            }

            Toast.makeText(this, "App or command not found: " + cmd, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Command not available on this device", Toast.LENGTH_SHORT).show();
        }
    }

    private void showTaskManager() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(info);

        long available = info.availMem / (1024 * 1024);
        long total = info.totalMem / (1024 * 1024);

        String[] names = new String[installedApps.size()];
        for (int i = 0; i < installedApps.size(); i++) {
            names[i] = installedApps.get(i).label + " (Open App Info / Force Stop)";
        }

        new AlertDialog.Builder(this)
            .setTitle("Task Manager | Free: " + available + "/" + total + " MB")
            .setItems(names, (dialog, which) -> {
                String pkg = installedApps.get(which).packageName;
                try {
                    Intent appInfo = new Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + pkg)
                    );
                    startActivity(appInfo);
                } catch (Exception e) {
                    Toast.makeText(this, "App information unavailable", Toast.LENGTH_SHORT).show();
                }
            })
            .setPositiveButton("Refresh RAM", (dialog, which) -> refreshBackgroundApps())
            .setNegativeButton("Close", null)
            .show();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_R && (event.isMetaPressed() || event.isCtrlPressed())) {
            showRunCommandDialog();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateRamDisplay();
    }

    class DesktopAdapter extends BaseAdapter {
        @Override
        public int getCount() { return installedApps.size(); }
        @Override
        public Object getItem(int position) { return installedApps.get(position); }
        @Override
        public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout layout = new LinearLayout(MainActivity.this);
            layout.setOrientation(LinearLayout.VERTICAL);
            layout.setGravity(Gravity.CENTER);
            layout.setPadding(4, 8, 4, 8);

            ImageView icon = new ImageView(MainActivity.this);
            icon.setLayoutParams(new LinearLayout.LayoutParams(64, 64));
            icon.setImageDrawable(installedApps.get(position).icon);

            TextView label = new TextView(MainActivity.this);
            label.setText(installedApps.get(position).label);
            label.setTextColor(Color.WHITE);
            label.setTextSize(11);
            label.setMaxLines(2);
            label.setGravity(Gravity.CENTER);

            layout.addView(icon);
            layout.addView(label);
            return layout;
        }
    }

    class StartListAdapter extends BaseAdapter {
        @Override
        public int getCount() { return installedApps.size(); }
        @Override
        public Object getItem(int position) { return installedApps.get(position); }
        @Override
        public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout layout = new LinearLayout(MainActivity.this);
            layout.setOrientation(LinearLayout.HORIZONTAL);
            layout.setGravity(Gravity.CENTER_VERTICAL);
            layout.setPadding(8, 8, 8, 8);

            ImageView icon = new ImageView(MainActivity.this);
            icon.setLayoutParams(new LinearLayout.LayoutParams(42, 42));
            icon.setImageDrawable(installedApps.get(position).icon);

            TextView label = new TextView(MainActivity.this);
            label.setText(installedApps.get(position).label);
            label.setTextColor(Color.WHITE);
            label.setTextSize(13);
            label.setPadding(16, 0, 0, 0);

            layout.addView(icon);
            layout.addView(label);
            return layout;
        }
    }
}
