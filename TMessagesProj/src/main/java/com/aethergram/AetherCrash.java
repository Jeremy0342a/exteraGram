// AetherGram. GPL v3 or later.
package com.aethergram;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import android.util.Log;

import org.telegram.messenger.ApplicationLoader;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;

/** Keeps the last Java crash and reads Android's record of how the app last died. */
public final class AetherCrash {

    public static void install() {
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                AetherGhost.prefs().edit().putString("last_crash", Log.getStackTraceString(error)).commit();
            } catch (Throwable ignore) {
            }
            if (previous != null) previous.uncaughtException(thread, error);
        });
    }

    public static String report() {
        StringBuilder out = new StringBuilder("AetherGram, Android ")
                .append(Build.VERSION.RELEASE).append(", ").append(Build.MODEL).append('\n');
        String java = AetherGhost.prefs().getString("last_crash", null);
        if (java != null) {
            out.append("\n--- Java ---\n").append(java, 0, Math.min(java.length(), 3000));
        }
        if (Build.VERSION.SDK_INT >= 30) {
            ActivityManager manager = (ActivityManager) ApplicationLoader.applicationContext.getSystemService(Context.ACTIVITY_SERVICE);
            for (ApplicationExitInfo info : manager.getHistoricalProcessExitReasons(null, 0, 5)) {
                out.append("\n--- exit reason=").append(info.getReason())
                        .append(" status=").append(info.getStatus())
                        .append(" time=").append(info.getTimestamp())
                        .append(' ').append(info.getDescription());
                // Java crashes and ANRs carry a readable trace, native ones are binary
                if (info.getReason() == ApplicationExitInfo.REASON_ANR) {
                    out.append('\n').append(head(info));
                }
            }
        }
        return out.toString();
    }

    private static String head(ApplicationExitInfo info) {
        StringBuilder text = new StringBuilder();
        try (InputStream stream = info.getTraceInputStream()) {
            if (stream == null) return "";
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream));
            String line;
            while ((line = reader.readLine()) != null && text.length() < 2000) {
                text.append(line).append('\n');
            }
        } catch (Exception ignore) {
        }
        return text.toString();
    }
}
