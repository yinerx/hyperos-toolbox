package com.yiner.hyperostoolbox.assistant

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

enum class Assistant(
    val id: String,
    val displayName: String,
    val packageName: String,
    val needsAssistantRole: Boolean,
    val powerKeyValue: String,
) {
    GEMINI(
        id = "gemini",
        displayName = "Gemini",
        packageName = "com.google.android.googlequicksearchbox",
        needsAssistantRole = true,
        powerKeyValue = PowerKey.LAUNCH_GOOGLE_SEARCH,
    ),
    GROK(
        id = "grok",
        displayName = "Grok Bot",
        packageName = "ai.x.grok.bot",
        needsAssistantRole = true,
        powerKeyValue = PowerKey.LAUNCH_GOOGLE_SEARCH,
    ),
    CHATGPT(
        id = "chatgpt",
        displayName = "ChatGPT",
        packageName = "com.openai.chatgpt",
        needsAssistantRole = true,
        powerKeyValue = PowerKey.LAUNCH_GOOGLE_SEARCH,
    ),
    XIAOAI(
        id = "xiaoai",
        displayName = "小爱同学",
        packageName = "com.miui.voiceassist",
        needsAssistantRole = false,
        powerKeyValue = PowerKey.LAUNCH_VOICE_ASSISTANT,
    ),
    CLAUDE(
        id = "claude",
        displayName = "Claude",
        packageName = "com.anthropic.claude",
        needsAssistantRole = true,
        powerKeyValue = PowerKey.LAUNCH_GOOGLE_SEARCH,
    ),
    PERPLEXITY(
        id = "perplexity",
        displayName = "Perplexity",
        packageName = "ai.perplexity.app.android",
        needsAssistantRole = true,
        powerKeyValue = PowerKey.LAUNCH_GOOGLE_SEARCH,
    ),
    COPILOT(
        id = "copilot",
        displayName = "Copilot",
        packageName = "com.microsoft.copilot",
        needsAssistantRole = true,
        powerKeyValue = PowerKey.LAUNCH_GOOGLE_SEARCH,
    ),
    ALEXA(
        id = "alexa",
        displayName = "Alexa",
        packageName = "com.amazon.dee.app",
        needsAssistantRole = true,
        powerKeyValue = PowerKey.LAUNCH_GOOGLE_SEARCH,
    ),
    MUSE(
        id = "muse",
        displayName = "Muse",
        packageName = "com.facebook.aura",
        needsAssistantRole = true,
        powerKeyValue = PowerKey.LAUNCH_GOOGLE_SEARCH,
    );

    companion object {
        val cycleOrder: List<Assistant> = entries.toList()

        fun fromId(id: String?): Assistant? = entries.find { it.id == id }

        fun fromRoleHolder(packageName: String?): Assistant? =
            entries.find { it.needsAssistantRole && it.packageName == packageName }
    }
}

object PowerKey {
    const val KEY = "long_press_power_key"
    const val LAUNCH_GOOGLE_SEARCH = "launch_google_search"
    const val LAUNCH_VOICE_ASSISTANT = "launch_voice_assistant"
}

data class AssistantAvailability(
    val assistant: Assistant,
    val installed: Boolean,
    val roleEligible: Boolean,
) {
    val visible: Boolean get() = installed && selectable
    val selectable: Boolean get() = installed && (!assistant.needsAssistantRole || roleEligible)
    val hiddenReason: String? get() = null
    val disabledReason: String?
        get() = when {
            !installed -> null
            assistant.needsAssistantRole && !roleEligible -> "此应用无法设为默认数字助理"
            else -> null
        }
}

object AssistantDetector {
    private val queryFlags: Int
        get() {
            var flags = PackageManager.MATCH_DISABLED_COMPONENTS
            if (Build.VERSION.SDK_INT >= 24) {
                flags = flags or
                    PackageManager.MATCH_DIRECT_BOOT_AWARE or
                    PackageManager.MATCH_DIRECT_BOOT_UNAWARE
            }
            return flags
        }

    fun isInstalled(pm: PackageManager, packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun isRoleEligible(pm: PackageManager, packageName: String): Boolean {
        val vis = Intent("android.service.voice.VoiceInteractionService").setPackage(packageName)
        val assist = Intent(Intent.ACTION_ASSIST).setPackage(packageName)
        val components = queryServices(pm, vis).mapNotNull { it.serviceInfo } +
            queryActivities(pm, assist).mapNotNull { it.activityInfo }
        if (components.isEmpty()) return false
        // Manifest-disabled (DEFAULT + enabled=false) can still be assigned the role,
        // as with Grok Bot. Explicitly disabled components cannot; shell cannot re-enable them.
        return components.any { info ->
            val state = pm.getComponentEnabledSetting(ComponentName(info.packageName, info.name))
            state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED &&
                state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
        }
    }

    fun inspect(pm: PackageManager, assistant: Assistant): AssistantAvailability {
        val installed = isInstalled(pm, assistant.packageName)
        val eligible = if (!installed) {
            false
        } else if (!assistant.needsAssistantRole) {
            true
        } else {
            isRoleEligible(pm, assistant.packageName)
        }
        return AssistantAvailability(assistant, installed, eligible)
    }

    fun visible(pm: PackageManager): List<AssistantAvailability> =
        Assistant.cycleOrder.map { inspect(pm, it) }.filter { it.visible }

    fun selectable(pm: PackageManager): List<Assistant> =
        visible(pm).filter { it.selectable }.map { it.assistant }

    private fun queryServices(pm: PackageManager, intent: Intent) =
        if (Build.VERSION.SDK_INT >= 33) {
            pm.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(queryFlags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentServices(intent, queryFlags)
        }

    private fun queryActivities(pm: PackageManager, intent: Intent) =
        if (Build.VERSION.SDK_INT >= 33) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(queryFlags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, queryFlags)
        }
}
