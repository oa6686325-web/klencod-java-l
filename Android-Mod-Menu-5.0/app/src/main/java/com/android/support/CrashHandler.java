package com.android.support;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FilenameFilter;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.Thread.UncaughtExceptionHandler;
import java.nio.charset.Charset;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

/**
 * نسخة متوافقة مع AIDE (Java 7): بدون lambda وبدون API 28.
 * المسار: Android/media/PACKAGE/files/crash_logs
 */
public final class CrashHandler {

    private static final String TAG = "AppCrash";
    private static final String LOG_DIR = "crash_logs";
    private static final String FILE_PREFIX = "crash_";
    private static final String FILE_EXTENSION = ".txt";
    private static final int MAX_LOGS = 5;
    private static final boolean SHOW_TOASTS = true;

    private static UncaughtExceptionHandler defaultHandler;
    private static Context appContext;

    private CrashHandler() {}

    public static void init(Context context) {
        appContext = context.getApplicationContext();
        defaultHandler = Thread.getDefaultUncaughtExceptionHandler();

        cleanOldLogs();

        Thread.setDefaultUncaughtExceptionHandler(new UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable throwable) {
                Log.e(TAG, "Uncaught exception detected", throwable);
                try {
                    handleException(thread, throwable);
                } catch (Throwable t) {
                    Log.e(TAG, "Error in crash handler", t);
                    callDefault(thread, throwable);
                }
            }
        });
    }

    private static void callDefault(Thread thread, Throwable throwable) {
        if (defaultHandler != null) {
            defaultHandler.uncaughtException(thread, throwable);
        } else {
            android.os.Process.killProcess(android.os.Process.myPid());
            System.exit(10);
        }
    }

    private static void handleException(Thread thread, Throwable throwable) {
        File crashFile = saveCrashLog(throwable);

        if (SHOW_TOASTS && appContext != null) {
            showCrashNotification(crashFile);
        }

        // ننتظر شوي عشان يظهر الـ Toast ويكتمل حفظ الملف
        try {
            Thread.sleep(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        callDefault(thread, throwable);
    }

    private static File saveCrashLog(Throwable throwable) {
        String timeStamp = new SimpleDateFormat("yyyy_MM_dd-HH_mm_ss", Locale.US)
                .format(new Date());
        File logFile = new File(getLogDirectory(), FILE_PREFIX + timeStamp + FILE_EXTENSION);

        try {
            writeCrashLog(logFile, throwable);
            Log.i(TAG, "Crash log saved to: " + logFile.getAbsolutePath());
            return logFile;
        } catch (IOException e) {
            Log.e(TAG, "Failed to save crash log", e);
            return null;
        }
    }

    private static void writeCrashLog(File file, Throwable throwable) throws IOException {
        File parentDir = file.getParentFile();
        if (parentDir != null && !parentDir.exists()) {
            if (!parentDir.mkdirs()) {
                Log.w(TAG, "Failed to create directory: " + parentDir.getAbsolutePath());
            }
        }

        String logContent = buildCrashReport(throwable);

        FileOutputStream fos = new FileOutputStream(file);
        try {
            fos.write(logContent.getBytes(Charset.forName("UTF-8")));
            fos.flush();
        } finally {
            fos.close();
        }
    }

    private static String buildCrashReport(Throwable throwable) {
        StringBuilder report = new StringBuilder();

        report.append("=============== CRASH REPORT ===============\n");
        report.append("Time: ").append(getCurrentTime()).append("\n");
        report.append("App Version: ").append(getAppVersion()).append("\n");
        report.append("Android API: ").append(Build.VERSION.SDK_INT).append("\n");
        report.append("Android Version: ").append(Build.VERSION.RELEASE).append("\n");
        report.append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n");
        report.append("Product: ").append(Build.PRODUCT).append("\n");
        report.append("Board: ").append(Build.BOARD).append("\n");
        report.append("Fingerprint: ").append(Build.FINGERPRINT).append("\n");
        report.append("Thread: ").append(Thread.currentThread().getName()).append("\n");
        report.append("=============== STACK TRACE ===============\n");

        // printStackTrace يطبع الـ "Caused by" تلقائياً
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        throwable.printStackTrace(pw);
        pw.flush();
        report.append(sw.toString());

        report.append("\n\n=============== ALL THREADS ===============\n");
        Map<Thread, StackTraceElement[]> allThreads = Thread.getAllStackTraces();
        for (Map.Entry<Thread, StackTraceElement[]> entry : allThreads.entrySet()) {
            Thread t = entry.getKey();
            report.append("\nThread: ").append(t.getName())
                    .append(" [ID: ").append(t.getId())
                    .append(", State: ").append(t.getState())
                    .append(", Priority: ").append(t.getPriority())
                    .append("]\n");

            for (StackTraceElement element : entry.getValue()) {
                report.append("    at ").append(element.toString()).append("\n");
            }
        }

        return report.toString();
    }

    private static File getLogDirectory() {
        File standardAppDir = appContext.getExternalFilesDir(null);
        if (standardAppDir == null) {
            Log.e(TAG, "Cannot get app directory, using internal storage");
            return new File(appContext.getFilesDir(), LOG_DIR);
        }

        String standardPath = standardAppDir.getAbsolutePath();
        String targetPath = standardPath.replace(
                "Android/data/" + appContext.getPackageName(),
                "Android/media/" + appContext.getPackageName());
        File logDir = new File(targetPath, LOG_DIR);

        if (!logDir.exists()) {
            if (logDir.mkdirs()) {
                Log.i(TAG, "Created log directory: " + logDir.getAbsolutePath());
            } else {
                Log.e(TAG, "Failed to create Android/media directory, falling back to standard location");
                return new File(standardAppDir, LOG_DIR);
            }
        }
        return logDir;
    }

    private static String getDisplayPath(File file) {
        if (file == null) return null;
        String absolutePath = file.getAbsolutePath();
        int androidIndex = absolutePath.indexOf("/Android/");
        if (androidIndex != -1) {
            return absolutePath.substring(androidIndex + 1);
        }
        return file.getName();
    }

    private static void showCrashNotification(File crashFile) {
        final String message;
        if (crashFile != null && crashFile.exists()) {
            message = "CRASH! check:\n" + getDisplayPath(crashFile);
        } else {
            message = "CRASH! Could not save log.";
        }

        // الـ Toast يحتاج Looper، فنشغّله في Thread خاص
        // (لأن الـ main thread ممكن يكون هو اللي كراش)
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Looper.prepare();
                    final Looper looper = Looper.myLooper();
                    Toast.makeText(appContext, message, Toast.LENGTH_LONG).show();
                    new Handler(looper).postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            looper.quit();
                        }
                    }, 2500);
                    Looper.loop();
                } catch (Throwable t) {
                    Log.e(TAG, "Failed to show toast", t);
                }
            }
        }).start();
    }

    @SuppressWarnings("deprecation")
    private static String getAppVersion() {
        if (appContext == null) return "unknown";

        try {
            PackageInfo pInfo = appContext.getPackageManager()
                    .getPackageInfo(appContext.getPackageName(), 0);
            return pInfo.versionName + " (" + pInfo.versionCode + ")";
        } catch (PackageManager.NameNotFoundException e) {
            return "unknown";
        }
    }

    private static String getCurrentTime() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US)
                .format(new Date());
    }

    /** تسجيل استثناء يدوياً */
    public static void logException(Throwable throwable) {
        Log.e(TAG, "Manual exception logging", throwable);
        saveCrashLog(throwable);
    }

    /** يحذف السجلات القديمة ويبقي آخر MAX_LOGS */
    public static void cleanOldLogs() {
        File logDir = getLogDirectory();
        if (!logDir.exists() || !logDir.isDirectory()) return;

        File[] logs = logDir.listFiles(new FilenameFilter() {
            @Override
            public boolean accept(File dir, String name) {
                return name.startsWith(FILE_PREFIX) && name.endsWith(FILE_EXTENSION);
            }
        });

        if (logs != null && logs.length > MAX_LOGS) {
            // الأحدث أولاً
            Arrays.sort(logs, new Comparator<File>() {
                @Override
                public int compare(File f1, File f2) {
                    long a = f1.lastModified();
                    long b = f2.lastModified();
                    return a < b ? 1 : (a > b ? -1 : 0);
                }
            });

            for (int i = MAX_LOGS; i < logs.length; i++) {
                if (!logs[i].delete()) {
                    Log.w(TAG, "Failed to delete old log: " + logs[i].getName());
                }
            }
        }
    }
}

