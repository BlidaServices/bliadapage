package rkr.simplekeyboard.inputmethod.latin;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class CrashLogger {
    private static final String TAG = "CrashLogger";
    private static volatile boolean sInstalled;

    private CrashLogger() {
    }

    static void install(final Context context) {
        if (sInstalled || context == null) {
            return;
        }
        sInstalled = true;
        final Context appContext = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                writeCrash(appContext, thread, throwable);
            } catch (Throwable ignored) {
                // Never crash the crash logger.
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable);
            }
        });
    }

    private static void writeCrash(final Context context, final Thread thread,
            final Throwable throwable) throws Exception {
        File dir = context.getExternalFilesDir(null);
        if (dir == null) {
            dir = context.getFilesDir();
        }
        if (dir == null) {
            return;
        }
        final File file = new File(dir, "last-crash.txt");
        final PrintWriter pw = new PrintWriter(new FileWriter(file, false));
        try {
            pw.println("time=" + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(new Date()));
            pw.println("package=" + context.getPackageName());
            pw.println("android=" + Build.VERSION.RELEASE + " sdk=" + Build.VERSION.SDK_INT);
            pw.println("device=" + Build.MANUFACTURER + " " + Build.MODEL);
            pw.println("thread=" + thread.getName());
            throwable.printStackTrace(pw);
        } finally {
            pw.close();
        }
        Log.e(TAG, "Crash written to " + file.getAbsolutePath(), throwable);
    }
}
