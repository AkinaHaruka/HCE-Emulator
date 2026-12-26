package com.akinachan.ecard.mipaykit.runtime

import com.akinachan.ecard.mipaykit.model.MiPayKitCardConfig
import com.akinachan.ecard.mipaykit.model.MiPayKitEventRecord
import com.akinachan.ecard.mipaykit.model.MiPayKitLaunchConfig

data class MiPayKitRuntimeSnapshot(
    val connected: Boolean = false,
    val hostApiVersion: Int = 0,
    val activeCardId: String? = null,
    val cardConfigs: Map<String, MiPayKitCardConfig> = emptyMap(),
    val observedCardIds: Map<String, String> = emptyMap(),
    val events: List<MiPayKitEventRecord> = emptyList(),
    val launchConfig: MiPayKitLaunchConfig = MiPayKitLaunchConfig(),
    val pendingLaunchRemainingSec: Int? = null,
    val lastActionStatus: String? = null
)

data class MiPayKitCardOption(
    val cardKey: String,
    val displayLabel: String,
    val subtitle: String,
    val isLocal: Boolean,
    val eventCount: Int
)
