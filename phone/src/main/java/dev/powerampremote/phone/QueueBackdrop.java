package dev.powerampremote.phone;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;

/** One ephemeral, bounded Player-only backdrop. No image analysis, disk cache or playback owner. */
final class QueueBackdrop {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static long generation;
    private static Thread worker;
    private static Bitmap ready;

    static void prepare(Activity activity, View playerContent, Runnable completed) {
        clear();
        long token = generation;
        View scene = activity.findViewById(android.R.id.content);
        if (scene.getWidth() <= 0 || scene.getHeight() <= 0) { completed.run(); return; }
        float scale = Math.min(1f, QueueBackdropBlur.MAX_EDGE / (float) Math.max(scene.getWidth(), scene.getHeight()));
        Bitmap snapshot = Bitmap.createBitmap(Math.max(1, Math.round(scene.getWidth() * scale)),
                Math.max(1, Math.round(scene.getHeight() * scale)), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(snapshot);
        canvas.drawColor(0xff101720);
        canvas.scale(scale, scale);
        int[] sceneLocation = new int[2], contentLocation = new int[2];
        scene.getLocationInWindow(sceneLocation);
        playerContent.getLocationInWindow(contentLocation);
        // Never copy navigation or a mini-player into a second layer.
        canvas.clipRect(0, 0, scene.getWidth(), contentLocation[1] - sceneLocation[1] + playerContent.getHeight());
        try {
            scene.draw(canvas);
        } catch (RuntimeException unsupportedSoftwareDraw) {
            // A platform-only/hardware bitmap may not be software-drawable. Stay readable, not blank.
            completed.run();
            return;
        }
        worker = new Thread(() -> {
            int width = snapshot.getWidth(), height = snapshot.getHeight();
            int[] pixels = new int[width * height];
            snapshot.getPixels(pixels, 0, width, 0, 0, width, height);
            QueueBackdropBlur.blur(pixels, width, height);
            if (Thread.currentThread().isInterrupted()) return;
            snapshot.setPixels(pixels, 0, width, 0, 0, width, height);
            MAIN.post(() -> {
                if (token != generation) return;
                worker = null;
                ready = snapshot;
                completed.run();
            });
        }, "QueueBackdrop");
        worker.setDaemon(true);
        worker.start();
    }

    static Drawable drawable(Activity activity) {
        if (ready == null) return new ColorDrawable(0xff101720);
        BitmapDrawable image = new BitmapDrawable(activity.getResources(), ready);
        image.setGravity(Gravity.FILL);
        image.setFilterBitmap(true);
        return new LayerDrawable(new Drawable[]{image, new ColorDrawable(0x40101720)});
    }

    static void clear() {
        generation++;
        if (worker != null) worker.interrupt();
        worker = null;
        ready = null; // Do not recycle a bitmap still drawn by the outgoing Queue window.
    }

    private QueueBackdrop() { }
}
