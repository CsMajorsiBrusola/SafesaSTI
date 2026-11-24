
package com.example.myapplication.ui;

import android.os.Handler;
import android.os.Looper;
import android.view.View;

public class AutoDismissNoticeController {

    private final View targetView;
    private final long timeoutMillis;
    private final Runnable onDismissed;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideRunnable = this::dismiss;

    private boolean isDismissing = false;

    public AutoDismissNoticeController(View targetView, long timeoutMillis, Runnable onDismissed) {
        this.targetView = targetView;
        this.timeoutMillis = timeoutMillis;
        this.onDismissed = onDismissed;
    }

    public void attach() {
        targetView.setClickable(true);
        targetView.setOnClickListener(v -> dismiss());
    }

    public void show() {
        targetView.animate().cancel();
        isDismissing = false;

        targetView.setAlpha(1f);
        targetView.setVisibility(View.VISIBLE);

        handler.removeCallbacks(hideRunnable);
        handler.postDelayed(hideRunnable, timeoutMillis);
    }

    public void dismiss() {
        handler.removeCallbacks(hideRunnable);

        if (isDismissing || targetView.getVisibility() != View.VISIBLE) {
            return;
        }

        isDismissing = true;

        targetView.animate()
                .alpha(0f)
                .setDuration(250)
                .withEndAction(() -> {
                    targetView.setVisibility(View.GONE);
                    isDismissing = false;

                    if (onDismissed != null) {
                        onDismissed.run();
                    }
                })
                .start();
    }

    public void cancel() {
        handler.removeCallbacks(hideRunnable);
        targetView.animate().cancel();
        isDismissing = false;
    }
}
