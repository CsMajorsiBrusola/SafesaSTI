package com.safesasti.app.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.view.ViewGroup;
import android.view.Window;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.text.format.DateUtils;

import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;

import com.google.firebase.Timestamp;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SnapshotMetadata;
import com.safesasti.app.R;
import com.safesasti.app.data.ReporterConductRepository;
import com.safesasti.app.data.IncidentEscalationRepository;
import com.safesasti.app.data.ReporterProfileRepository;
import com.safesasti.app.data.ReportRateLimitRepository;
import com.safesasti.app.data.UserSessionManager;
import com.safesasti.app.model.ConductStatus;
import com.safesasti.app.model.ReporterConductProfile;
import com.safesasti.app.model.SOSMode;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class ReporterProfileController {
    private final Context context;
    private final UserSessionManager session;
    private final ReporterConductRepository conduct = new ReporterConductRepository();
    private final ReporterProfileRepository repository = new ReporterProfileRepository();
    private final ReportRateLimitRepository rateLimits;
    private final IncidentEscalationController escalation;
    private Dialog dialog;
    private Dialog existingIncidentDialog;
    private boolean checkingIncidents;
    private int incidentCheckGeneration;
    private ReportTracking tracking;

    public ReporterProfileController(Context context, Runnable requestMicrophonePermission) {
        this.context = context;
        session = new UserSessionManager(context);
        rateLimits = new ReportRateLimitRepository(context);
        escalation = new IncidentEscalationController(context,
                new IncidentEscalationRepository(rateLimits), requestMicrophonePermission);
    }

    public void onEscalationMicrophonePermissionResult(boolean granted) {
        escalation.onMicrophonePermissionResult(granted);
    }

    public void show() {
        dismiss();
        String uid = session.getFirebaseUid();
        if (uid == null) {
            return;
        }

        Dialog opened = new Dialog(context);
        dialog = opened;
        opened.requestWindowFeature(Window.FEATURE_NO_TITLE);
        opened.setContentView(R.layout.dialog_reporter_profile);
        ViewCompat.setAccessibilityHeading(opened.findViewById(R.id.profileTitle), true);
        ViewCompat.setAccessibilityHeading(opened.findViewById(R.id.profileConductHeading), true);
        ViewCompat.setAccessibilityHeading(opened.findViewById(R.id.profileLatestHeading), true);
        ReportTracking reports = new ReportTracking(opened, uid);
        tracking = reports;
        opened.setCanceledOnTouchOutside(true);
        FirebaseAuth auth = FirebaseAuth.getInstance();
        FirebaseAuth.AuthStateListener authListener = state -> {
            if (dialog == opened && !uid.equals(session.getFirebaseUid())) {
                dismiss();
            }
        };
        opened.setOnDismissListener(ignored -> {
            auth.removeAuthStateListener(authListener);
            reports.close();
            if (dialog == opened) {
                escalation.dismiss();
                dialog = null;
                tracking = null;
            }
        });
        opened.findViewById(R.id.profileClose).setOnClickListener(view -> dismiss());
        reports.setupIncidentToggle();
        opened.findViewById(R.id.profileIdentityRetry)
                .setOnClickListener(view -> loadIdentity(opened, uid));
        opened.findViewById(R.id.profileConductRetry)
                .setOnClickListener(view -> loadConduct(opened, uid, false));
        opened.show();
        auth.addAuthStateListener(authListener);

        Window window = opened.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(context.getResources().getDisplayMetrics().widthPixels
                    - dp(32), dp(480));
            window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        reports.observeUnresolved();
        loadIdentity(opened, uid);
        loadConduct(opened, uid, true);
    }

    public void dismiss() {
        incidentCheckGeneration++;
        if (existingIncidentDialog != null) {
            existingIncidentDialog.dismiss();
            existingIncidentDialog = null;
        }
        escalation.dismiss();
        Dialog opened = dialog;
        dialog = null;
        if (tracking != null) {
            tracking.close();
            tracking = null;
        }
        if (opened != null) {
            opened.dismiss();
        }
    }

    public void checkExistingIncident(SOSMode mode, Runnable reportNew) {
        if (checkingIncidents || existingIncidentDialog != null || escalation.isShowing()) {
            return;
        }
        String uid = session.getFirebaseUid();
        if (uid == null) {
            reportNew.run();
            return;
        }
        checkingIncidents = true;
        int generation = ++incidentCheckGeneration;
        Tasks.withTimeout(repository.getUnresolvedReports(uid), 3, TimeUnit.SECONDS)
                .addOnCompleteListener(task -> {
                    checkingIncidents = false;
                    if (generation != incidentCheckGeneration
                            || !uid.equals(session.getFirebaseUid())) {
                        return;
                    }
                    List<DocumentSnapshot> matches = new ArrayList<>();
                    if (task.isSuccessful() && !isUnconfirmed(task.getResult().getMetadata())) {
                        for (DocumentSnapshot report : task.getResult()) {
                            if (isDuplicateCandidate(uid, mode.name(), report.get("reporterUid"),
                                    report.get("emergencyType"), report.get("status"))) {
                                matches.add(report);
                            }
                        }
                    }
                    if (matches.isEmpty()) {
                        reportNew.run();
                    } else {
                        showExistingIncidents(matches, uid, reportNew);
                    }
                });
    }

    static boolean isDuplicateCandidate(String uid, String category, Object owner,
                                        Object reportCategory, Object status) {
        return uid.equals(owner) && category.equals(reportCategory)
                && IncidentEscalationController.isOpenStatus(status);
    }

    private void showExistingIncidents(List<DocumentSnapshot> matches, String uid, Runnable reportNew) {
        Dialog opened = new Dialog(context);
        existingIncidentDialog = opened;
        opened.requestWindowFeature(Window.FEATURE_NO_TITLE);
        opened.setContentView(R.layout.dialog_existing_incident);
        opened.setCanceledOnTouchOutside(true);
        FirebaseAuth auth = FirebaseAuth.getInstance();
        FirebaseAuth.AuthStateListener accountListener = ignored -> {
            if (!uid.equals(session.getFirebaseUid())) {
                opened.dismiss();
            }
        };
        opened.setOnDismissListener(ignored -> {
            auth.removeAuthStateListener(accountListener);
            if (existingIncidentDialog == opened) {
                existingIncidentDialog = null;
            }
        });
        opened.findViewById(R.id.profileClose).setOnClickListener(view -> opened.dismiss());
        RadioGroup options = opened.findViewById(R.id.existingIncidentOptions);
        for (int i = 0; i < matches.size(); i++) {
            DocumentSnapshot report = matches.get(i);
            RadioButton option = new RadioButton(context);
            option.setId(i + 1);
            option.setMinHeight(dp(48));
            option.setPadding(dp(12), dp(8), dp(12), dp(8));
            option.setTextColor(ContextCompat.getColor(context, R.color.profile_text_primary));
            option.setButtonTintList(ContextCompat.getColorStateList(context, R.color.profile_text_primary));
            option.setBackgroundResource(R.drawable.bg_profile_action);
            Object submitted = report.get("createdAt");
            Long count = IncidentEscalationRepository.summaryFromReport(report).getCount();
            CharSequence details = describeReport(report, false);
            if (submitted instanceof Timestamp) {
                details = TextUtils.concat(details, "\n", DateUtils.getRelativeTimeSpanString(
                        ((Timestamp) submitted).toDate().getTime(),
                        System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS));
            }
            if (count != null) {
                details = TextUtils.concat(details, "\n", context.getString(R.string.existing_incident_count, count));
            }
            option.setText(details);
            RadioGroup.LayoutParams params = new RadioGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = dp(4);
            options.addView(option, params);
        }
        options.check(1);
        opened.findViewById(R.id.existingIncidentEscalate).setOnClickListener(view -> {
            int selected = options.getCheckedRadioButtonId() - 1;
            opened.dismiss();
            if (uid.equals(session.getFirebaseUid()) && selected >= 0 && selected < matches.size()) {
                escalation.show(matches.get(selected), true);
            }
        });
        opened.findViewById(R.id.existingIncidentNew).setOnClickListener(view -> {
            opened.dismiss();
            if (uid.equals(session.getFirebaseUid())) {
                reportNew.run();
            }
        });
        opened.show();
        auth.addAuthStateListener(accountListener);
        Window window = opened.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(Math.min(context.getResources().getDisplayMetrics().widthPixels
                    - dp(32), dp(480)), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private boolean isCurrent(Dialog opened, String uid) {
        return dialog == opened && opened.isShowing() && uid != null
                && uid.equals(session.getFirebaseUid());
    }

    private void loadIdentity(Dialog opened, String uid) {
        TextView identity = opened.findViewById(R.id.profileIdentity);
        TextView name = opened.findViewById(R.id.profileName);
        View retry = opened.findViewById(R.id.profileIdentityRetry);
        name.setText(R.string.profile_loading);
        identity.setText("");
        identity.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        repository.getIdentity(uid).addOnCompleteListener(task -> {
            if (!isCurrent(opened, uid)) {
                return;
            }
            if (!task.isSuccessful()) {
                name.setText(R.string.profile_unavailable);
                showReadFailure(identity, task.getException(), "identity");
                identity.setVisibility(View.VISIBLE);
                retry.setVisibility(View.VISIBLE);
                return;
            }
            DocumentSnapshot user = task.getResult();
            if (!user.exists()) {
                name.setText(R.string.profile_identity_empty);
                return;
            }
            String role = user.getString("role");
            name.setText(value(user.getString("fullName")));
            String details = context.getString(R.string.profile_identity_details,
                    value(user.getString("identificationNumber")),
                    roleLabel(role));
            showResult(identity, details, user.getMetadata().isFromCache());
            identity.setVisibility(View.VISIBLE);
        });
    }

    private void loadConduct(Dialog opened, String uid, boolean loadLatestReport) {
        TextView statistics = opened.findViewById(R.id.profileConduct);
        View retry = opened.findViewById(R.id.profileConductRetry);
        retry.setVisibility(View.GONE);
        statistics.setVisibility(View.VISIBLE);
        statistics.setText(R.string.profile_loading);
        conduct.getCurrentProfile(new ReporterConductRepository.ConductProfileCallback() {
            @Override
            public void onSuccess(ReporterConductProfile profile) {
                if (!isCurrent(opened, uid)) {
                    return;
                }
                showConduct(opened, profile, false);
                if (!loadLatestReport) {
                    return;
                }
                String reportId = profile.getLastReportId();
                tracking.startLatest(reportId);
            }

            @Override
            public void onFailure(String message) {
                if (isCurrent(opened, uid)) {
                    conduct.getReference(uid).get(Source.CACHE).addOnCompleteListener(task -> {
                        if (!isCurrent(opened, uid)) {
                            return;
                        }
                        retry.setVisibility(View.VISIBLE);
                        if (task.isSuccessful() && task.getResult().exists()
                                && !task.getResult().getMetadata().hasPendingWrites()) {
                            try {
                                ReporterConductProfile cachedProfile =
                                        ReporterConductProfile.fromDocument(task.getResult());
                                showConduct(opened, cachedProfile, true);
                                if (loadLatestReport) {
                                    tracking.startLatest(cachedProfile.getLastReportId());
                                }
                                return;
                            } catch (RuntimeException invalidProfile) {
                                statistics.setText(message);
                                if (loadLatestReport) {
                                    tracking.startLatest(null);
                                }
                                return;
                            }
                        }
                        statistics.setText(message);
                        if (loadLatestReport) {
                            tracking.startLatest(null);
                        }
                    });
                }
            }
        });
    }

    private void showConduct(Dialog opened, ReporterConductProfile profile, boolean cached) {
        ConductStatus status = rateLimits.hasCachedStatus()
                ? rateLimits.getConductStatus() : null;
        TextView classification = opened.findViewById(R.id.profileClassification);
        classification.setText(value(status == null ? null : status.getDisplayName()));
        classification.setTextColor(ContextCompat.getColor(context, conductColor(status)));
        setCount(opened, R.id.profileReportCount, profile.getTotalReports());
        setCount(opened, R.id.profileRestrictionCount, profile.getTotalRestrictions());
        setCount(opened, R.id.profileSuspensionCount, profile.getTotalSuspensions());
        TextView feedback = opened.findViewById(R.id.profileConduct);
        feedback.setText(cached ? context.getString(R.string.profile_cached) : "");
        feedback.setVisibility(cached ? View.VISIBLE : View.GONE);
    }

    private int conductColor(ConductStatus status) {
        if (status == null) {
            return R.color.profile_text_secondary;
        }
        switch (status) {
            case GOOD_STANDING: return R.color.conduct_good_standing;
            case CAUTIONED: return R.color.conduct_cautioned;
            case FLAGGED: return R.color.conduct_flagged;
            case RESTRICTED: return R.color.conduct_restricted;
            case SUSPENDED: return R.color.conduct_suspended;
            default: return R.color.profile_text_secondary;
        }
    }

    private void setCount(Dialog opened, int id, long count) {
        TextView view = opened.findViewById(id);
        view.setText(java.text.NumberFormat.getIntegerInstance().format(count));
    }

    private final class ReportTracking {
        private final Dialog opened;
        private final String uid;
        private final TextView latest;
        private final TextView latestRetry;
        private final View toggle;
        private final TextView incidentCount;
        private final TextView incidentFeedback;
        private final TextView incidentRetry;
        private final LinearLayout incidentList;
        private final View incidentScroll;
        private final List<DocumentSnapshot> unresolved = new ArrayList<>();

        private ListenerRegistration unresolvedListener;
        private ListenerRegistration latestListener;
        private int unresolvedGeneration;
        private int latestGeneration;
        private boolean queryHasServerResult;
        private boolean queryFailed;
        private boolean cacheReadStarted;
        private boolean latestFailed;
        private String latestId;
        private String expandedReportId;
        private DocumentSnapshot lastLatest;

        ReportTracking(Dialog opened, String uid) {
            this.opened = opened;
            this.uid = uid;
            latest = opened.findViewById(R.id.profileLatest);
            latestRetry = opened.findViewById(R.id.profileLatestRetry);
            toggle = opened.findViewById(R.id.profileIncidentsToggle);
            incidentCount = opened.findViewById(R.id.profileIncidentsCount);
            incidentFeedback = opened.findViewById(R.id.profileIncidentFeedback);
            incidentRetry = opened.findViewById(R.id.profileIncidentsButton);
            incidentList = opened.findViewById(R.id.profileIncidents);
            incidentScroll = opened.findViewById(R.id.profileIncidentScroll);
        }

        void close() {
            unresolvedGeneration++;
            if (unresolvedListener != null) {
                unresolvedListener.remove();
                unresolvedListener = null;
            }
            stopLatestListener();
        }

        void setupIncidentToggle() {
            View panel = opened.findViewById(R.id.profileIncidentsPanel);
            ViewCompat.setStateDescription(toggle, context.getText(R.string.profile_collapsed));
            toggle.setOnClickListener(view -> {
                boolean expand = panel.getVisibility() != View.VISIBLE;
                TransitionManager.beginDelayedTransition((ViewGroup) panel.getParent(),
                        new AutoTransition().setDuration(150));
                panel.setVisibility(expand ? View.VISIBLE : View.GONE);
                ViewCompat.setStateDescription(toggle, context.getText(expand
                        ? R.string.profile_expanded : R.string.profile_collapsed));
                incidentCount.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0,
                        expand ? R.drawable.ic_profile_collapse : R.drawable.ic_profile_expand, 0);
            });
            incidentRetry.setOnClickListener(view -> observeUnresolved());
        }

        void observeUnresolved() {
            if (unresolvedListener != null) {
                unresolvedListener.remove();
            }
            int generation = ++unresolvedGeneration;
            queryHasServerResult = false;
            queryFailed = false;
            unresolved.clear();
            escalation.updateIncidents(unresolved, false);
            renderIncidents(false);
            clearIncidentCount();
            incidentFeedback.setVisibility(View.VISIBLE);
            incidentFeedback.setText(R.string.profile_loading);
            incidentRetry.setVisibility(View.GONE);

            // A latest report previously supplied by the query is awaiting a fresh snapshot.
            if (latestId != null && latestListener == null) {
                latest.setText(R.string.profile_loading);
                cacheReadStarted = false;
            }
            unresolvedListener = repository.observeUnresolvedReports(uid, (snapshot, error) -> {
                if (!isCurrent(opened, uid) || generation != unresolvedGeneration) {
                    return;
                }
                unresolved.clear();
                if (error != null) {
                    queryFailed = true;
                    queryHasServerResult = false;
                    unresolvedListener = null;
                    escalation.updateIncidents(unresolved, false);
                    renderIncidents(false);
                    clearIncidentCount();
                    showReadFailure(incidentFeedback, error, "unresolved reports listener");
                    incidentFeedback.setVisibility(View.VISIBLE);
                    incidentRetry.setVisibility(View.VISIBLE);
                    reconcileLatest();
                    return;
                }
                for (DocumentSnapshot report : snapshot.getDocuments()) {
                    if (owns(report)) {
                        unresolved.add(report);
                    }
                }
                boolean cached = isUnconfirmed(snapshot.getMetadata());
                escalation.updateIncidents(unresolved, !cached);
                queryHasServerResult = !cached;
                queryFailed = false;
                incidentCount.setText(cached
                        ? context.getString(R.string.profile_incidents_saved_count, unresolved.size())
                        : java.text.NumberFormat.getIntegerInstance().format(unresolved.size()));
                toggle.setContentDescription(cached
                        ? context.getString(R.string.profile_incidents_cached_count, unresolved.size())
                        : context.getString(R.string.profile_incidents_count, unresolved.size()));
                renderIncidents(cached);
                if (cached) {
                    incidentFeedback.setText(unresolved.isEmpty()
                            ? R.string.profile_offline : R.string.profile_tracking_cached);
                } else if (unresolved.isEmpty()) {
                    incidentFeedback.setText(R.string.profile_incidents_empty);
                }
                incidentFeedback.setVisibility(cached || unresolved.isEmpty()
                        ? View.VISIBLE : View.GONE);
                incidentRetry.setVisibility(cached ? View.VISIBLE : View.GONE);
                reconcileLatest();
            });
        }

        private void clearIncidentCount() {
            incidentCount.setText("");
            toggle.setContentDescription(context.getText(R.string.profile_incidents));
        }

        void startLatest(String reportId) {
            stopLatestListener();
            latestId = reportId;
            cacheReadStarted = false;
            latestFailed = false;
            lastLatest = null;
            latest.setText(R.string.profile_loading);
            latestRetry.setVisibility(View.GONE);
            if (reportId == null || reportId.isEmpty()) {
                findLatest(null);
            } else {
                reconcileLatest();
            }
        }

        private void findLatest(String missingId) {
            int generation = ++latestGeneration;
            repository.getLatestReport(uid).addOnCompleteListener(task -> {
                if (!isCurrent(opened, uid) || generation != latestGeneration) {
                    return;
                }
                if (!task.isSuccessful()) {
                    showReadFailure(latest, task.getException(), "latest report query");
                    showLatestRetry(() -> startLatest(null));
                    return;
                }
                DocumentSnapshot report = task.getResult().isEmpty() ? null
                        : task.getResult().getDocuments().get(0);
                boolean cached = isUnconfirmed(task.getResult().getMetadata());
                if (!owns(report) || report.getId().equals(missingId)) {
                    latest.setText(cached ? R.string.profile_offline : R.string.profile_reports_empty);
                    if (cached) {
                        showLatestRetry(() -> startLatest(null));
                    }
                    return;
                }
                latestId = report.getId();
                cacheReadStarted = true;
                showLatest(report, cached);
                reconcileLatest();
            });
        }

        private void reconcileLatest() {
            if (latestId == null || latestId.isEmpty()) {
                return;
            }
            for (DocumentSnapshot report : unresolved) {
                if (latestId.equals(report.getId())) {
                    stopLatestListener();
                    latestFailed = false;
                    showLatest(report, !queryHasServerResult);
                    return;
                }
            }
            if (latestListener != null || latestFailed) {
                return;
            }
            if (queryHasServerResult || queryFailed) {
                observeLatest();
            } else if (lastLatest != null) {
                showLatest(lastLatest, true);
            } else if (!cacheReadStarted) {
                cacheReadStarted = true;
                String id = latestId;
                int generation = latestGeneration;
                repository.getCachedReport(id).addOnCompleteListener(task -> {
                    if (!isCurrent(opened, uid) || generation != latestGeneration) {
                        return;
                    }
                    if (task.isSuccessful() && owns(task.getResult())) {
                        showLatest(task.getResult(), true);
                    } else {
                        latest.setText(R.string.profile_offline);
                        showLatestRetry(this::observeUnresolved);
                    }
                });
            }
        }

        private void observeLatest() {
            String id = latestId;
            int generation = ++latestGeneration;
            latest.setText(R.string.profile_loading);
            latestRetry.setVisibility(View.GONE);
            latestListener = repository.observeReport(id, (report, error) -> {
                if (!isCurrent(opened, uid) || generation != latestGeneration) {
                    return;
                }
                if (error != null) {
                    stopLatestListener();
                    latestFailed = true;
                    lastLatest = null;
                    showReadFailure(latest, error, "latest report listener");
                    showLatestRetry(() -> startLatest(id));
                } else if (owns(report)) {
                    showLatest(report, isUnconfirmed(report.getMetadata()));
                } else if (!isUnconfirmed(report.getMetadata())) {
                    stopLatestListener();
                    latestId = null;
                    lastLatest = null;
                    findLatest(id);
                } else {
                    latest.setText(R.string.profile_offline);
                    showLatestRetry(() -> startLatest(id));
                }
            });
        }

        private void stopLatestListener() {
            latestGeneration++;
            if (latestListener != null) {
                latestListener.remove();
                latestListener = null;
            }
        }

        private boolean owns(DocumentSnapshot report) {
            return report != null && report.exists() && uid.equals(report.get("reporterUid"));
        }

        private void showLatest(DocumentSnapshot report, boolean cached) {
            lastLatest = report;
            CharSequence details = describeReport(report, true);
            latest.setText(cached ? TextUtils.concat(details, "\n\n",
                    context.getText(R.string.profile_tracking_cached)) : details);
            if (cached) {
                showLatestRetry(latestListener == null ? this::observeUnresolved
                        : () -> startLatest(report.getId()));
            } else {
                latestRetry.setVisibility(View.GONE);
            }
        }

        private void showLatestRetry(Runnable retry) {
            latestRetry.setOnClickListener(view -> retry.run());
            latestRetry.setVisibility(View.VISIBLE);
        }

        private void renderIncidents(boolean cached) {
            incidentList.removeAllViews();
            for (DocumentSnapshot report : unresolved) {
                boolean expanded = report.getId().equals(expandedReportId);
                TextView item = new TextView(context);
                CharSequence description = describeReport(report, expanded);
                if (expanded) {
                    CharSequence summary = IncidentEscalationController.summary(context, report);
                    if (summary.length() > 0) {
                        description = TextUtils.concat(description, "\n\n", summary);
                    }
                }
                item.setText(description);
                item.setTextColor(ContextCompat.getColor(context, R.color.profile_text_primary));
                item.setTextSize(14);
                item.setMinHeight(dp(48));
                item.setGravity(android.view.Gravity.CENTER_VERTICAL);
                item.setPadding(dp(8), dp(8), dp(8), dp(8));
                item.setBackgroundResource(R.drawable.bg_profile_action);
                item.setCompoundDrawablePadding(dp(8));
                item.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0,
                        expanded ? R.drawable.ic_profile_collapse : R.drawable.ic_profile_expand, 0);
                item.setFocusable(true);
                ViewCompat.setStateDescription(item, context.getText(expanded
                        ? R.string.profile_expanded : R.string.profile_collapsed));
                item.setOnClickListener(view -> {
                    expandedReportId = expanded ? null : report.getId();
                    renderIncidents(cached);
                });
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (incidentList.getChildCount() > 0) {
                    params.topMargin = dp(4);
                }
                if (expanded && IncidentEscalationController.isEligible(report)) {
                    LinearLayout details = new LinearLayout(context);
                    details.setOrientation(LinearLayout.VERTICAL);
                    details.addView(item);
                    TextView action = new TextView(context, null, 0, R.style.ReporterProfileAction);
                    action.setText(R.string.escalation_title);
                    action.setGravity(android.view.Gravity.CENTER);
                    action.setOnClickListener(view -> {
                        if (isCurrent(opened, uid) && owns(report)) {
                            escalation.show(report, !cached);
                        }
                    });
                    LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    actionParams.topMargin = dp(4);
                    details.addView(action, actionParams);
                    incidentList.addView(details, params);
                } else {
                    incidentList.addView(item, params);
                }
            }
            incidentScroll.setVisibility(unresolved.isEmpty() ? View.GONE : View.VISIBLE);
        }
    }

    private boolean isUnconfirmed(SnapshotMetadata metadata) {
        return metadata.isFromCache() || metadata.hasPendingWrites();
    }

    private CharSequence describeReport(DocumentSnapshot report, boolean expanded) {
        Object storedTime = report.get("createdAt");
        String type = storedString(report, "emergencyType");
        String status = storedString(report, "status");
        int categoryColor = R.color.profile_text_primary;
        if ("MEDICAL".equals(type)) {
            categoryColor = R.color.conduct_cautioned;
        } else if ("FIRERESCUE".equals(type)) {
            categoryColor = R.color.conduct_good_standing;
        } else if ("SECURITY".equals(type)) {
            categoryColor = R.color.profile_security_accent;
        }
        CharSequence category = colored(label(type), categoryColor);
        CharSequence currentStatus = colored(label(status), R.color.white);
        CharSequence summary = TextUtils.concat(category, "\n", currentStatus);
        if (!expanded || !(storedTime instanceof Timestamp)) {
            return summary;
        }
        String submitted = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(((Timestamp) storedTime).toDate());
        String submission = context.getString(R.string.profile_report_submitted, submitted);
        return TextUtils.concat(summary, "\n\n", context.getText(R.string.profile_report_progress),
                "\n", submission);
    }

    private String storedString(DocumentSnapshot report, String field) {
        Object value = report.get(field);
        return value instanceof String ? (String) value : null;
    }

    private CharSequence colored(String text, int color) {
        SpannableString result = new SpannableString(text);
        result.setSpan(new ForegroundColorSpan(ContextCompat.getColor(context, color)),
                0, result.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        return result;
    }

    private String roleLabel(String role) {
        if ("STUDENT".equalsIgnoreCase(role)) {
            return context.getString(R.string.profile_student);
        }
        if ("TEACHER".equalsIgnoreCase(role) || "FACULTY".equalsIgnoreCase(role)) {
            return context.getString(R.string.profile_faculty);
        }
        return value(role);
    }

    private String label(String storedValue) {
        if (storedValue == null) {
            return value(null);
        }
        switch (storedValue) {
            case "MEDICAL": return context.getString(R.string.profile_medical);
            case "FIRERESCUE": return context.getString(R.string.profile_fire_rescue);
            case "SECURITY": return context.getString(R.string.profile_security);
            case "pending": return context.getString(R.string.profile_pending);
            case "responding": return context.getString(R.string.profile_responding);
            case "resolved": return context.getString(R.string.profile_resolved);
            default: return value(storedValue);
        }
    }

    private String value(String value) {
        return value == null || value.trim().isEmpty()
                ? context.getString(R.string.profile_unavailable) : value;
    }

    private void showResult(TextView view, String value, boolean cached) {
        view.setText(cached ? context.getString(R.string.profile_cached_result, value) : value);
    }

    private void showReadFailure(TextView view, Exception error, String operation) {
        FirebaseFirestoreException.Code code = firestoreCode(error);
        boolean indexRequired = code == FirebaseFirestoreException.Code.FAILED_PRECONDITION
                && error.getMessage() != null && error.getMessage().contains("requires an index");
        Log.w("ReporterProfile", operation + " failed: " + code
                + (indexRequired ? " (index required)" : ""));
        switch (code) {
            case UNAVAILABLE:
                view.setText(R.string.profile_offline);
                break;
            case PERMISSION_DENIED:
                view.setText(R.string.profile_access_denied);
                break;
            case FAILED_PRECONDITION:
                view.setText(R.string.profile_query_unavailable);
                break;
            default:
                view.setText(R.string.profile_error);
        }
    }

    private FirebaseFirestoreException.Code firestoreCode(Exception error) {
        return error instanceof FirebaseFirestoreException
                ? ((FirebaseFirestoreException) error).getCode()
                : FirebaseFirestoreException.Code.UNKNOWN;
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
