package ir.gapchat.mobile;

import android.app.Activity;
import android.util.Log;
import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.Date;

/** Keeps a crash log inside the app data folder and lets the platform dialog still show. */
final class CrashGuard {
    static void install(final Activity activity) {
        final File dir = activity.getFilesDir();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try (PrintWriter writer = new PrintWriter(new FileWriter(new File(dir, "crash.log"), true))) {
                writer.println("--- " + new Date() + " thread=" + thread.getName());
                error.printStackTrace(writer);
            } catch (Throwable ignored) { }
            Log.e("GapGPT", "uncaught error", error);
            // Show the reason on screen so a crash can be reported instead of vanishing.
            try {
                activity.runOnUiThread(() -> {
                    new android.app.AlertDialog.Builder(activity)
                        .setTitle("برنامه دچار مشکل شد")
                        .setMessage(describe(error))
                        .setPositiveButton("بستن", (dialog, which) -> System.exit(2))
                        .setCancelable(false)
                        .show();
                });
            } catch (Throwable ignored) { }
        });
    }

    /** A short, readable description of a crash. */
    static String describe(Throwable error) {
        StringBuilder sb = new StringBuilder();
        sb.append(error.getClass().getName()).append(": ")
          .append(error.getMessage() == null ? "(بدون پیام)" : error.getMessage()).append("\n\n");
        StackTraceElement[] trace = error.getStackTrace();
        for (int i = 0; i < Math.min(trace.length, 14); i++) sb.append("at ").append(trace[i]).append("\n");
        Throwable cause = error.getCause();
        if (cause != null) sb.append("\nCaused by: ").append(describe(cause));
        return sb.toString();
    }
}
