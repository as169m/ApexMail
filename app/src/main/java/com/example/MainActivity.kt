package com.example

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.apexmail.ApexMailApplication
import com.example.apexmail.core.designsystem.ApexMailTheme
import com.example.apexmail.feature.ApexMailRoot
import com.example.apexmail.feature.ApexMailViewModel

class MainActivity : FragmentActivity() {

    private val viewModel: ApexMailViewModel by viewModels {
        ApexMailViewModel.Factory((application as ApexMailApplication).container)
    }

    private val externalComposeState = mutableStateOf<Triple<String, String, String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()

            LaunchedEffect(prefs.screenshotProtection) {
                if (prefs.screenshotProtection) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            ApexMailTheme(
                themeMode = prefs.themeMode,
                dynamicColor = prefs.dynamicColor,
                accentColorHex = prefs.accentColorHex,
                fontScale = prefs.fontScale,
                isSystemDark = isSystemInDarkTheme()
            ) {
                ApexMailRoot(
                    viewModel = viewModel,
                    onRequestBiometric = { promptBiometricUnlock() },
                    externalComposeRequest = externalComposeState.value,
                    onConsumeExternalCompose = { externalComposeState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val data = intent?.data
        if (data != null && data.scheme == "com.aistudio.apexmail" && data.host == "oauth2redirect") {
            viewModel.handleOAuthRedirect(data)
            return
        }
        if (intent?.action == Intent.ACTION_SENDTO && data?.scheme == "mailto") {
            val to = data.schemeSpecificPart.orEmpty().substringBefore('?')
            externalComposeState.value = Triple(to, "", "")
        } else if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val subj = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
            val body = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            externalComposeState.value = Triple("", subj, body)
        }
    }

    private fun promptBiometricUnlock() {
        val bm = BiometricManager.from(this)
        val canAuth = bm.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            viewModel.showMessage("Biometric authentication unavailable on this device. Use PIN or disable lock.")
            return
        }
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    viewModel.unlockApp()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    viewModel.showMessage(errString.toString())
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Apex Mail")
            .setSubtitle("Verify identity to access encrypted email accounts")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        prompt.authenticate(promptInfo)
    }
}
