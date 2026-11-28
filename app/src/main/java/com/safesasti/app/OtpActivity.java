package com.safesasti.app;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.safesasti.app.data.OtpApiRepository;
import com.safesasti.app.data.UserSessionManager;
import com.safesasti.app.model.OtpRequestResult;
import com.safesasti.app.model.OtpVerificationResult;
import com.safesasti.app.ui.OtpInputController;
import com.safesasti.app.ui.VerificationDialogController;

import java.util.Locale;

public class OtpActivity extends AppCompatActivity {

    public static final String EXTRA_ID = "identificationNumber";
    public static final String EXTRA_ROLE = "role";
    public static final String EXTRA_MASKED_EMAIL = "maskedEmail";
    public static final String EXTRA_REQUEST_ID = "requestId";
    public static final String EXTRA_EXPIRES_IN = "expiresIn";
    public static final String EXTRA_RESEND_AFTER = "resendAfter";

    private static final String KEY_RESEND_DEADLINE = "resendDeadline";
    private static final String KEY_EXPIRY_DEADLINE = "expiryDeadline";
    private static final String KEY_CODE_CONSUMED = "codeConsumed";

    private static final long MINIMUM_LOADING_TIME = 800;
    private static final long FAILURE_DISPLAY_TIME = 1500;
    private static final long SUCCESS_DISPLAY_TIME = 800;

    private OtpInputController otpInputController;
    private VerificationDialogController verificationDialogController;
    private OtpApiRepository otpApiRepository;
    private UserSessionManager sessionManager;
    private FirebaseAuth firebaseAuth;

    private Button btnVerifyOtp;
    private TextView btnResendOtp;
    private TextView tvMaskedEmail;

    private String identificationNumber;
    private String role;
    private String requestId;
    private String maskedEmail;

    private boolean isBusy = false;
    private boolean codeConsumed = false;

    private long resendDeadline;
    private long expiryDeadline;

    private CountDownTimer resendTimer;

