package com.safesasti.app.ui;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.widget.EditText;

/**
 * Manages individual OTP input fields within the verification interface.
 *
 * Handles typed and pasted digits, automatic focus navigation,
 * backward navigation using the delete key, input completeness
 * validation, and input clearing.
 *
 * This controller manages local input behavior only and does
 * not communicate with the authentication backend.
 */
public class OtpInputController {

    // Array containing the individual OTP input fields.
    private final EditText[] inputs;

    // Prevents recursive text change events during programmatic updates.
    private boolean updating = false;

    /**
     * Initializes the OTP input controller and registers
     * the required input event listeners.
     *
     * @param inputs Individual OTP input fields arranged
     *               in their intended display order.
     */
    public OtpInputController(EditText... inputs) {

        this.inputs = inputs;
        setupInputs();
    }

    /**
     * Configures text change and keyboard event listeners
     * for each OTP input field.
     *
     * Handles automatic digit distribution, pasted OTP values,
     * forward focus navigation, and backward navigation when
     * the delete key is pressed on an empty field.
     */
    private void setupInputs() {

        for (int i = 0; i < inputs.length; i++) {

            // Preserve the current field index for its event listeners.
            final int index = i;

            inputs[i].addTextChangedListener(new TextWatcher() {

                @Override
                public void beforeTextChanged(
                        CharSequence s, int start,
                        int count, int after
                ) {
                    // No action required before the text changes.
                }

                @Override
                public void onTextChanged(
                        CharSequence s, int start,
                        int before, int count
                ) {
                    // Input processing is handled in afterTextChanged().
                }

                /**
                 * Processes entered or pasted OTP digits and
                 * distributes them across the appropriate input fields.
                 *
                 * @param s Updated content of the current input field.
                 */
                @Override
                public void afterTextChanged(Editable s) {

                    // Ignore events triggered by programmatic updates.
                    if (updating) return;

                    // Extract numeric digits from the entered content.
                    String value = s.toString()
                            .replaceAll("[^0-9]", "");

                    // No digit distribution is required for empty values.
                    if (value.isEmpty()) return;

                    updating = true;

                    // Start from the first field when a complete OTP
                    // is pasted; otherwise, start from the current field.
                    int startIndex = value.length() == inputs.length
                            ? 0 : index;

                    int written = 0;

                    // Distribute digits without exceeding the
                    // number of available OTP input fields.
                    for (int j = 0;
                         j < value.length()
                                 && startIndex + j < inputs.length;
                         j++) {

                        inputs[startIndex + j].setText(
                                String.valueOf(value.charAt(j))
                        );

                        written++;
                    }

                    // Allow subsequent user-generated text change events.
                    updating = false;

                    // Determine the next input field while ensuring
                    // that the index remains within the array bounds.
                    int nextIndex = Math.min(
                            startIndex + written,
                            inputs.length - 1
                    );

                    // Move focus to the next available input position.
                    inputs[nextIndex].requestFocus();

                    // Position the cursor at the end of the field.
                    inputs[nextIndex].setSelection(
                            inputs[nextIndex].length()
                    );
                }
            });

            // Handle backward navigation when the delete key
            // is pressed while the current input field is empty.
            inputs[i].setOnKeyListener((v, keyCode, event) -> {

                if (keyCode == KeyEvent.KEYCODE_DEL
                        && event.getAction() == KeyEvent.ACTION_DOWN
                        && inputs[index].length() == 0
                        && index > 0) {

                    // Clear the preceding digit and move focus backward.
                    inputs[index - 1].setText("");
                    inputs[index - 1].requestFocus();

                    // Consume the handled keyboard event.
                    return true;
                }

                // Allow Android to process other keyboard events normally.
                return false;
            });
        }
    }

    /**
     * Combines the contents of all OTP input fields
     * into a single String.
     *
     * Preserves the input order and any leading zeros.
     *
     * This method does not independently validate whether
     * the OTP is complete.
     *
     * @return Combined OTP value.
     */
    public String getOtp() {

        StringBuilder otp = new StringBuilder();

        for (EditText input : inputs) {
            otp.append(input.getText().toString());
        }

        return otp.toString();
    }

    /**
     * Determines whether all OTP input fields contain
     * exactly one numeric digit.
     *
     * Used before submitting the entered OTP for verification.
     *
     * @return True if every input field contains one numeric digit;
     *         otherwise, false.
     */
    public boolean isComplete() {

        for (EditText input : inputs) {

            // Reject empty fields, non-numeric characters,
            // and fields containing more than one digit.
            if (!input.getText().toString().matches("[0-9]")) {
                return false;
            }
        }

        return true;
    }

    /**
     * Clears all OTP input fields and returns focus
     * to the first field.
     *
     * Temporarily disables text change processing to prevent
     * automatic digit distribution during programmatic clearing.
     */
    public void clear() {

        updating = true;

        for (EditText input : inputs) {
            input.setText("");
        }

        updating = false;

        inputs[0].requestFocus();
    }

    /**
     * Moves focus to the first empty OTP input field.
     *
     * Allows the user to continue entering an incomplete OTP
     * without clearing previously entered digits.
     *
     * Leaves the current focus unchanged when no empty
     * input field exists.
     */
    public void focusFirstEmpty() {

        for (EditText input : inputs) {

            if (input.length() == 0) {
                input.requestFocus();
                return;
            }
        }
    }
}
