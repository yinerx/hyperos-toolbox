package com.yiner.hyperostoolbox.assistant

import android.content.Context

object AssistantOrderStore {
    private const val PREFS = "assistant_toggle"
    private const val PREF_ORDER = "cycle_order"

    fun defaultIds(): List<String> = Assistant.cycleOrder.map { it.id }

    fun savedIds(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(PREF_ORDER, null)
            ?.trim()
            .orEmpty()
        if (raw.isEmpty()) return defaultIds()
        val parsed = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        return parsed.ifEmpty { defaultIds() }
    }

    fun save(context: Context, ids: List<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(PREF_ORDER, ids.joinToString(","))
            .apply()
    }

    /**
     * Saved order, skipping apps that are no longer installed.
     * Newly installed apps are appended at the end in the default order.
     */
    fun resolved(context: Context): List<Assistant> {
        val installed = Assistant.cycleOrder.filter {
            AssistantDetector.inspect(context.packageManager, it).visible
        }
        val byId = installed.associateBy { it.id }
        val ordered = ArrayList<Assistant>()
        for (id in savedIds(context)) {
            val assistant = byId[id] ?: continue
            if (assistant !in ordered) ordered.add(assistant)
        }
        for (assistant in Assistant.cycleOrder) {
            if (assistant in installed && assistant !in ordered) {
                ordered.add(assistant)
            }
        }
        return ordered
    }

    fun resolvedAvailability(context: Context): List<AssistantAvailability> =
        resolved(context).map { AssistantDetector.inspect(context.packageManager, it) }

    fun selectable(context: Context): List<Assistant> =
        resolvedAvailability(context).filter { it.selectable }.map { it.assistant }
}
