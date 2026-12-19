package com.example.applicationfinal.ui;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.Prefs;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** 私人區上鎖：4 位數密碼或指紋（FR-06-8）。解鎖後 5 分鐘內不需再輸入。 */
public final class PrivateLock {
    private PrivateLock() {}

    private static long unlockedUntil;

    public static boolean isUnlocked(Activity a) {
        return !Prefs.lockOn(a) || System.currentTimeMillis() < unlockedUntil;
    }

    public static void lockNow() { unlockedUntil = 0; }

    private static void success(Runnable ok) {
        unlockedUntil = System.currentTimeMillis() + 5 * 60 * 1000;
        ok.run();
    }

    public static void prompt(Activity a, Runnable ok) {
        if (isUnlocked(a)) {
            ok.run();
            return;
        }
        if (Prefs.bioOn(a) && Build.VERSION.SDK_INT >= 28
                && a.getPackageManager().hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)) {
            BiometricPrompt bp = new BiometricPrompt.Builder(a)
                    .setTitle(a.getString(R.string.lock_title))
                    .setNegativeButton(a.getString(R.string.lock_use_pin), a.getMainExecutor(), (d, w) -> pinDialog(a, ok))
                    .build();
            bp.authenticate(new CancellationSignal(), a.getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                @Override
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                    success(ok);
                }

                @Override
                public void onAuthenticationError(int code, CharSequence msg) {
                    if (code != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED && code != BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                        pinDialog(a, ok);
                    }
                }
            });
            return;
        }
        pinDialog(a, ok);
    }

    private static EditText pinInput(Activity a) {
        EditText e = new EditText(a);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4)});
        e.setTextSize(30);
        e.setGravity(Gravity.CENTER);
        e.setLetterSpacing(0.5f);
        return e;
    }

    private static void pinDialog(Activity a, Runnable ok) {
        EditText e = pinInput(a);
        AlertDialog d = new MaterialAlertDialogBuilder(a)
                .setTitle("🔒 " + a.getString(R.string.lock_title))
                .setView(e)
                .setPositiveButton(R.string.ok, null)
                .setNegativeButton(R.string.cancel, null)
                .show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (e.getText().toString().equals(Prefs.pin(a))) {
                d.dismiss();
                success(ok);
            } else {
                e.setText("");
                e.setError(a.getString(R.string.lock_wrong));
            }
        });
    }

    /** 設定新密碼（輸入兩次）。 */
    public static void setupPin(Activity a, Runnable done) {
        EditText e1 = pinInput(a);
        AlertDialog d = new MaterialAlertDialogBuilder(a)
                .setTitle(R.string.lock_set_title)
                .setMessage(R.string.lock_set_msg)
                .setView(e1)
                .setPositiveButton(R.string.next, null)
                .setNegativeButton(R.string.cancel, null)
                .show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String pin = e1.getText().toString();
            if (pin.length() != 4) {
                e1.setError(a.getString(R.string.lock_need4));
                return;
            }
            d.dismiss();
            EditText e2 = pinInput(a);
            AlertDialog d2 = new MaterialAlertDialogBuilder(a)
                    .setTitle(R.string.lock_again)
                    .setView(e2)
                    .setPositiveButton(R.string.ok, null)
                    .setNegativeButton(R.string.cancel, null)
                    .show();
            d2.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v2 -> {
                if (!pin.equals(e2.getText().toString())) {
                    e2.setText("");
                    e2.setError(a.getString(R.string.lock_mismatch));
                    return;
                }
                d2.dismiss();
                Prefs.setLock(a, true, pin);
                unlockedUntil = System.currentTimeMillis() + 5 * 60 * 1000;
                Toast.makeText(a, R.string.lock_set_done, Toast.LENGTH_SHORT).show();
                done.run();
            });
        });
    }
}
