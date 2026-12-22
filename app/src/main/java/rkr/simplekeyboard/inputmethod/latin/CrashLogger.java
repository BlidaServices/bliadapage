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

public final class CrashLogger {
    private static final String TAG = "CrashLogger";
    private static final String PREFS = "crash_logger";
    private static final String KEY = "last_crash";
    private static volatile boolean sInstalled;

    private CrashLogger() {
    }

    public static void install(final Context context) {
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
            } else {
                android.os.Process.killProcess(android.os.Process.myPid());
                System.exit(10);
            }
        });
    }

    public static String getLastCrash(final Context context) {
        try {
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void clearLastCrash(final Context context) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply();
            final File dir = context.getExternalFilesDir(null);
            if (dir != null) new File(dir, "last-crash.txt").delete();
        } catch (Throwable ignored) {
        }
    }

    private static void writeCrash(final Context context, final Thread thread,
            final Throwable throwable) throws Exception {
        final StringBuilder sb = new StringBuilder();
        sb.append("time=").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(new Date())).append('\n');
        sb.append("package=").append(context.getPackageName()).append('\n');
        sb.append("android=").append(Build.VERSION.RELEASE).append(" sdk=").append(Build.VERSION.SDK_INT).append('\n');
        sb.append("device=").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append('\n');
        sb.append("thread=").append(thread.getName()).append('\n');
        final java.io.StringWriter sw = new java.io.StringWriter();
        final PrintWriter spw = new PrintWriter(sw);
        throwable.printStackTrace(spw);
        spw.close();
        sb.append(sw.toString());
        final String text = sb.toString();

        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, text).apply();
        } catch (Throwable ignored) {
        }

        File dir = context.getExternalFilesDir(null);
        if (dir == null) {
            dir = context.getFilesDir();
        }
        if (dir != null) {
            final PrintWriter pw = new PrintWriter(new FileWriter(new File(dir, "last-crash.txt"), false));
            try {
                pw.print(text);
            } finally {
                pw.close();
            }
        }
        Log.e(TAG, "Crash captured\n" + text, throwable);
    }
}
