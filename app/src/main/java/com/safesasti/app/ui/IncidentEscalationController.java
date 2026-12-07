package com.safesasti.app.ui;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageButton;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;

import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.safesasti.app.R;
import com.safesasti.app.audio.VoiceRecorderController;
import com.safesasti.app.data.IncidentEscalationRepository;
import com.safesasti.app.model.EscalationCooldown;
import com.safesasti.app.model.EscalationPriority;
import com.safesasti.app.model.EscalationReason;
import com.safesasti.app.model.EscalationSummary;
import com.safesasti.app.model.ReportAudio;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

final class IncidentEscalationController {
    private static final int MAX_RECORDING_MILLIS = 15_000;
    private static final Executor AUDIO_PREPARATION_EXECUTOR = Executors.newSingleThreadExecutor();

    private enum ReasonOption {
        ASSISTANCE_DELAYED(R.id.escalationAssistanceDelayed, EscalationReason.ASSISTANCE_DELAYED),
        SITUATION_WORSENING(R.id.escalationSituationWorsening, EscalationReason.SITUATION_WORSENING),
        IMMEDIATE_THREAT_TO_LIFE(R.id.escalationImmediateThreat,
                EscalationReason.IMMEDIATE_THREAT_TO_LIFE),
        ADDITIONAL_CASUALTIES(R.id.escalationAdditionalCasualties,
                EscalationReason.ADDITIONAL_CASUALTIES),
        OTHER(R.id.escalationOther, EscalationReason.OTHER);

        final int viewId;
        final EscalationReason reason;

        ReasonOption(int viewId, EscalationReason reason) {
            this.viewId = viewId;
            this.reason = reason;
        }
    }

    private enum PriorityStyle {
        HIGH(R.string.escalation_high, R.color.conduct_cautioned),
        URGENT(R.string.escalation_urgent, R.color.conduct_flagged),
        CRITICAL(R.string.escalation_critical, R.color.conduct_restricted);

        final int label;
        final int color;

        PriorityStyle(int label, int color) {
            this.label = label;
            this.color = color;
        }

        static PriorityStyle forPriority(EscalationPriority priority) {
            switch (priority) {
                case HIGH: return HIGH;
                case URGENT: return URGENT;
                case CRITICAL: return CRITICAL;
            }
            throw new AssertionError(priority);
        }
    }

    private enum SubmissionState {
        UNAVAILABLE, COOLDOWN, COOLDOWN_UNKNOWN, SUBMITTING, SUCCESS, FAILURE
    }

    private final Context context;
    private final IncidentEscalationRepository repository;
    private final Runnable requestMicrophonePermission;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Dialog dialog;
    private FirebaseAuth.AuthStateListener accountListener;
    private Runnable dismissAfterSuccess;
    private Dialog pendingMicrophoneDialog;
    private DocumentSnapshot incident;
    private boolean confirmedIncident;
    private EscalationReason reason;
    private VoiceRecorderController recorder;
    private CountDownTimer countdown;
    private IncidentEscalationRepository.PreparedSubmission preparedSubmission;
    private SubmissionState submissionState = SubmissionState.UNAVAILABLE;
    private boolean submissionInFlight;
    private boolean cooldownActive;

    IncidentEscalationController(Context context, IncidentEscalationRepository repository,
                                 Runnable requestMicrophonePermission) {
        this.context = context;
        this.repository = repository;
        this.requestMicrophonePermission = requestMicrophonePermission;
    }

    static boolean isEligible(DocumentSnapshot report) {
        return isOpenStatus(report.get("status"));
    }

    static boolean isOpenStatus(Object status) {
        return "pending".equals(status) || "responding".equals(status);
    }

    boolean isShowing() {
        return dialog != null || submissionInFlight;
    }

