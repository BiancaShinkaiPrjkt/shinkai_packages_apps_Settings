/*
 * SPDX-FileCopyrightText: 2026 Bianca Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.network.ethernet

import android.net.IpConfiguration

data class BiancaEthernetLinkSnapshot(
    val ipv4Address: String? = null,
    val ipv4PrefixLength: Int? = null,
    val ipv6Addresses: List<String> = emptyList(),
    val gateway: String? = null,
    val dnsServers: List<String> = emptyList(),
)

data class BiancaEthernetInterfaceInfo(
    val name: String,
    val state: Int,
    val role: Int,
    val ipConfiguration: IpConfiguration = IpConfiguration(),
    val link: BiancaEthernetLinkSnapshot = BiancaEthernetLinkSnapshot(),
) {
    val isLinkUp: Boolean
        get() = state == 2

    val isServerMode: Boolean
        get() = role == 2

    val isStatic: Boolean
        get() = ipConfiguration.ipAssignment == IpConfiguration.IpAssignment.STATIC
}

data class BiancaStaticIpDraft(
    val ipAddress: String = "",
    val prefixOrMask: String = "24",
    val gateway: String = "",
    val dns1: String = "",
    val dns2: String = "",
)

data class BiancaEthernetUiState(
    val supported: Boolean = true,
    val ethernetEnabled: Boolean = true,
    val interfaces: List<BiancaEthernetInterfaceInfo> = emptyList(),
    val isApplying: Boolean = false,
)
