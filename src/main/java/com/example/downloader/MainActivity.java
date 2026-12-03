package com.example.downloader;

import java.net.URL;

import java.net.HttpURLConnection;

import android.provider.Settings;

import android.os.Build;



















import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.provider.DocumentsContract;
import android.net.Uri;
import android.widget.ScrollView;
import android.widget.PopupMenu;
import android.view.View;
import android.view.MenuItem;
import android.view.Menu;
import android.content.Context;
import android.content.ClipboardManager;
import android.content.ClipData;
import android.app.AlertDialog;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipEntry;
import java.io.InputStream;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import android.content.Intent;
import android.content.SharedPreferences;
import android.app.UiModeManager;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.AdapterView;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.NumberPicker;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import org.json.JSONArray;

import android.app.Activity;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    private volatile String lastEngineError = "";

    private static final String PREFS_NAME = "media_grabber_preset";

    private EditText etUrl, etStartTime, etEndTime;
    private TextView tvPresetInfo, tvQualityLabel, tvStatus;
    private Button btnExit, btnUsePreset, btnSavePreset, btnClearPreset;
    private Button btnMenu;
    private final StringBuilder engineLogs = new StringBuilder();
    private SharedPreferences prefs;
    private boolean autoRetryEnabled = true;
    private boolean cleanupTempEnabled = true;
    private String outputFolderPath = "/sdcard/Download";
    private static final int REQ_PICK_FOLDER = 4091;
    private TextView tvSettingsFolderValue;

    private Button btnFormatMp3, btnFormatMp4, btnQual1, btnQual2, btnQual3, btnDownload;
    private CheckBox cbTrim;

    // Defaults: MP3 (1), Best (1), Trim off
    private final AtomicBoolean isUpdatingPlugin = new AtomicBoolean(false);
    private final AtomicBoolean isDownloading = new AtomicBoolean(false);
    private int selectedFormat = 1;
    private int selectedQuality = 1;
    private int currentStep = 1;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        applyThemeMode(getSavedThemeMode());
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        applyAdaptivePalette();
        prefs = getSharedPreferences("mediagrabber_prefs", MODE_PRIVATE);
        autoRetryEnabled = prefs.getBoolean("auto_retry_once", true);
        outputFolderPath = prefs.getString("output_folder", outputFolderPath);
        cleanupTempEnabled = prefs.getBoolean("cleanup_temp_files", true);
        btnMenu = findViewById(R.id.btnMenu);
        if (btnMenu != null) {
            btnMenu.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showMainMenu(v);
                }
            });
        }


        bindViews();
        setupListeners();
        handleIncomingIntent(getIntent());
        refreshPresetLabel();
        updateSelectionUI();
    }

    private void bindViews() {
        btnExit = findViewById(R.id.btnExit);
        etUrl = findViewById(R.id.etUrl);
        tvPresetInfo = findViewById(R.id.tvPresetInfo);
        btnUsePreset = findViewById(R.id.btnUsePreset);
        btnSavePreset = findViewById(R.id.btnSavePreset);
        btnClearPreset = findViewById(R.id.btnClearPreset);
        btnFormatMp3 = findViewById(R.id.btnFormatMp3);
        btnFormatMp4 = findViewById(R.id.btnFormatMp4);
        tvQualityLabel = findViewById(R.id.tvQualityLabel);
        btnQual1 = findViewById(R.id.btnQual1);
        btnQual2 = findViewById(R.id.btnQual2);
        btnQual3 = findViewById(R.id.btnQual3);
        cbTrim = findViewById(R.id.cbTrim);
        etStartTime = findViewById(R.id.etStartTime);
        etEndTime = findViewById(R.id.etEndTime);
        setupTimeDialField(etStartTime, "Start Time", "00:00:00");
        setupTimeDialField(etEndTime, "End Time", "00:00:30");
        btnDownload = findViewById(R.id.btnDownload);
        tvStatus = findViewById(R.id.tvStatus);
        applyAdaptivePalette();
    }

    private void setupListeners() {
        btnExit.setOnClickListener(new android.view.View.OnClickListener() { @Override public void onClick(android.view.View v) { finishAffinity(); } });
        btnFormatMp3.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
            selectedFormat = 1;
            selectedQuality = 1;
            currentStep = 2;
            updateSelectionUI();
            }
        });

        btnFormatMp4.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
            selectedFormat = 2;
            selectedQuality = 1;
            currentStep = 2;
            updateSelectionUI();
            }
        });

        btnQual1.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
            selectedQuality = 1;
            currentStep = 3;
            updateSelectionUI();
            }
        });

        btnQual2.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
            selectedQuality = 2;
            currentStep = 3;
            updateSelectionUI();
            }
        });

        btnQual3.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
            selectedQuality = 3;
            currentStep = 3;
            updateSelectionUI();
            }
        });

        btnSavePreset.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            prefs.edit()
                    .putBoolean("has_preset", true)
                    .putInt("fmt", selectedFormat)
                    .putInt("qual", selectedQuality)
                    .putBoolean("trim", cbTrim.isChecked())
                    .putString("start", etStartTime.getText().toString().trim())
                    .putString("end", etEndTime.getText().toString().trim())
                    .apply();
            refreshPresetLabel();
            Toast.makeText(MainActivity.this, "Preset saved", Toast.LENGTH_SHORT).show();
            }
        });

        btnUsePreset.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            if (!prefs.getBoolean("has_preset", false)) {
                Toast.makeText(MainActivity.this, "No preset saved yet", Toast.LENGTH_SHORT).show();
                return;
            }
            selectedFormat = prefs.getInt("fmt", 1);
            selectedQuality = prefs.getInt("qual", 1);
            cbTrim.setChecked(prefs.getBoolean("trim", false));
            etStartTime.setText(prefs.getString("start", ""));
            etEndTime.setText(prefs.getString("end", ""));
            currentStep = 3;
            updateSelectionUI();
            Toast.makeText(MainActivity.this, "Preset applied", Toast.LENGTH_SHORT).show();
            }
        });

        btnClearPreset.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().clear().apply();
            refreshPresetLabel();
            Toast.makeText(MainActivity.this, "Preset cleared", Toast.LENGTH_SHORT).show();
            }
        });

        btnDownload.setOnClickListener(new android.view.View.OnClickListener() { @Override public void onClick(android.view.View v) { startDownloadProcess(); } });
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent != null && Intent.ACTION_SEND.equals(intent.getAction())) {
            String sharedText = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (sharedText != null && !sharedText.isEmpty()) {
                Matcher m = Pattern.compile("(https?://\\S+)").matcher(sharedText);
                etUrl.setText(m.find() ? m.group(1) : sharedText.trim());
            }
        }
    }

    private void refreshPresetLabel() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (!prefs.getBoolean("has_preset", false)) {
            tvPresetInfo.setText("Preset: None saved (Defaults: MP3, Best, No trim)");
            return;
        }
        String fmtText = prefs.getInt("fmt", 1) == 1 ? "MP3" : "MP4";
        int q = prefs.getInt("qual", 1);
        String trimText = prefs.getBoolean("trim", false) ? "Trim: On" : "Trim: Off";
        tvPresetInfo.setText("Saved Preset: " + fmtText + " • Qual " + q + " • " + trimText);
    }

    private void updateSelectionUI() {
        boolean mp3Selected = (selectedFormat == 1);
        boolean mp4Selected = (selectedFormat == 2);
        btnFormatMp3.setSelected(mp3Selected);
        btnFormatMp4.setSelected(mp4Selected);
        styleOptionButton(btnFormatMp3, mp3Selected);
        styleOptionButton(btnFormatMp4, mp4Selected);

        if (selectedFormat == 1) {
            tvQualityLabel.setText("Audio Quality (Step " + currentStep + "/3)");
            btnQual1.setText("Best");
            btnQual2.setText("192k");
            btnQual3.setText("128k");
        } else {
            tvQualityLabel.setText("Video Quality (Step " + currentStep + "/3)");
            btnQual1.setText("Best");
            btnQual2.setText("1080p");
            btnQual3.setText("720p");
        }

        boolean q1 = (selectedQuality == 1);
        boolean q2 = (selectedQuality == 2);
        boolean q3 = (selectedQuality == 3);
        btnQual1.setSelected(q1);
        btnQual2.setSelected(q2);
        btnQual3.setSelected(q3);
        styleOptionButton(btnQual1, q1);
        styleOptionButton(btnQual2, q2);
        styleOptionButton(btnQual3, q3);
    }

    private boolean ensureStorageAccessForDownload() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                appendLog("Requesting All Files Access for external folder writes...");
                try {
                    Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                } catch (Throwable t) {
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                    } catch (Throwable ignored) {}
                }
                return false;
            }
        }
        return true;
    }

    private synchronized void ensureExecutorActive() {
        if (executor == null || executor.isShutdown() || executor.isTerminated()) {
            executor = java.util.concurrent.Executors.newSingleThreadExecutor();
        }
    }

    private void startDownloadProcess() {
        if (isUpdatingPlugin.get()) {
            showOptionMismatchDialog(
                    "Plugin Update in Progress",
                    "• Issue: You started a plugin update and the update hasn't finished yet.\n"
                            + "• How to fix: Wait until the plugin update completes, then tap Download Now."
            );
            return;
        }
        if (!isDownloading.compareAndSet(false, true)) {
            Toast.makeText(MainActivity.this, "Download already in progress", Toast.LENGTH_SHORT).show();
            return;
        }

        String url = etUrl.getText().toString().trim();
        if (url.isEmpty()) {
            isDownloading.set(false);
            Toast.makeText(MainActivity.this, "Please share or paste a link first", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!ensureStorageAccessForDownload()) {
            isDownloading.set(false);
            setStatus("Grant All Files Access in Settings, then tap Download Now again.");
            return;
        }

        File plannedTargetDir = getOutputFolderFile();
        if (plannedTargetDir == null || (!plannedTargetDir.exists() && !plannedTargetDir.mkdirs())) {
            isDownloading.set(false);
            showOptionMismatchDialog(
                    "Save Folder Unavailable",
                    "• Issue: The selected save folder could not be created or accessed.\n"
                            + "• How to fix: Open Save Folder from the menu and choose a valid storage folder."
            );
            return;
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            showOptionMismatchDialog(
                    "Invalid Link",
                    "• Issue: The link does not start with http:// or https://.\n"
                            + "• How to fix: Paste or share a full video/audio URL (for example, starting with https://)."
            );
            return;
        }

        btnDownload.setEnabled(false);
        setStatus("Checking video & options...");

        final boolean trimEnabled = cbTrim.isChecked();
        final String startTime = etStartTime.getText().toString().trim();
        final String endTime = etEndTime.getText().toString().trim();

        ensureExecutorActive();
        executor.execute(new Runnable() {
                @Override
                public void run() {
                try {
                    ensureBundledEngine();
                } catch (Exception ex) {
                    setStatus("Asset extract error: " + ex.getMessage());
                    isDownloading.set(false); mainHandler.post(new Runnable() { @Override public void run() { if (!isFinishing() && !isDestroyed()) btnDownload.setEnabled(!isUpdatingPlugin.get()); } });
                    return;
                }

                String checkAdvice = validateOptionsAgainstVideo(url, trimEnabled, startTime, endTime);
                if (checkAdvice != null) {
                    setStatus("Selection check failed");
                    final String msg = checkAdvice;
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            isDownloading.set(false);
                            if (!isFinishing() && !isDestroyed()) btnDownload.setEnabled(!isUpdatingPlugin.get());
                            showOptionMismatchDialog("Options Don't Match Video", msg);
                        }
                    });
                    return;
                }

                setStatus("Starting download...");
            File targetOutDir = getOutputFolderFile();
            File outDir = getStagingDownloadDir();
            if (!outDir.exists()) {
                outDir.mkdirs();
            }

            List<String> cmd = buildYtDlpCommand(url, outDir, trimEnabled, startTime, endTime);
                int code = runCommand(cmd);
            if (code == 0) {
                exportCompletedFilesToTarget(outDir, targetOutDir);
            }

            if (code != 0) {
                setStatus("First attempt failed. Retrying once...");
                // removed yt-dlp fallback
                code = runCommand(cmd);
            }

            cleanupLeftovers(outDir);

            final int finalCode = code;
            mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        isDownloading.set(false);
                        if (!isFinishing() && !isDestroyed()) btnDownload.setEnabled(!isUpdatingPlugin.get());
                        if (finalCode == 0) {
                            setStatus("Done! " + outputFolderPath + " and cleaned temp files.");
                            Toast.makeText(MainActivity.this, "Download complete!", Toast.LENGTH_SHORT).show();
                        } else {
                            String errLower = (lastEngineError != null) ? lastEngineError.toLowerCase(java.util.Locale.US) : "";
                            boolean looksLikeTrimRangeError = trimEnabled && (
                                    errLower.contains("invalid argument")
                                            || errLower.contains("code 234")
                                            || errLower.contains("end time")
                                            || errLower.contains("start time")
                                            || errLower.contains("duration")
                                            || errLower.contains("sections")
                            );
                            if (looksLikeTrimRangeError) {
                                setStatus("Trim range is outside the video length");
                                showOptionMismatchDialog(
                                        "Trim Time Out of Range",
                                        "• Issue: Your selected trim range (" + startTime + " to " + endTime + ") is beyond the video's actual length.\n"
                                                + "• How to fix: Tap Start / End to set times within the video length, or uncheck Trim clip to download the full file."
                                );
                            } else {
                                setStatus("Download failed. Check the link, connection, or options and try again.");
                            }
                        }
                    }
                });
            }
        });
    }
    private String validateOptionsAgainstVideo(String url, boolean trimEnabled, String startTime, String endTime) {
        long sSec = parseHmsToSeconds(startTime);
        long eSec = parseHmsToSeconds(endTime);
        if (trimEnabled && eSec <= sSec) {
            return "• Issue: End time (" + formatHmsFromSeconds(eSec) + ") is not after Start time (" + formatHmsFromSeconds(sSec) + ").\n"
                    + "• How to fix: Open the End dial and set a time greater than " + formatHmsFromSeconds(sSec) + ", or turn off Trim clip.";
        }

        try {
            File nativeDir = new File(getApplicationInfo().nativeLibraryDir);
            List<String> probeCmd = new ArrayList<>();
            probeCmd.add(new File(nativeDir, "libpybin.so").getAbsolutePath());
            probeCmd.add("-m");
            probeCmd.add("yt_dlp");
            probeCmd.add("--dump-json");
            probeCmd.add("--no-download");
            probeCmd.add("--no-playlist");
            probeCmd.add(url);

            ProcessBuilder pb = new ProcessBuilder(probeCmd);
            pb.redirectErrorStream(true);
            Process proc = pb.start();
            StringBuilder out = new StringBuilder();
            try (java.io.BufferedReader br = new java.io.BufferedReader(
                    new java.io.InputStreamReader(proc.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (line.trim().startsWith("{")) {
                        out.append(line.trim());
                    }
                }
            }
            int exitCode = proc.waitFor();
            if (exitCode != 0 || out.length() == 0) {
                return null;
            }

            JSONObject info = new JSONObject(out.toString());
            long durationSec = Math.round(info.optDouble("duration", 0.0));
            StringBuilder issues = new StringBuilder();

            if (trimEnabled && durationSec > 0) {
                String durFmt = formatHmsFromSeconds(durationSec);
                if (sSec >= durationSec) {
                    issues.append("• Issue: Start time (").append(formatHmsFromSeconds(sSec))
                            .append(") is at or past the video length (").append(durFmt).append(").\n")
                            .append("• How to fix: Set Start time below ").append(durFmt).append(" using the dial.\n\n");
                }
                if (eSec > durationSec) {
                    issues.append("• Issue: End time (").append(formatHmsFromSeconds(eSec))
                            .append(") is longer than the video length (").append(durFmt).append(").\n")
                            .append("• How to fix: Set End time to ").append(durFmt).append(" or less using the dial.\n\n");
                }
            }

            JSONArray formats = info.optJSONArray("formats");
            boolean hasAudio = false;
            boolean hasVideo = false;
            if (formats != null) {
                for (int i = 0; i < formats.length(); i++) {
                    JSONObject f = formats.optJSONObject(i);
                    if (f == null) continue;
                    String acodec = f.optString("acodec", "none");
                    String vcodec = f.optString("vcodec", "none");
                    if (!"none".equals(acodec) && !acodec.isEmpty()) hasAudio = true;
                    if (!"none".equals(vcodec) && !vcodec.isEmpty()) hasVideo = true;
                }
            }

            if (selectedFormat == 1 && !hasAudio && formats != null && formats.length() > 0) {
                issues.append("• Issue: MP3 Audio was selected, but this link has no audio track.\n")
                        .append("• How to fix: Switch Format to MP4 Video or try another link.\n\n");
            } else if (selectedFormat != 1 && !hasVideo && formats != null && formats.length() > 0) {
                issues.append("• Issue: MP4 Video was selected, but this link has no video stream.\n")
                        .append("• How to fix: Switch Format to MP3 Audio or try another link.\n\n");
            }

            return issues.length() == 0 ? null : issues.toString().trim();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private long parseHmsToSeconds(String raw) {
        if (raw == null) return 0L;
        String clean = raw.trim();
        if (clean.isEmpty()) return 0L;
        String[] parts = clean.split(":");
        try {
            if (parts.length == 3) {
                long h = Math.max(0L, Long.parseLong(parts[0].trim()));
                long m = Math.max(0L, Math.min(59L, Long.parseLong(parts[1].trim())));
                long s = Math.max(0L, Math.min(59L, Long.parseLong(parts[2].trim())));
                return h * 3600L + m * 60L + s;
            } else if (parts.length == 2) {
                long m = Math.max(0L, Long.parseLong(parts[0].trim()));
                long s = Math.max(0L, Math.min(59L, Long.parseLong(parts[1].trim())));
                return m * 60L + s;
            } else if (parts.length == 1) {
                return Math.max(0L, Long.parseLong(clean));
            }
        } catch (NumberFormatException ignored) {
        }
        return 0L;
    }

    private String formatHmsFromSeconds(long totalSec) {
        if (totalSec < 0) totalSec = 0;
        long h = totalSec / 3600;
        long m = (totalSec % 3600) / 60;
        long s = totalSec % 60;
        return String.format(java.util.Locale.US, "%02d:%02d:%02d", h, m, s);
    }

    private void showOptionMismatchDialog(String title, String message) {
        try {
            TextView tv = new TextView(MainActivity.this);
            tv.setText(message);
            tv.setTextSize(14f);
            int pad = (int) (18 * getResources().getDisplayMetrics().density);
            tv.setPadding(pad, pad, pad, pad / 2);

            AlertDialog dialog = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                    .setTitle(title)
                    .setView(tv)
                    .setPositiveButton("OK", null)
                    .create();
            dialog.show();
            styleDialogContent(tv);
        } catch (Throwable ignored) {
            Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
        }
    }

    private File ensureBundledEngine() throws java.io.IOException {
        File nativeDir = new File(getApplicationInfo().nativeLibraryDir);
        File pyBin = new File(nativeDir, "libpybin.so");
        if (!pyBin.exists()) {
            String[] found = nativeDir.list();
            String listStr = (found == null) ? "null" : java.util.Arrays.toString(found);
            throw new java.io.IOException("Missing libpybin.so in " + nativeDir.getAbsolutePath() + " (found: " + listStr + ")");
        }
        ensurePythonRuntime();
        ensureCaBundle();
        return nativeDir;
    }

    private List<String> buildYtDlpCommand(String url, File outDir, boolean trim, String start, String end) {
        List<String> args = new ArrayList<>();
        String nativeDir = getApplicationInfo().nativeLibraryDir;
        args.add(new File(nativeDir, "libpybin.so").getAbsolutePath());
        args.add("-m");
        args.add("yt_dlp");
        args.add("--ffmpeg-location");
        args.add(new File(nativeDir, "libffmpeg.so").getAbsolutePath());
        if (selectedFormat == 1) {
            args.add("-x");
            args.add("--audio-format");
            args.add("mp3");
            if (selectedQuality == 1) {
                args.add("--audio-quality");
                args.add("192K");
            } else if (selectedQuality == 2) {
                args.add("--audio-quality");
                args.add("128K");
            } else {
                args.add("--audio-quality");
                args.add("0");
            }
        } else {
            args.add("-f");
            args.add("bv*[ext=mp4]+ba[ext=m4a]/b[ext=mp4]/b");
            args.add("--merge-output-format");
            args.add("mp4");
        }
        if (trim && start != null && !start.isEmpty() && end != null && !end.isEmpty()) {
            args.add("--download-sections");
            args.add("*" + start + "-" + end);
            args.add("--force-keyframes-at-cuts");
        }
        args.add("--no-mtime");
        args.add("-o");
        args.add(new File(outDir, "%(title)s.%(ext)s").getAbsolutePath());
        if (!args.contains("--no-playlist")) {
            args.add("--no-playlist");
        }
        args.add(url);
        return args;
    }

    private File ensureCaBundle() throws java.io.IOException {
        File caFile = new File(getFilesDir(), "cacert.pem");
        if (caFile.exists() && caFile.length() > 0) {
            return caFile;
        }
        try (InputStream is = getAssets().open("cacert.pem");
             FileOutputStream fos = new FileOutputStream(caFile)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = is.read(buf)) > 0) {
                fos.write(buf, 0, n);
            }
        }
        return caFile;
    }

    private File ensurePythonRuntime() throws java.io.IOException {
        File pyRoot = new File(getFilesDir(), "py");
        File marker = new File(pyRoot, ".extracted_v1");
        if (marker.exists() && new File(pyRoot, "lib/python3.14/site-packages/yt_dlp").exists()) {
            return pyRoot;
        }
        if (pyRoot.exists()) {
            deleteRecursive(pyRoot);
        }
        pyRoot.mkdirs();
        try (InputStream is = getAssets().open("py_runtime.zip");
             ZipInputStream zis = new ZipInputStream(is)) {
            ZipEntry entry;
            byte[] buf = new byte[16384];
            while ((entry = zis.getNextEntry()) != null) {
                File outFile = new File(pyRoot, entry.getName());
                String canonicalRoot = pyRoot.getCanonicalPath() + File.separator;
                if (!outFile.getCanonicalPath().startsWith(canonicalRoot) && !outFile.getCanonicalPath().equals(pyRoot.getCanonicalPath())) {
                    throw new java.io.IOException("Blocked zip entry: " + entry.getName());
                }
                if (entry.isDirectory()) {
                    outFile.mkdirs();
                } else {
                    File parent = outFile.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    try (FileOutputStream fos = new FileOutputStream(outFile)) {
                        int n;
                        while ((n = zis.read(buf)) > 0) {
                            fos.write(buf, 0, n);
                        }
                    }
                }
                zis.closeEntry();
            }
        }
        new FileOutputStream(marker).close();
        return pyRoot;
    }

    private void deleteRecursive(File f) {
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deletePluginRecursive(c);
            }
        }
        f.delete();
    }

    private int runCommand(List<String> cmd) {
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            String nativeDir = getApplicationInfo().nativeLibraryDir;
            File pyRoot = new File(getFilesDir(), "py");
            File pyLib = new File(pyRoot, "lib/python3.14");
            File sitePkg = new File(pyLib, "site-packages");
            pb.environment().put("LD_LIBRARY_PATH", nativeDir);
            pb.environment().put("PYTHONHOME", pyRoot.getAbsolutePath());
            pb.environment().put("PYTHONPATH", sitePkg.getAbsolutePath() + ":" + pyLib.getAbsolutePath());
            File caFile = new File(getFilesDir(), "cacert.pem");
            if (caFile.exists()) {
                String caPath = caFile.getAbsolutePath();
                pb.environment().put("SSL_CERT_FILE", caPath);
                pb.environment().put("REQUESTS_CA_BUNDLE", caPath);
                pb.environment().put("CURL_CA_BUNDLE", caPath);
            }
            pb.redirectErrorStream(true);
            Process process = pb.start();
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            StringBuilder outBuf = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                    if (!trimmed.isEmpty()) { appendLog(trimmed); }
                if (!trimmed.isEmpty()) {
                    if (outBuf.length() > 0) outBuf.append(" | ");
                    outBuf.append(trimmed);
                    if (outBuf.length() > 400) {
                        outBuf.delete(0, outBuf.length() - 400);
                    }
                    if (!trimmed.isEmpty()) {
                    String simple = simplifyStatusLine(trimmed);
                    if (simple != null) {
                        setStatus(simple);
                    }
                }
                }
            }
            int exitCode = process.waitFor();
            if (exitCode != 0 && outBuf.length() > 0) {
                lastEngineError = "exit=" + exitCode + " [" + outBuf.toString() + "]";
            }
            return exitCode;
        } catch (Exception e) {
            lastEngineError = e.getClass().getSimpleName() + ": " + e.getMessage();
            setStatus(lastEngineError);
            return -1;
        }
    }

    private void cleanupLeftovers(File dir) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (!f.isFile()) continue;
            String name = f.getName().toLowerCase();
            if (name.endsWith(".webp") || name.endsWith(".jpg") || name.endsWith(".jpeg")
                    || name.endsWith(".png") || name.endsWith(".part")
                    || name.endsWith(".ytdl") || name.endsWith(".temp")
                    || name.matches(".*\\.f[0-9]+.*")) {
                f.delete();
            }
        }
    }

    private String simplifyStatusLine(String raw) {
        if (raw == null) return "Ready";
        String s = raw.trim();
        if (s.isEmpty()) return "Ready";
        String low = s.toLowerCase();
        if (low.startsWith("error:") || low.contains("unable to ") || low.startsWith("exit=") || low.contains("failed")) {
            int colon = s.indexOf(':');
            return colon > 0 && colon < 40 ? s.substring(0, Math.min(s.length(), 90)) : (s.length() > 90 ? s.substring(0, 90) + "..." : s);
        }
        if (low.contains("[download]") && low.contains("%")) {
            int pctIdx = s.indexOf('%');
            int start = s.lastIndexOf(' ', pctIdx);
            String pct = start >= 0 ? s.substring(start + 1, pctIdx + 1) : "";
            return pct.isEmpty() ? "Downloading..." : "Downloading... " + pct;
        }
        if (low.contains("[download] destination:") || low.contains("downloading 1 format") || low.contains("downloading webpage") || low.contains("downloading player") || low.contains("downloading m3u8") || low.contains("extracting url")) {
            return "Downloading...";
        }
        if (low.contains("[extractaudio]") || low.contains("[ffmpeg]") || low.contains("[merger]") || low.contains("post-process") || low.contains("converting") || low.contains("trim")) {
            return "Processing...";
        }
        if (low.startsWith("exported ->")) {
            return "Exporting...";
        }
        if (low.startsWith("done!") || low.equals("ready") || low.startsWith("preparing") || low.startsWith("updating") || low.equals("yt-dlp plugin updated!")) {
            return s;
        }
        return null;
    }

    private static final String PREF_THEME_MODE = "theme_mode";

    private int getSavedThemeMode() {
        return getSharedPreferences("mediagrabber_prefs", MODE_PRIVATE).getInt(PREF_THEME_MODE, 0);
    }

    private void applyThemeMode(int mode) {
        getSharedPreferences("mediagrabber_prefs", MODE_PRIVATE).edit().putInt(PREF_THEME_MODE, mode).apply();
        try {
            UiModeManager uiModeManager = (UiModeManager) getSystemService(UI_MODE_SERVICE);
            if (uiModeManager != null) {
                int uiMode = UiModeManager.MODE_NIGHT_AUTO;
                if (mode == 1) uiMode = UiModeManager.MODE_NIGHT_NO;
                else if (mode == 2) uiMode = UiModeManager.MODE_NIGHT_YES;
                uiModeManager.setNightMode(uiMode);
            }
        } catch (Throwable ignored) {}
    }

    private String getThemeLabel(int mode) {
        if (mode == 1) return "Light";
        if (mode == 2) return "Dark";
        return "Device Default";
    }

    private boolean isDarkThemeActive() {
        int mode = getSavedThemeMode();
        if (mode == 2) return true;
        if (mode == 1) return false;
        int uiNight = getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return uiNight == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }


    private void styleOptionButton(Button b, boolean selected) {
        if (b == null) return;
        boolean dark = isDarkThemeActive();
        android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
        gd.setCornerRadius(14f);
        if (selected) {
            gd.setColor(dark ? Color.parseColor("#1E3A8A") : Color.parseColor("#DBEAFE"));
            gd.setStroke(2, dark ? Color.parseColor("#3B82F6") : Color.parseColor("#1D4ED8"));
            b.setBackground(gd);
            b.setTextColor(dark ? Color.parseColor("#EFF6FF") : Color.parseColor("#1D4ED8"));
        } else {
            gd.setColor(dark ? Color.parseColor("#1E2432") : Color.parseColor("#E8EEF5"));
            gd.setStroke(2, dark ? Color.parseColor("#262D3D") : Color.parseColor("#CBD5E1"));
            b.setBackground(gd);
            b.setTextColor(dark ? Color.parseColor("#E2E8F0") : Color.parseColor("#0F172A"));
        }
    }

    private void applyAdaptivePalette() {
        boolean dark = isDarkThemeActive();
        int bgColor = dark ? Color.parseColor("#0B0D12") : Color.parseColor("#F4F6FA");
        int cardColor = dark ? Color.parseColor("#141821") : Color.parseColor("#FFFFFF");
        int borderColor = dark ? Color.parseColor("#262D3D") : Color.parseColor("#D8E0EA");
        int textPrimary = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
        int textMuted = dark ? Color.parseColor("#94A3B8") : Color.parseColor("#475569");
        int btnBgColor = dark ? Color.parseColor("#1E2432") : Color.parseColor("#E8EEF5");
        int accentColor = dark ? Color.parseColor("#2563EB") : Color.parseColor("#1D4ED8");

        View contentRoot = findViewById(android.R.id.content);
        if (contentRoot != null) {
            contentRoot.setBackgroundColor(bgColor);
            if (contentRoot instanceof ViewGroup && ((ViewGroup) contentRoot).getChildCount() > 0) {
                View mainChild = ((ViewGroup) contentRoot).getChildAt(0);
                mainChild.setBackgroundColor(bgColor);
                styleViewTree(mainChild, cardColor, borderColor, textPrimary, textMuted, btnBgColor, accentColor, dark, true);
            }
        }
        if (tvStatus != null) {
            tvStatus.setTextColor(dark ? Color.parseColor("#E2E8F0") : Color.parseColor("#0F172A"));
            GradientDrawable badge = new GradientDrawable();
            badge.setColor(dark ? Color.parseColor("#181D28") : Color.parseColor("#E2E8F0"));
            badge.setStroke(2, dark ? Color.parseColor("#262D3D") : Color.parseColor("#CBD5E1"));
            badge.setCornerRadius(16f);
            tvStatus.setBackground(badge);
        }
    }

    private void styleViewTree(View v, int cardColor, int borderColor, int textPrimary, int textMuted, int btnBgColor, int accentColor, boolean dark, boolean isRoot) {
        if (!isRoot && v instanceof LinearLayout && v.getBackground() != null) {
            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setColor(cardColor);
            cardBg.setStroke(2, borderColor);
            cardBg.setCornerRadius(20f);
            v.setBackground(cardBg);
        }
        if (v instanceof EditText) {
            EditText et = (EditText) v;
            et.setTextColor(textPrimary);
            et.setHintTextColor(textMuted);
            GradientDrawable etBg = new GradientDrawable();
            etBg.setColor(dark ? Color.parseColor("#181D28") : Color.parseColor("#EEF2F6"));
            etBg.setStroke(2, borderColor);
            etBg.setCornerRadius(14f);
            et.setBackground(etBg);
        } else if (v instanceof Button) {
            Button b = (Button) v;
            String txt = b.getText() != null ? b.getText().toString() : "";
            boolean isPrimary = txt.contains("Download") || txt.equals("Cancel");
            boolean isActiveOption = b.isSelected() || b.isActivated();
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(14f);
            if (isPrimary) {
                bg.setColor(txt.equals("Cancel") ? Color.parseColor("#DC2626") : accentColor);
                b.setBackground(bg);
                b.setTextColor(Color.WHITE);
            } else if (isActiveOption) {
                bg.setColor(dark ? Color.parseColor("#1E3A8A") : Color.parseColor("#DBEAFE"));
                bg.setStroke(2, accentColor);
                b.setBackground(bg);
                b.setTextColor(dark ? Color.parseColor("#EFF6FF") : accentColor);
            } else if (!b.isEnabled()) {
                bg.setColor(dark ? Color.parseColor("#171C26") : Color.parseColor("#EEF2F6"));
                bg.setStroke(2, dark ? Color.parseColor("#262D3D") : Color.parseColor("#CBD5E1"));
                b.setBackground(bg);
                b.setTextColor(dark ? Color.parseColor("#64748B") : Color.parseColor("#64748B"));
            } else {
                bg.setColor(btnBgColor);
                bg.setStroke(2, borderColor);
                b.setBackground(bg);
                b.setTextColor(textPrimary);
            }
        } else if (v instanceof TextView && v != tvStatus) {
            TextView tv = (TextView) v;
            tv.setTextColor(textPrimary);
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                styleViewTree(vg.getChildAt(i), cardColor, borderColor, textPrimary, textMuted, btnBgColor, accentColor, dark, false);
            }
        }
    }

    private void showThemePickerDialog() {
        final String[] themeOptions = {"Device Default", "Light", "Dark"};
        final int currentTheme = getSavedThemeMode();
        final int[] selectedTheme = {currentTheme};
        AlertDialog.Builder builder = new AlertDialog.Builder(MainActivity.this);
        builder.setTitle("Theme (" + getThemeLabel(currentTheme) + ")");
        builder.setSingleChoiceItems(themeOptions, currentTheme, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                selectedTheme[0] = which;
            }
        });
        builder.setPositiveButton("Apply", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                applyThemeMode(selectedTheme[0]);
                recreate();
            }
        });
        builder.setNegativeButton("Cancel", null);
        builder.create().show();
    }

    private void setStatus(String message) {
        final String clean;
        if (message == null || message.trim().isEmpty()) {
            clean = "Ready";
        } else if (message.contains("\n") || message.contains("[youtube]") || message.contains("WARNING:") || message.contains("[info]") || message.contains("http")) {
            String mapped = null;
            for (String ln : message.split("\n")) {
                String s = simplifyStatusLine(ln);
                if (s != null) mapped = s;
            }
            clean = (mapped != null) ? mapped : "Downloading...";
        } else {
            clean = message.trim();
        }
        mainHandler.post(new Runnable() { @Override public void run() { tvStatus.setText(clean); } });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (executor != null && !executor.isShutdown()) {
            executor.shutdownNow();
        }
    }
    private File getStagingDownloadDir() {
        File base = getExternalFilesDir("downloads");
        if (base == null) {
            base = new File(getFilesDir(), "downloads");
        }
        if (!base.exists()) {
            base.mkdirs();
        }
        return base;
    }

    private void exportCompletedFilesToTarget(File stagingDir, File targetDir) {
        if (stagingDir == null || targetDir == null || !stagingDir.exists()) return;
        if (stagingDir.getAbsolutePath().equals(targetDir.getAbsolutePath())) return;
        if (!targetDir.exists()) {
            targetDir.mkdirs();
        }
        File[] files = stagingDir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f == null || !f.isFile()) continue;
            String low = f.getName().toLowerCase();
            if (low.endsWith(".part") || low.endsWith(".ytdl") || low.endsWith(".temp")) continue;
            if (targetDir.getUsableSpace() < f.length() + (10L * 1024L * 1024L)) {
                final String msg = "• Issue: Not enough free storage space in " + targetDir.getAbsolutePath() + " to save " + f.getName() + ".\n"
                        + "• How to fix: Free up storage space or choose another folder in Save Folder.";
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing() && !isDestroyed()) {
                            showOptionMismatchDialog("Low Storage Space", msg);
                        }
                    }
                });
                continue;
            }
            File dest = new File(targetDir, f.getName());
            if (dest.exists()) {
                String rawName = f.getName();
                int dot = rawName.lastIndexOf('.');
                String baseName = (dot > 0) ? rawName.substring(0, dot) : rawName;
                String ext = (dot > 0) ? rawName.substring(dot) : "";
                int idxNum = 1;
                while (dest.exists() && idxNum < 1000) {
                    dest = new File(targetDir, baseName + " (" + idxNum + ")" + ext);
                    idxNum++;
                }
            }
            java.io.InputStream in = null;
            java.io.OutputStream out = null;
            try {
                in = new java.io.FileInputStream(f);
                out = new java.io.FileOutputStream(dest);
                byte[] buf = new byte[8192];
                int len;
                while ((len = in.read(buf)) > 0) {
                    out.write(buf, 0, len);
                }
                out.flush();
                appendLog("Exported -> " + dest.getAbsolutePath());
                f.delete();
            } catch (Exception e) {
                appendLog("Could not export to " + targetDir.getAbsolutePath() + " (" + e.getMessage() + "). Kept in: " + f.getAbsolutePath());
            } finally {
                try { if (in != null) in.close(); } catch (Exception ignored) {}
                try { if (out != null) out.close(); } catch (Exception ignored) {}
            }
        }
    }

    private File getOutputFolderFile() {
        String raw = (outputFolderPath == null || outputFolderPath.trim().isEmpty())
                ? outputFolderPath : outputFolderPath.trim();
        File dir = new File(raw);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private void appendLog(String line) {
        synchronized (engineLogs) {
            engineLogs.append(line).append("\n");
            if (engineLogs.length() > 60000) {
                engineLogs.delete(0, engineLogs.length() - 40000);
            }
        }
    }

    private void showMainMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        Menu menu = popup.getMenu();
        menu.add(0, 2, 1, "Logs");
        menu.add(0, 3, 2, "Download Options");
        menu.add(0, 4, 3, "Save Folder");
        menu.add(0, 6, 4, "Update Plugin");
        menu.add(0, 7, 5, "Theme");
menu.add(0, 5, 4, "Runtime Info");

        popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                switch (item.getItemId()) {
                    case 2:
                        showLogsDialog();
                        return true;
                    case 3:
                        showDownloadOptionsDialog();
                        return true;
                    case 4:
                        showSaveFolderDialog();
                        return true;
                    case 6:
                        updateYtDlpPlugin();
                        return true;
                    case 7:
                        showThemeDialog();
                        return true;
case 5:
                        showRuntimeInfoDialog();
                        return true;
                    default:
                        return false;
                }
            }
        });
        popup.show();
    }

    private void setupTimeDialField(final EditText field, final String title, final String defaultHms) {
        if (field == null) return;
        String cur = field.getText() != null ? field.getText().toString().trim() : "";
        if (cur.isEmpty()) {
            field.setText(defaultHms);
        }
        field.setKeyListener(null);
        field.setFocusable(false);
        field.setFocusableInTouchMode(false);
        field.setCursorVisible(false);
        field.setClickable(true);
        field.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!field.isEnabled()) return;
                showHmsDialDialog(title, field);
            }
        });
    }

    private int[] parseHmsParts(String raw, int fallbackH, int fallbackM, int fallbackS) {
        if (raw == null) return new int[]{fallbackH, fallbackM, fallbackS};
        String clean = raw.trim();
        if (clean.isEmpty()) return new int[]{fallbackH, fallbackM, fallbackS};
        String[] parts = clean.split(":");
        try {
            if (parts.length == 3) {
                int h = Math.max(0, Integer.parseInt(parts[0].trim()));
                int m = Math.max(0, Math.min(59, Integer.parseInt(parts[1].trim())));
                int s = Math.max(0, Math.min(59, Integer.parseInt(parts[2].trim())));
                return new int[]{h, m, s};
            } else if (parts.length == 2) {
                int m = Math.max(0, Math.min(59, Integer.parseInt(parts[0].trim())));
                int s = Math.max(0, Math.min(59, Integer.parseInt(parts[1].trim())));
                return new int[]{0, m, s};
            } else if (parts.length == 1) {
                int totalSec = Math.max(0, Integer.parseInt(parts[0].trim()));
                int h = totalSec / 3600;
                int m = (totalSec % 3600) / 60;
                int s = totalSec % 60;
                return new int[]{h, m, s};
            }
        } catch (NumberFormatException ignored) {
        }
        return new int[]{fallbackH, fallbackM, fallbackS};
    }

    private String formatHms(int h, int m, int s) {
        String hStr = (h >= 100)
                ? String.valueOf(h)
                : String.format(java.util.Locale.US, "%02d", h);
        return String.format(java.util.Locale.US, "%s:%02d:%02d", hStr, m, s);
    }

    private void showHmsDialDialog(final String title, final EditText targetField) {
        try {
            String existing = targetField.getText() != null ? targetField.getText().toString() : "";
            int[] init = parseHmsParts(existing, 0, 0, 0);

            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER);
            int pad = (int) (16 * getResources().getDisplayMetrics().density);
            row.setPadding(pad, pad, pad, pad / 2);

            final EditText etHours = createSeparateTimeInput(String.valueOf(init[0]), "0", 5);
            final EditText etMins = createSeparateTimeInput(
                    String.format(java.util.Locale.US, "%02d", init[1]), "00", 2);
            final EditText etSecs = createSeparateTimeInput(
                    String.format(java.util.Locale.US, "%02d", init[2]), "00", 2);

            row.addView(wrapTypedTimeColumn("Hours", etHours));
            row.addView(wrapTypedTimeColumn("Mins", etMins));
            row.addView(wrapTypedTimeColumn("Secs", etSecs));

            styleDialogContent(row);

            AlertDialog dialog = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                    .setTitle(title)
                    .setView(row)
                    .setPositiveButton("Set", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int which) {
                            int h = parseClampedUnit(etHours.getText().toString().trim(), 0, 99999);
                            int m = parseClampedUnit(etMins.getText().toString().trim(), 0, 59);
                            int s = parseClampedUnit(etSecs.getText().toString().trim(), 0, 59);
                            targetField.setText(formatHms(h, m, s));
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .create();
            dialog.show();
            styleDialogContent(dialog.findViewById(android.R.id.content));
        } catch (Throwable t) {
            setStatus("Time input error: " + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    private EditText createSeparateTimeInput(String initialText, String hintText, int maxLen) {
        EditText input = new EditText(MainActivity.this);
        input.setText(initialText);
        input.setHint(hintText);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setGravity(android.view.Gravity.CENTER);
        input.setTextSize(18f);
        input.setSingleLine(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(maxLen)});
        input.setSelectAllOnFocus(true);
        int w = (int) ((maxLen > 2 ? 84 : 66) * getResources().getDisplayMetrics().density);
        input.setMinimumWidth(w);
        return input;
    }

    private LinearLayout wrapTypedTimeColumn(String labelText, EditText input) {
        LinearLayout col = new LinearLayout(MainActivity.this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        int hPad = (int) (8 * getResources().getDisplayMetrics().density);
        col.setPadding(hPad, 0, hPad, 0);

        TextView tv = new TextView(MainActivity.this);
        tv.setText(labelText);
        tv.setTextSize(12f);
        tv.setPadding(0, 0, 0, (int) (6 * getResources().getDisplayMetrics().density));

        col.addView(tv);
        col.addView(input);
        return col;
    }

    private int parseClampedUnit(String raw, int minVal, int maxVal) {
        if (raw == null || raw.isEmpty()) return minVal;
        try {
            int val = Integer.parseInt(raw);
            return Math.max(minVal, Math.min(maxVal, val));
        } catch (NumberFormatException ignored) {
            return minVal;
        }
    }

    private NumberPicker createDialPicker(int min, int max, int initial, NumberPicker.Formatter formatter) {
        NumberPicker picker = new NumberPicker(MainActivity.this);
        picker.setMinValue(min);
        picker.setMaxValue(max);
        picker.setValue(Math.max(min, Math.min(max, initial)));
        picker.setFormatter(formatter);
        picker.setWrapSelectorWheel(true);
        picker.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        return picker;
    }

    private LinearLayout wrapDialColumn(String labelText, NumberPicker picker) {
        LinearLayout col = new LinearLayout(MainActivity.this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        int hPad = (int) (10 * getResources().getDisplayMetrics().density);
        col.setPadding(hPad, 0, hPad, 0);

        TextView tv = new TextView(MainActivity.this);
        tv.setText(labelText);
        tv.setTextSize(12f);
        tv.setPadding(0, 0, 0, (int) (6 * getResources().getDisplayMetrics().density));

        col.addView(tv);
        col.addView(picker);
        return col;
    }

    private void resetToMainMenu() {
        if (etUrl != null) etUrl.setText("");
        if (cbTrim != null) cbTrim.setChecked(false);
        if (etStartTime != null) etStartTime.setText("00:00");
        if (etEndTime != null) etEndTime.setText("00:30");
        setStatus("Ready");
        }

    private void showLogsDialog() {
        try {
            String logText;
            synchronized (engineLogs) {
                logText = engineLogs.length() == 0 ? "No engine logs captured yet." : engineLogs.toString();
            }
            TextView tv = new TextView(MainActivity.this);
            tv.setText(logText);
            tv.setTextIsSelectable(true);
            tv.setTextSize(12f);
            tv.setPadding(36, 24, 36, 24);
            ScrollView scroll = new ScrollView(MainActivity.this);
            scroll.addView(tv);

            new AlertDialog.Builder(MainActivity.this)
                    .setTitle("Engine Logs")
                    .setView(scroll)
                    .setPositiveButton("Copy", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int w) {
                            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) {
                                cm.setPrimaryClip(ClipData.newPlainText("MediaGrabber Logs", logText));
                                Toast.makeText(MainActivity.this, "Logs copied", Toast.LENGTH_SHORT).show();
                            }
                        }
                    })
                    .setNeutralButton("Clear", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int w) {
                            synchronized (engineLogs) {
                                engineLogs.setLength(0);
                            }
                            Toast.makeText(MainActivity.this, "Logs cleared", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("Close", null)
                    .show();
        } catch (Throwable t) {
            setStatus("Logs error: " + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    private void launchFolderPicker() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(intent, REQ_PICK_FOLDER);
        } catch (Throwable t) {
            setStatus("Folder picker error: " + t.getMessage());
        }
    }

    private String resolvePickedFolderPath(Uri treeUri) {
        if (treeUri == null) return outputFolderPath;
        try {
            String docId = DocumentsContract.getTreeDocumentId(treeUri);
            if (docId != null && docId.startsWith("primary:")) {
                String rel = docId.substring("primary:".length());
                if (rel.isEmpty()) return "/sdcard";
                return "/sdcard/" + rel;
            }
            String rawPath = treeUri.getPath();
            if (rawPath != null && rawPath.contains("/tree/primary:")) {
                String rel = rawPath.substring(rawPath.indexOf("/tree/primary:") + "/tree/primary:".length());
                return rel.isEmpty() ? "/sdcard" : "/sdcard/" + rel;
            }
        } catch (Throwable ignored) {
        }
        return outputFolderPath;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_FOLDER && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                final int takeFlags = data.getFlags()
                        & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                getContentResolver().takePersistableUriPermission(uri, takeFlags);
            } catch (Throwable ignored) {
            }
            String chosenPath = resolvePickedFolderPath(uri);
            outputFolderPath = chosenPath;
            File outF = new File(outputFolderPath);
            if (!outF.exists()) {
                outF.mkdirs();
            }
            if (prefs != null) {
                prefs.edit().putString("output_folder", outputFolderPath).apply();
            }
            if (tvSettingsFolderValue != null) {
                tvSettingsFolderValue.setText(outputFolderPath);
            }
            Toast.makeText(MainActivity.this, "Folder: " + outputFolderPath, Toast.LENGTH_SHORT).show();
        }
    }

    private void openFolderBrowser(final File currentDir, final String[] pickedHolder) {
        final File dir = (currentDir != null && currentDir.exists() && currentDir.isDirectory())
                ? currentDir : new File("/sdcard");
        File[] children = dir.listFiles();
        final java.util.List<File> subDirs = new java.util.ArrayList<>();
        if (children != null) {
            java.util.Arrays.sort(children, new java.util.Comparator<File>() {
                @Override
                public int compare(File a, File b) {
                    return a.getName().compareToIgnoreCase(b.getName());
                }
            });
            for (File c : children) {
                if (c != null && c.isDirectory() && !c.getName().startsWith(".")) {
                    subDirs.add(c);
                }
            }
        }

        final String[] itemLabels = new String[subDirs.size()];
        for (int i = 0; i < subDirs.size(); i++) {
            itemLabels[i] = subDirs.get(i).getName() + "/";
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(MainActivity.this)
                .setTitle("Folder: " + dir.getAbsolutePath())
                .setPositiveButton("Select This Folder", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        pickedHolder[0] = dir.getAbsolutePath();
                        if (tvSettingsFolderValue != null) {
                            tvSettingsFolderValue.setText(pickedHolder[0]);
                        }
                    }
                })
                .setNegativeButton("Cancel", null);

        if (!"/sdcard".equals(dir.getAbsolutePath()) && dir.getParentFile() != null) {
            builder.setNeutralButton("Up (..)", new android.content.DialogInterface.OnClickListener() {
                @Override
                public void onClick(android.content.DialogInterface dialog, int which) {
                    openFolderBrowser(dir.getParentFile(), pickedHolder);
                }
            });
        }

        if (itemLabels.length == 0) {
            builder.setMessage("No subfolders inside this directory.");
        } else {
            builder.setItems(itemLabels, new android.content.DialogInterface.OnClickListener() {
                @Override
                public void onClick(android.content.DialogInterface dialog, int which) {
                    openFolderBrowser(subDirs.get(which), pickedHolder);
                }
            });
        }
        builder.show();
    }

    private void showSettingsDialog() {
        try {
            final String[] pickedHolder = new String[]{
                    (outputFolderPath == null || outputFolderPath.trim().isEmpty())
                            ? outputFolderPath : outputFolderPath.trim()
            };

            android.widget.LinearLayout container = new android.widget.LinearLayout(MainActivity.this);
            container.setOrientation(android.widget.LinearLayout.VERTICAL);
            container.setPadding(48, 24, 48, 8);

            final android.widget.CheckBox cbRetry = new android.widget.CheckBox(MainActivity.this);
            cbRetry.setText("Retry once automatically on failure");
            cbRetry.setChecked(autoRetryEnabled);
            container.addView(cbRetry);

            final android.widget.CheckBox cbClean = new android.widget.CheckBox(MainActivity.this);
            cbClean.setText("Clean up partial (.part/.ytdl) files");
            cbClean.setChecked(cleanupTempEnabled);
            container.addView(cbClean);

            TextView tvFolderLbl = new TextView(MainActivity.this);
            tvFolderLbl.setText("Save Folder (browse into any subfolder):");
            tvFolderLbl.setPadding(0, 20, 0, 8);
            container.addView(tvFolderLbl);

            tvSettingsFolderValue = new TextView(MainActivity.this);
            tvSettingsFolderValue.setText(pickedHolder[0]);
            tvSettingsFolderValue.setTextSize(13f);
            tvSettingsFolderValue.setPadding(0, 0, 0, 12);
            container.addView(tvSettingsFolderValue);

            Button btnBrowse = new Button(MainActivity.this);
            btnBrowse.setText("Browse Folders");
            btnBrowse.setAllCaps(false);
            btnBrowse.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    File startDir = new File(pickedHolder[0]);
                    if (!startDir.exists() || !startDir.isDirectory()) {
                        startDir = new File("/sdcard");
                    }
                    openFolderBrowser(startDir, pickedHolder);
                }
            });
            container.addView(btnBrowse);

            AlertDialog.Builder settingsBuilder = new AlertDialog.Builder(MainActivity.this);
                    
            final int[] pendingThemeMode = new int[]{ getSavedThemeMode() };
            final Spinner themeSpinner = new Spinner(MainActivity.this);
            ArrayAdapter<String> themeAdapter = new ArrayAdapter<String>(
                    MainActivity.this,
                    android.R.layout.simple_spinner_dropdown_item,
                    new String[]{"Device Default", "Light", "Dark"}
            );
            themeSpinner.setAdapter(themeAdapter);
            themeSpinner.setSelection(pendingThemeMode[0]);
            themeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    pendingThemeMode[0] = position;
                }
                @Override
                public void onNothingSelected(AdapterView<?> parent) {}
            });
            if (container instanceof ViewGroup) {
                TextView themeLabel = new TextView(MainActivity.this);
                themeLabel.setText("Theme");
                themeLabel.setPadding(0, 24, 0, 8);
                ((ViewGroup) container).addView(themeLabel);
                ((ViewGroup) container).addView(themeSpinner);
            }

             new AlertDialog.Builder(MainActivity.this)
                .setTitle("Settings")
                .setView(container)
                    .setPositiveButton("Save", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface dialog, int which) {
                            autoRetryEnabled = cbRetry.isChecked();
                            cleanupTempEnabled = cbClean.isChecked();
                            String chosen = pickedHolder[0];
                            if (chosen == null || chosen.trim().isEmpty()) chosen = outputFolderPath;
                            outputFolderPath = chosen.trim();
                            File outF = new File(outputFolderPath);
                            if (!outF.exists()) outF.mkdirs();
                            if (prefs != null) {
                                prefs.edit()
                                        .putBoolean("auto_retry_once", autoRetryEnabled)
                                        .putBoolean("cleanup_temp_files", cleanupTempEnabled)
                                        .putString("output_folder", outputFolderPath)
                                        .apply();
                            }
                            Toast.makeText(MainActivity.this, "Saved -> " + outputFolderPath, Toast.LENGTH_SHORT).show();
                            if (pendingThemeMode[0] != getSavedThemeMode()) {
                                applyThemeMode(pendingThemeMode[0]);
                                applyAdaptivePalette();
                            }
                        }
                    })
                    .setNeutralButton("Update Plugin", new android.content.DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(android.content.DialogInterface dialog, int which) {
                                    updateYtDlpPlugin();
                                }
                            })
                            .setNegativeButton("Reset Default", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface dialog, int which) {
                            pickedHolder[0] = "/sdcard/Download";
                            outputFolderPath = "/sdcard/Download";
                            if (tvSettingsFolderValue != null) {
                                tvSettingsFolderValue.setText(outputFolderPath);
                            }
                            if (prefs != null) {
                                prefs.edit().putString("output_folder", outputFolderPath).apply();
                            }
                            Toast.makeText(MainActivity.this, "Reset to /sdcard/Download", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        } catch (Throwable t) {
            setStatus("Settings error: " + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    private int getDialogThemeRes() {
        return isDarkThemeActive()
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
    }

    private void styleDialogContent(View root) {
        if (root == null) return;
        boolean dark = isDarkThemeActive();
        int bg = dark ? Color.parseColor("#141821") : Color.parseColor("#FFFFFF");
        int fg = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
        int muted = dark ? Color.parseColor("#94A3B8") : Color.parseColor("#475569");
        root.setBackgroundColor(bg);
        if (root instanceof TextView) {
            TextView tv = (TextView) root;
            tv.setTextColor(fg);
            if (root instanceof EditText) {
                ((EditText) root).setHintTextColor(muted);
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                styleDialogContent(vg.getChildAt(i));
            }
        }
    }

    private void showDownloadOptionsDialog() {
        try {
            LinearLayout container = new LinearLayout(MainActivity.this);
            container.setOrientation(LinearLayout.VERTICAL);
            int pad = (int) (18 * getResources().getDisplayMetrics().density);
            container.setPadding(pad, pad, pad, pad / 2);

            final android.widget.CheckBox cbRetry = new android.widget.CheckBox(MainActivity.this);
            cbRetry.setText("Retry once automatically on failure");
            cbRetry.setChecked(autoRetryEnabled);
            container.addView(cbRetry);

            final android.widget.CheckBox cbClean = new android.widget.CheckBox(MainActivity.this);
            cbClean.setText("Clean up partial (.part/.ytdl) files");
            cbClean.setChecked(cleanupTempEnabled);
            container.addView(cbClean);

            styleDialogContent(container);

            AlertDialog dialog = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                    .setTitle("Download Options")
                    .setView(container)
                    .setPositiveButton("Save", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int which) {
                            autoRetryEnabled = cbRetry.isChecked();
                            cleanupTempEnabled = cbClean.isChecked();
                            if (prefs != null) {
                                prefs.edit()
                                        .putBoolean("auto_retry_once", autoRetryEnabled)
                                        .putBoolean("cleanup_temp_files", cleanupTempEnabled)
                                        .apply();
                            }
                            Toast.makeText(MainActivity.this, "Download options saved", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .create();
            dialog.show();
            styleDialogContent(dialog.findViewById(android.R.id.content));
        } catch (Throwable t) {
            setStatus("Options error: " + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    private void showSaveFolderDialog() {
        try {
            final String[] pickedHolder = new String[]{outputFolderPath};
            LinearLayout container = new LinearLayout(MainActivity.this);
            container.setOrientation(LinearLayout.VERTICAL);
            int pad = (int) (18 * getResources().getDisplayMetrics().density);
            container.setPadding(pad, pad, pad, pad / 2);

            TextView label = new TextView(MainActivity.this);
            label.setText("Save Folder (browse into any subfolder):");
            label.setTextSize(13f);
            label.setPadding(0, 0, 0, 6);
            container.addView(label);

            tvSettingsFolderValue = new TextView(MainActivity.this);
            tvSettingsFolderValue.setText(pickedHolder[0]);
            tvSettingsFolderValue.setTextSize(14f);
            tvSettingsFolderValue.setPadding(0, 0, 0, 12);
            container.addView(tvSettingsFolderValue);

            Button btnBrowse = new Button(MainActivity.this);
            btnBrowse.setText("Browse Folders");
            btnBrowse.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    File startDir = new File(pickedHolder[0]);
                    if (!startDir.exists()) startDir = new File("/sdcard/Download");
                    openFolderBrowser(startDir, pickedHolder);
                }
            });
            container.addView(btnBrowse);

            styleDialogContent(container);

            AlertDialog dialog = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                    .setTitle("Save Folder")
                    .setView(container)
                    .setPositiveButton("Save", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int which) {
                            String chosen = pickedHolder[0];
                            if (chosen == null || chosen.trim().isEmpty()) chosen = outputFolderPath;
                            outputFolderPath = chosen.trim();
                            File outF = new File(outputFolderPath);
                            if (!outF.exists()) outF.mkdirs();
                            if (prefs != null) {
                                prefs.edit().putString("output_folder", outputFolderPath).apply();
                            }
                            Toast.makeText(MainActivity.this, "Saved -> " + outputFolderPath, Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNeutralButton("Reset Default", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int which) {
                            outputFolderPath = "/sdcard/Download";
                            if (tvSettingsFolderValue != null) {
                                tvSettingsFolderValue.setText(outputFolderPath);
                            }
                            if (prefs != null) {
                                prefs.edit().putString("output_folder", outputFolderPath).apply();
                            }
                            Toast.makeText(MainActivity.this, "Reset to /sdcard/Download", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .create();
            dialog.show();
        } catch (Throwable t) {
            setStatus("Save folder error: " + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    private void showThemeDialog() {
        try {
            final String[] modes = new String[]{"System Default", "Light", "Dark"};
            final int current = getSavedThemeMode();
            final int[] selected = new int[]{current};

            AlertDialog dialog = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                    .setTitle("Theme")
                    .setSingleChoiceItems(modes, current, new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int which) {
                            selected[0] = which;
                        }
                    })
                    .setPositiveButton("Apply", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int which) {
                            applyThemeMode(selected[0]);
                            applyAdaptivePalette();
                            Toast.makeText(MainActivity.this, "Theme: " + modes[selected[0]], Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .create();
            dialog.show();
        } catch (Throwable t) {
            setStatus("Theme error: " + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    private void updateYtDlpPlugin() {
        if (isDownloading.get()) {
            showOptionMismatchDialog(
                    "Download in Progress",
                    "• Issue: A download is currently running.\n"
                            + "• How to fix: Wait for the current download to finish, then tap Update Plugin."
            );
            return;
        }
        if (!isUpdatingPlugin.compareAndSet(false, true)) {
            showOptionMismatchDialog(
                    "Plugin Update Already Running",
                    "• Issue: A plugin update is already in progress.\n"
                            + "• How to fix: Wait for the current update to finish before starting another one."
            );
            return;
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (!isFinishing() && !isDestroyed() && btnDownload != null) {
                    btnDownload.setEnabled(false);
                }
            }
        });
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
        setStatus("Updating yt-dlp plugin...");
        appendLog("Checking latest yt-dlp source release...");
        executor.execute(new Runnable() {
            @Override
            public void run() {
                File sitePkg = new File(getFilesDir(), "py/lib/python3.14/site-packages");
                File targetPkg = new File(sitePkg, "yt_dlp");
                File tmpZip = new File(getCacheDir(), "yt_dlp_update.zip");
                HttpURLConnection conn = null;
                try {
                    if (!sitePkg.exists()) {
                        sitePkg.mkdirs();
                    }
                    URL url = new URL("https://github.com/yt-dlp/yt-dlp/archive/refs/heads/master.zip");
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(30000);
                    conn.setRequestProperty("User-Agent", "MediaGrabber-Android");
                    int code = conn.getResponseCode();
                    if (code != HttpURLConnection.HTTP_OK) {
                        throw new Exception("HTTP " + code + " downloading yt-dlp update");
                    }
                    try (java.io.InputStream in = conn.getInputStream();
                         java.io.FileOutputStream out = new java.io.FileOutputStream(tmpZip)) {
                        byte[] buf = new byte[8192];
                        int n;
                        long total = 0;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                            total += n;
                        }
                        appendLog("Downloaded yt-dlp package (" + (total / 1024) + " KB)");
                    }

                    File stagedDir = new File(getCacheDir(), "yt_dlp_extracted");
                    deletePluginRecursive(stagedDir);
                    stagedDir.mkdirs();

                    try (ZipInputStream zis = new ZipInputStream(new java.io.BufferedInputStream(new java.io.FileInputStream(tmpZip)))) {
                        ZipEntry entry;
                        byte[] buf = new byte[8192];
                        while ((entry = zis.getNextEntry()) != null) {
                            String name = entry.getName();
                            int slash = name.indexOf('/');
                            String inner = slash >= 0 ? name.substring(slash + 1) : name;
                            if (!inner.startsWith("yt_dlp/")) {
                                zis.closeEntry();
                                continue;
                            }
                            File outFile = new File(stagedDir, inner);
                            String canonBase = stagedDir.getCanonicalPath();
                            String canonOut = outFile.getCanonicalPath();
                            if (!canonOut.startsWith(canonBase + File.separator) && !canonOut.equals(canonBase)) {
                                throw new SecurityException("Blocked zip path traversal: " + inner);
                            }
                            if (entry.isDirectory()) {
                                outFile.mkdirs();
                            } else {
                                File parent = outFile.getParentFile();
                                if (parent != null && !parent.exists()) parent.mkdirs();
                                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(outFile)) {
                                    int len;
                                    while ((len = zis.read(buf)) > 0) {
                                        fos.write(buf, 0, len);
                                    }
                                }
                            }
                            zis.closeEntry();
                        }
                    }

                    File extractedYtDlp = new File(stagedDir, "yt_dlp");
                    if (!extractedYtDlp.exists() || !extractedYtDlp.isDirectory()) {
                        throw new Exception("yt_dlp folder missing inside downloaded archive");
                    }

                    deletePluginRecursive(targetPkg);
                    copyRecursive(extractedYtDlp, targetPkg);
                    deletePluginRecursive(stagedDir);
                    if (tmpZip.exists()) tmpZip.delete();

                    appendLog("yt-dlp plugin updated at: " + targetPkg.getAbsolutePath());
                    setStatus("yt-dlp plugin updated!");
                } catch (Exception e) {
                    appendLog("Plugin update failed: " + e.getMessage());
                    setStatus("Plugin update failed: " + e.getMessage());
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }
        });
    
                } finally {
                    isUpdatingPlugin.set(false);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!isFinishing() && !isDestroyed() && btnDownload != null && !isDownloading.get()) {
                                btnDownload.setEnabled(true);
                            }
                        }
                    });
                }
            }
        });
    }

    private void deletePluginRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deletePluginRecursive(c);
            }
        }
        f.delete();
    }

    private void copyRecursive(File srcDir, File dstDir) throws Exception {
        if (srcDir.isDirectory()) {
            if (!dstDir.exists()) dstDir.mkdirs();
            File[] children = srcDir.listFiles();
            if (children != null) {
                for (File c : children) {
                    copyRecursive(c, new File(dstDir, c.getName()));
                }
            }
        } else {
            File parent = dstDir.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            try (java.io.InputStream in = new java.io.FileInputStream(srcDir);
                 java.io.OutputStream out = new java.io.FileOutputStream(dstDir)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
            }
        }
    }

    private void showRuntimeInfoDialog() {
        String nativeDir = getApplicationInfo().nativeLibraryDir;
        boolean hasPyBin = new File(nativeDir, "libpybin.so").exists();
        boolean hasFfmpeg = new File(nativeDir, "libffmpeg.so").exists();
        boolean hasPyDir = new File(getFilesDir(), "py/lib/python3.14/site-packages/yt_dlp").exists();
        boolean hasCerts = new File(getFilesDir(), "cacert.pem").exists();
        String info = "Mode: Standalone (No Root / No Termux)\n"
                + "Python 3.14 binary (libpybin.so): " + (hasPyBin ? "OK" : "Missing") + "\n"
                + "FFmpeg (libffmpeg.so): " + (hasFfmpeg ? "OK" : "Missing") + "\n"
                + "yt_dlp runtime extracted: " + (hasPyDir ? "OK" : "Pending first run") + "\n"
                + "CA bundle (cacert.pem): " + (hasCerts ? "OK" : "Missing");
        new AlertDialog.Builder(this)
                .setTitle("Runtime Info")
                .setMessage(info)
                .setPositiveButton("OK", null)
                .show();
    }

}
