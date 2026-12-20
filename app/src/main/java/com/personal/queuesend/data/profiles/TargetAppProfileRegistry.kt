package com.personal.queuesend.data.profiles

import android.content.Context
import com.personal.queuesend.domain.model.AppTargetProfile
import com.personal.queuesend.domain.model.SandboxTestTags
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TargetAppProfileRegistry @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val sandboxPackageName: String get() = context.packageName

    val sandboxProfile: AppTargetProfile by lazy {
        AppTargetProfile(
            packageName = context.packageName,
            displayName = "Test Chat",
            inputViewIds = listOf(SandboxTestTags.INPUT),
            sendViewIds = listOf(SandboxTestTags.SEND_BTN),
            chatTitleViewIds = emptyList(),
            isSmsApp = false,
            isSandbox = true
        )
    }

    val knownProfiles: List<AppTargetProfile> by lazy {
        listOf(
            sandboxProfile,
            AppTargetProfile(
                packageName = "com.whatsapp",
                displayName = "WhatsApp",
                inputViewIds = listOf("com.whatsapp:id/entry"),
                sendViewIds = listOf("com.whatsapp:id/send"),
                chatTitleViewIds = listOf("com.whatsapp:id/conversation_contact_name")
            ),
            AppTargetProfile(
                packageName = "com.whatsapp.w4b",
                displayName = "WA Business",
                inputViewIds = listOf("com.whatsapp.w4b:id/entry"),
                sendViewIds = listOf("com.whatsapp.w4b:id/send"),
                chatTitleViewIds = listOf("com.whatsapp.w4b:id/conversation_contact_name")
            ),
            AppTargetProfile(
                packageName = "com.facebook.orca",
                displayName = "Messenger",
                inputViewIds = emptyList(),
                sendViewIds = emptyList(),
                chatTitleViewIds = emptyList(),
                preferPasteFallback = true
            ),
            AppTargetProfile(
                packageName = "org.telegram.messenger",
                displayName = "Telegram",
                inputViewIds = emptyList(),
                sendViewIds = emptyList(),
                chatTitleViewIds = emptyList()
            ),
            AppTargetProfile(
                packageName = "org.telegram.messenger.web",
                displayName = "Telegram Web",
                inputViewIds = emptyList(),
                sendViewIds = emptyList(),
                chatTitleViewIds = emptyList()
            ),
            AppTargetProfile(
                packageName = "org.thunderdog.challegram",
                displayName = "Telegram X",
                inputViewIds = emptyList(),
                sendViewIds = emptyList(),
                chatTitleViewIds = emptyList()
            ),
            AppTargetProfile(
                packageName = "com.instagram.android",
                displayName = "Instagram",
                inputViewIds = listOf("com.instagram.android:id/row_thread_composer_edittext"),
                sendViewIds = listOf("com.instagram.android:id/row_thread_composer_button_send"),
                chatTitleViewIds = listOf("com.instagram.android:id/header_title")
            ),
            AppTargetProfile(
                packageName = "com.google.android.apps.messaging",
                displayName = "Messages",
                inputViewIds = listOf("com.google.android.apps.messaging:id/compose_message_text"),
                sendViewIds = listOf(
                    "com.google.android.apps.messaging:id/send_message_button_icon",
                    "com.google.android.apps.messaging:id/send_message_button_container"
                ),
                chatTitleViewIds = listOf("com.google.android.apps.messaging:id/conversation_title"),
                isSmsApp = true
            ),
            AppTargetProfile(
                packageName = "com.samsung.android.messaging",
                displayName = "Samsung SMS",
                inputViewIds = listOf("com.samsung.android.messaging:id/message_edit_text"),
                sendViewIds = listOf("com.samsung.android.messaging:id/send_button"),
                chatTitleViewIds = emptyList(),
                isSmsApp = true
            )
        )
    }

    val selectableTargets: List<AppTargetProfile> by lazy {
        listOf(
            sandboxProfile,
            profileFor("com.whatsapp"),
            profileFor("com.whatsapp.w4b"),
            profileFor("com.facebook.orca"),
            profileFor("org.telegram.messenger"),
            profileFor("com.instagram.android"),
            profileFor("com.google.android.apps.messaging"),
            profileFor("com.samsung.android.messaging")
        )
    }

    fun profileFor(packageName: String?): AppTargetProfile {
        if (packageName == null) {
            return genericProfile("")
        }
        return knownProfiles.firstOrNull { it.packageName == packageName }
            ?: genericProfile(packageName)
    }

    fun displayNameFor(packageName: String?): String {
        if (packageName.isNullOrBlank()) return "Any App"
        return knownProfiles.firstOrNull { it.packageName == packageName }?.displayName
            ?: packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }

    fun isSandbox(packageName: String?): Boolean = packageName == context.packageName

    fun isSmsApp(packageName: String?): Boolean {
        return packageName != null && knownProfiles.any { it.packageName == packageName && it.isSmsApp }
    }

    private fun genericProfile(packageName: String): AppTargetProfile {
        return AppTargetProfile(
            packageName = packageName,
            displayName = if (packageName.isBlank()) "Any App" else packageName.substringAfterLast('.')
        )
    }

    companion object {
        val POSITIVE_SEND_LABELS = listOf(
            "send", "send sms", "send mms", "send rcs", "send by rcs", "send message",
            "পাঠান", "সেন্ড"
        )

        val NEGATIVE_SEND_BLOCKLIST = listOf(
            "voice", "mic", "microphone", "audio", "record",
            "like", "thumbs", "thumb", "camera", "attach", "attachment",
            "emoji", "sticker", "gif", "call", "video", "gallery", "photo", "plus", "more",
            "ভয়েস", "মাইক", "অডিও", "রেকর্ড", "ক্যামেরা", "লাইক", "কল"
        )
    }
}
