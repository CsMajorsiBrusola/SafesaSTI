package com.example.myapplication.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.view.Window;

import com.example.myapplication.R;

public class SOSConfirmationDialogController {

    private final Context context;
    private final long autoDismissMs;
    private final Runnable onDismissedCallback;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Dialog dialog;

    public SOSConfirmationDialogController(Context context, long autoDismissMs, Runnable onDismissedCallback) {
        this.context = context;
        this.autoDismissMs = autoDismissMs;
        this.onDismissedCallback = onDismissedCallback;
    }

    public void show() {
        dismiss(); // Ensure no duplicate dialogs stack

        dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_sos_confirmation);
        dialog.setCanceledOnTouchOutside(true);

        if (dialog.getWindow() != null) {
            // Transparent window background so CardView rounded corners render cleanly
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }

        // Allow tapping inside the card itself to dismiss immediately
        dialog.findViewById(R.id.dialogContentContainer).setOnClickListener(v -> dialog.dismiss());

        // Fires whether dismissed by timer, outside tap, inside tap, or back button
        dialog.setOnDismissListener(d -> {
            handler.removeCallbacksAndMessages(null);
            onDismissedCallback.run();
        });

        dialog.show();
        handler.postDelayed(this::dismiss, autoDismissMs);
    }

    public void dismiss() {
        handler.removeCallbacksAndMessages(null);
        if (dialog != null && dialog.isShowing()) {
            dialog.dismiss();
        }
    }
}