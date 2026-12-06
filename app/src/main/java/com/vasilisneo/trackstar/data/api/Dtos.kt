package com.vasilisneo.trackstar.data.api

import com.google.gson.annotations.SerializedName

// Request/response shapes matching fitness-book-api's auth DTOs
// (com.fitnessbook.dto.*). See the backend AuthController for the endpoints.

data class CheckEmailRequest(val email: String)
data class CheckEmailResponse(val exists: Boolean)

// checkDevices: warn before this log-in logs out a device (409 DEVICE_LIMIT → DeviceLimitPrompt →
// again with the device chosen, replaceSessionId, or replaceOldest). deviceId / deviceName / platform
// say which device is logging in (DeviceIdentity), so it keeps its own place and can be listed.
data class LoginRequest(
    val email: String,
    val password: String,
    val checkDevices: Boolean? = true,
    val replaceOldest: Boolean? = null,
    val replaceSessionId: String? = null,
    val deviceId: String = com.vasilisneo.trackstar.data.auth.DeviceIdentity.id,
    val deviceName: String = com.vasilisneo.trackstar.data.auth.DeviceIdentity.name,
    val platform: String = com.vasilisneo.trackstar.data.auth.DeviceIdentity.PLATFORM,
)

data class RegisterRequest(
    val email: String,
    val password: String,
    val firstName: String,
    val lastName: String,
    val age: Int?,
    val role: String,           // "athlete" | "coach"
    val gender: String,         // "male" | "female"
    val height: Double?,
    val weight: Double?,
    val country: String?,
    val deviceId: String = com.vasilisneo.trackstar.data.auth.DeviceIdentity.id,
    val deviceName: String = com.vasilisneo.trackstar.data.auth.DeviceIdentity.name,
    val platform: String = com.vasilisneo.trackstar.data.auth.DeviceIdentity.PLATFORM,
)

data class AuthResponse(
    val token: String,
    val refreshToken: String?,
    val userId: String,
    val email: String,
    val firstName: String?,
    val lastName: String?,
    val role: String,
    // Jackson serialises the Java `boolean isNewUser` getter as JSON field "newUser".
    @SerializedName("newUser") val isNewUser: Boolean = false,
)

// Social sign-in (Google/Apple). provider = "google" | "apple"; identityToken is the ID token from
// the provider that the backend verifies. firstName/lastName/email are only used when creating a
// brand-new account (the backend derives the email from the verified token for Google).
data class SocialAuthRequest(
    val provider: String,
    val identityToken: String,
    val firstName: String?,
    val lastName: String?,
    val email: String?,
    val checkDevices: Boolean? = true,
    val replaceOldest: Boolean? = null,
    val replaceSessionId: String? = null,
    val deviceId: String = com.vasilisneo.trackstar.data.auth.DeviceIdentity.id,
    val deviceName: String = com.vasilisneo.trackstar.data.auth.DeviceIdentity.name,
    val platform: String = com.vasilisneo.trackstar.data.auth.DeviceIdentity.PLATFORM,
)

/** A device logged in to the account (Settings › Devices, and the DEVICE_LIMIT chooser). */
data class SignedInDevice(
    val id: String,
    val deviceName: String?,
    val platform: String?,
    val signedInAt: Long = 0,
    val lastActiveAt: Long = 0,
    /** This device. */
    val current: Boolean? = null,
) {
    val displayName: String
        get() = deviceName?.takeIf { it.isNotBlank() } ?: when (platform) {
            "ios" -> "iPhone"; "android" -> "Android phone"; else -> com.vasilisneo.trackstar.ui.i18n.tr("Unknown device")
        }
}

/** 409 DEVICE_LIMIT: every slot is taken; the devices to choose from. */
data class DeviceLimitResponse(val code: String?, val devices: List<SignedInDevice>?)

data class RefreshRequest(val refreshToken: String)

data class ForgotPasswordRequest(val email: String)

/** Error bodies come back as {"message": "..."}. */
data class MessageResponse(val message: String?)
