package com.forcesleep.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import com.forcesleep.data.Store
import com.forcesleep.service.GuardService
import com.forcesleep.service.LendNotice

/** Owner check (phone PIN / pattern / fingerprint) that ends lend mode. The only Force Sleep screen a guest can reach. */
class LendUnlockActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.setBackgroundColor(Ui.BG)
        if (Store(this).lend == null) { finish(); return }
        if (Build.VERSION.SDK_INT >= 30) {
            BiometricPrompt.Builder(this)
                .setTitle("End lend mode")
                .setSubtitle("Owner only — use your phone's PIN or fingerprint")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build()
                .authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = done(true)
                    override fun onAuthenticationError(code: Int, msg: CharSequence) = done(false)
                })
        } else {
            @Suppress("DEPRECATION")
            val i = getSystemService(KeyguardManager::class.java)
                .createConfirmDeviceCredentialIntent("End lend mode", "Owner only")
            if (i == null) done(false) else @Suppress("DEPRECATION") startActivityForResult(i, 1)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) = done(resultCode == RESULT_OK)

    private fun done(ok: Boolean) {
        if (ok) {
            Store(this).lend = null
            LendNotice.cancel(this)
        }
        GuardService.instance?.refresh()
        finish()
    }
}
