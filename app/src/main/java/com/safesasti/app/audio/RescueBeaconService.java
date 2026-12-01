package com.safesasti.app.audio;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.safesasti.app.MainActivity;
import com.safesasti.app.R;

/**
 * Foreground service responsible for managing Rescue Beacon
 * distress audio playback.
 *
 * Plays intermittent distress audio to help nearby individuals
 * and emergency responders locate a person who may be trapped
 * or unable to communicate verbally.
 *
 * Maintains playback independently of the calling activity,
 * allowing the Rescue Beacon to remain operational while the
 * application is backgrounded or the device screen is locked.
 *
 * Operates entirely offline without requiring database access
 * or an active internet connection.
 */
public class RescueBeaconService extends Service {

    // Intent action used to activate the Rescue Beacon.
    public static final String ACTION_START =
            "com.safesasti.app.action.START_RESCUE_BEACON";

    // Intent action used to deactivate the Rescue Beacon.
    public static final String ACTION_STOP =
            "com.safesasti.app.action.STOP_RESCUE_BEACON";

    // Package-restricted broadcast announcing playback state changes.
    public static final String ACTION_STATE_CHANGED =
            "com.safesasti.app.action.RESCUE_BEACON_STATE_CHANGED";

    /** Represents the current operational phase of the Rescue Beacon. */
    public enum BeaconState {
        INACTIVE,
        PLAYING,
        SILENT
    }

    // Shared state for components running in the same application process.
    private static volatile BeaconState currentState = BeaconState.INACTIVE;

    /**
     * Retrieves the latest service state for UI synchronization.
     *
     * @return Current Rescue Beacon operational phase.
     */
    public static BeaconState getCurrentState() {
        return currentState;
    }

    /**
     * Determines whether a beacon session is active, including silent intervals.
     *
     * @return True when the beacon is playing or temporarily silent.
     */
    public static boolean isActive() {
        return currentState != BeaconState.INACTIVE;
    }

    /**
     * Updates the shared playback state and notifies application components.
     * Receivers should query getCurrentState() to obtain the latest state.
     *
     * @param state New operational phase.
     */
    private void publishState(BeaconState state) {
        if (currentState == state) {
            return;
        }

        currentState = state;

        Intent intent = new Intent(ACTION_STATE_CHANGED);
        intent.setPackage(getPackageName());
        sendBroadcast(intent);
    }

    // Tag used for service-related diagnostic messages.
    private static final String TAG = "RescueBeaconService";

    // Notification channel associated with the Rescue Beacon.
    private static final String CHANNEL_ID =
            "rescue_beacon_channel";

    // Unique identifier for the foreground notification.
    private static final int NOTIFICATION_ID = 2001;

    // Duration of each distress audio playback interval.
    private static final long PLAYBACK_DURATION_MS = 5000L;

    // Duration of silence between distress audio intervals.
    private static final long SILENCE_DURATION_MS = 5000L;

    // Media player responsible for local distress audio playback.
    private MediaPlayer mediaPlayer;

    // Wake lock used to maintain the intermittent playback cycle.
    private PowerManager.WakeLock wakeLock;

    // Indicates whether the Rescue Beacon is currently active.
    private boolean isBeaconActive = false;

    // Executes playback interval callbacks on the main thread.
    private final Handler playbackHandler =
            new Handler(Looper.getMainLooper());

    // Runnable responsible for beginning a playback interval.
    private final Runnable playbackRunnable =
            this::playDistressAudio;

    // Runnable responsible for beginning a silence interval.
    private final Runnable silenceRunnable =
            this::pauseDistressAudio;

    /**
     * Initializes the foreground service and creates the
     * notification channel required for ongoing playback.
     */
    @Override
    public void onCreate() {

        super.onCreate();

        createNotificationChannel();
    }

    /**
     * Processes activation and deactivation requests received
     * from the Rescue Beacon controller or notification actions.
     *
     * Prevents duplicate activation when the service is already
     * managing an active Rescue Beacon session.
     *
     * Returns START_NOT_STICKY to prevent unintended automatic
     * activation after the service is terminated by Android.
     *
     * @param intent Intent containing the requested operation.
     * @param flags Additional service start information.
     * @param startId Unique identifier for the start request.
     * @return Service restart behavior.
     */
    @Override
    public int onStartCommand(
            Intent intent,
            int flags,
            int startId
    ) {

        if (intent == null) {

            stopSelf();

            return START_NOT_STICKY;
        }

        String action = intent.getAction();

        // Process an explicit Rescue Beacon stop request.
        if (ACTION_STOP.equals(action)) {

            stopBeacon();

            return START_NOT_STICKY;
        }

        // Process an explicit Rescue Beacon activation request.
        if (ACTION_START.equals(action)) {

            if (!isBeaconActive) {
                startBeacon();
            }

        } else {

            // Reject unsupported service operations.
            stopSelf();
        }

        return START_NOT_STICKY;
    }

