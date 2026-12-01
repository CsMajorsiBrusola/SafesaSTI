package com.safesasti.app.audio;

import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

/**
 * Manages the activation and deactivation of the Rescue Beacon.
 *
 * Serves as a communication layer between the calling activity
 * and RescueBeaconService, separating emergency audio playback
 * from activity-specific UI operations.
 *
 * Uses a foreground service to allow distress audio playback
 * to continue when the application is backgrounded or the
 * device screen is locked.
 *
 * Supports toggle-based activation using the actual operational
 * state of the Rescue Beacon service.
 *
 * Does not require an internet connection, database access,
 * or external audio resources.
 */
public class RescueBeaconController {

    // Tag used for controller-related diagnostic messages.
    private static final String TAG = "RescueBeaconController";

    // Application context used to avoid retaining activity references.
    private final Context context;

    /**
     * Initializes the Rescue Beacon controller with the
     * application context.
     *
     * Uses the application context instead of the activity
     * context to prevent unnecessary activity retention.
     *
     * @param context Context provided by the calling activity.
     */
    public RescueBeaconController(Context context) {

        this.context = context.getApplicationContext();
    }

    /**
     * Requests activation of the Rescue Beacon foreground service.
     *
     * The service is responsible for managing distress audio
     * playback, playback intervals, and foreground notifications.
     *
     * Playback continues independently of the calling activity
     * until explicitly stopped or terminated by the system.
     *
     * Must be called while the application is in a state
     * that permits foreground service activation.
     */
    public void start() {

        // Prevent unnecessary activation of an active beacon.
        if (isActive()) {
            return;
        }

        Intent intent = new Intent(
                context,
                RescueBeaconService.class
        );

        // Identify the requested service operation.
        intent.setAction(RescueBeaconService.ACTION_START);

        try {

            // Start the foreground service responsible for audio playback.
            ContextCompat.startForegroundService(context, intent);

        } catch (RuntimeException exception) {

            // Handle rejected or unsuccessful service start requests.
            Log.e(
                    TAG,
                    "Unable to start the Rescue Beacon.",
                    exception
            );

            Toast.makeText(
                    context,
                    "Unable to activate Rescue Beacon.",
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    /**
     * Requests deactivation of the Rescue Beacon service.
     *
     * Stops distress audio playback and allows the service
     * to release its associated resources.
     *
     * Does not start a new service when the Rescue Beacon
     * is already inactive.
     */
    public void stop() {

        Intent intent = new Intent(
                context,
                RescueBeaconService.class
        );

        // Stop the existing service without creating a new instance.
        context.stopService(intent);
    }

    /**
     * Toggles the current operational state of the Rescue Beacon.
     *
     * Activates the service when inactive and deactivates it
     * when an existing beacon session is active.
     *
     * Both playing and silent intervals are considered active
     * to prevent accidental reactivation during playback pauses.
     *
     * Intended for use with the SOS button's long-press gesture.
     */
    public void toggle() {

        if (isActive()) {

            // Deactivate the existing Rescue Beacon session.
            stop();

        } else {

            // Activate a new Rescue Beacon session.
            start();
        }
    }

    /**
     * Determines whether the Rescue Beacon is currently active.
     *
     * Retrieves the operational state directly from the service
     * instead of maintaining a separate controller state.
     *
     * @return True during playing and silent intervals.
     */
    public boolean isActive() {

        return RescueBeaconService.isActive();
    }

    /**
     * Determines whether the Rescue Beacon is currently
     * within its distress audio playback interval.
     *
     * Used by the calling activity to synchronize visual
     * feedback with the service's playback state.
     *
     * @return True when the service reports active playback.
     */
    public boolean isPlaying() {

        return getCurrentState()
                == RescueBeaconService.BeaconState.PLAYING;
    }

    /**
     * Retrieves the current operational phase of the Rescue Beacon.
     *
     * Allows the calling activity to distinguish between
     * inactive, playing, and silent service states.
     *
     * @return Current Rescue Beacon operational state.
     */
    public RescueBeaconService.BeaconState getCurrentState() {

        return RescueBeaconService.getCurrentState();
    }
}