package com.example.apexmail.core.security

import android.net.Uri
import android.util.Base64
import com.example.BuildConfig
import com.example.apexmail.core.common.ApexResult
import com.example.apexmail.core.common.ErrorCode
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

enum class OAuthProviderType(
    val displayName: String,
    val authEndpoint: String,
    val tokenEndpoint: String,
    val scopes: String
) {
    GOOGLE(
        displayName = "Google / Gmail",
        authEndpoint = "https://accounts.google.com/o/oauth2/v2/auth",
        tokenEndpoint = "https://oauth2.googleapis.com/token",
        scopes = "openid email profile https://www.googleapis.com/auth/gmail.modify https://mail.google.com/"
    ),
    MICROSOFT(
        displayName = "Microsoft 365 / Outlook",
        authEndpoint = "https://login.microsoftonline.com/common/oauth2/v2.0/authorize",
        tokenEndpoint = "https://login.microsoftonline.com/common/oauth2/v2.0/token",
        scopes = "openid email profile offline_access https://graph.microsoft.com/Mail.ReadWrite https://graph.microsoft.com/Mail.Send https://graph.microsoft.com/User.Read"
    ),
    YAHOO(
        displayName = "Yahoo Mail",
        authEndpoint = "https://api.login.yahoo.com/oauth2/request_auth",
        tokenEndpoint = "https://api.login.yahoo.com/oauth2/get_token",
        scopes = "openid email mail-w"
    )
}

data class PkceSession(
    val provider: OAuthProviderType,
    val codeVerifier: String,
    val codeChallenge: String,
    val state: String,
    val clientId: String,
    val authUri: Uri
)

@JsonClass(generateAdapter = true)
data class OAuthTokenResponse(
    @Json(name = "access_token") val accessToken: String = "",
    @Json(name = "refresh_token") val refreshToken: String? = null,
    @Json(name = "expires_in") val expiresInSeconds: Long = 3600L,
    @Json(name = "token_type") val tokenType: String = "Bearer",
    @Json(name = "scope") val scope: String? = null,
    @Json(name = "error") val error: String? = null,
    @Json(name = "error_description") val errorDescription: String? = null
)

/**
 * RFC 7636 OAuth 2.0 Authorization Code Flow with PKCE.
 * Public native client — NEVER uses or embeds an OAuth client secret.
 */