    /**
     * Activates the Rescue Beacon and initializes the resources
     * required for continuous intermittent audio playback.
     *
     * Promotes the service to foreground execution before
     * preparing the media player.
     *
     * Acquires a partial wake lock to maintain playback intervals
     * when the device screen is turned off.
     */
    private void startBeacon() {

        if (isBeaconActive) {
            return;
        }

        try {

            // Display the required foreground notification.
            Notification notification = buildNotification();

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {

                startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                );

            } else {

                startForeground(
                        NOTIFICATION_ID,
                        notification
                );
            }

            // Prepare the locally stored distress audio.
            initializeMediaPlayer();

            // Maintain playback scheduling while the screen is off.
            acquireWakeLock();

            isBeaconActive = true;

            // Begin the first distress audio interval immediately.
            playDistressAudio();

        } catch (RuntimeException exception) {

            Log.e(
                    TAG,
                    "Unable to activate the Rescue Beacon.",
                    exception
            );

            stopBeacon();
        }
    }

    /**
     * Initializes the media player using the distress audio
     * resource bundled with the application.
     *
     * Uses alarm audio attributes to classify playback as
     * an audible emergency signal.
     *
     * Enables looping so shorter audio resources can continue
     * throughout the configured playback interval.
     */
    private void initializeMediaPlayer() {

        releaseMediaPlayer();

        AudioAttributes audioAttributes =
                new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(
                                AudioAttributes.CONTENT_TYPE_SONIFICATION
                        )
                        .build();

        mediaPlayer = MediaPlayer.create(
                this,
                R.raw.rescue_beacon,
                audioAttributes,
                0
        );

        // Reject activation when the audio resource cannot be loaded.
        if (mediaPlayer == null) {

            throw new IllegalStateException(
                    "Unable to initialize Rescue Beacon audio."
            );
        }

        mediaPlayer.setLooping(true);

        // Use full player-level volume without modifying
        // the user's system-wide alarm volume.
        mediaPlayer.setVolume(1.0f, 1.0f);

        // Stop the service if an unrecoverable playback error occurs.
        mediaPlayer.setOnErrorListener((player, what, extra) -> {

            Log.e(
                    TAG,
                    "Rescue Beacon playback error: "
                            + what + ", " + extra
            );

            stopBeacon();

            return true;
        });
    }

    /**
     * Begins a distress audio playback interval.
     *
     * Restarts playback from the beginning of the audio resource
     * and schedules the next silence interval.
     */
    private void playDistressAudio() {

        if (!isBeaconActive || mediaPlayer == null) {
            return;
        }

        try {

            mediaPlayer.seekTo(0);
            mediaPlayer.start();

            // Notify the interface that the sound interval has begun.
            publishState(BeaconState.PLAYING);

            // Schedule the next silence interval.
            playbackHandler.postDelayed(
                    silenceRunnable,
                    PLAYBACK_DURATION_MS
            );

        } catch (IllegalStateException exception) {

            Log.e(
                    TAG,
                    "Unable to play distress audio.",
                    exception
            );

            stopBeacon();
        }
    }

    /**
     * Temporarily pauses distress audio playback.
     *
     * Provides a silent interval during which the user may
     * listen for nearby individuals or emergency responders.
     *
     * Automatically schedules the next playback interval
     * while the Rescue Beacon remains active.
     */
    private void pauseDistressAudio() {

        if (!isBeaconActive || mediaPlayer == null) {
            return;
        }

        try {

            if (mediaPlayer.isPlaying()) {
                mediaPlayer.pause();
            }

            // Notify the interface that the silent interval has begun.
            publishState(BeaconState.SILENT);

            // Schedule the next distress audio interval.
            playbackHandler.postDelayed(
                    playbackRunnable,
                    SILENCE_DURATION_MS
            );

        } catch (IllegalStateException exception) {

            Log.e(
                    TAG,
                    "Unable to pause distress audio.",
                    exception
            );

            stopBeacon();
        }
    }

    /**
     * Acquires a partial wake lock to maintain playback
     * scheduling while the device screen is turned off.
     *
     * Does not keep the display illuminated.
     *
     * The wake lock remains associated with the active Rescue
     * Beacon session and is released during service cleanup.
     */
    private void acquireWakeLock() {

        PowerManager powerManager =
                (PowerManager) getSystemService(POWER_SERVICE);

        if (powerManager == null) {

            throw new IllegalStateException(
                    "PowerManager is unavailable."
            );
        }

        wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                getPackageName() + ":RescueBeaconWakeLock"
        );

        wakeLock.setReferenceCounted(false);

        wakeLock.acquire();
    }

    /**
     * Releases the partial wake lock associated with the
     * Rescue Beacon playback session.
     *
     * Prevents unnecessary battery consumption after the
     * Rescue Beacon has been deactivated.
     */
    private void releaseWakeLock() {

        if (wakeLock != null) {

            if (wakeLock.isHeld()) {
                wakeLock.release();
            }

            wakeLock = null;
        }
    }

    /**
     * Creates the notification channel used by the Rescue Beacon.
     *
     * Uses low notification importance to prevent notification
     * sounds from interfering with the distress audio itself.
     *
     * Notification channels are required on Android 8.0
     * and later versions.
     */
    private void createNotificationChannel() {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            NotificationChannel channel =
                    new NotificationChannel(
                            CHANNEL_ID,
                            "Rescue Beacon",
                            NotificationManager.IMPORTANCE_LOW
                    );

            channel.setDescription(
                    "Displays active Rescue Beacon playback."
            );

            channel.setSound(null, null);
            channel.enableVibration(false);
            channel.setShowBadge(false);

            NotificationManager notificationManager =
                    getSystemService(NotificationManager.class);

            if (notificationManager != null) {

                notificationManager.createNotificationChannel(
                        channel
                );
            }
        }
    }

    /**
     * Builds the ongoing foreground notification displayed
     * while the Rescue Beacon remains active.
     *
     * Provides an action for stopping distress audio without
     * requiring the user to reopen the application.
     *
     * Allows the user to return to MainActivity by selecting
     * the notification itself.
     *
     * @return Configured Rescue Beacon foreground notification.
     */
    private Notification buildNotification() {

        // Create an intent that returns the user to MainActivity.
        Intent openIntent = new Intent(
                this,
                MainActivity.class
        );

        openIntent.setFlags(
                Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
        );

        PendingIntent openPendingIntent =
                PendingIntent.getActivity(
                        this,
                        0,
                        openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT
                                | PendingIntent.FLAG_IMMUTABLE
                );

        // Create an intent that stops the Rescue Beacon service.
        Intent stopIntent = new Intent(
                this,
                RescueBeaconService.class
        );

        stopIntent.setAction(ACTION_STOP);

        PendingIntent stopPendingIntent =
                PendingIntent.getService(
                        this,
                        1,
                        stopIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT
                                | PendingIntent.FLAG_IMMUTABLE
                );

        return new NotificationCompat.Builder(
                this,
                CHANNEL_ID
        )
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("Rescue Beacon Active")
                .setContentText(
                        "Playing intermittent distress audio."
                )
                .setContentIntent(openPendingIntent)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setForegroundServiceBehavior(
                        NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE
                )
                .addAction(
                        android.R.drawable.ic_media_pause,
                        "Stop Beacon",
                        stopPendingIntent
                )
                .build();
    }

    /**
     * Deactivates the Rescue Beacon and releases all resources
     * associated with distress audio playback.
     *
     * Removes pending playback callbacks, releases the media
     * player and wake lock, dismisses the foreground notification,
     * and requests termination of the service.
     */
    private void stopBeacon() {

        releaseBeaconResources();

        stopForeground(STOP_FOREGROUND_REMOVE);

        stopSelf();
    }

    /**
     * Releases resources associated with an active Rescue
     * Beacon session.
     *
     * May be called repeatedly without recreating resources
     * or scheduling additional playback operations.
     */
    private void releaseBeaconResources() {

        isBeaconActive = false;

        // Remove pending playback and silence callbacks.
        playbackHandler.removeCallbacks(playbackRunnable);
        playbackHandler.removeCallbacks(silenceRunnable);

        releaseMediaPlayer();

        releaseWakeLock();

        // Restore the default interface after playback resources are released.
        publishState(BeaconState.INACTIVE);
    }

    /**
     * Releases the media player responsible for distress audio.
     *
     * Removes the playback error listener before releasing
     * the underlying audio resources.
     */
    private void releaseMediaPlayer() {

        if (mediaPlayer != null) {

            mediaPlayer.setOnErrorListener(null);

            mediaPlayer.release();

            mediaPlayer = null;
        }
    }

    /**
     * Releases all remaining service-owned resources before
     * the foreground service is destroyed.
     *
     * Handles explicit service termination as well as normal
     * Android service lifecycle cleanup.
     */
    @Override
    public void onDestroy() {

        releaseBeaconResources();

        stopForeground(STOP_FOREGROUND_REMOVE);

        super.onDestroy();
    }

    /**
     * Indicates that this service does not support direct binding.
     *
     * Communication is performed through explicit intent actions
     * instead of a bound service interface.
     *
     * @param intent Intent requesting service binding.
     * @return Null because service binding is unsupported.
     */
    @Nullable
    @Override
    public IBinder onBind(Intent intent) {

        return null;
    }
}
