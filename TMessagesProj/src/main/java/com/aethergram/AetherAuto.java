// AetherGram. GPL v3 or later.
package com.aethergram;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import com.exteragram.messenger.appicons.AppIcon;
import com.exteragram.messenger.appicons.AppIconController;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;

/** Recolors the theme and the launcher icon when the profile photo changes. */
public final class AetherAuto {
    private static final int ICONS = 13; // 12 hues + gray

    private static boolean busy;

    public static boolean isEnabled() {
        return AetherGhost.prefs().getBoolean("auto", false);
    }

    public static boolean hasIcon() {
        return AetherGhost.prefs().getInt("auto_icon", -1) >= 0;
    }

    public static int pattern() {
        return AetherGhost.prefs().getInt("pattern", AetherThemeGenerator.PATTERN_LILIES);
    }

    public static boolean black() {
        return AetherGhost.prefs().getBoolean("black", true);
    }

    public static void saveStyle(int pattern, boolean black) {
        // forget the photo so the new style is applied on the next check
        AetherGhost.prefs().edit().putInt("pattern", pattern).putBoolean("black", black).remove("auto_photo").apply();
    }

    public static void setEnabled(boolean enabled, int pattern, boolean black) {
        saveStyle(pattern, black);
        AetherGhost.prefs().edit().putBoolean("auto", enabled).apply();
        if (enabled) check();
    }

    /** The user picked an icon by hand. */
    public static void disable() {
        if (!isEnabled() && !hasIcon()) return;
        AetherGhost.prefs().edit().putBoolean("auto", false).putInt("auto_icon", -1).apply();
        for (int i = 0; i < ICONS; i++) setComponent(alias(i), false);
    }

    /** Call on the UI thread. */
    public static void check() {
        if (!isEnabled() || busy) return;
        int account = UserConfig.selectedAccount;
        TLRPC.User user = UserConfig.getInstance(account).getCurrentUser();
        if (user == null || user.photo == null || user.photo.photo_big == null) return;
        long photoId = user.photo.photo_id;
        if (photoId == AetherGhost.prefs().getLong("auto_photo", 0)) return;

        FileLoader loader = FileLoader.getInstance(account);
        File found = loader.getPathToAttach(user.photo.photo_big, true);
        if (!found.exists()) found = loader.getPathToAttach(user.photo.photo_big, false);
        if (!found.exists()) {
            // applied by a later check, once the download is done
            loader.loadFile(ImageLocation.getForUser(user, ImageLocation.TYPE_BIG), user, null, FileLoader.PRIORITY_HIGH, 1);
            AndroidUtilities.runOnUIThread(AetherAuto::check, 4000);
            return;
        }
        busy = true;
        File photo = found;
        int pattern = pattern();
        boolean black = black();
        Utilities.globalQueue.postRunnable(() -> {
            File theme = null;
            int icon = -1;
            try {
                Bitmap bitmap = BitmapFactory.decodeFile(photo.getAbsolutePath());
                if (bitmap != null) {
                    float[] hue = AetherThemeGenerator.dominantHues(bitmap);
                    icon = hue[2] < 0.05f ? 12 : Math.round(hue[0] / 30f) % 12;
                    File file = new File(ApplicationLoader.applicationContext.getCacheDir(), "aether_auto.attheme");
                    AetherThemeGenerator.generate(ApplicationLoader.applicationContext, bitmap, pattern, black, file);
                    bitmap.recycle();
                    theme = file;
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
            File result = theme;
            int resultIcon = icon;
            AndroidUtilities.runOnUIThread(() -> {
                busy = false;
                if (result != null && isEnabled()) apply(result, resultIcon, photoId);
            });
        });
    }

    private static void apply(File file, int icon, long photoId) {
        Theme.ThemeInfo info = Theme.applyThemeFile(file, "AetherGram Auto", null, false);
        if (info == null) return;
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.needSetDayNightTheme, info, false, null, -1);
        AetherGhost.prefs().edit().putLong("auto_photo", photoId).putInt("auto_icon", icon).apply();
    }

    private static boolean background;

    public static void onForeground() {
        background = false;
        AndroidUtilities.cancelRunOnUIThread(switchIcon);
        check();
    }

    /** Switching launcher entries can close the open window, so it waits until the app is hidden. */
    public static void onBackground() {
        background = true;
        AndroidUtilities.cancelRunOnUIThread(switchIcon);
        AndroidUtilities.runOnUIThread(switchIcon, 5000);
    }

    private static final Runnable switchIcon = () -> {
        int icon = AetherGhost.prefs().getInt("auto_icon", -1);
        if (!background || !isEnabled() || icon < 0) return;
        Utilities.globalQueue.postRunnable(() -> {
            // enable the new launcher entry first so the app never has none
            setComponent(alias(icon), true);
            for (int i = 0; i < ICONS; i++) if (i != icon) setComponent(alias(i), false);
            Context context = ApplicationLoader.applicationContext;
            for (AppIcon other : AppIconController.getAllIcons()) setComponent(other.getComponentName(context), false);
        });
    };

    private static ComponentName alias(int index) {
        return new ComponentName(ApplicationLoader.applicationContext.getPackageName(), "com.aethergram.Icon" + index);
    }

    private static void setComponent(ComponentName name, boolean enabled) {
        ApplicationLoader.applicationContext.getPackageManager().setComponentEnabledSetting(name,
                enabled ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP);
    }
}