    private final Handler verificationHandler =
            new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_otp);

        identificationNumber =
                getIntent().getStringExtra(EXTRA_ID);

        role = getIntent().getStringExtra(EXTRA_ROLE);

        requestId = getIntent().getStringExtra(EXTRA_REQUEST_ID);

        maskedEmail =
                getIntent().getStringExtra(EXTRA_MASKED_EMAIL);

        if (identificationNumber == null
                || role == null
                || requestId == null
                || requestId.isEmpty()) {

            finish();
            return;
        }

        firebaseAuth = FirebaseAuth.getInstance();
        sessionManager = new UserSessionManager(this);
        otpApiRepository = new OtpApiRepository();

        verificationDialogController =
                new VerificationDialogController(this);

        long now = SystemClock.elapsedRealtime();

        resendDeadline = now
                + getIntent().getIntExtra(EXTRA_RESEND_AFTER, 60)
                * 1000L;

        expiryDeadline = now
                + getIntent().getIntExtra(EXTRA_EXPIRES_IN, 300)
                * 1000L;

        if (savedInstanceState != null) {

            requestId = savedInstanceState.getString(
                    EXTRA_REQUEST_ID, requestId
            );

            maskedEmail = savedInstanceState.getString(
                    EXTRA_MASKED_EMAIL, maskedEmail
            );

            resendDeadline = savedInstanceState.getLong(
                    KEY_RESEND_DEADLINE, resendDeadline
            );

            expiryDeadline = savedInstanceState.getLong(
                    KEY_EXPIRY_DEADLINE, expiryDeadline
            );

            codeConsumed = savedInstanceState.getBoolean(
                    KEY_CODE_CONSUMED, false
            );
        }

        initViews();
        initListeners();
        startResendCountdown();
    }

    private void initViews() {

        otpInputController = new OtpInputController(
                findViewById(R.id.etOtp1),
                findViewById(R.id.etOtp2),
                findViewById(R.id.etOtp3),
                findViewById(R.id.etOtp4),
                findViewById(R.id.etOtp5),
                findViewById(R.id.etOtp6)
        );

        btnVerifyOtp = findViewById(R.id.btnVerifyOtp);
        btnResendOtp = findViewById(R.id.btnResendOtp);
        tvMaskedEmail = findViewById(R.id.tvMaskedEmail);

        updateMaskedEmail();
    }

    private void initListeners() {

        findViewById(R.id.btnBack)
                .setOnClickListener(v -> {

                    if (!isBusy) {
                        finish();
                    }
                });

        btnVerifyOtp.setOnClickListener(v -> verifyOtp());

        btnResendOtp.setOnClickListener(v -> resendOtp());

        getOnBackPressedDispatcher().addCallback(
                this,
                new OnBackPressedCallback(true) {

                    @Override
                    public void handleOnBackPressed() {

                        if (!isBusy) {
                            finish();
                        }
                    }
                }
        );
    }

    private void updateMaskedEmail() {

        tvMaskedEmail.setText(
                maskedEmail != null && !maskedEmail.isEmpty()
                        ? maskedEmail
                        : "Registered institutional email"
        );
    }

    private void verifyOtp() {

        if (isBusy || codeConsumed) return;

        if (SystemClock.elapsedRealtime() >= expiryDeadline) {

            Toast.makeText(
                    this,
                    "Your verification code has expired. "
                            + "Please request a new code.",
                    Toast.LENGTH_LONG
            ).show();

            return;
        }

        if (!otpInputController.isComplete()) {

            Toast.makeText(
                    this,
                    "Please enter the complete 6-digit code.",
                    Toast.LENGTH_SHORT
            ).show();

            otpInputController.focusFirstEmpty();

            return;
        }

        String otp = otpInputController.getOtp();

        setBusy(true);

        verificationDialogController.showSpinnerOnly();

        long startTime = SystemClock.elapsedRealtime();

        otpApiRepository.verifyOtp(
                identificationNumber,
                requestId,
                otp,
                new OtpApiRepository.ApiCallback<>() {

                    @Override
                    public void onSuccess(OtpVerificationResult result) {

                        if (isFinishing() || isDestroyed()) return;

                        if (!result.success) {

                            String message = result.message.isEmpty()
                                    ? "Verification failed."
                                    : result.message;

                            if (result.remainingAttempts >= 0) {

                                message += "\nRemaining attempts: "
                                        + result.remainingAttempts;
                            }

                            if (result.remainingAttempts == 0) {
                                codeConsumed = true;
                            }

                            String failureMessage = message;

                            runAfterMinimumLoading(
                                    startTime,
                                    () -> showFailure(failureMessage)
                            );

                            return;
                        }

                        // The backend has consumed the OTP.
                        codeConsumed = true;

                        if (result.customToken.isEmpty()) {

                            runAfterMinimumLoading(
                                    startTime,
                                    () -> showFailure(
                                            "Authentication token is missing. "
                                                    + "Please request a new code."
                                    )
                            );

                            return;
                        }

                        authenticateUser(
                                result.customToken,
                                startTime
                        );
                    }

                    @Override
                    public void onFailure(String message) {

                        runAfterMinimumLoading(
                                startTime,
                                () -> showFailure(message)
                        );
                    }
                }
        );
    }

    private void authenticateUser(
            String customToken,
            long startTime
    ) {

        firebaseAuth.signInWithCustomToken(customToken)
                .addOnCompleteListener(task -> {

                    if (isFinishing() || isDestroyed()) return;

                    if (!task.isSuccessful()
                            || firebaseAuth.getCurrentUser() == null) {

                        runAfterMinimumLoading(
                                startTime,
                                () -> showFailure(
                                        "Authentication failed. "
                                                + "Please request a new code."
                                )
                        );

                        return;
                    }

                    // Save local details only after Firebase sign-in.
                    sessionManager.saveUserSession(
                            identificationNumber,
                            role
                    );

                    runAfterMinimumLoading(
                            startTime,
                            this::showVerificationSuccess
                    );
                });
    }

    private void resendOtp() {

        if (isBusy) return;

        if (SystemClock.elapsedRealtime() < resendDeadline) {
            return;
        }

        setBusy(true);

        verificationDialogController.showSpinnerOnly();

        long startTime = SystemClock.elapsedRealtime();

        otpApiRepository.requestOtp(
                identificationNumber,
                role,
                new OtpApiRepository.ApiCallback<>() {

                    @Override
                    public void onSuccess(OtpRequestResult result) {

                        runAfterMinimumLoading(startTime, () -> {

                            if (!result.success) {

                                showFailure(
                                        result.message.isEmpty()
                                                ? "Unable to resend code."
                                                : result.message
                                );

                                return;
                            }

                            if (result.requestId.isEmpty()
                                    || result.maskedEmail.isEmpty()) {

                                showFailure(
                                        "Invalid verification response."
                                );

                                return;
                            }

                            // Replace the previous verification request.
                            requestId = result.requestId;
                            maskedEmail = result.maskedEmail;
                            codeConsumed = false;

                            long now = SystemClock.elapsedRealtime();

                            resendDeadline = now
                                    + result.resendAfter * 1000L;

                            expiryDeadline = now
                                    + result.expiresIn * 1000L;

                            updateMaskedEmail();

                            otpInputController.clear();

                            verificationDialogController.dismiss();

                            setBusy(false);

                            startResendCountdown();

                            Toast.makeText(
                                    OtpActivity.this,
                                    "A new verification code has been sent.",
                                    Toast.LENGTH_SHORT
                            ).show();
                        });
                    }

                    @Override
                    public void onFailure(String message) {

                        runAfterMinimumLoading(
                                startTime,
                                () -> showFailure(message)
                        );
                    }
                }
        );
    }

    private void startResendCountdown() {

        if (resendTimer != null) {
            resendTimer.cancel();
        }

        long remaining = Math.max(
                0,
                resendDeadline - SystemClock.elapsedRealtime()
        );

        updateResendButton();

        if (remaining == 0) return;

        resendTimer = new CountDownTimer(remaining, 1000) {

            @Override
            public void onTick(long millisUntilFinished) {
                updateResendButton();
            }

            @Override
            public void onFinish() {
                updateResendButton();
            }
        }.start();
    }

    @SuppressLint("SetTextI18n")
    private void updateResendButton() {

        long remaining = Math.max(
                0,
                resendDeadline - SystemClock.elapsedRealtime()
        );

        if (remaining > 0) {

            long seconds = (remaining + 999) / 1000;

            btnResendOtp.setText(
                    String.format(
                            Locale.getDefault(),
                            "Resend code in %02d:%02d",
                            seconds / 60,
                            seconds % 60
                    )
            );

            btnResendOtp.setEnabled(false);
            btnResendOtp.setAlpha(0.5f);

        } else {

            btnResendOtp.setText("Resend code");
            btnResendOtp.setEnabled(!isBusy);
            btnResendOtp.setAlpha(isBusy ? 0.5f : 1f);
        }
    }

    private void setBusy(boolean busy) {

        isBusy = busy;

        btnVerifyOtp.setEnabled(!busy && !codeConsumed);

        findViewById(R.id.btnBack).setEnabled(!busy);

        updateResendButton();
    }

    private void runAfterMinimumLoading(
            long startTime,
            Runnable action
    ) {

        if (isFinishing() || isDestroyed()) return;

        long elapsed = SystemClock.elapsedRealtime() - startTime;

        long remaining = Math.max(
                0,
                MINIMUM_LOADING_TIME - elapsed
        );

        verificationHandler.postDelayed(() -> {

            if (isFinishing() || isDestroyed()) return;

            action.run();

        }, remaining);
    }

    private void showFailure(String message) {

        verificationDialogController.showFailure(message);

        verificationHandler.postDelayed(() -> {

            if (isFinishing() || isDestroyed()) return;

            verificationDialogController.dismiss();

            otpInputController.clear();

            setBusy(false);

        }, FAILURE_DISPLAY_TIME);
    }

    private void showVerificationSuccess() {

        verificationDialogController.showSuccess();

        verificationHandler.postDelayed(() -> {

            if (isFinishing() || isDestroyed()) return;

            verificationDialogController.dismiss();

            navigateToMain();

        }, SUCCESS_DISPLAY_TIME);
    }

    private void navigateToMain() {

        Intent intent = new Intent(this, MainActivity.class);

        intent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TASK
        );

        startActivity(intent);

        finish();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {

        super.onSaveInstanceState(outState);

        outState.putString(EXTRA_REQUEST_ID, requestId);
        outState.putString(EXTRA_MASKED_EMAIL, maskedEmail);
        outState.putLong(KEY_RESEND_DEADLINE, resendDeadline);
        outState.putLong(KEY_EXPIRY_DEADLINE, expiryDeadline);
        outState.putBoolean(KEY_CODE_CONSUMED, codeConsumed);
    }

    @Override
    protected void onDestroy() {

        if (resendTimer != null) {
            resendTimer.cancel();
        }

        verificationHandler.removeCallbacksAndMessages(null);

        if (verificationDialogController != null) {
            verificationDialogController.dismiss();
        }

        super.onDestroy();
    }
}