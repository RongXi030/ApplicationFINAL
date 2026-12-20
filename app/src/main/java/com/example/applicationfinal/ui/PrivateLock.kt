package com.example.applicationfinal.ui

import android.app.Activity
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.example.applicationfinal.R
import com.example.applicationfinal.data.Prefs
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** 私人區上鎖：4 位數密碼或指紋（FR-06-8）。解鎖後 5 分鐘內不需再輸入。 */
object PrivateLock {
    private var unlockedUntil: Long = 0

    fun isUnlocked(a: Activity): Boolean = !Prefs.lockOn(a) || System.currentTimeMillis() < unlockedUntil

    fun lockNow() {
        unlockedUntil = 0
    }

    private fun success(ok: Runnable) {
        unlockedUntil = System.currentTimeMillis() + 5 * 60 * 1000
        ok.run()
    }

    fun prompt(a: Activity, ok: Runnable) {
        if (isUnlocked(a)) {
            ok.run()
            return
        }
        if (Prefs.bioOn(a) && Build.VERSION.SDK_INT >= 28 &&
            a.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        ) {
            val bp = BiometricPrompt.Builder(a)
                .setTitle(a.getString(R.string.lock_title))
                .setNegativeButton(a.getString(R.string.lock_use_pin), a.mainExecutor) { _, _ -> pinDialog(a, ok) }
                .build()
            bp.authenticate(CancellationSignal(), a.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    success(ok)
                }

                override fun onAuthenticationError(code: Int, msg: CharSequence?) {
                    if (code != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED && code != BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                        pinDialog(a, ok)
                    }
                }
            })
            return
        }
        pinDialog(a, ok)
    }

    private fun pinInput(a: Activity): EditText {
        val e = EditText(a)
        e.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        e.filters = arrayOf<InputFilter>(InputFilter.LengthFilter(4))
        e.setTextSize(30f)
        e.gravity = Gravity.CENTER
        e.letterSpacing = 0.5f
        return e
    }

    private fun pinDialog(a: Activity, ok: Runnable) {
        val e = pinInput(a)
        val d = MaterialAlertDialogBuilder(a)
            .setTitle("🔒 " + a.getString(R.string.lock_title))
            .setView(e)
            .setPositiveButton(R.string.ok, null)
            .setNegativeButton(R.string.cancel, null)
            .show()
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (e.text.toString() == Prefs.pin(a)) {
                d.dismiss()
                success(ok)
            } else {
                e.setText("")
                e.error = a.getString(R.string.lock_wrong)
            }
        }
    }

    /** 設定新密碼（輸入兩次）。 */
    fun setupPin(a: Activity, done: Runnable) {
        val e1 = pinInput(a)
        val d = MaterialAlertDialogBuilder(a)
            .setTitle(R.string.lock_set_title)
            .setMessage(R.string.lock_set_msg)
            .setView(e1)
            .setPositiveButton(R.string.next, null)
            .setNegativeButton(R.string.cancel, null)
            .show()
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val pin = e1.text.toString()
            if (pin.length != 4) {
                e1.error = a.getString(R.string.lock_need4)
                return@setOnClickListener
            }
            d.dismiss()
            val e2 = pinInput(a)
            val d2 = MaterialAlertDialogBuilder(a)
                .setTitle(R.string.lock_again)
                .setView(e2)
                .setPositiveButton(R.string.ok, null)
                .setNegativeButton(R.string.cancel, null)
                .show()
            d2.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (pin != e2.text.toString()) {
                    e2.setText("")
                    e2.error = a.getString(R.string.lock_mismatch)
                    return@setOnClickListener
                }
                d2.dismiss()
                Prefs.setLock(a, true, pin)
                unlockedUntil = System.currentTimeMillis() + 5 * 60 * 1000
                Toast.makeText(a, R.string.lock_set_done, Toast.LENGTH_SHORT).show()
                done.run()
            }
        }
    }
}
