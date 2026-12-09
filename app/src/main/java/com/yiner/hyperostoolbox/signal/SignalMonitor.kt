package com.yiner.hyperostoolbox.signal

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import android.util.Log
import java.util.concurrent.Executor

data class SimSignal(
    val slot: Int,
    val subId: Int,
    val level: Int,
    val inService: Boolean,
    val networkLabel: String?,
)

data class SignalState(
    val permissionMissing: Boolean = false,
    val sims: List<SimSignal> = emptyList(),
    val dataSubId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
) {
    /** 数据卡的网络类型，用于左边的小标签。 */
    val dataLabel: String?
        get() = (sims.firstOrNull { it.subId == dataSubId } ?: sims.firstOrNull())
            ?.takeIf { it.inService }?.networkLabel
}

/** 每张卡的信号格数、是否有服务、网络类型。回调都在主线程。 */
class SignalMonitor(
    private val context: Context,
    private val onChange: (SignalState) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val executor = Executor { main.post(it) }
    private val sm = context.getSystemService(SubscriptionManager::class.java)
    private val baseTm = context.getSystemService(TelephonyManager::class.java)

    private class Entry(
        val slot: Int,
        val subId: Int,
        val tm: TelephonyManager,
        var callback: TelephonyCallback? = null,
        var level: Int = 0,
        var inService: Boolean = false,
        var networkType: Int = TelephonyManager.NETWORK_TYPE_UNKNOWN,
        var overrideType: Int = TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NONE,
    )

    private val entries = mutableListOf<Entry>()
    private var subsListener: SubscriptionManager.OnSubscriptionsChangedListener? = null
    private var running = false

    fun start() {
        if (running) return
        running = true
        if (!SignalController.hasPhonePermission(context)) {
            onChange(SignalState(permissionMissing = true))
            return
        }
        val l = object : SubscriptionManager.OnSubscriptionsChangedListener() {
            override fun onSubscriptionsChanged() = rebuild()
        }
        subsListener = l
        sm.addOnSubscriptionsChangedListener(executor, l)
        rebuild()
    }

    fun stop() {
        running = false
        subsListener?.let { sm.removeOnSubscriptionsChangedListener(it) }
        subsListener = null
        clear()
    }

    private fun clear() {
        entries.forEach { e -> e.callback?.let { runCatching { e.tm.unregisterTelephonyCallback(it) } } }
        entries.clear()
    }

    // 只在确认有 READ_PHONE_STATE 之后调用，且每次读取都包在 runCatching 里。
    @android.annotation.SuppressLint("MissingPermission")
    private fun rebuild() {
        if (!running) return
        clear()
        val subs = try {
            sm.activeSubscriptionInfoList.orEmpty().sortedBy { it.simSlotIndex }
        } catch (e: SecurityException) {
            onChange(SignalState(permissionMissing = true))
            return
        }
        for (info in subs) {
            val tm = baseTm.createForSubscriptionId(info.subscriptionId)
            val e = Entry(info.simSlotIndex, info.subscriptionId, tm)
            runCatching { tm.signalStrength }.getOrNull()?.let { e.level = levelOf(it) }
            runCatching { tm.serviceState }.getOrNull()?.let { e.inService = inService(it, e.level) }
            runCatching { tm.dataNetworkType }.getOrNull()?.let { e.networkType = it }
            val cb = object : TelephonyCallback(),
                TelephonyCallback.SignalStrengthsListener,
                TelephonyCallback.ServiceStateListener,
                TelephonyCallback.DisplayInfoListener {
                override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
                    e.level = levelOf(signalStrength)
                    publish()
                }

                override fun onServiceStateChanged(serviceState: ServiceState) {
                    e.inService = inService(serviceState, e.level)
                    publish()
                }

                override fun onDisplayInfoChanged(telephonyDisplayInfo: TelephonyDisplayInfo) {
                    e.networkType = telephonyDisplayInfo.networkType
                    e.overrideType = telephonyDisplayInfo.overrideNetworkType
                    publish()
                }
            }
            try {
                tm.registerTelephonyCallback(executor, cb)
                e.callback = cb
            } catch (ex: Exception) {
                Log.w("StackedSignal", "register callback failed for sub ${info.subscriptionId}", ex)
            }
            entries += e
        }
        publish()
    }

    private fun publish() {
        val state = SignalState(
            sims = entries.map {
                SimSignal(it.slot, it.subId, it.level, it.inService, SignalLevels.label(it.networkType, it.overrideType))
            },
            dataSubId = SubscriptionManager.getDefaultDataSubscriptionId(),
        )
        onChange(state)
    }

    private fun levelOf(s: SignalStrength): Int = SignalLevels.level(s.toString(), s.level)

    private fun inService(s: ServiceState, level: Int): Boolean =
        s.state == ServiceState.STATE_IN_SERVICE || (s.state != ServiceState.STATE_POWER_OFF && level > 0 && s.state != ServiceState.STATE_EMERGENCY_ONLY)
}

/** 纯函数部分，便于单元测试。 */
object SignalLevels {
    private val miuiLevel = Regex("""miuiLevel\s*=\s*(-?\d+)""")

    /**
     * 小米状态栏用的是 miuiLevel（在 SignalStrength 的文字描述里），和安卓标准的 level 不一样。
     * 能读到就用它，读不到用标准 level。结果限定在 0..4。
     */
    fun level(description: String, fallback: Int): Int {
        val values = miuiLevel.findAll(description).mapNotNull { it.groupValues[1].toIntOrNull() }.toList()
        val v = values.maxOrNull() ?: fallback
        return v.coerceIn(0, 4)
    }

    fun label(networkType: Int, overrideType: Int): String? {
        when (overrideType) {
            TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA,
            TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED -> return "5G"
            TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA,
            TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO -> return "4G+"
        }
        return when (networkType) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G"
            TelephonyManager.NETWORK_TYPE_LTE, TelephonyManager.NETWORK_TYPE_IWLAN -> "4G"
            TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_HSDPA, TelephonyManager.NETWORK_TYPE_HSUPA,
            TelephonyManager.NETWORK_TYPE_UMTS, TelephonyManager.NETWORK_TYPE_EVDO_0,
            TelephonyManager.NETWORK_TYPE_EVDO_A, TelephonyManager.NETWORK_TYPE_EVDO_B,
            TelephonyManager.NETWORK_TYPE_TD_SCDMA, TelephonyManager.NETWORK_TYPE_EHRPD -> "3G"
            TelephonyManager.NETWORK_TYPE_EDGE -> "E"
            TelephonyManager.NETWORK_TYPE_GPRS, TelephonyManager.NETWORK_TYPE_GSM,
            TelephonyManager.NETWORK_TYPE_CDMA, TelephonyManager.NETWORK_TYPE_1xRTT -> "2G"
            else -> null
        }
    }
}