class OAuthPkceManager(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val tokenAdapter = moshi.adapter(OAuthTokenResponse::class.java)

    @Volatile
    var activeSession: PkceSession? = null
        private set

    fun resolveClientId(provider: OAuthProviderType, customClientId: String = ""): String {
        if (customClientId.isNotBlank()) return customClientId.trim()
        val configured = when (provider) {
            OAuthProviderType.GOOGLE -> BuildConfig.GOOGLE_OAUTH_CLIENT_ID
            OAuthProviderType.MICROSOFT -> BuildConfig.MICROSOFT_OAUTH_CLIENT_ID
            OAuthProviderType.YAHOO -> BuildConfig.YAHOO_OAUTH_CLIENT_ID
        }.trim()
        return if (configured.equals("CONFIGURE_IN_SECRETS", ignoreCase = true)) "" else configured
    }

    fun generateCodeVerifier(): String {
        val randomBytes = ByteArray(48)
        SecureRandom().nextBytes(randomBytes)
        return Base64.encodeToString(randomBytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    fun computeS256Challenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(StandardCharsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    fun createAuthorizationSession(
        provider: OAuthProviderType,
        loginHint: String? = null,
        customClientId: String = ""
    ): ApexResult<PkceSession> {
        val clientId = resolveClientId(provider, customClientId)
        if (clientId.isBlank()) {
            return ApexResult.Error(
                message = "No OAuth Client ID configured for ${provider.displayName}. Configure it in AI Studio Secrets or enter a public OAuth Client ID, or use an App Password via IMAP/SMTP.",
                code = ErrorCode.INVALID_CONFIG
            )
        }
        val verifier = generateCodeVerifier()
        val challenge = computeS256Challenge(verifier)
        val stateBytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
        val state = Base64.encodeToString(stateBytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

        val uriBuilder = Uri.parse(provider.authEndpoint).buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", provider.scopes)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", state)
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("prompt", "consent")

        if (!loginHint.isNullOrBlank()) {
            uriBuilder.appendQueryParameter("login_hint", loginHint)
        }

        val session = PkceSession(
            provider = provider,
            codeVerifier = verifier,
            codeChallenge = challenge,
            state = state,
            clientId = clientId,
            authUri = uriBuilder.build()
        )
        activeSession = session
        return ApexResult.Success(session)
    }

    suspend fun exchangeAuthorizationCode(
        redirectUri: Uri
    ): ApexResult<OAuthTokenResponse> = withContext(Dispatchers.IO) {
        val session = activeSession
            ?: return@withContext ApexResult.Error("No active OAuth session found.", ErrorCode.INVALID_CREDENTIALS)

        val error = redirectUri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            activeSession = null
            return@withContext ApexResult.Error(
                redirectUri.getQueryParameter("error_description") ?: "OAuth consent denied: $error",
                ErrorCode.INVALID_CREDENTIALS
            )
        }

        val returnedState = redirectUri.getQueryParameter("state")
        if (returnedState != session.state) {
            activeSession = null
            return@withContext ApexResult.Error("OAuth state mismatch (CSRF protection triggered).", ErrorCode.INVALID_CREDENTIALS)
        }

        val code = redirectUri.getQueryParameter("code")
        if (code.isNullOrBlank()) {
            return@withContext ApexResult.Error("Authorization code missing in OAuth redirect.", ErrorCode.INVALID_CREDENTIALS)
        }

        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("client_id", session.clientId)
            .add("code", code)
            .add("redirect_uri", REDIRECT_URI)
            .add("code_verifier", session.codeVerifier)
            .build()

        executeTokenRequest(session.provider.tokenEndpoint, form).also {
            activeSession = null
        }
    }

    suspend fun refreshAccessToken(
        provider: OAuthProviderType,
        refreshToken: String,
        customClientId: String = ""
    ): ApexResult<OAuthTokenResponse> = withContext(Dispatchers.IO) {
        val clientId = resolveClientId(provider, customClientId)
        if (clientId.isBlank()) {
            return@withContext ApexResult.Error("OAuth Client ID not configured for refresh.", ErrorCode.TOKEN_EXPIRED)
        }
        val form = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("client_id", clientId)
            .add("refresh_token", refreshToken)
            .build()
        executeTokenRequest(provider.tokenEndpoint, form)
    }

    private fun executeTokenRequest(endpoint: String, formBody: FormBody): ApexResult<OAuthTokenResponse> {
        return runCatching {
            val request = Request.Builder()
                .url(endpoint)
                .post(formBody)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val parsed = runCatching { tokenAdapter.fromJson(raw) }.getOrNull()
                if (response.isSuccessful && parsed != null && parsed.accessToken.isNotBlank()) {
                    ApexResult.Success(parsed)
                } else {
                    ApexResult.Error(
                        message = parsed?.errorDescription ?: parsed?.error ?: "Token exchange failed (HTTP ${response.code})",
                        code = if (response.code == 400 || response.code == 401) ErrorCode.TOKEN_EXPIRED else ErrorCode.NETWORK_INTERRUPTED
                    )
                }
            }
        }.getOrElse { err ->
            ApexResult.Error(
                message = LogRedactor.redact(err.message ?: "OAuth network error"),
                code = ErrorCode.NETWORK_INTERRUPTED,
                cause = err
            )
        }
    }

    companion object {
        const val REDIRECT_URI = "com.aistudio.apexmail://oauth2redirect"
    }
}
