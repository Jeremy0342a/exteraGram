// AetherGram. GPL v3 or later.
package com.aethergram;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/** Builds a .attheme from the colors of a picture. Runs fully on the device. */
public final class AetherThemeGenerator {
    public static final int PATTERN_NONE = 0;
    public static final int PATTERN_LILIES = 1;
    public static final int PATTERN_PETALS = 2;

    private static final String[][] TEXT_PAIRS = {
            {"windowBackgroundWhiteBlackText", "windowBackgroundWhite"},
            {"windowBackgroundWhiteGrayText", "windowBackgroundWhite"},
            {"chat_messageTextIn", "chat_inBubble"},
            {"chat_messageTextOut", "chat_outBubble"},
            {"chats_name", "windowBackgroundWhite"},
            {"chats_message", "windowBackgroundWhite"},
            {"actionBarDefaultTitle", "actionBarDefault"}};

    public static void generate(Context context, Bitmap image, int pattern, boolean black, File out) throws IOException {
        float[] hue = dominantHues(image);
        boolean gray = hue[2] < 0.05f;

        Map<String, Integer> theme = new LinkedHashMap<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(context.getAssets().open("night.attheme")))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                String key = line.substring(0, eq);
                if (key.startsWith("chat_wallpaper") || key.startsWith("chat_outBubbleGradient")) continue;
                String value = line.substring(eq + 1).trim();
                int color = value.startsWith("#") ? Color.parseColor(value) : Integer.parseInt(value);
                theme.put(key, recolor(key, color, hue, gray));
            }
        }
        if (black) {
            float[] hsv = new float[3];
            for (Map.Entry<String, Integer> e : theme.entrySet()) {
                int c = e.getValue();
                Color.colorToHSV(c, hsv);
                if (hsv[2] < 0.30f && !e.getKey().contains("Bubble")) {
                    hsv[2] *= 0.3f;
                    e.setValue(Color.HSVToColor(Color.alpha(c), hsv));
                }
            }
            theme.put("chat_inBubble", hsv(hue[0], gray ? 0 : 0.45f, 0.09f));
            theme.put("chat_outBubble", hsv(hue[1], gray ? 0 : 0.84f, 0.40f));
        }
        for (String[] pair : TEXT_PAIRS) {
            Integer fg = theme.get(pair[0]), bg = theme.get(pair[1]);
            if (fg != null && bg != null) theme.put(pair[0], readable(fg, bg));
        }

        Bitmap wallpaper = wallpaper(hue, gray, pattern, black);
        try (OutputStream stream = new FileOutputStream(out)) {
            for (Map.Entry<String, Integer> e : theme.entrySet()) {
                stream.write((e.getKey() + "=" + e.getValue() + "\n").getBytes(StandardCharsets.UTF_8));
            }
            stream.write("WPS\n".getBytes(StandardCharsets.UTF_8));
            wallpaper.compress(Bitmap.CompressFormat.JPEG, 90, stream);
            stream.write("\nWPE\n".getBytes(StandardCharsets.UTF_8));
        } finally {
            wallpaper.recycle();
        }
    }

    private static int hsv(float h, float s, float v) {
        return Color.HSVToColor(new float[]{h, s, v});
    }

    /** {primary hue, secondary hue, colorfulness} */
    private static float[] dominantHues(Bitmap image) {
        double[] bins = new double[36];
        double total = 0;
        int count = 0;
        float[] hsv = new float[3];
        int step = Math.max(1, Math.min(image.getWidth(), image.getHeight()) / 200);
        for (int y = 0; y < image.getHeight(); y += step) {
            for (int x = 0; x < image.getWidth(); x += step) {
                int c = image.getPixel(x, y);
                if (Color.alpha(c) < 128) continue;
                Color.colorToHSV(c, hsv);
                count++;
                if (hsv[1] < 0.2f || hsv[2] < 0.2f) continue;
                double weight = hsv[1] * hsv[2];
                bins[(int) (hsv[0] / 10f) % 36] += weight;
                total += weight;
            }
        }
        int first = 0;
        for (int i = 1; i < 36; i++) if (bins[i] > bins[first]) first = i;
        int second = -1;
        for (int i = 0; i < 36; i++) {
            int distance = Math.min(Math.abs(i - first), 36 - Math.abs(i - first));
            if (distance >= 4 && (second < 0 || bins[i] > bins[second])) second = i;
        }
        float a = first * 10 + 5;
        float b = bins[second] > bins[first] * 0.15 ? second * 10 + 5 : a;
        return new float[]{a, b, count == 0 ? 0 : (float) (total / count)};
    }

    private static int recolor(String key, int color, float[] hue, boolean gray) {
        String k = key.toLowerCase(java.util.Locale.ROOT);
        if (k.contains("red") || k.contains("green") || k.contains("error")
                || k.startsWith("avatar_background") || k.startsWith("avatar_nameinmessage")) {
            return color;
        }
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        if (hsv[1] < 0.35f || hsv[2] < 0.35f) {
            hsv[1] = gray ? 0 : (hsv[2] < 0.5f ? 0.28f : Math.min(hsv[1], 0.08f));
            hsv[0] = hue[0];
        } else {
            hsv[0] = k.contains("out") ? hue[1] : hue[0];
            if (gray) hsv[1] = 0;
        }
        return Color.HSVToColor(Color.alpha(color), hsv);
    }

    private static double luminance(int c) {
        double[] v = {Color.red(c) / 255.0, Color.green(c) / 255.0, Color.blue(c) / 255.0};
        for (int i = 0; i < 3; i++) {
            v[i] = v[i] <= 0.03928 ? v[i] / 12.92 : Math.pow((v[i] + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
    }

    private static double contrast(int a, int b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    /** Pushes text toward white or black until WCAG 4.5:1. */
    private static int readable(int fg, int bg) {
        int target = contrast(Color.WHITE, bg) >= contrast(Color.BLACK, bg) ? Color.WHITE : Color.BLACK;
        int color = fg | 0xff000000;
        for (int i = 1; i <= 10 && contrast(color, bg) < 4.5; i++) {
            float t = i / 10f;
            color = Color.rgb(
                    Math.round(Color.red(fg) * (1 - t) + Color.red(target) * t),
                    Math.round(Color.green(fg) * (1 - t) + Color.green(target) * t),
                    Math.round(Color.blue(fg) * (1 - t) + Color.blue(target) * t));
        }
        return color;
    }

    private static Bitmap wallpaper(float[] hue, boolean gray, int pattern, boolean black) {
        Bitmap bitmap = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(black ? Color.BLACK : hsv(hue[0], gray ? 0 : 0.45f, 0.12f));
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Random random = new Random(11);
        if (pattern == PATTERN_LILIES) {
            int violet = hsv(hue[0], gray ? 0 : 0.85f, 0.75f) & 0xffffff;
            paint.setStrokeWidth(2);
            for (int i = 0; i < 260; i++) {
                boolean top = i % 2 == 0;
                float x = top ? 1080 - random.nextInt(420) : random.nextInt(420);
                float y = top ? random.nextInt(380) : 2400 - random.nextInt(380);
                paint.setColor(violet | (20 + random.nextInt(50)) << 24);
                canvas.drawLine(x, y, x + 40 + random.nextInt(90), y - 30 - random.nextInt(50), paint);
            }
            int[][] blooms = {{930, 250, 95}, {820, 370, 62}, {1010, 430, 55}, {110, 2080, 100}, {250, 2200, 70}, {70, 2260, 52}};
            for (int[] b : blooms) {
                float turn = random.nextFloat() * 57;
                for (int i = 0; i < 7; i++) {
                    petal(canvas, paint, b[0], b[1], turn + i * 360f / 7, b[2] * (0.85f + random.nextFloat() * 0.3f), 110);
                }
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.BLACK);
                canvas.drawCircle(b[0], b[1], 7, paint);
            }
        }
        if (pattern != PATTERN_NONE) {
            int count = pattern == PATTERN_PETALS ? 45 : 14;
            for (int i = 0; i < count; i++) {
                petal(canvas, paint, random.nextInt(1080), random.nextInt(2400), random.nextFloat() * 360, 25 + random.nextInt(30), 45);
            }
        }
        return bitmap;
    }

    private static void petal(Canvas canvas, Paint paint, float x, float y, float degrees, float length, int alpha) {
        Path path = new Path();
        path.moveTo(0, 0);
        path.quadTo(length * 0.45f, -length * 0.27f, length, 0);
        path.quadTo(length * 0.45f, length * 0.27f, 0, 0);
        canvas.save();
        canvas.translate(x, y);
        canvas.rotate(degrees);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(alpha, 178, 160, 190));
        canvas.drawPath(path, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2);
        paint.setColor(Color.argb(alpha, 215, 200, 225));
        canvas.drawPath(path, paint);
        canvas.drawLine(0, 0, length * 0.6f, 0, paint);
        canvas.restore();
        paint.setStyle(Paint.Style.FILL);
    }
}