    void show(DocumentSnapshot report, boolean confirmed) {
        if (submissionInFlight || !isEligible(report)) {
            return;
        }
        dismiss();
        incident = report;
        confirmedIncident = confirmed;
        Dialog opened = new Dialog(context);
        dialog = opened;
        opened.requestWindowFeature(Window.FEATURE_NO_TITLE);
        opened.setContentView(R.layout.dialog_incident_escalation);
        ((TextView) opened.findViewById(R.id.escalationTitle))
                .setText(titleLabel(context, report));
        opened.findViewById(R.id.escalationUnavailable).setVisibility(
                IncidentEscalationRepository.isSubmissionEnabled() ? View.GONE : View.VISIBLE);
        opened.setCanceledOnTouchOutside(true);
        opened.setOnDismissListener(ignored -> {
            if (dialog == opened) {
                release();
            }
        });
        accountListener = ignored -> {
            if (dialog == opened && !isCurrentOwner(report)) {
                dismiss();
            }
        };
        FirebaseAuth.getInstance().addAuthStateListener(accountListener);

        ViewCompat.setAccessibilityHeading(opened.findViewById(R.id.escalationTitle), true);
        ViewCompat.setAccessibilityHeading(opened.findViewById(R.id.escalationReasonHeading), true);
        ViewCompat.setAccessibilityHeading(opened.findViewById(R.id.escalationAudioHeading), true);
        opened.findViewById(R.id.escalationClose).setOnClickListener(view -> dismiss());
        opened.findViewById(R.id.escalationConfirm).setOnClickListener(view -> confirmEscalation());
        RadioGroup reasons = opened.findViewById(R.id.escalationReasons);
        for (ReasonOption option : ReasonOption.values()) {
            styleReason(reasons.findViewById(option.viewId),
                    PriorityStyle.forPriority(option.reason.getPriority()).color);
        }
        reasons.setOnCheckedChangeListener((group, checkedId) -> selectReason(checkedId));

        TextView audioHeading = opened.findViewById(R.id.escalationAudioHeading);
        String heading = context.getString(R.string.escalation_voice_update);
        SpannableString audioTitle = new SpannableString(heading + " "
                + context.getString(R.string.escalation_optional_audio));
        audioTitle.setSpan(new ForegroundColorSpan(color(R.color.profile_text_secondary)),
                heading.length(), audioTitle.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        audioHeading.setText(audioTitle);

        TextView audioStatus = opened.findViewById(R.id.escalationAudioStatus);
        audioStatus.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                audioStatus.setVisibility(text.length() == 0 ? View.GONE : View.VISIBLE);
            }

            @Override
            public void afterTextChanged(Editable text) {}
        });

        ImageButton record = opened.findViewById(R.id.escalationRecord);
        recorder = new VoiceRecorderController(record, audioStatus,
                opened.findViewById(R.id.escalationTimer), opened.findViewById(R.id.escalationWaveform),
                MAX_RECORDING_MILLIS, null, false);
        recorder.attach(() -> {
            if (pendingMicrophoneDialog == null) {
                pendingMicrophoneDialog = opened;
                requestMicrophonePermission.run();
            }
        }, this::updateConfirmation);
        opened.findViewById(R.id.escalationClearAudio).setOnClickListener(view -> recorder.reset());

        refreshAvailability();
        opened.show();
        Window window = opened.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(context.getResources().getDisplayMetrics().widthPixels - dp(32),
                    dp(480));
            window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void styleReason(RadioButton button, int priorityColor) {
        int[] checked = {android.R.attr.state_checked};
        StateListDrawable background = new StateListDrawable();
        background.addState(checked, reasonSurface(R.color.escalation_reason_selected,
                priorityColor));
        background.addState(new int[0], reasonSurface(R.color.escalation_reason_surface,
                R.color.profile_border));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(color(R.color.profile_ripple)),
                background, null));

        StateListDrawable indicator = new StateListDrawable();
        Drawable selected = ContextCompat.getDrawable(context, R.drawable.ic_escalation_radio_checked)
                .mutate();
        selected.setTint(color(priorityColor));
        indicator.addState(checked, selected);
        Drawable unselected = ContextCompat.getDrawable(context, R.drawable.ic_escalation_radio)
                .mutate();
        unselected.setTint(color(R.color.profile_text_secondary));
        indicator.addState(new int[0], unselected);
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(
                button.getCompoundDrawablesRelative()[0], null, indicator, null);
    }

    private GradientDrawable reasonSurface(int surface, int border) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color(surface));
        shape.setStroke(dp(1), color(border));
        shape.setCornerRadius(dp(12));
        return shape;
    }

    private int color(int resourceId) {
        return ContextCompat.getColor(context, resourceId);
    }

    void onMicrophonePermissionResult(boolean granted) {
        Dialog requested = pendingMicrophoneDialog;
        pendingMicrophoneDialog = null;
        if (dialog == requested && requested != null && requested.isShowing()) {
            TextView status = requested.findViewById(R.id.escalationAudioStatus);
            status.setText(granted ? R.string.escalation_mic_ready : R.string.escalation_mic_denied);
        }
    }

    void updateIncidents(List<DocumentSnapshot> reports, boolean confirmed) {
        if (dialog == null || incident == null) {
            return;
        }
        for (DocumentSnapshot report : reports) {
            if (incident.getId().equals(report.getId())) {
                incident = report;
                confirmedIncident = confirmed;
                refreshAvailability();
                return;
            }
        }
        if (confirmed) {
            dismiss();
        } else {
            confirmedIncident = false;
            refreshAvailability();
        }
    }

    void dismiss() {
        Dialog opened = dialog;
        release();
        if (opened != null) {
            opened.dismiss();
        }
    }

    private void release() {
        stopCountdown();
        if (accountListener != null) {
            FirebaseAuth.getInstance().removeAuthStateListener(accountListener);
            accountListener = null;
        }
        if (dismissAfterSuccess != null) {
            mainHandler.removeCallbacks(dismissAfterSuccess);
            dismissAfterSuccess = null;
        }
        dialog = null;
        if (recorder != null) {
            recorder.reset();
            recorder = null;
        }
        incident = null;
        reason = null;
        preparedSubmission = null;
        submissionState = SubmissionState.UNAVAILABLE;
        cooldownActive = false;
    }

    private boolean canConfirm() {
        return IncidentEscalationRepository.isSubmissionEnabled() && dialog != null && !submissionInFlight
                && submissionState != SubmissionState.SUCCESS && reason != null
                && !recorder.isRecording() && isCurrentOwner(incident)
                && (preparedSubmission != null || (confirmedIncident && !cooldownActive));
    }

    private void updateConfirmation() {
        if (dialog != null) {
            View confirm = dialog.findViewById(R.id.escalationConfirm);
            boolean enabled = canConfirm();
            confirm.setEnabled(enabled);
            confirm.setAlpha(enabled ? 1f : 0.55f);
        }
    }

    private void confirmEscalation() {
        if (!canConfirm()) {
            return;
        }
        Dialog opened = dialog;
        DocumentSnapshot report = incident;
        submissionInFlight = true;
        stopCountdown();
        setDraftEditingEnabled(false);
        renderState(SubmissionState.SUBMITTING, 0);
        if (preparedSubmission != null) {
            submitPrepared(opened, report);
            return;
        }

        EscalationReason selectedReason = reason;
        File recording = recorder.getAudioFile();
        TaskCompletionSource<IncidentEscalationRepository.PreparedSubmission> preparation =
                new TaskCompletionSource<>();
        try {
            AUDIO_PREPARATION_EXECUTOR.execute(() -> {
                try {
                    preparation.setResult(repository.prepareSubmission(report, selectedReason,
                            recording == null ? null : readRecording(recording)));
                } catch (Exception exception) {
                    preparation.setException(exception);
                }
            });
        } catch (RuntimeException exception) {
            preparation.setException(exception);
        }
        preparation.getTask().addOnCompleteListener(task -> {
                    if (!isCurrentDialog(opened, report)) {
                        submissionInFlight = false;
                        return;
                    }
                    if (!task.isSuccessful()) {
                        submissionInFlight = false;
                        setDraftEditingEnabled(true);
                        renderState(SubmissionState.FAILURE, 0);
                        return;
                    }
                    preparedSubmission = task.getResult();
                    recorder.reset();
                    setDraftEditingEnabled(false);
                    submitPrepared(opened, report);
                });
    }

    private void submitPrepared(Dialog opened, DocumentSnapshot report) {
        repository.submitEscalation(preparedSubmission).addOnCompleteListener(task -> {
            submissionInFlight = false;
            if (!isCurrentDialog(opened, report)) {
                return;
            }
            if (task.isSuccessful()) {
                preparedSubmission = null;
                renderState(SubmissionState.SUCCESS, 0);
                Dialog completedDialog = dialog;
                dismissAfterSuccess = () -> {
                    if (dialog == completedDialog) {
                        dismiss();
                    }
                };
                mainHandler.postDelayed(dismissAfterSuccess, 1000L);
            } else {
                // Retry the exact prepared payload and request ID after an uncertain result.
                renderState(SubmissionState.FAILURE, 0);
            }
        });
    }

    private boolean isCurrentDialog(Dialog opened, DocumentSnapshot report) {
        return dialog == opened && opened.isShowing() && isCurrentOwner(report);
    }

    private boolean isCurrentOwner(DocumentSnapshot report) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null && user.getUid().equals(report.get("reporterUid"));
    }

    private void setDraftEditingEnabled(boolean enabled) {
        for (ReasonOption option : ReasonOption.values()) {
            dialog.findViewById(option.viewId).setEnabled(enabled);
        }
        dialog.findViewById(R.id.escalationRecord).setEnabled(enabled);
        dialog.findViewById(R.id.escalationClearAudio).setEnabled(enabled);
    }

    private static byte[] readRecording(File recording) throws IOException {
        try (FileInputStream input = new FileInputStream(recording);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (output.size() + read > ReportAudio.MAX_AUDIO_SIZE_BYTES) {
                    throw new IOException("Escalation recording exceeds the size limit");
                }
                output.write(buffer, 0, read);
            }
            if (output.size() == 0) {
                throw new IOException("Escalation recording is empty");
            }
            return output.toByteArray();
        }
    }

    private void selectReason(int checkedId) {
        for (ReasonOption option : ReasonOption.values()) {
            if (option.viewId == checkedId) {
                reason = option.reason;
                refreshAvailability();
                return;
            }
        }
    }

    private void refreshAvailability() {
        stopCountdown();
        EscalationSummary incidentSummary = IncidentEscalationRepository.summaryFromReport(incident);

        TextView priority = dialog.findViewById(R.id.escalationPriority);
        if (reason == null) {
            priority.setText(R.string.escalation_select_reason);
            priority.setTextColor(color(R.color.profile_text_secondary));
        } else {
            PriorityStyle style = PriorityStyle.forPriority(reason.getPriority());
            priority.setText(style.label);
            priority.setTextColor(color(style.color));
        }

        long remaining = 0;
        if (reason != null) {
            remaining = confirmedIncident
                    ? repository.getEstimatedCooldownMillis(incidentSummary, reason.getPriority())
                    : EscalationCooldown.UNKNOWN_MILLIS;
        }
        cooldownActive = remaining > 0;
        if (submissionInFlight || submissionState == SubmissionState.SUCCESS
                || (submissionState == SubmissionState.FAILURE && preparedSubmission != null)) {
            updateConfirmation();
            return;
        }
        if (!cooldownActive) {
            renderState(remaining == EscalationCooldown.UNKNOWN_MILLIS
                    ? SubmissionState.COOLDOWN_UNKNOWN : SubmissionState.UNAVAILABLE, 0);
            return;
        }
        Dialog opened = dialog;
        renderState(SubmissionState.COOLDOWN, remaining);
        countdown = new CountDownTimer(remaining, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                renderState(SubmissionState.COOLDOWN, millisUntilFinished);
            }

            @Override
            public void onFinish() {
                if (dialog == opened && opened.isShowing()) {
                    if (isCurrentOwner(incident)) {
                        // Recheck the newest report snapshot and trusted-time estimate locally.
                        refreshAvailability();
                    } else {
                        dismiss();
                    }
                }
            }
        }.start();
    }

    private void renderState(SubmissionState state, long remainingMillis) {
        submissionState = state;
        TextView feedback = dialog.findViewById(R.id.escalationFeedback);
        View feedbackCard = dialog.findViewById(R.id.escalationFeedbackCard);
        TextView confirm = dialog.findViewById(R.id.escalationConfirm);
        updateConfirmation();
        if (state == SubmissionState.COOLDOWN) {
            long seconds = (remainingMillis + 999) / 1000;
            confirm.setText(context.getString(R.string.escalation_confirm_cooldown,
                    seconds / 60, seconds % 60));
        } else {
            confirm.setText(R.string.escalation_confirm);
        }
        feedbackCard.setVisibility(state == SubmissionState.UNAVAILABLE
                || state == SubmissionState.COOLDOWN ? View.GONE : View.VISIBLE);
        switch (state) {
            case COOLDOWN:
                break;
            case COOLDOWN_UNKNOWN:
                feedback.setText(R.string.escalation_cooldown_unknown);
                break;
            case SUBMITTING:
                feedback.setText(R.string.escalation_submitting);
                break;
            case SUCCESS:
                feedback.setText(R.string.escalation_success);
                break;
            case FAILURE:
                feedback.setText(R.string.escalation_failure);
                break;
            case UNAVAILABLE:
                feedback.setText(R.string.escalation_unavailable);
                break;
        }
    }

    static CharSequence summary(Context context, DocumentSnapshot report) {
        return formatProfileSummary(context, IncidentEscalationRepository.summaryFromReport(report));
    }

    private static CharSequence titleLabel(Context context, DocumentSnapshot report) {
        EscalationSummary summary = IncidentEscalationRepository.summaryFromReport(report);
        Long count = summary.getCount();
        if (count == null) {
            return context.getText(R.string.escalation_title);
        }
        return context.getString(R.string.escalation_action_count,
                summary.isLegacy() ? 0L : count);
    }

    private static CharSequence formatProfileSummary(Context context, EscalationSummary summary) {
        Long count = summary.getCount();
        if (summary.isLegacy() || count == null) {
            return "";
        }
        Long unacknowledged = summary.getUnacknowledgedCount();
        if (unacknowledged == null) {
            return "";
        }
        return context.getString(R.string.escalation_acknowledgement_counts,
                count - unacknowledged, unacknowledged);
    }

    private void stopCountdown() {
        if (countdown != null) {
            countdown.cancel();
            countdown = null;
        }
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
