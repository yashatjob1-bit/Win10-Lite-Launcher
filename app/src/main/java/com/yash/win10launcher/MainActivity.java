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
        Button btnRefresh = findViewById(R.id.btnBoostRam);
        Button btnFocus = findViewById(R.id.btnGameMode);
        Button btnRun = findViewById(R.id.btnRunDialog);
        Button btnApps = findViewById(R.id.btnTaskMgr);

        loadInstalledApps();
        updateRamDisplay();

        btnStart.setOnClickListener(v -> toggleStartMenu());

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

        btnRefresh.setOnClickListener(v -> refreshBackgroundApps());

        btnFocus.setOnClickListener(v -> {
            focusMode = !focusMode;
            if (focusMode) {
                rootLayout.setBackgroundColor(Color.BLACK);
                btnFocus.setText("Focus: ON");
            } else {
                rootLayout.setBackgroundColor(Color.rgb(0, 99, 166));
                btnFocus.setText("Focus View");
            }
        });

        btnRun.setOnClickListener(v -> {
            startMenu.setVisibility(View.GONE);
            showRunDialog();
        });

        btnApps.setOnClickListener(v -> {
            startMenu.setVisibility(View.GONE);
            showAppManager();
        });
    }

    private void toggleStartMenu() {
        startMenu.setVisibility(startMenu.getVisibility() == View.VISIBLE
                ? View.GONE : View.VISIBLE);
    }

    private void loadInstalledApps() {
        PackageManager pm = getPackageManager();
        Intent intent = new Intent(Intent.ACTION_MAIN, null);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);

        List<ResolveInfo> results = pm.queryIntentActivities(intent, 0);
        installedApps.clear();

        for (ResolveInfo result : results) {
            String packageName = result.activityInfo.packageName;
            if (packageName.equals(getPackageName())) continue;

            AppInfo app = new AppInfo();
            app.label = result.loadLabel(pm).toString();
            app.packageName = packageName;
            app.icon = result.loadIcon(pm);
            installedApps.add(app);
        }

        Collections.sort(installedApps,
                (first, second) -> first.label.compareToIgnoreCase(second.label));
        desktopGrid.setAdapter(new DesktopAdapter());
        startAppList.setAdapter(new StartListAdapter());
    }

    private void launchApp(String packageName, boolean tryMultiWindow) {
        try {
            Intent launchIntent = getPackageManager().getLaunchIntentForPackage(packageName);
            if (launchIntent == null) {
                showToast("This app cannot be launched");
                return;
            }
            if (tryMultiWindow && android.os.Build.VERSION.SDK_INT >= 24) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT);
            }
            startActivity(launchIntent);
        } catch (ActivityNotFoundException | SecurityException exception) {
            showToast("Android could not open this app");
        }
    }

    private void refreshBackgroundApps() {
        ActivityManager manager = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (manager == null) return;

        int requests = 0;
        for (AppInfo app : installedApps) {
            if (app.packageName.equals(getPackageName())) continue;
            try {
                manager.killBackgroundProcesses(app.packageName);
                requests++;
            } catch (Exception ignored) {
                // Android may refuse to stop protected or active processes.
            }
        }
        System.gc();
        updateRamDisplay();
        showToast("Background cleanup requested for " + requests + " apps. Android decides what can stop.");
    }

    private void updateRamDisplay() {
        ActivityManager manager = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (manager == null || txtRamStatus == null) return;

        ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(memory);
        long freeMb = memory.availMem / (1024 * 1024);
        long totalMb = memory.totalMem / (1024 * 1024);
        txtRamStatus.setText("RAM " + freeMb + "/" + totalMb + " MB");
    }

    private void showRunDialog() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("settings, wifi, apps, boost, Chrome...");

        new AlertDialog.Builder(this)
                .setTitle("Run (Win + R)")
                .setView(input)
                .setPositiveButton("Run", (dialog, which) -> {
                    String command = input.getText().toString().trim().toLowerCase();
                    executeCommand(command);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void executeCommand(String command) {
        if (command.isEmpty()) {
            showToast("Please type a command");
            return;
        }
        try {
            if (command.equals("settings") || command.equals("control")) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
                return;
            }
            if (command.equals("wifi")) {
                startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
                return;
            }
            if (command.equals("apps")) {
                startActivity(new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS));
                return;
            }
            if (command.equals("boost") || command.equals("clean")) {
                refreshBackgroundApps();
                return;
            }
            if (command.equals("bluetooth")) {
                startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
                return;
            }
            for (AppInfo app : installedApps) {
                if (app.label.toLowerCase().contains(command)
                        || app.packageName.toLowerCase().contains(command)) {
                    launchApp(app.packageName, false);
                    return;
                }
            }
            showToast("App or command not found: " + command);
        } catch (Exception exception) {
            showToast("This setting is not available on this device");
        }
    }

    private void showAppManager() {
        ActivityManager manager = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(memory);
        long freeMb = memory.availMem / (1024 * 1024);
        long totalMb = memory.totalMem / (1024 * 1024);

        String[] labels = new String[installedApps.size()];
        for (int i = 0; i < installedApps.size(); i++) {
            labels[i] = installedApps.get(i).label + " — App info";
        }

        new AlertDialog.Builder(this)
                .setTitle("App Manager | RAM " + freeMb + "/" + totalMb + " MB")
                .setItems(labels, (dialog, which) -> openAppInfo(installedApps.get(which).packageName))
                .setPositiveButton("Refresh RAM", (dialog, which) -> refreshBackgroundApps())
                .setNegativeButton("Close", null)
                .show();
    }

    private void openAppInfo(String packageName) {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + packageName));
            startActivity(intent);
        } catch (Exception exception) {
            showToast("App information is unavailable");
        }
    }

    private void showToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_R
                && (event.isMetaPressed() || event.isCtrlPressed())) {
            showRunDialog();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        if (startMenu.getVisibility() == View.VISIBLE) {
            startMenu.setVisibility(View.GONE);
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateRamDisplay();
    }

    private class DesktopAdapter extends BaseAdapter {
        @Override public int getCount() { return installedApps.size(); }
        @Override public Object getItem(int position) { return installedApps.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout item = new LinearLayout(MainActivity.this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(4, 8, 4, 8);

            ImageView icon = new ImageView(MainActivity.this);
            icon.setLayoutParams(new LinearLayout.LayoutParams(58, 58));
            icon.setImageDrawable(installedApps.get(position).icon);

            TextView label = new TextView(MainActivity.this);
            label.setText(installedApps.get(position).label);
            label.setTextColor(Color.WHITE);
            label.setTextSize(11);
            label.setMaxLines(2);
            label.setGravity(Gravity.CENTER);
            label.setShadowLayer(2, 1, 1, Color.BLACK);

            item.addView(icon);
            item.addView(label);
            return item;
        }
    }

    private class StartListAdapter extends BaseAdapter {
        @Override public int getCount() { return installedApps.size(); }
        @Override public Object getItem(int position) { return installedApps.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout item = new LinearLayout(MainActivity.this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(8, 8, 8, 8);

            ImageView icon = new ImageView(MainActivity.this);
            icon.setLayoutParams(new LinearLayout.LayoutParams(42, 42));
            icon.setImageDrawable(installedApps.get(position).icon);

            TextView label = new TextView(MainActivity.this);
            label.setText(installedApps.get(position).label);
            label.setTextColor(Color.WHITE);
            label.setTextSize(13);
            label.setPadding(14, 0, 0, 0);

            item.addView(icon);
            item.addView(label);
            return item;
        }
    }
}
