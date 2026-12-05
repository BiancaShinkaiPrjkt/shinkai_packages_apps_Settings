/*
 * SPDX-FileCopyrightText: 2026 ShinkaiProject
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.nfc.accesscard

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.os.Handler
import android.os.Looper
import android.os.SystemProperties
import android.service.quicksettings.TileService
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class NfcAccessCard(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val uid: String,
    val sak: String = "",
    val atqa: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

object NfcAccessCardStore {
    private const val PREFS_NAME = "nfc_access_cards"
    private const val KEY_CARDS = "cards"
    private const val PROP_CE_UID = "persist.nfc.ce_uid"
    private const val PROP_CE_SAK = "persist.nfc.ce_sak"
    private const val NFC_REAPPLY_TIMEOUT_MS = 3500L
    private const val LAUNCHER_ALIAS_CLASS =
        "com.android.settings.nfc.accesscard.NfcAccessCardLauncherActivity"

    private val VALID_UID_LENGTHS = setOf(8, 14, 20)
    private val HEX_REGEX = Regex("^[0-9A-Fa-f]+$")

    fun normalizeHex(raw: String): String =
        raw.replace(":", "").replace(" ", "").replace("-", "").trim().uppercase()

    fun isValidUid(raw: String): Boolean {
        val cleaned = normalizeHex(raw)
        return cleaned.length in VALID_UID_LENGTHS && HEX_REGEX.matches(cleaned)
    }

    fun isValidSak(raw: String): Boolean {
        val cleaned = normalizeHex(raw)
        return cleaned.isEmpty() || (cleaned.length == 2 && HEX_REGEX.matches(cleaned))
    }

    fun formatUid(uid: String): String {
        val cleaned = normalizeHex(uid)
        if (cleaned.isEmpty()) return ""
        return cleaned.chunked(2).joinToString(":")
    }

    fun bytesToHex(bytes: ByteArray?): String {
        if (bytes == null || bytes.isEmpty()) return ""
        return bytes.joinToString("") { "%02X".format(it) }
    }

    fun getActiveUid(): String {
        val raw = SystemProperties.get(PROP_CE_UID, "")
        val normalized = normalizeHex(raw)
        return if (isValidUid(normalized)) normalized else ""
    }

    fun getActiveSak(): String {
        val raw = SystemProperties.get(PROP_CE_SAK, "")
        val normalized = normalizeHex(raw)
        return if (isValidSak(normalized)) normalized else ""
    }

    fun setActiveEmulation(uid: String, sak: String) {
        val normalizedUid = normalizeHex(uid)
        val normalizedSak = normalizeHex(sak)
        require(isValidUid(normalizedUid)) { "Invalid NFC UID: $uid" }
        require(isValidSak(normalizedSak)) { "Invalid NFC SAK: $sak" }
        SystemProperties.set(PROP_CE_UID, normalizedUid)
        SystemProperties.set(PROP_CE_SAK, normalizedSak)
    }

    fun clearActiveEmulation() {
        SystemProperties.set(PROP_CE_UID, "")
        SystemProperties.set(PROP_CE_SAK, "")
    }

    fun loadCards(context: Context): List<NfcAccessCard> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_CARDS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val uid = normalizeHex(obj.optString("uid", ""))
                    val sak = normalizeHex(obj.optString("sak", ""))
                    if (!isValidUid(uid) || !isValidSak(sak)) continue
                    add(
                        NfcAccessCard(
                            id = obj.optString("id", "").ifEmpty { UUID.randomUUID().toString() },
                            name = obj.optString("name", ""),
                            uid = uid,
                            sak = sak,
                            atqa = normalizeHex(obj.optString("atqa", "")),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveCards(context: Context, cards: List<NfcAccessCard>) {
        val array = JSONArray()
        cards.forEach { card ->
            array.put(
                JSONObject().apply {
                    put("id", card.id)
                    put("name", card.name)
                    put("uid", normalizeHex(card.uid))
                    put("sak", normalizeHex(card.sak))
                    put("atqa", normalizeHex(card.atqa))
                    put("createdAt", card.createdAt)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CARDS, array.toString())
            .apply()
    }

    fun addCard(context: Context, card: NfcAccessCard): List<NfcAccessCard> {
        val normalized = card.copy(
            uid = normalizeHex(card.uid),
            sak = normalizeHex(card.sak),
            atqa = normalizeHex(card.atqa),
        )
        val updated = loadCards(context) + normalized
        saveCards(context, updated)
        return updated
    }

    fun deleteCard(context: Context, id: String): List<NfcAccessCard> {
        val updated = loadCards(context).filterNot { it.id == id }
        saveCards(context, updated)
        return updated
    }

    fun findActiveCard(cards: List<NfcAccessCard>): NfcAccessCard? {
        val activeUid = getActiveUid()
        if (activeUid.isEmpty()) return null
        val activeSak = getActiveSak()
        return cards.firstOrNull { it.uid == activeUid && it.sak == activeSak }
            ?: cards.firstOrNull { it.uid == activeUid }
    }

    fun reapplyNfcAdapter(context: Context, onFinished: () -> Unit = {}) {
        val appContext = context.applicationContext ?: context
        val adapter = NfcAdapter.getDefaultAdapter(appContext)
        if (adapter == null || !adapter.isEnabled) {
            onFinished()
            return
        }

        val handler = Handler(Looper.getMainLooper())
        val completed = AtomicBoolean(false)
        lateinit var receiver: BroadcastReceiver
        lateinit var timeoutRunnable: Runnable

        fun finishReapply() {
            if (!completed.compareAndSet(false, true)) return
            handler.removeCallbacks(timeoutRunnable)
            runCatching { appContext.unregisterReceiver(receiver) }
            adapter.enable()
            onFinished()
        }

        receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != NfcAdapter.ACTION_ADAPTER_STATE_CHANGED) return
                val state = intent.getIntExtra(NfcAdapter.EXTRA_ADAPTER_STATE, NfcAdapter.STATE_OFF)
                if (state == NfcAdapter.STATE_OFF) {
                    finishReapply()
                }
            }
        }
        timeoutRunnable = Runnable { finishReapply() }

        appContext.registerReceiver(
            receiver,
            IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED),
        )
        handler.postDelayed(timeoutRunnable, NFC_REAPPLY_TIMEOUT_MS)
        adapter.disable()
    }

    fun notifyTileChanged(context: Context) {
        val appContext = context.applicationContext ?: context
        runCatching {
            TileService.requestListeningState(
                appContext,
                ComponentName(appContext, NfcAccessCardTileService::class.java),
            )
        }
    }

    fun isLauncherIconEnabled(context: Context): Boolean {
        val component = ComponentName(context.packageName, LAUNCHER_ALIAS_CLASS)
        return context.packageManager.getComponentEnabledSetting(component) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }

    fun setLauncherIconEnabled(context: Context, enabled: Boolean) {
        val component = ComponentName(context.packageName, LAUNCHER_ALIAS_CLASS)
        val newState = if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        context.packageManager.setComponentEnabledSetting(
            component,
            newState,
            PackageManager.DONT_KILL_APP,
        )
    }
}
