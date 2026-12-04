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
import android.widget.ImageView;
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
    private ImageView ivFormatIcon;
    private ImageView ivHeaderAppIcon;
    private TextView tvPresetInfo, tvQualityLabel, tvStatus;
    private Button btnExit, btnUsePreset, btnSavePreset, btnClearPreset;
    private Button btnMenu, btnDownloads;
    private final StringBuilder engineLogs = new StringBuilder();
    private SharedPreferences prefs;
    private boolean autoRetryEnabled = true;
    private boolean cleanupTempEnabled = true;
    private String outputFolderPath = "/sdcard/Download";
    private static final int REQ_PICK_FOLDER = 4091;
    private TextView tvSettingsFolderValue;

    private Button btnFormatMp3, btnFormatMp4, btnQual1, btnQual2, btnQual3, btnDownload;
    private CheckBox cbTrim, cbTrimToEnd;
    private CheckBox cbEmbedTitle, cbEmbedArtist, cbEmbedDate, cbEmbedSourceLink, cbEmbedThumbnail;
    private boolean embedTitleEnabled = true;
    private boolean embedArtistEnabled = true;
    private boolean embedDateEnabled = true;
    private boolean embedSourceLinkEnabled = false;
    private boolean embedThumbnailEnabled = true;

    // Defaults: MP3 (1), Best (1), Trim off
    private final AtomicBoolean isUpdatingPlugin = new AtomicBoolean(false);
    private final AtomicBoolean isDownloading = new AtomicBoolean(false);
    private int selectedFormat = 1;
    private int selectedQuality = 1;
    private int currentStep = 1;

    private ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        applyThemeMode(getSavedThemeMode());
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        applyAdaptivePalette();
        updateFormatHeaderIcon();
        ensureExecutorActive();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    ensureBundledEngine();
                } catch (Throwable ignored) {
                }
            }
        });
        prefs = getSharedPreferences("mediagrabber_prefs", MODE_PRIVATE);
        autoRetryEnabled = prefs.getBoolean("auto_retry_once", true);
        outputFolderPath = prefs.getString("output_folder", outputFolderPath);
        cleanupTempEnabled = prefs.getBoolean("cleanup_temp_files", true);
        embedTitleEnabled = prefs.getBoolean("embed_title", true);
        embedArtistEnabled = prefs.getBoolean("embed_artist", true);
        embedDateEnabled = prefs.getBoolean("embed_date", true);
        embedSourceLinkEnabled = prefs.getBoolean("embed_source_link", false);
        embedThumbnailEnabled = prefs.getBoolean("embed_thumbnail", true);
        btnMenu = findViewById(R.id.btnMenu);
        btnDownloads = findViewById(R.id.btnDownloads);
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
        Button btnSupportedLinks = findViewById(R.id.btnSupportedLinks);
        if (btnSupportedLinks != null) {
            applyTapAnimation(btnSupportedLinks);
        btnSupportedLinks.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showSupportedLinksDialog();
                }
            });
        }
        tvPresetInfo = findViewById(R.id.tvPresetInfo);
        btnUsePreset = findViewById(R.id.btnUsePreset);
        btnSavePreset = findViewById(R.id.btnSavePreset);
        btnClearPreset = findViewById(R.id.btnClearPreset);
        btnFormatMp3 = findViewById(R.id.btnFormatMp3);
        ivFormatIcon = findViewById(R.id.ivFormatIcon);
        ivHeaderAppIcon = findViewById(R.id.ivHeaderAppIcon);
        btnFormatMp4 = findViewById(R.id.btnFormatMp4);
        tvQualityLabel = findViewById(R.id.tvQualityLabel);
        btnQual1 = findViewById(R.id.btnQual1);
        btnQual2 = findViewById(R.id.btnQual2);
        btnQual3 = findViewById(R.id.btnQual3);
        cbTrim = findViewById(R.id.cbTrim);
        cbTrimToEnd = findViewById(R.id.cbTrimToEnd);
        setupTrimToEndControls();
        cbEmbedTitle = findViewById(R.id.cbEmbedTitle);
        cbEmbedArtist = findViewById(R.id.cbEmbedArtist);
        cbEmbedDate = findViewById(R.id.cbEmbedDate);
        cbEmbedSourceLink = findViewById(R.id.cbEmbedSourceLink);
        cbEmbedThumbnail = findViewById(R.id.cbEmbedThumbnail);
        bindEmbedToggle(cbEmbedTitle, "embed_title", embedTitleEnabled);
        bindEmbedToggle(cbEmbedArtist, "embed_artist", embedArtistEnabled);
        bindEmbedToggle(cbEmbedDate, "embed_date", embedDateEnabled);
        bindEmbedToggle(cbEmbedSourceLink, "embed_source_link", embedSourceLinkEnabled);
        bindEmbedToggle(cbEmbedThumbnail, "embed_thumbnail", embedThumbnailEnabled);
        etStartTime = findViewById(R.id.etStartTime);
        etEndTime = findViewById(R.id.etEndTime);
        setupTimeDialField(etStartTime, "Start Time", "00:00:00");
        setupTimeDialField(etEndTime, "End Time", "00:00:30");
        btnDownload = findViewById(R.id.btnDownload);
        centerButtonIconAndText(btnDownload, R.drawable.ic_download, "Download Now");
        tvStatus = findViewById(R.id.tvStatus);
        applyAdaptivePalette();
        maybePromptFirstLaunchPluginUpdate();
    }

    private void setupListeners() {
        btnExit.setOnClickListener(new android.view.View.OnClickListener() { @Override public void onClick(android.view.View v) { finishAffinity(); } });
        btnFormatMp3.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
            selectedFormat = 1;
            updateFormatHeaderIcon();
            selectedQuality = 1;
            currentStep = 2;
            updateSelectionUI();
            }
        });

        btnFormatMp4.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
            selectedFormat = 2;
            updateFormatHeaderIcon();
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
                    .putBoolean("trim_to_end", cbTrimToEnd != null && cbTrimToEnd.isChecked())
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
            boolean savedTrim = prefs.getBoolean("trim", false);
            boolean savedTrimToEnd = prefs.getBoolean("trim_to_end", false);
            cbTrim.setChecked(savedTrim || savedTrimToEnd);
            if (cbTrimToEnd != null) cbTrimToEnd.setChecked(savedTrimToEnd);
            updateTrimEndFieldState();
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

        if (btnDownloads != null) {
            applyTapAnimation(btnDownloads);
            btnDownloads.setOnClickListener(new android.view.View.OnClickListener() {
                @Override
                public void onClick(android.view.View v) {
                    showDownloadedFilesDialog();
                }
            });
        }
        applyTapAnimation(btnDownload);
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
        if (btnFormatMp3 == null || btnFormatMp4 == null || btnQual1 == null || btnQual2 == null || btnQual3 == null) {
            return;
        }
        boolean mp3Selected = (selectedFormat == 1);
        boolean mp4Selected = (selectedFormat == 2);
        btnFormatMp3.setSelected(mp3Selected);
        btnFormatMp4.setSelected(mp4Selected);
        styleOptionButton(btnFormatMp3, mp3Selected);
        styleOptionButton(btnFormatMp4, mp4Selected);

        if (tvQualityLabel != null) {
            if (selectedFormat == 1) {
                tvQualityLabel.setText("Audio Quality (Step " + currentStep + "/3)");
            } else {
                tvQualityLabel.setText("Video Quality (Step " + currentStep + "/3)");
            }
        }
        if (selectedFormat == 1) {
            btnQual1.setText("Best");
            btnQual2.setText("192k");
            btnQual3.setText("128k");
        } else {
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
        String storageIssue = checkOutputFolderAndStorage();
        if (storageIssue != null) {
            showOptionMismatchDialog("Storage Check Failed", storageIssue);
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

        final boolean trimToEnd = (cbTrimToEnd != null && cbTrimToEnd.isChecked());
        final boolean trimEnabled = cbTrim.isChecked() || trimToEnd;
        final String startTime = etStartTime.getText().toString().trim();
        final String endTime = trimToEnd ? "" : etEndTime.getText().toString().trim();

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

                String checkAdvice = validateOptionsAgainstVideo(url, trimEnabled, trimToEnd, startTime, endTime);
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

            List<String> cmd = buildYtDlpCommand(url, outDir, trimEnabled, trimToEnd, startTime, endTime);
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
        return validateOptionsAgainstVideo(url, trimEnabled, false, startTime, endTime);
    }

    private String validateOptionsAgainstVideo(String url, boolean trimEnabled, boolean trimToEnd, String startTime, String endTime) {
        long sSec = parseHmsToSeconds(startTime);
        long eSec = parseHmsToSeconds(endTime);
        if (trimEnabled && !trimToEnd && eSec <= sSec) {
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
                if (!trimToEnd && eSec > durationSec) {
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
        return buildYtDlpCommand(url, outDir, trim, false, start, end);
    }

    private List<String> buildYtDlpCommand(String url, File outDir, boolean trim, boolean trimToEnd, String start, String end) {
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
        if (trim && start != null && !start.isEmpty()) {
            if (trimToEnd) {
                args.add("--download-sections");
                args.add("*" + start + "-inf");
                args.add("--force-keyframes-at-cuts");
            } else if (end != null && !end.isEmpty()) {
                args.add("--download-sections");
                args.add("*" + start + "-" + end);
                args.add("--force-keyframes-at-cuts");
            }
        }
        args.add("--no-mtime");
        appendEmbedMetadataArgs(args);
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
        File marker = new File(pyRoot, ".extracted_v2");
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
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(999f);
        if (selected) {
            gd.setColor(dark ? Color.parseColor("#2563EB") : Color.parseColor("#2563EB"));
            gd.setStroke(1, dark ? Color.parseColor("#93C5FD") : Color.parseColor("#1D4ED8"));
            b.setBackground(gd);
            b.setTextColor(Color.parseColor("#FFFFFF"));
        } else {
            gd.setColor(dark ? Color.parseColor("#1E2533") : Color.parseColor("#EEF2F8"));
            gd.setStroke(1, dark ? Color.parseColor("#2C3548") : Color.parseColor("#DCE3EE"));
            b.setBackground(gd);
            b.setTextColor(dark ? Color.parseColor("#CBD5E1") : Color.parseColor("#1E293B"));
        }
    }

    private void applyAdaptivePalette() {
        boolean dark = isDarkThemeActive();
        int bgColor = dark ? Color.parseColor("#0E1117") : Color.parseColor("#F3F6FB");
        int cardColor = dark ? Color.parseColor("#161B24") : Color.parseColor("#FFFFFF");
        int borderColor = dark ? Color.parseColor("#232B3A") : Color.parseColor("#E2E8F0");
        int textPrimary = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
        int textMuted = dark ? Color.parseColor("#94A3B8") : Color.parseColor("#64748B");
        int btnBgColor = dark ? Color.parseColor("#1E2533") : Color.parseColor("#EEF2F8");
        int accentColor = dark ? Color.parseColor("#2563EB") : Color.parseColor("#2563EB");

        updateFormatHeaderIcon();
        View contentRoot = findViewById(android.R.id.content);
        if (contentRoot != null) {
            contentRoot.setBackgroundColor(bgColor);
            if (contentRoot instanceof ViewGroup && ((ViewGroup) contentRoot).getChildCount() > 0) {
                View mainChild = ((ViewGroup) contentRoot).getChildAt(0);
                mainChild.setBackgroundColor(bgColor);
                styleViewTree(mainChild, cardColor, borderColor, textPrimary, textMuted, btnBgColor, accentColor, dark, true);
            }
        }
        if (btnDownload != null) {
            GradientDrawable ctaBg = new GradientDrawable();
            ctaBg.setCornerRadius(999f);
            ctaBg.setColor(accentColor);
            ctaBg.setStroke(1, dark ? Color.parseColor("#60A5FA") : Color.parseColor("#1D4ED8"));
            btnDownload.setBackground(ctaBg);
            btnDownload.setText("Download Now");
            btnDownload.setTextColor(Color.parseColor("#FFFFFF"));
            btnDownload.setAllCaps(false);
            centerButtonIconAndText(btnDownload, R.drawable.ic_download, "Download Now");
        }
        if (tvStatus != null) {
            tvStatus.setTextColor(dark ? Color.parseColor("#CBD5E1") : Color.parseColor("#334155"));
            GradientDrawable badge = new GradientDrawable();
            badge.setColor(dark ? Color.parseColor("#141922") : Color.parseColor("#E9EEF5"));
            badge.setStroke(1, borderColor);
            badge.setCornerRadius(32f);
            tvStatus.setBackground(badge);
        }
        updateSelectionUI();
        updateTrimEndFieldState();
    }

    private void styleViewTree(View v, int cardColor, int borderColor, int textPrimary, int textMuted, int btnBgColor, int accentColor, boolean dark, boolean isRoot) {
        if (!isRoot && v instanceof LinearLayout && v.getBackground() != null) {
            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setColor(cardColor);
            cardBg.setStroke(1, borderColor);
            cardBg.setCornerRadius(48f);
            v.setBackground(cardBg);
        }
        if (v instanceof EditText) {
            EditText et = (EditText) v;
            et.setTextColor(textPrimary);
            et.setHintTextColor(textMuted);
            GradientDrawable etBg = new GradientDrawable();
            etBg.setColor(dark ? Color.parseColor("#11161F") : Color.parseColor("#F1F5F9"));
            etBg.setStroke(1, borderColor);
            etBg.setCornerRadius(999f);
            et.setBackground(etBg);
        } else if (v instanceof Button) {
            Button b = (Button) v;
            if (b == btnDownload) {
                return;
            }
            if (b == btnFormatMp3 || b == btnFormatMp4 || b == btnQual1 || b == btnQual2 || b == btnQual3) {
                styleOptionButton(b, b.isSelected());
                return;
            }
            boolean isSecondaryAction = (b == btnExit || b == btnMenu || b == btnUsePreset || b == btnSavePreset || b == btnClearPreset);
            GradientDrawable bBg = new GradientDrawable();
            bBg.setCornerRadius(999f);
            bBg.setColor(isSecondaryAction
                    ? (dark ? Color.parseColor("#1C2331") : Color.parseColor("#EEF2F8"))
                    : btnBgColor);
            bBg.setStroke(1, borderColor);
            b.setBackground(bBg);
            if (b == btnExit) {
                b.setTextColor(dark ? Color.parseColor("#FCA5A5") : Color.parseColor("#DC2626"));
            } else if (b == btnUsePreset) {
                b.setTextColor(dark ? Color.parseColor("#93C5FD") : Color.parseColor("#2563EB"));
            } else if (b == btnClearPreset) {
                b.setTextColor(textMuted);
            } else {
                b.setTextColor(textPrimary);
            }
        } else if (v instanceof CheckBox) {
            CheckBox cb = (CheckBox) v;
            cb.setTextColor(textPrimary);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                cb.setButtonTintList(android.content.res.ColorStateList.valueOf(
                        dark ? Color.parseColor("#60A5FA") : Color.parseColor("#2563EB")
                ));
            }
        } else if (v instanceof TextView) {
            TextView tv = (TextView) v;
            String t = tv.getText() != null ? tv.getText().toString() : "";
            boolean isHeaderTitle = "Media Grabber".equals(t);
            boolean isSectionLabel = "Target Link".equals(t) || "Output Format".equals(t) || "Trim Range".equals(t)
                    || t.startsWith("Audio Quality") || t.startsWith("Video Quality")
                    || "Embed in Downloaded File".equals(t) || "Audio & video extractor".equals(t);
            if (isHeaderTitle) {
                tv.setTextColor(textPrimary);
            } else if (isSectionLabel || t.startsWith("Preset:")) {
                tv.setTextColor(textMuted);
            } else {
                tv.setTextColor(textPrimary);
            }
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
        final boolean dark = isDarkThemeActive();
        final int cardBg = dark ? Color.parseColor("#181E29") : Color.parseColor("#FFFFFF");
        final int rowBg = dark ? Color.parseColor("#212938") : Color.parseColor("#F1F5F9");
        final int border = dark ? Color.parseColor("#2D374B") : Color.parseColor("#E2E8F0");
        final int fg = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
        final int muted = dark ? Color.parseColor("#94A3B8") : Color.parseColor("#64748B");
        final float density = getResources().getDisplayMetrics().density;

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * density);
        sheet.setPadding(pad, pad, pad, pad);
        GradientDrawable sheetShape = new GradientDrawable();
        sheetShape.setColor(cardBg);
        sheetShape.setStroke(1, border);
        sheetShape.setCornerRadius(24f * density);
        sheet.setBackground(sheetShape);

        TextView titleTv = new TextView(this);
        titleTv.setText("Tools & Preferences");
        titleTv.setTextColor(fg);
        titleTv.setTextSize(17f);
        titleTv.setTypeface(null, android.graphics.Typeface.BOLD);
        sheet.addView(titleTv);

        TextView subTv = new TextView(this);
        subTv.setText("Logs, output folder, engine updates, and theme");
        subTv.setTextColor(muted);
        subTv.setTextSize(12f);
        subTv.setPadding(0, (int) (4 * density), 0, (int) (14 * density));
        sheet.addView(subTv);

        final AlertDialog[] holder = new AlertDialog[1];
        Object[][] items = new Object[][]{
                new Object[]{"Logs", "View yt-dlp & ffmpeg execution output", 2},
                new Object[]{"Download Options", "Auto-retry & temp cleanup settings", 3},
                new Object[]{"Save Folder", "Current: " + outputFolderPath, 4},
                new Object[]{"Runtime Info", "Engine & storage environment details", 5},
                new Object[]{"Update Plugin", "Fetch latest yt-dlp source release", 6},
                new Object[]{"Theme", "System, Light, or Dark appearance", 7},
                new Object[]{"Report Bugs / Feedback", "Send bugs, feedback & logs to mildgamer5308@gmail.com", 8},
                new Object[]{"Created By", "Crafted by MiLDy • Media Grabber", 9},
                new Object[]{"About This App", "Creator info, app purpose & how to download", 10}
        };

        for (int i = 0; i < items.length; i++) {
            final int actionId = (Integer) items[i][2];
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setClickable(true);
            row.setFocusable(true);
            int rPadH = (int) (14 * density);
            int rPadV = (int) (11 * density);
            row.setPadding(rPadH, rPadV, rPadH, rPadV);

            GradientDrawable rowShape = new GradientDrawable();
            rowShape.setColor(rowBg);
            rowShape.setStroke(1, border);
            rowShape.setCornerRadius(16f * density);
            row.setBackground(rowShape);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.bottomMargin = (int) (8 * density);
            row.setLayoutParams(lp);

            TextView label = new TextView(this);
            label.setText((String) items[i][0]);
            label.setTextColor(actionId == 6 ? Color.parseColor("#60A5FA") : fg);
            label.setTextSize(14f);
            label.setTypeface(null, android.graphics.Typeface.BOLD);
            row.addView(label);

            TextView desc = new TextView(this);
            desc.setText((String) items[i][1]);
            desc.setTextColor(muted);
            desc.setTextSize(11.5f);
            desc.setPadding(0, (int) (2 * density), 0, 0);
            row.addView(desc);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (holder[0] != null) holder[0].dismiss();
                    switch (actionId) {
                        case 2:
                            showLogsDialog();
                            break;
                        case 3:
                            showDownloadOptionsDialog();
                            break;
                        case 4:
                            showSaveFolderDialog();
                            break;
                        case 5:
                            showRuntimeInfoDialog();
                            break;
                        case 6:
                            updateYtDlpPlugin();
                            break;
                        case 7:
                            showThemeDialog();
                            break;
                        case 8:
                            showReportBugDialog();
                            break;
                        case 9:
                            showCreatorInfoDialog();
                            break;
                        case 10:
                            showAboutAppDialog();
                            break;
                    }
                }
            });
            sheet.addView(row);
        }

        AlertDialog dialog = new AlertDialog.Builder(this, getDialogThemeRes())
                .setView(sheet)
                .setNegativeButton("Close", null)
                .create();
        holder[0] = dialog;
        polishDialogWindow(dialog, sheet);
        dialog.show();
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

        final boolean dark = isDarkThemeActive();
        final int cardBg = dark ? Color.parseColor("#161C26") : Color.parseColor("#FFFFFF");
        final int chipBg = dark ? Color.parseColor("#1F2838") : Color.parseColor("#F1F5F9");
        final int rowBg = dark ? Color.parseColor("#1D2533") : Color.parseColor("#F8FAFC");
        final int border = dark ? Color.parseColor("#2B364A") : Color.parseColor("#E2E8F0");
        final int fg = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
        final int muted = dark ? Color.parseColor("#94A3B8") : Color.parseColor("#64748B");
        final int accent = Color.parseColor("#2563EB");
        final float density = getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * density);
        root.setPadding(pad, pad, pad, (int) (10 * density));
        GradientDrawable rootShape = new GradientDrawable();
        rootShape.setColor(cardBg);
        rootShape.setStroke(1, border);
        rootShape.setCornerRadius(24f * density);
        root.setBackground(rootShape);

        TextView heading = new TextView(this);
        heading.setText("Choose Save Folder");
        heading.setTextColor(fg);
        heading.setTextSize(17f);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(heading);

        TextView pathChip = new TextView(this);
        pathChip.setText(dir.getAbsolutePath());
        pathChip.setTextColor(dark ? Color.parseColor("#93C5FD") : Color.parseColor("#1D4ED8"));
        pathChip.setTextSize(12f);
        int cPadH = (int) (12 * density);
        int cPadV = (int) (8 * density);
        pathChip.setPadding(cPadH, cPadV, cPadH, cPadV);
        GradientDrawable chipShape = new GradientDrawable();
        chipShape.setColor(chipBg);
        chipShape.setStroke(1, border);
        chipShape.setCornerRadius(14f * density);
        pathChip.setBackground(chipShape);
        LinearLayout.LayoutParams pathLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        pathLp.topMargin = (int) (8 * density);
        pathLp.bottomMargin = (int) (10 * density);
        pathChip.setLayoutParams(pathLp);
        root.addView(pathChip);

        final AlertDialog[] holder = new AlertDialog[1];

        if (!"/sdcard".equals(dir.getAbsolutePath()) && dir.getParentFile() != null) {
            TextView upBtn = new TextView(this);
            upBtn.setText("↑  Back to Parent Folder");
            upBtn.setTextColor(fg);
            upBtn.setTextSize(13f);
            upBtn.setTypeface(null, android.graphics.Typeface.BOLD);
            upBtn.setClickable(true);
            upBtn.setFocusable(true);
            upBtn.setPadding((int) (14 * density), (int) (10 * density), (int) (14 * density), (int) (10 * density));
            GradientDrawable upShape = new GradientDrawable();
            upShape.setColor(chipBg);
            upShape.setStroke(1, border);
            upShape.setCornerRadius(14f * density);
            upBtn.setBackground(upShape);
            LinearLayout.LayoutParams upLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            upLp.bottomMargin = (int) (8 * density);
            upBtn.setLayoutParams(upLp);
            upBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (holder[0] != null) holder[0].dismiss();
                    openFolderBrowser(dir.getParentFile(), pickedHolder);
                }
            });
            root.addView(upBtn);
        }

        ScrollView listScroll = new ScrollView(this);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (int) (260 * density)
        );
        listScroll.setLayoutParams(scrollLp);

        LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);

        if (subDirs.isEmpty()) {
            TextView emptyTv = new TextView(this);
            emptyTv.setText("No subfolders inside this directory.");
            emptyTv.setTextColor(muted);
            emptyTv.setTextSize(13f);
            emptyTv.setPadding((int) (8 * density), (int) (16 * density), (int) (8 * density), (int) (16 * density));
            listBox.addView(emptyTv);
        } else {
            android.graphics.drawable.Drawable folderIcon = getResources().getDrawable(R.drawable.ic_folder);
            for (int i = 0; i < subDirs.size(); i++) {
                final File sub = subDirs.get(i);
                LinearLayout folderRow = new LinearLayout(this);
                folderRow.setOrientation(LinearLayout.HORIZONTAL);
                folderRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
                folderRow.setClickable(true);
                folderRow.setFocusable(true);
                folderRow.setPadding((int) (12 * density), (int) (10 * density), (int) (12 * density), (int) (10 * density));
                GradientDrawable fShape = new GradientDrawable();
                fShape.setColor(rowBg);
                fShape.setStroke(1, border);
                fShape.setCornerRadius(14f * density);
                folderRow.setBackground(fShape);

                LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                fLp.bottomMargin = (int) (6 * density);
                folderRow.setLayoutParams(fLp);

                android.widget.ImageView iconView = new android.widget.ImageView(this);
                if (folderIcon != null && folderIcon.getConstantState() != null) {
                    iconView.setImageDrawable(folderIcon.getConstantState().newDrawable().mutate());
                }
                LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(
                        (int) (20 * density),
                        (int) (20 * density)
                );
                icLp.rightMargin = (int) (12 * density);
                iconView.setLayoutParams(icLp);
                folderRow.addView(iconView);

                TextView nameTv = new TextView(this);
                nameTv.setText(sub.getName());
                nameTv.setTextColor(fg);
                nameTv.setTextSize(14f);
                folderRow.addView(nameTv);

                folderRow.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (holder[0] != null) holder[0].dismiss();
                        openFolderBrowser(sub, pickedHolder);
                    }
                });
                listBox.addView(folderRow);
            }
        }

        listScroll.addView(listBox);
        root.addView(listScroll);

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        actLp.topMargin = (int) (12 * density);
        actionRow.setLayoutParams(actLp);

        Button cancelBtn = new Button(this);
        cancelBtn.setText("Cancel");
        cancelBtn.setAllCaps(false);
        cancelBtn.setTextColor(muted);
        cancelBtn.setTextSize(13f);
        GradientDrawable cancelShape = new GradientDrawable();
        cancelShape.setColor(chipBg);
        cancelShape.setStroke(1, border);
        cancelShape.setCornerRadius(999f);
        cancelBtn.setBackground(cancelShape);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, (int) (42 * density), 1f);
        cLp.rightMargin = (int) (6 * density);
        cancelBtn.setLayoutParams(cLp);
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (holder[0] != null) holder[0].dismiss();
            }
        });
        actionRow.addView(cancelBtn);

        Button selectBtn = new Button(this);
        selectBtn.setText("Use This Folder");
        selectBtn.setAllCaps(false);
        selectBtn.setTextColor(Color.parseColor("#FFFFFF"));
        selectBtn.setTextSize(13f);
        selectBtn.setTypeface(null, android.graphics.Typeface.BOLD);
        GradientDrawable selShape = new GradientDrawable();
        selShape.setColor(accent);
        selShape.setCornerRadius(999f);
        selectBtn.setBackground(selShape);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, (int) (42 * density), 1.3f);
        sLp.leftMargin = (int) (6 * density);
        selectBtn.setLayoutParams(sLp);
        selectBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickedHolder[0] = dir.getAbsolutePath();
                if (tvSettingsFolderValue != null) {
                    tvSettingsFolderValue.setText(pickedHolder[0]);
                }
                if (holder[0] != null) holder[0].dismiss();
            }
        });
        actionRow.addView(selectBtn);

        root.addView(actionRow);

        AlertDialog dialog = new AlertDialog.Builder(this, getDialogThemeRes())
                .setView(root)
                .create();
        holder[0] = dialog;
        polishDialogWindow(dialog, root);
        dialog.show();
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
                ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert;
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

    private LinearLayout createRoundedCardShell(String titleText, String subtitleText, int accentHex) {
        boolean dark = isDarkThemeActive();
        int cardBg = dark ? Color.parseColor("#161C26") : Color.parseColor("#FFFFFF");
        int border = dark ? Color.parseColor("#2B364A") : Color.parseColor("#E2E8F0");
        int fg = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
        int muted = dark ? Color.parseColor("#94A3B8") : Color.parseColor("#64748B");
        float density = getResources().getDisplayMetrics().density;

        LinearLayout card = new LinearLayout(MainActivity.this);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * density);
        card.setPadding(pad, pad, pad, (int) (12 * density));

        GradientDrawable shape = new GradientDrawable();
        shape.setColor(cardBg);
        shape.setStroke(1, border);
        shape.setCornerRadius(24f * density);
        card.setBackground(shape);

        TextView titleTv = new TextView(MainActivity.this);
        titleTv.setText(titleText);
        titleTv.setTextColor(fg);
        titleTv.setTextSize(17f);
        titleTv.setTypeface(null, android.graphics.Typeface.BOLD);
        card.addView(titleTv);

        if (subtitleText != null && !subtitleText.isEmpty()) {
            TextView subTv = new TextView(MainActivity.this);
            subTv.setText(subtitleText);
            subTv.setTextColor(muted);
            subTv.setTextSize(12f);
            subTv.setPadding(0, (int) (4 * density), 0, (int) (12 * density));
            card.addView(subTv);
        }
        return card;
    }

    private void showDownloadOptionsDialog() {
        try {
            boolean dark = isDarkThemeActive();
            int fg = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
            int tint = dark ? Color.parseColor("#60A5FA") : Color.parseColor("#2563EB");
            float density = getResources().getDisplayMetrics().density;

            LinearLayout card = createRoundedCardShell(
                    "Download Options",
                    "Configure retry and temporary file cleanup",
                    0xFF60A5FA
            );

            final android.widget.CheckBox cbRetry = new android.widget.CheckBox(MainActivity.this);
            cbRetry.setText("Retry once automatically on failure");
            cbRetry.setChecked(autoRetryEnabled);
            cbRetry.setTextColor(fg);
            cbRetry.setTextSize(13.5f);
            cbRetry.setPadding(0, (int) (4 * density), 0, (int) (8 * density));
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                cbRetry.setButtonTintList(android.content.res.ColorStateList.valueOf(tint));
            }
            card.addView(cbRetry);

            final android.widget.CheckBox cbClean = new android.widget.CheckBox(MainActivity.this);
            cbClean.setText("Clean up partial (.part/.ytdl) files");
            cbClean.setChecked(cleanupTempEnabled);
            cbClean.setTextColor(fg);
            cbClean.setTextSize(13.5f);
            cbClean.setPadding(0, (int) (4 * density), 0, (int) (4 * density));
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                cbClean.setButtonTintList(android.content.res.ColorStateList.valueOf(tint));
            }
            card.addView(cbClean);

            AlertDialog dialog = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                    .setView(card)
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
            polishDialogWindow(dialog, card);
            dialog.show();
        } catch (Throwable t) {
            setStatus("Options error: " + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    private void showSaveFolderDialog() {
        try {
            final String[] pickedHolder = new String[]{outputFolderPath};
            boolean dark = isDarkThemeActive();
            int chipBg = dark ? Color.parseColor("#1F2838") : Color.parseColor("#F1F5F9");
            int border = dark ? Color.parseColor("#2B364A") : Color.parseColor("#E2E8F0");
            int pathFg = dark ? Color.parseColor("#93C5FD") : Color.parseColor("#1D4ED8");
            float density = getResources().getDisplayMetrics().density;

            LinearLayout card = createRoundedCardShell(
                    "Save Folder",
                    "Choose destination directory for downloads",
                    0xFF60A5FA
            );

            tvSettingsFolderValue = new TextView(MainActivity.this);
            tvSettingsFolderValue.setText(pickedHolder[0]);
            tvSettingsFolderValue.setTextColor(pathFg);
            tvSettingsFolderValue.setTextSize(12.5f);
            int pH = (int) (12 * density);
            int pV = (int) (10 * density);
            tvSettingsFolderValue.setPadding(pH, pV, pH, pV);
            GradientDrawable pathShape = new GradientDrawable();
            pathShape.setColor(chipBg);
            pathShape.setStroke(1, border);
            pathShape.setCornerRadius(14f * density);
            tvSettingsFolderValue.setBackground(pathShape);
            LinearLayout.LayoutParams pathLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            pathLp.bottomMargin = (int) (12 * density);
            tvSettingsFolderValue.setLayoutParams(pathLp);
            card.addView(tvSettingsFolderValue);

            Button btnBrowse = new Button(MainActivity.this);
            btnBrowse.setText("Browse Folders");
            btnBrowse.setAllCaps(false);
            btnBrowse.setTextColor(dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A"));
            btnBrowse.setTextSize(13f);
            GradientDrawable bShape = new GradientDrawable();
            bShape.setColor(chipBg);
            bShape.setStroke(1, border);
            bShape.setCornerRadius(999f);
            btnBrowse.setBackground(bShape);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (int) (42 * density)
            );
            btnBrowse.setLayoutParams(bLp);
            btnBrowse.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    File startDir = new File(pickedHolder[0]);
                    if (!startDir.exists()) startDir = new File("/sdcard/Download");
                    openFolderBrowser(startDir, pickedHolder);
                }
            });
            card.addView(btnBrowse);

            AlertDialog dialog = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                    .setView(card)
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
            polishDialogWindow(dialog, card);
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
            boolean dark = isDarkThemeActive();
            int rowBg = dark ? Color.parseColor("#1D2533") : Color.parseColor("#F8FAFC");
            int activeBg = dark ? Color.parseColor("#1E3A5F") : Color.parseColor("#DBEAFE");
            int border = dark ? Color.parseColor("#2B364A") : Color.parseColor("#E2E8F0");
            int activeBorder = dark ? Color.parseColor("#60A5FA") : Color.parseColor("#2563EB");
            int fg = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
            float density = getResources().getDisplayMetrics().density;

            LinearLayout card = createRoundedCardShell(
                    "Theme",
                    "Choose appearance mode",
                    0xFF60A5FA
            );

            final TextView[] optionViews = new TextView[modes.length];
            for (int i = 0; i < modes.length; i++) {
                final int idx = i;
                final TextView opt = new TextView(MainActivity.this);
                boolean isSel = (idx == selected[0]);
                opt.setText((isSel ? "●  " : "○  ") + modes[idx]);
                opt.setTextColor(isSel ? (dark ? Color.parseColor("#93C5FD") : Color.parseColor("#1D4ED8")) : fg);
                opt.setTextSize(14f);
                opt.setTypeface(null, isSel ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
                opt.setClickable(true);
                opt.setFocusable(true);
                opt.setPadding((int) (14 * density), (int) (11 * density), (int) (14 * density), (int) (11 * density));

                GradientDrawable optShape = new GradientDrawable();
                optShape.setColor(isSel ? activeBg : rowBg);
                optShape.setStroke(1, isSel ? activeBorder : border);
                optShape.setCornerRadius(14f * density);
                opt.setBackground(optShape);

                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                lp.bottomMargin = (int) (8 * density);
                opt.setLayoutParams(lp);
                optionViews[i] = opt;

                opt.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        selected[0] = idx;
                        boolean dNow = isDarkThemeActive();
                        for (int j = 0; j < optionViews.length; j++) {
                            boolean sel = (j == selected[0]);
                            optionViews[j].setText((sel ? "●  " : "○  ") + modes[j]);
                            optionViews[j].setTextColor(sel
                                    ? (dNow ? Color.parseColor("#93C5FD") : Color.parseColor("#1D4ED8"))
                                    : fg);
                            optionViews[j].setTypeface(null, sel ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
                            GradientDrawable g = new GradientDrawable();
                            g.setColor(sel ? activeBg : rowBg);
                            g.setStroke(1, sel ? activeBorder : border);
                            g.setCornerRadius(14f * density);
                            optionViews[j].setBackground(g);
                        }
                    }
                });
                card.addView(opt);
            }

            AlertDialog dialog = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                    .setView(card)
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
            polishDialogWindow(dialog, card);
            dialog.show();
        } catch (Throwable t) {
            setStatus("Theme error: " + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    private void maybePromptFirstLaunchPluginUpdate() {
        try {
            if (prefs == null) {
                prefs = getSharedPreferences("mediagrabber_prefs", MODE_PRIVATE);
            }
            final String key = "first_launch_plugin_update_prompted";
            if (prefs.getBoolean(key, false)) {
                return;
            }
            View root = findViewById(android.R.id.content);
            Runnable showPrompt = new Runnable() {
                @Override
                public void run() {
                    if (isFinishing() || isDestroyed()) return;
                    if (prefs.getBoolean(key, false)) return;
                    prefs.edit().putBoolean(key, true).apply();

                    LinearLayout card = createRoundedCardShell(
                            "Update Plugins",
                            "Get the latest extractor & runtime plugins for best compatibility",
                            0xFF2563EB
                    );
                    float density = getResources().getDisplayMetrics().density;
                    boolean dark = isDarkThemeActive();

                    TextView bodyTv = new TextView(MainActivity.this);
                    bodyTv.setText(
                            "Would you like to update your plugins (including yt-dlp) now before downloading?\n\n"
                                    + "You can also update anytime from the menu."
                    );
                    bodyTv.setTextColor(dark ? Color.parseColor("#E2E8F0") : Color.parseColor("#1E293B"));
                    bodyTv.setTextSize(13f);
                    bodyTv.setPadding((int) (4 * density), (int) (4 * density), (int) (4 * density), (int) (4 * density));
                    card.addView(bodyTv);

                    AlertDialog dlg = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                            .setView(card)
                            .setPositiveButton("Update Now", new android.content.DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(android.content.DialogInterface dialog, int which) {
                                    updateYtDlpPlugin();
                                }
                            })
                            .setNegativeButton("Later", null)
                            .create();
                    polishDialogWindow(dlg, card);
                    dlg.show();
                }
            };
            if (root != null) {
                root.postDelayed(showPrompt, 450L);
            } else {
                showPrompt.run();
            }
        } catch (Throwable ignored) {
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

        boolean dark = isDarkThemeActive();
        int boxBg = dark ? Color.parseColor("#11161F") : Color.parseColor("#F1F5F9");
        int border = dark ? Color.parseColor("#2B364A") : Color.parseColor("#E2E8F0");
        int fg = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
        int muted = dark ? Color.parseColor("#94A3B8") : Color.parseColor("#64748B");
        float density = getResources().getDisplayMetrics().density;

        final LinearLayout card = createRoundedCardShell(
                "Update yt-dlp Plugin",
                "Downloading latest source bundle from GitHub",
                0xFF60A5FA
        );

        final TextView stepTv = new TextView(MainActivity.this);
        stepTv.setText("Status: Initializing updater...");
        stepTv.setTextColor(dark ? Color.parseColor("#93C5FD") : Color.parseColor("#1D4ED8"));
        stepTv.setTextSize(13f);
        stepTv.setTypeface(null, android.graphics.Typeface.BOLD);
        stepTv.setPadding(0, (int) (2 * density), 0, (int) (10 * density));
        card.addView(stepTv);

        final TextView logTv = new TextView(MainActivity.this);
        logTv.setText("• Checking latest yt-dlp source release...");
        logTv.setTextColor(fg);
        logTv.setTextSize(12f);
        logTv.setPadding((int) (12 * density), (int) (10 * density), (int) (12 * density), (int) (10 * density));
        GradientDrawable logShape = new GradientDrawable();
        logShape.setColor(boxBg);
        logShape.setStroke(1, border);
        logShape.setCornerRadius(14f * density);
        logTv.setBackground(logShape);
        card.addView(logTv);

        final AlertDialog[] dlgHolder = new AlertDialog[1];
        AlertDialog dlg = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                .setView(card)
                .setCancelable(false)
                .setPositiveButton("Done", null)
                .create();
        dlgHolder[0] = dlg;
        polishDialogWindow(dlg, card);
        dlg.show();

        final Button doneBtn = dlg.getButton(AlertDialog.BUTTON_POSITIVE);
        if (doneBtn != null) {
            doneBtn.setEnabled(false);
            doneBtn.setAlpha(0.5f);
        }

        final StringBuilder progressLog = new StringBuilder("• Checking latest yt-dlp source release...");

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
                final Runnable publishUi = new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing() && !isDestroyed()) {
                            logTv.setText(progressLog.toString());
                        }
                    }
                };
                try {
                    setStatus("Updating yt-dlp plugin...");
                    appendLog("Checking latest yt-dlp source release...");
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            stepTv.setText("Status: Downloading archive...");
                            publishUi.run();
                        }
                    });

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
                        long total = 0;
                        try (java.io.InputStream in = conn.getInputStream();
                             java.io.FileOutputStream out = new java.io.FileOutputStream(tmpZip)) {
                            byte[] buf = new byte[8192];
                            int n;
                            while ((n = in.read(buf)) > 0) {
                                out.write(buf, 0, n);
                                total += n;
                            }
                        }
                        String dlMsg = "Downloaded yt-dlp package (" + (total / 1024) + " KB)";
                        appendLog(dlMsg);
                        progressLog.append("\n• ").append(dlMsg);
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                stepTv.setText("Status: Extracting & installing...");
                                publishUi.run();
                            }
                        });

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

                        String doneMsg = "Updated at: " + targetPkg.getAbsolutePath();
                        appendLog("yt-dlp plugin updated at: " + targetPkg.getAbsolutePath());
                        setStatus("yt-dlp plugin updated!");
                        progressLog.append("\n• ").append(doneMsg);
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                stepTv.setText("Status: Update complete!");
                                stepTv.setTextColor(Color.parseColor("#34D399"));
                                publishUi.run();
                            }
                        });
                    } catch (final Exception e) {
                        appendLog("Plugin update failed: " + e.getMessage());
                        setStatus("Plugin update failed: " + e.getMessage());
                        progressLog.append("\n• Error: ").append(e.getMessage());
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                stepTv.setText("Status: Update failed");
                                stepTv.setTextColor(Color.parseColor("#F87171"));
                                publishUi.run();
                            }
                        });
                    } finally {
                        if (conn != null) conn.disconnect();
                    }
                } finally {
                    isUpdatingPlugin.set(false);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!isFinishing() && !isDestroyed()) {
                                if (btnDownload != null && !isDownloading.get()) {
                                    btnDownload.setEnabled(true);
                                }
                                if (doneBtn != null) {
                                    doneBtn.setEnabled(true);
                                    doneBtn.setAlpha(1f);
                                }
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
        try {
            File nativeDir = new File(getApplicationInfo().nativeLibraryDir);
            File pySo = new File(nativeDir, "libpybin.so");
            File ffSo = new File(nativeDir, "libffmpeg.so");
            File pyRoot = new File(getFilesDir(), "py");
            File marker = new File(pyRoot, ".extracted_v2");
            File sitePkg = new File(pyRoot, "lib/python3.14/site-packages");
            File caPem = new File(getFilesDir(), "cacert.pem");

            StringBuilder sb = new StringBuilder();
            sb.append("• Mode: Standalone (No Root / No Termux)\n");
            sb.append("• pybin (libpybin.so): ").append(pySo.exists() ? "OK" : "MISSING").append("\n");
            sb.append("• ffmpeg (libffmpeg.so): ").append(ffSo.exists() ? "OK" : "MISSING").append("\n");
            sb.append("• Runtime Marker (.extracted_v2): ").append(marker.exists() ? "OK" : "MISSING").append("\n");
            sb.append("• CA Bundle (cacert.pem): ").append((caPem.exists() && caPem.length() > 0) ? "OK" : "MISSING").append("\n");
            sb.append("• Save folder: ").append(outputFolderPath).append("\n\n");
            sb.append("Bundled Python Packages:\n");

            String[][] pkgs = new String[][]{
                {"yt_dlp", "yt_dlp"},
                {"mutagen", "mutagen"},
                {"certifi", "certifi"},
                {"websockets", "websockets"},
                {"Cryptodome", "Cryptodome"},
                {"brotli", "brotli"}
            };
            for (String[] entry : pkgs) {
                File pkgDir = new File(sitePkg, entry[1]);
                File pkgFile = new File(sitePkg, entry[1] + ".py");
                boolean ok = pkgDir.exists() || pkgFile.exists();
                sb.append("  - ").append(entry[0]).append(": ").append(ok ? "OK" : "MISSING").append("\n");
            }

            String info = sb.toString().trim();

            boolean dark = isDarkThemeActive();
            int boxBg = dark ? Color.parseColor("#11161F") : Color.parseColor("#F1F5F9");
            int border = dark ? Color.parseColor("#2B364A") : Color.parseColor("#E2E8F0");
            int fg = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
            float density = getResources().getDisplayMetrics().density;

            LinearLayout card = createRoundedCardShell(
                    "Runtime Info",
                    "Engine & storage environment status",
                    0xFF60A5FA
            );

            TextView bodyTv = new TextView(MainActivity.this);
            bodyTv.setText(info);
            bodyTv.setTextColor(fg);
            bodyTv.setTextSize(12.5f);
            bodyTv.setTextIsSelectable(true);
            bodyTv.setPadding((int) (12 * density), (int) (10 * density), (int) (12 * density), (int) (10 * density));
            GradientDrawable box = new GradientDrawable();
            box.setColor(boxBg);
            box.setStroke(1, border);
            box.setCornerRadius(14f * density);
            bodyTv.setBackground(box);
            card.addView(bodyTv);

            AlertDialog dlg = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                    .setView(card)
                    .setPositiveButton("Close", null)
                    .create();
            polishDialogWindow(dlg, card);
            dlg.show();
        } catch (Throwable t) {
            setStatus("Runtime info error: " + t.getMessage());
        }
    }


    private void bindEmbedToggle(CheckBox cb, final String prefKey, boolean initialValue) {
        if (cb == null) return;
        cb.setChecked(initialValue);
        cb.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                syncEmbedToggleState(prefKey, isChecked);
            }
        });
    }

    private void syncEmbedToggleState(String prefKey, boolean checked) {
        if ("embed_title".equals(prefKey)) embedTitleEnabled = checked;
        else if ("embed_artist".equals(prefKey)) embedArtistEnabled = checked;
        else if ("embed_date".equals(prefKey)) embedDateEnabled = checked;
        else if ("embed_source_link".equals(prefKey)) embedSourceLinkEnabled = checked;
        else if ("embed_thumbnail".equals(prefKey)) embedThumbnailEnabled = checked;
        if (prefs != null) {
            prefs.edit().putBoolean(prefKey, checked).apply();
        }
    }

    private void appendEmbedMetadataArgs(List<String> args) {
        boolean useTitle = (cbEmbedTitle != null) ? cbEmbedTitle.isChecked() : embedTitleEnabled;
        boolean useArtist = (cbEmbedArtist != null) ? cbEmbedArtist.isChecked() : embedArtistEnabled;
        boolean useDate = (cbEmbedDate != null) ? cbEmbedDate.isChecked() : embedDateEnabled;
        boolean useLink = (cbEmbedSourceLink != null) ? cbEmbedSourceLink.isChecked() : embedSourceLinkEnabled;
        boolean useThumb = (cbEmbedThumbnail != null) ? cbEmbedThumbnail.isChecked() : embedThumbnailEnabled;

        if (useTitle || useArtist || useDate || useLink) {
            args.add("--add-metadata");
            if (useTitle) {
                args.add("--parse-metadata");
                args.add("%(title)s:%(meta_title)s");
            }
            if (useArtist) {
                args.add("--parse-metadata");
                args.add("%(artist,uploader,channel)s:%(meta_artist)s");
            }
            if (useDate) {
                args.add("--parse-metadata");
                args.add("%(upload_date,release_date)s:%(meta_date)s");
            }
            if (useLink) {
                args.add("--parse-metadata");
                args.add("%(webpage_url)s:%(meta_comment)s");
            }
        }
        if (useThumb) {
            args.add("--embed-thumbnail");
        }
    }
    private void setupTrimToEndControls() {
        updateTrimEndFieldState();
        if (cbTrim != null) {
            cbTrim.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                    if (!isChecked && cbTrimToEnd != null && cbTrimToEnd.isChecked()) {
                        cbTrimToEnd.setChecked(false);
                    }
                    updateTrimEndFieldState();
                }
            });
        }
        if (cbTrimToEnd != null) {
            cbTrimToEnd.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                    if (isChecked && cbTrim != null && !cbTrim.isChecked()) {
                        cbTrim.setChecked(true);
                    }
                    updateTrimEndFieldState();
                }
            });
        }
    }

    private void updateTrimEndFieldState() {
        boolean trimActive = (cbTrim != null && cbTrim.isChecked());
        boolean toEnd = trimActive && (cbTrimToEnd != null && cbTrimToEnd.isChecked());

        if (cbTrimToEnd != null) {
            cbTrimToEnd.setEnabled(trimActive);
            cbTrimToEnd.setClickable(trimActive);
            cbTrimToEnd.setAlpha(trimActive ? 1.0f : 0.45f);
        }

        if (etStartTime != null) {
            etStartTime.setEnabled(trimActive);
            etStartTime.setClickable(trimActive);
            etStartTime.setAlpha(trimActive ? 1.0f : 0.45f);
        }

        if (etEndTime != null) {
            boolean endEditable = trimActive && !toEnd;
            etEndTime.setEnabled(endEditable);
            etEndTime.setClickable(endEditable);
            etEndTime.setAlpha(endEditable ? 1.0f : 0.45f);
            etEndTime.setHint(toEnd ? "End of file" : "End (00:30)");
        }
    }

    private String checkOutputFolderAndStorage() {
        String folderPath = (outputFolderPath == null || outputFolderPath.trim().isEmpty())
                ? "/sdcard/Download" : outputFolderPath.trim();
        java.io.File outDir = new java.io.File(folderPath);
        if (!outDir.exists() && !outDir.mkdirs()) {
            return "• Issue: Save folder does not exist and could not be created (" + folderPath + ").\n"
                    + "• How to fix: Check storage permissions or pick a valid folder from Save Folder in the menu.";
        }
        if (!outDir.isDirectory() || !outDir.canWrite()) {
            return "• Issue: Save folder is not writable (" + folderPath + ").\n"
                    + "• How to fix: Open Save Folder in the menu and select a writable directory.";
        }
        try {
            android.os.StatFs statFs = new android.os.StatFs(outDir.getAbsolutePath());
            long availBytes = statFs.getAvailableBytes();
            long minRequiredBytes = 100L * 1024L * 1024L; // 100 MB safety buffer
            if (availBytes < minRequiredBytes) {
                double availMb = availBytes / (1024.0 * 1024.0);
                return "• Issue: Low free space in " + folderPath + " (" + String.format(java.util.Locale.US, "%.1f MB", availMb) + " free; at least 100.0 MB recommended).\n"
                        + "• How to fix: Free up storage space or choose another folder with enough free space.";
            }
        } catch (Exception ignored) {
            // If StatFs is unavailable for a custom path, do not block valid writable folders
        }
        return null;
    }

    private void setupTimeDialField(final EditText target, final String labelTitle, final String defaultVal) {
        if (target == null) return;
        target.setFocusable(false);
        target.setFocusableInTouchMode(false);
        target.setCursorVisible(false);
        target.setLongClickable(false);
        applyTapAnimation(target);
        target.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    boolean dark = isDarkThemeActive();
                    int inputBg = dark ? Color.parseColor("#11161F") : Color.parseColor("#F1F5F9");
                    int border = dark ? Color.parseColor("#2B364A") : Color.parseColor("#CBD5E1");
                    int fg = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
                    int hintFg = dark ? Color.parseColor("#64748B") : Color.parseColor("#94A3B8");
                    float density = getResources().getDisplayMetrics().density;

                    LinearLayout card = createRoundedCardShell(
                            labelTitle,
                            "Enter timestamp (HH:MM:SS or MM:SS)",
                            0xFF60A5FA
                    );

                    final EditText input = new EditText(MainActivity.this);
                    String cur = target.getText() != null ? target.getText().toString().trim() : "";
                    input.setText(cur.isEmpty() ? defaultVal : cur);
                    input.setHint(defaultVal);
                    input.setTextColor(fg);
                    input.setHintTextColor(hintFg);
                    input.setTextSize(15f);
                    input.setSingleLine(true);
                    input.setSelection(input.getText().length());
                    int pH = (int) (14 * density);
                    int pV = (int) (12 * density);
                    input.setPadding(pH, pV, pH, pV);

                    GradientDrawable box = new GradientDrawable();
                    box.setColor(inputBg);
                    box.setStroke((int) (1.2f * density), border);
                    box.setCornerRadius(14f * density);
                    input.setBackground(box);
                    card.addView(input);

                    AlertDialog dlg = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                            .setView(card)
                            .setPositiveButton("Set", new android.content.DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(android.content.DialogInterface d, int which) {
                                    String val = input.getText() != null ? input.getText().toString().trim() : "";
                                    if (val.isEmpty()) val = defaultVal;
                                    target.setText(val);
                                    animateViewPop(target);
                                }
                            })
                            .setNeutralButton("Reset", new android.content.DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(android.content.DialogInterface d, int which) {
                                    target.setText(defaultVal);
                                    animateViewPop(target);
                                }
                            })
                            .setNegativeButton("Cancel", null)
                            .create();
                    polishDialogWindow(dlg, card);
                    dlg.show();
                } catch (Throwable t) {
                    setStatus("Time picker error: " + t.getMessage());
                }
            }
        });
    }

    private void showDownloadedFilesDialog() {
        try {
            File dir = new File(outputFolderPath);
            java.util.List<File> files = new java.util.ArrayList<File>();
            if (dir.exists() && dir.isDirectory()) {
                File[] raw = dir.listFiles();
                if (raw != null) {
                    for (File f : raw) {
                        if (f == null || !f.isFile()) continue;
                        String name = f.getName().toLowerCase(java.util.Locale.ROOT);
                        if (name.startsWith(".") || name.endsWith(".part") || name.endsWith(".ytdl") || name.endsWith(".temp") || name.endsWith(".tmp")) {
                            continue;
                        }
                        if (name.endsWith(".mp3") || name.endsWith(".mp4") || name.endsWith(".m4a") || name.endsWith(".webm") || name.endsWith(".mkv") || name.endsWith(".opus") || name.endsWith(".wav") || name.endsWith(".ogg") || name.endsWith(".flac")) {
                            files.add(f);
                        }
                    }
                }
            }
            java.util.Collections.sort(files, new java.util.Comparator<File>() {
                @Override
                public int compare(File a, File b) {
                    return Long.compare(b.lastModified(), a.lastModified());
                }
            });

            boolean dark = isDarkThemeActive();
            int cardBg = dark ? Color.parseColor("#11161F") : Color.parseColor("#F8FAFC");
            int border = dark ? Color.parseColor("#263042") : Color.parseColor("#E2E8F0");
            int fg = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
            int muted = dark ? Color.parseColor("#94A3B8") : Color.parseColor("#64748B");
            float density = getResources().getDisplayMetrics().density;

            LinearLayout card = createRoundedCardShell(
                    "Downloaded Files",
                    outputFolderPath,
                    0xFF2563EB
            );

            ScrollView sv = new ScrollView(MainActivity.this);
            sv.setFillViewport(true);
            LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (int) (320 * density)
            );
            sv.setLayoutParams(svLp);

            LinearLayout listBox = new LinearLayout(MainActivity.this);
            listBox.setOrientation(LinearLayout.VERTICAL);

            final AlertDialog[] holder = new AlertDialog[1];

            if (files.isEmpty()) {
                TextView emptyTv = new TextView(MainActivity.this);
                emptyTv.setText("No downloaded media files found in " + outputFolderPath + ".");
                emptyTv.setTextColor(muted);
                emptyTv.setTextSize(13f);
                emptyTv.setPadding((int) (8 * density), (int) (16 * density), (int) (8 * density), (int) (16 * density));
                listBox.addView(emptyTv);
            } else {
                for (final File f : files) {
                    LinearLayout itemRow = new LinearLayout(MainActivity.this);
                    itemRow.setOrientation(LinearLayout.VERTICAL);
                    int padH = (int) (12 * density);
                    int padV = (int) (10 * density);
                    itemRow.setPadding(padH, padV, padH, padV);

                    LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                    );
                    rowLp.bottomMargin = (int) (8 * density);
                    itemRow.setLayoutParams(rowLp);

                    GradientDrawable rowBg = new GradientDrawable();
                    rowBg.setColor(cardBg);
                    rowBg.setStroke(1, border);
                    rowBg.setCornerRadius(12f * density);
                    itemRow.setBackground(rowBg);

                    TextView titleTv = new TextView(MainActivity.this);
                    titleTv.setText(f.getName());
                    titleTv.setTextColor(fg);
                    titleTv.setTextSize(13f);
                    titleTv.setTypeface(null, android.graphics.Typeface.BOLD);
                    itemRow.addView(titleTv);

                    double mb = f.length() / (1024.0 * 1024.0);
                    String sizeStr = mb >= 1.0
                            ? String.format(java.util.Locale.US, "%.1f MB", mb)
                            : String.format(java.util.Locale.US, "%.0f KB", Math.max(1.0, f.length() / 1024.0));
                    String ext = "";
                    int dot = f.getName().lastIndexOf('.');
                    if (dot > 0 && dot < f.getName().length() - 1) {
                        ext = f.getName().substring(dot + 1).toUpperCase(java.util.Locale.ROOT) + " • ";
                    }
                    TextView metaTv = new TextView(MainActivity.this);
                    metaTv.setText(ext + sizeStr);
                    metaTv.setTextColor(muted);
                    metaTv.setTextSize(11.5f);
                    metaTv.setPadding(0, (int) (2 * density), 0, 0);
                    itemRow.addView(metaTv);

                    itemRow.setOnClickListener(new android.view.View.OnClickListener() {
                        @Override
                        public void onClick(android.view.View v) {
                            try {
                                android.net.Uri uri = android.net.Uri.fromFile(f);
                                Intent viewIntent = new Intent(Intent.ACTION_VIEW);
                                String lower = f.getName().toLowerCase(java.util.Locale.ROOT);
                                String mime = (lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".opus") || lower.endsWith(".wav") || lower.endsWith(".ogg") || lower.endsWith(".flac"))
                                        ? "audio/*" : "video/*";
                                viewIntent.setDataAndType(uri, mime);
                                viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                startActivity(Intent.createChooser(viewIntent, "Open file"));
                            } catch (Throwable ex) {
                                Toast.makeText(MainActivity.this, "Saved at: " + f.getAbsolutePath(), Toast.LENGTH_LONG).show();
                            }
                        }
                    });

                    itemRow.setOnLongClickListener(new android.view.View.OnLongClickListener() {
                        @Override
                        public boolean onLongClick(android.view.View v) {
                            new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                                    .setTitle("Delete File?")
                                    .setMessage(f.getName())
                                    .setPositiveButton("Delete", new android.content.DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(android.content.DialogInterface d, int which) {
                                            if (f.delete()) {
                                                Toast.makeText(MainActivity.this, "Deleted file", Toast.LENGTH_SHORT).show();
                                                if (holder[0] != null) holder[0].dismiss();
                                                showDownloadedFilesDialog();
                                            } else {
                                                Toast.makeText(MainActivity.this, "Could not delete file", Toast.LENGTH_SHORT).show();
                                            }
                                        }
                                    })
                                    .setNegativeButton("Cancel", null)
                                    .show();
                            return true;
                        }
                    });

                    listBox.addView(itemRow);
                }
            }

            sv.addView(listBox);
            card.addView(sv);

            AlertDialog dlg = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                    .setView(card)
                    .setPositiveButton("Close", null)
                    .create();
            holder[0] = dlg;
            polishDialogWindow(dlg, card);
            dlg.show();
        } catch (Throwable t) {
            setStatus("Downloads list error: " + t.getMessage());
        }
    }

    private void showLogsDialog() {
        try {
            String text;
            synchronized (engineLogs) {
                text = engineLogs.length() == 0 ? "No logs recorded yet." : engineLogs.toString();
            }
            boolean dark = isDarkThemeActive();
            int boxBg = dark ? Color.parseColor("#11161F") : Color.parseColor("#F1F5F9");
            int border = dark ? Color.parseColor("#2B364A") : Color.parseColor("#E2E8F0");
            int fg = dark ? Color.parseColor("#E2E8F0") : Color.parseColor("#0F172A");
            float density = getResources().getDisplayMetrics().density;

            LinearLayout card = createRoundedCardShell(
                    "Execution Logs",
                    "yt-dlp & FFmpeg background output",
                    0xFF60A5FA
            );

            ScrollView sv = new ScrollView(MainActivity.this);
            sv.setFillViewport(true);
            LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (int) (280 * density)
            );
            sv.setLayoutParams(svLp);

            TextView logView = new TextView(MainActivity.this);
            logView.setText(text);
            logView.setTextColor(fg);
            logView.setTextSize(12f);
            logView.setTextIsSelectable(true);
            logView.setPadding((int) (13 * density), (int) (11 * density), (int) (13 * density), (int) (11 * density));

            GradientDrawable box = new GradientDrawable();
            box.setColor(boxBg);
            box.setStroke(1, border);
            box.setCornerRadius(14f * density);
            logView.setBackground(box);

            sv.addView(logView);
            card.addView(sv);

            final String logsToCopy = text;
            Button btnCopyLogs = new Button(MainActivity.this);
            btnCopyLogs.setText("Copy Logs");
            btnCopyLogs.setAllCaps(false);
            btnCopyLogs.setTextColor(Color.parseColor("#FFFFFF"));
            btnCopyLogs.setTextSize(13f);
            btnCopyLogs.setTypeface(null, android.graphics.Typeface.BOLD);
            LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (int) (42 * density)
            );
            copyLp.topMargin = (int) (10 * density);
            btnCopyLogs.setLayoutParams(copyLp);
            GradientDrawable copyBg = new GradientDrawable();
            copyBg.setColor(Color.parseColor("#2563EB"));
            copyBg.setCornerRadius(12f * density);
            btnCopyLogs.setBackground(copyBg);
            btnCopyLogs.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("Media Grabber Logs", logsToCopy));
                            Toast.makeText(MainActivity.this, "Logs copied to clipboard", Toast.LENGTH_SHORT).show();
                        }
                    } catch (Throwable ex) {
                        Toast.makeText(MainActivity.this, "Copy failed: " + ex.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                }
            });
            card.addView(btnCopyLogs);

            AlertDialog dlg = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                    .setView(card)
                    .setPositiveButton("Close", null)
                    .setNeutralButton("Clear", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int which) {
                            synchronized (engineLogs) {
                                engineLogs.setLength(0);
                            }
                            Toast.makeText(MainActivity.this, "Logs cleared", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .create();
            polishDialogWindow(dlg, card);
            dlg.show();
        } catch (Throwable t) {
            setStatus("Logs dialog error: " + t.getMessage());
        }
    }

    private void applyTapAnimation(final View v) {
        if (v == null) return;
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, android.view.MotionEvent event) {
                if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                    view.animate()
                            .scaleX(0.97f)
                            .scaleY(0.97f)
                            .setDuration(90)
                            .setInterpolator(new android.view.animation.DecelerateInterpolator())
                            .start();
                } else if (event.getAction() == android.view.MotionEvent.ACTION_UP
                        || event.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                    view.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(130)
                            .setInterpolator(new android.view.animation.OvershootInterpolator(1.2f))
                            .start();
                }
                return false;
            }
        });
    }

    private void animateViewPop(final View v) {
        if (v == null) return;
        v.animate()
                .scaleX(1.04f)
                .scaleY(1.04f)
                .setDuration(110)
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        v.animate()
                                .scaleX(1f)
                                .scaleY(1f)
                                .setDuration(130)
                                .setInterpolator(new android.view.animation.OvershootInterpolator(1.2f))
                                .start();
                    }
                })
                .start();
    }

    private void polishDialogWindow(final AlertDialog dialog, final View customRoot) {
        if (dialog == null) return;
        android.view.Window initWin = dialog.getWindow();
        if (initWin != null) {
            initWin.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        }
        if (customRoot != null) {
            customRoot.setAlpha(0f);
            customRoot.setScaleX(0.96f);
            customRoot.setScaleY(0.96f);
        }
        dialog.setOnShowListener(new android.content.DialogInterface.OnShowListener() {
            @Override
            public void onShow(android.content.DialogInterface d) {
                android.view.Window w = dialog.getWindow();
                if (w != null) {
                    w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
                }
                boolean dark = isDarkThemeActive();
                float density = getResources().getDisplayMetrics().density;
                int btnBg = dark ? Color.parseColor("#212938") : Color.parseColor("#EEF2F8");
                int btnBorder = dark ? Color.parseColor("#323E54") : Color.parseColor("#CBD5E1");
                int posBg = Color.parseColor("#2563EB");
                int[] ids = new int[]{
                        AlertDialog.BUTTON_POSITIVE,
                        AlertDialog.BUTTON_NEGATIVE,
                        AlertDialog.BUTTON_NEUTRAL
                };
                for (int id : ids) {
                    Button b = dialog.getButton(id);
                    if (b != null && b.getVisibility() == View.VISIBLE) {
                        b.setAllCaps(false);
                        GradientDrawable pill = new GradientDrawable();
                        pill.setCornerRadius(999f);
                        if (id == AlertDialog.BUTTON_POSITIVE) {
                            pill.setColor(posBg);
                            b.setTextColor(Color.parseColor("#FFFFFF"));
                        } else {
                            pill.setColor(btnBg);
                            pill.setStroke(1, btnBorder);
                            b.setTextColor(dark ? Color.parseColor("#E2E8F0") : Color.parseColor("#1E293B"));
                        }
                        b.setBackground(pill);
                        b.setPadding(
                                (int) (14 * density),
                                (int) (6 * density),
                                (int) (14 * density),
                                (int) (6 * density)
                        );
                        applyTapAnimation(b);
                    }
                }
                if (customRoot != null) {
                    customRoot.animate()
                            .alpha(1f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(180)
                            .setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator())
                            .start();
                }
            }
        });
    }

    private String getRecentLogsSnippet(int maxChars) {
        String raw;
        synchronized (engineLogs) {
            raw = engineLogs.toString().trim();
        }
        if (raw.isEmpty()) {
            return "(No recent execution logs captured yet.)";
        }
        if (raw.length() > maxChars) {
            return "...(trimmed earlier logs)\n" + raw.substring(raw.length() - maxChars);
        }
        return raw;
    }

    private void showCreatorInfoDialog() {
        try {
            boolean dark = isDarkThemeActive();
            int boxBg = dark ? Color.parseColor("#11161F") : Color.parseColor("#F1F5F9");
            int border = dark ? Color.parseColor("#2B364A") : Color.parseColor("#E2E8F0");
            int fg = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
            float density = getResources().getDisplayMetrics().density;

            LinearLayout card = createRoundedCardShell(
                    "Created By MiLDy",
                    "Media Grabber • Audio & video extractor",
                    0xFF60A5FA
            );

            TextView bodyTv = new TextView(MainActivity.this);
            bodyTv.setText(
                    "• Developer: MiLDy\n"
                            + "• Engine: yt-dlp + FFmpeg\n"
                            + "• Save Folder: " + outputFolderPath + "\n"
                            + "• Contact: mildgamer5308@gmail.com"
            );
            bodyTv.setTextColor(fg);
            bodyTv.setTextSize(13f);
            bodyTv.setTextIsSelectable(true);
            bodyTv.setPadding((int) (14 * density), (int) (12 * density), (int) (14 * density), (int) (12 * density));
            GradientDrawable box = new GradientDrawable();
            box.setColor(boxBg);
            box.setStroke(1, border);
            box.setCornerRadius(14f * density);
            bodyTv.setBackground(box);
            card.addView(bodyTv);

            AlertDialog dlg = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                    .setView(card)
                    .setPositiveButton("Close", null)
                    .create();
            polishDialogWindow(dlg, card);
            dlg.show();
        } catch (Throwable t) {
            setStatus("Info error: " + t.getMessage());
        }
    }

    private void showReportBugDialog() {
        try {
            final String recentLogs = getRecentLogsSnippet(8000);
            final StringBuilder bodyBuilder = new StringBuilder();
            bodyBuilder.append("Bug Report — Media Grabber\n");
            bodyBuilder.append("Developer: MiLDy\n");
            bodyBuilder.append("Device: ").append(android.os.Build.MANUFACTURER)
                    .append(" ").append(android.os.Build.MODEL)
                    .append(" (Android ").append(android.os.Build.VERSION.RELEASE).append(")\n");
            bodyBuilder.append("Save Folder: ").append(outputFolderPath).append("\n");
            bodyBuilder.append("Status: ").append(tvStatus != null ? tvStatus.getText().toString() : "").append("\n\n");
            bodyBuilder.append("--- Recent Logs ---\n");
            bodyBuilder.append(recentLogs);

            boolean dark = isDarkThemeActive();
            int boxBg = dark ? Color.parseColor("#11161F") : Color.parseColor("#F1F5F9");
            int border = dark ? Color.parseColor("#2B364A") : Color.parseColor("#E2E8F0");
            int fg = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
            float density = getResources().getDisplayMetrics().density;

            LinearLayout card = createRoundedCardShell(
                    "Report Bugs / Feedback",
                    "To: mildgamer5308@gmail.com",
                    0xFF60A5FA
            );

            TextView previewTv = new TextView(MainActivity.this);
            previewTv.setText(bodyBuilder.toString());
            previewTv.setTextColor(fg);
            previewTv.setTextSize(11.5f);
            previewTv.setMaxLines(12);
            previewTv.setPadding((int) (12 * density), (int) (10 * density), (int) (12 * density), (int) (10 * density));
            GradientDrawable box = new GradientDrawable();
            box.setColor(boxBg);
            box.setStroke(1, border);
            box.setCornerRadius(14f * density);
            previewTv.setBackground(box);
            card.addView(previewTv);

            AlertDialog dlg = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                    .setView(card)
                    .setPositiveButton("Send Email", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int which) {
                            String fullText = bodyBuilder.toString();
                            try {
                                Intent emailIntent = new Intent(Intent.ACTION_SENDTO);
                                emailIntent.setData(Uri.parse("mailto:" + Uri.encode("mildgamer5308@gmail.com")
                                        + "?subject=" + Uri.encode("Media Grabber Bug Report")
                                        + "&body=" + Uri.encode(fullText)));
                                emailIntent.putExtra(Intent.EXTRA_EMAIL, new String[]{"mildgamer5308@gmail.com"});
                                emailIntent.putExtra(Intent.EXTRA_SUBJECT, "Media Grabber Bug Report");
                                emailIntent.putExtra(Intent.EXTRA_TEXT, fullText);
                                startActivity(Intent.createChooser(emailIntent, "Send bug report via email"));
                            } catch (Throwable ex) {
                                try {
                                    android.content.ClipboardManager cm = (android.content.ClipboardManager)
                                            getSystemService(CLIPBOARD_SERVICE);
                                    if (cm != null) {
                                        cm.setPrimaryClip(android.content.ClipData.newPlainText("Media Grabber Bug Report", fullText));
                                    }
                                    Toast.makeText(
                                            MainActivity.this,
                                            "No email app found — report copied to clipboard (mildgamer5308@gmail.com)",
                                            Toast.LENGTH_LONG
                                    ).show();
                                } catch (Throwable ignored) {
                                    Toast.makeText(MainActivity.this, "Could not open email client", Toast.LENGTH_SHORT).show();
                                }
                            }
                        }
                    })
                    .setNeutralButton("Copy Log", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int which) {
                            try {
                                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                                        getSystemService(CLIPBOARD_SERVICE);
                                if (cm != null) {
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("Media Grabber Bug Report", bodyBuilder.toString()));
                                }
                                Toast.makeText(MainActivity.this, "Bug report & logs copied", Toast.LENGTH_SHORT).show();
                            } catch (Throwable ignored) {
                            }
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .create();
            polishDialogWindow(dlg, card);
            dlg.show();
        } catch (Throwable t) {
            setStatus("Report bug error: " + t.getMessage());
        }
    }

    private void showSupportedLinksDialog() {
        try {
            boolean dark = isDarkThemeActive();
            int boxBg = dark ? Color.parseColor("#11161F") : Color.parseColor("#F1F5F9");
            int border = dark ? Color.parseColor("#2B364A") : Color.parseColor("#E2E8F0");
            int fg = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
            float density = getResources().getDisplayMetrics().density;

            LinearLayout card = createRoundedCardShell(
                    "Supported Links",
                    "Powered by your embedded yt-dlp & FFmpeg engine",
                    0xFF60A5FA
            );

            TextView bodyTv = new TextView(MainActivity.this);
            bodyTv.setText(
                    "Popular sources:\n"
                            + "• YouTube (videos, Shorts, live/VOD streams)\n"
                            + "• Instagram (Reels, posts, video clips)\n"
                            + "• X / Twitter (videos & media posts)\n"
                            + "• SoundCloud, Bandcamp & audio tracks\n"
                            + "• Reddit, Twitch clips, Vimeo & 1,000+ yt-dlp sites\n\n"
                            + "Tip: Direct MP3/MP4/MKV/WEBM/M3U8 links also work when supported by yt-dlp."
            );
            bodyTv.setTextColor(fg);
            bodyTv.setTextSize(12.5f);
            bodyTv.setPadding((int) (14 * density), (int) (12 * density), (int) (14 * density), (int) (12 * density));
            GradientDrawable box = new GradientDrawable();
            box.setColor(boxBg);
            box.setStroke(1, border);
            box.setCornerRadius(14f * density);
            bodyTv.setBackground(box);
            card.addView(bodyTv);

            AlertDialog dlg = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                    .setView(card)
                    .setPositiveButton("Got it", null)
                    .create();
            polishDialogWindow(dlg, card);
            dlg.show();
        } catch (Throwable t) {
            setStatus("Supported links error: " + t.getMessage());
        }
    }

    private void showAboutAppDialog() {
        try {
            boolean dark = isDarkThemeActive();
            int boxBg = dark ? Color.parseColor("#11161F") : Color.parseColor("#F1F5F9");
            int border = dark ? Color.parseColor("#2B364A") : Color.parseColor("#E2E8F0");
            int fg = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
            float density = getResources().getDisplayMetrics().density;

            LinearLayout card = createRoundedCardShell(
                    "About This App",
                    "Media Grabber • Creator & usage guide",
                    0xFF60A5FA
            );

            ScrollView scroll = new ScrollView(MainActivity.this);
            scroll.setFillViewport(true);
            LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (int) (320 * density)
            );
            scroll.setLayoutParams(scrollLp);

            TextView bodyTv = new TextView(MainActivity.this);
            bodyTv.setText(
                    "WHO MADE THIS\n"
                            + "• Creator: MiLDy\n"
                            + "• Contact / Bugs: mildgamer5308@gmail.com\n\n"
                            + "WHAT THIS APP IS FOR\n"
                            + "• Media Grabber is a standalone Android audio and video extractor powered by yt-dlp and FFmpeg.\n"
                            + "• Lets you save audio tracks or video clips directly to your device storage with optional trimming and metadata embedding.\n\n"
                            + "HOW TO DOWNLOAD\n"
                            + "1. Copy or share a supported video/audio link and paste it into Target Link.\n"
                            + "2. Pick your Output Format (MP3 Audio or MP4 Video) and quality/resolution.\n"
                            + "3. Optionally enable Trim Clip (Start / End) or metadata tags, or apply a saved Preset.\n"
                            + "4. Check or change your Save Folder in the menu (default: /sdcard/Download).\n"
                            + "5. Tap Download Now and watch progress in the status area or Execution Logs.\n\n"
                            + "HELPFUL TIPS\n"
                            + "• Use Update Plugin in the menu to pull the latest yt-dlp source release.\n"
                            + "• If something goes wrong, open Report Bugs / Feedback to share feedback or send recent logs to mildgamer5308@gmail.com.\n\n"
                            + "THIRD-PARTY LICENSES & CREDITS\n"
                            + "• yt-dlp (github.com/yt-dlp/yt-dlp): Unlicense (public domain dedication).\n"
                            + "• FFmpeg (ffmpeg.org): Built with --enable-gpl --enable-version3 (GPL); review FFmpeg GPL license and source obligations when publishing.\n"
                            + "• Python Runtime (python.org): Python Software Foundation (PSF) License; Python is a registered trademark of the PSF.\n"
                            + "• CA Certificates (cacert.pem): Mozilla/curl root CA certificate bundle for HTTPS verification.\n\n"
                            + "RESPONSIBLE USE\n"
                            + "• Respect platform terms of service, creator rights, and applicable laws when downloading media."
            );
            bodyTv.setTextColor(fg);
            bodyTv.setTextSize(12.5f);
            bodyTv.setTextIsSelectable(true);
            bodyTv.setPadding((int) (14 * density), (int) (12 * density), (int) (14 * density), (int) (12 * density));
            GradientDrawable box = new GradientDrawable();
            box.setColor(boxBg);
            box.setStroke(1, border);
            box.setCornerRadius(14f * density);
            bodyTv.setBackground(box);

            scroll.addView(bodyTv);
            card.addView(scroll);

            AlertDialog dlg = new AlertDialog.Builder(MainActivity.this, getDialogThemeRes())
                    .setView(card)
                    .setPositiveButton("Close", null)
                    .create();
            polishDialogWindow(dlg, card);
            dlg.show();
        } catch (Throwable t) {
            setStatus("About dialog error: " + t.getMessage());
        }
    }

    private void centerButtonIconAndText(final Button btn, final int iconResId, final String label) {
        if (btn == null) return;
        btn.post(new Runnable() {
            @Override
            public void run() {
                try {
                    float density = getResources().getDisplayMetrics().density;
                    btn.setGravity(android.view.Gravity.CENTER);
                    btn.setAllCaps(false);
                    btn.setTextColor(Color.WHITE);
                    btn.setCompoundDrawables(null, null, null, null);

                    android.graphics.drawable.Drawable icon = (iconResId != 0) ? getDrawable(iconResId) : null;
                    if (icon == null || label == null || label.isEmpty()) {
                        btn.setText(label != null ? label : "");
                        return;
                    }

                    int iconSize = Math.round(18 * density);
                    int gap = Math.round(8 * density);

                    android.graphics.drawable.Drawable centeredIcon = icon.mutate();
                    centeredIcon.setTint(Color.WHITE);
                    centeredIcon.setBounds(0, 0, iconSize, iconSize);

                    android.text.SpannableString spannable = new android.text.SpannableString("  " + label);
                    android.text.style.ImageSpan imageSpan = new android.text.style.ImageSpan(
                            centeredIcon,
                            android.text.style.ImageSpan.ALIGN_CENTER
                    );
                    spannable.setSpan(imageSpan, 0, 1, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);

                    android.text.style.ScaleXSpan gapSpan = new android.text.style.ScaleXSpan(
                            Math.max(0.25f, gap / Math.max(1f, btn.getPaint().measureText(" ")))
                    );
                    spannable.setSpan(gapSpan, 1, 2, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);

                    btn.setText(spannable);
                } catch (Throwable ignored) {
                    btn.setText(label);
                }
            }
        });
    }

    private void updateFormatHeaderIcon() {
        boolean dark = isDarkThemeActive();
        final int iconTint = dark ? Color.parseColor("#60A5FA") : Color.parseColor("#2563EB");
        final int headerTint = dark ? Color.parseColor("#FFFFFF") : Color.parseColor("#1E293B");
        if (ivHeaderAppIcon != null) {
            ivHeaderAppIcon.post(new Runnable() {
                @Override
                public void run() {
                    if (ivHeaderAppIcon == null) return;
                    android.graphics.drawable.Drawable d = getDrawable(R.drawable.ic_studio_spark);
                    if (d != null) {
                        d = d.mutate();
                        d.setColorFilter(headerTint, android.graphics.PorterDuff.Mode.SRC_IN);
                        ivHeaderAppIcon.setImageDrawable(d);
                    } else {
                        ivHeaderAppIcon.setImageResource(R.drawable.ic_studio_spark);
                        ivHeaderAppIcon.setColorFilter(headerTint, android.graphics.PorterDuff.Mode.SRC_IN);
                    }
                    ivHeaderAppIcon.invalidate();
                }
            });
        }
        if (ivFormatIcon != null) {
            int resId = (selectedFormat == 2) ? R.drawable.ic_video_cam : R.drawable.ic_media_wave;
            android.graphics.drawable.Drawable fd = getDrawable(resId);
            if (fd != null) {
                fd = fd.mutate();
                fd.setColorFilter(iconTint, android.graphics.PorterDuff.Mode.SRC_IN);
                ivFormatIcon.setImageDrawable(fd);
            } else {
                ivFormatIcon.setImageResource(resId);
                ivFormatIcon.setColorFilter(iconTint, android.graphics.PorterDuff.Mode.SRC_IN);
            }
            ivFormatIcon.invalidate();
            animateViewPop(ivFormatIcon);
        }
    }
}
