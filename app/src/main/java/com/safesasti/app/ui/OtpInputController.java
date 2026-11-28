
package com.safesasti.app.ui;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.widget.EditText;

public class OtpInputController {

    private final EditText[] inputs;
    private boolean updating = false;

    public OtpInputController(EditText... inputs) {
        this.inputs = inputs;
        setupInputs();
    }

    private void setupInputs() {

        for (int i = 0; i < inputs.length; i++) {

            final int index = i;

            inputs[i].addTextChangedListener(new TextWatcher() {

                @Override
                public void beforeTextChanged(
                        CharSequence s, int start,
                        int count, int after) {
                }

                @Override
                public void onTextChanged(
                        CharSequence s, int start,
                        int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {

                    if (updating) return;

                    String value = s.toString()
                            .replaceAll("[^0-9]", "");

                    if (value.isEmpty()) return;

                    updating = true;

                    // Distribute typed or pasted digits.
                    int startIndex = value.length() == inputs.length
                            ? 0 : index;

                    int written = 0;

                    for (int j = 0;
                         j < value.length()
                                 && startIndex + j < inputs.length;
                         j++) {

                        inputs[startIndex + j].setText(
                                String.valueOf(value.charAt(j))
                        );

                        written++;
                    }

                    updating = false;

                    int nextIndex = Math.min(
                            startIndex + written,
                            inputs.length - 1
                    );

                    inputs[nextIndex].requestFocus();

                    inputs[nextIndex].setSelection(
                            inputs[nextIndex].length()
                    );
                }
            });

            inputs[i].setOnKeyListener((v, keyCode, event) -> {

                if (keyCode == KeyEvent.KEYCODE_DEL
                        && event.getAction() == KeyEvent.ACTION_DOWN
                        && inputs[index].length() == 0
                        && index > 0) {

                    inputs[index - 1].setText("");
                    inputs[index - 1].requestFocus();

                    return true;
                }

                return false;
            });
        }
    }

    public String getOtp() {

        StringBuilder otp = new StringBuilder();

        for (EditText input : inputs) {
            otp.append(input.getText().toString());
        }

        return otp.toString();
    }

    public boolean isComplete() {

        for (EditText input : inputs) {

            if (!input.getText().toString().matches("[0-9]")) {
                return false;
            }
        }

        return true;
    }

    public void clear() {

        updating = true;

        for (EditText input : inputs) {
            input.setText("");
        }

        updating = false;

        inputs[0].requestFocus();
    }

    public void focusFirstEmpty() {

        for (EditText input : inputs) {

            if (input.length() == 0) {
                input.requestFocus();
                return;
            }
        }
    }
}
