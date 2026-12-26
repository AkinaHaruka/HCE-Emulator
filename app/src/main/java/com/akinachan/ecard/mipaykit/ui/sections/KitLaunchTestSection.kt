package com.akinachan.ecard.mipaykit.ui.sections

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.akinachan.ecard.R
import com.akinachan.ecard.mipaykit.model.MiPayKitLaunchConfig
import com.akinachan.ecard.mipaykit.ui.MiPayKitLaunchTestActivity
import com.akinachan.ecard.ui.MainActivity

private enum class LaunchTargetPreset {
    TEST_PAGE,
    HOME,
    CUSTOM
}

@Composable
internal fun KitLaunchTestSection(
    packageName: String,
    launchConfig: MiPayKitLaunchConfig,
    pendingLaunchRemainingSec: Int?,
    selectedCardKey: String?,
    onSaveLaunchConfig: (MiPayKitLaunchConfig) -> Unit,
    onTriggerLaunch: (targetPackage: String, targetClass: String, selectedCardKey: String?, delaySeconds: Int) -> Unit,
    onCancelPendingLaunch: () -> Unit
) {
    val testActivityClass = MiPayKitLaunchTestActivity::class.java.name
    val homeActivityClass = MainActivity::class.java.name

    var launchPkg by remember(launchConfig.targetPackage) {
        mutableStateOf(launchConfig.targetPackage.ifBlank { packageName })
    }
    var launchCls by remember(launchConfig.targetClass) {
        mutableStateOf(launchConfig.targetClass.ifBlank { testActivityClass })
    }
    var launchDelay by remember(launchConfig.delaySeconds) {
        mutableIntStateOf(launchConfig.delaySeconds)
    }
    var launchOnCharge by remember(launchConfig.launchOnChargeButton) {
        mutableStateOf(launchConfig.launchOnChargeButton)
    }
    val currentPreset = when {
        launchPkg == packageName && launchCls == testActivityClass -> LaunchTargetPreset.TEST_PAGE
        launchPkg == packageName && launchCls == homeActivityClass -> LaunchTargetPreset.HOME
        else -> LaunchTargetPreset.CUSTOM
    }

    KitSectionCard {
        Text(stringResource(R.string.mipay_kit_launch_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.mipay_kit_launch_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = currentPreset == LaunchTargetPreset.TEST_PAGE,
                onClick = {
                    launchPkg = packageName
                    launchCls = testActivityClass
                    onSaveLaunchConfig(MiPayKitLaunchConfig(launchPkg, launchCls, launchDelay, launchOnCharge))
                },
                label = { Text(stringResource(R.string.mipay_kit_launch_preset_test)) }
            )
            FilterChip(
                selected = currentPreset == LaunchTargetPreset.HOME,
                onClick = {
                    launchPkg = packageName
                    launchCls = homeActivityClass
                    onSaveLaunchConfig(MiPayKitLaunchConfig(launchPkg, launchCls, launchDelay, launchOnCharge))
                },
                label = { Text(stringResource(R.string.mipay_kit_launch_preset_home)) }
            )
            FilterChip(
                selected = currentPreset == LaunchTargetPreset.CUSTOM,
                onClick = { if (currentPreset != LaunchTargetPreset.CUSTOM) launchCls = "" },
                label = { Text(stringResource(R.string.mipay_kit_launch_preset_custom)) }
            )
        }
        OutlinedTextField(
            value = launchPkg,
            onValueChange = { launchPkg = it },
            singleLine = true,
            label = { Text(stringResource(R.string.mipay_kit_launch_pkg_label)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = launchCls,
            onValueChange = { launchCls = it },
            singleLine = true,
            label = { Text(stringResource(R.string.mipay_kit_launch_cls_label)) },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(0, 3, 5).forEach { seconds ->
                FilterChip(
                    selected = launchDelay == seconds,
                    onClick = {
                        launchDelay = seconds
                        onSaveLaunchConfig(MiPayKitLaunchConfig(launchPkg, launchCls, launchDelay, launchOnCharge))
                    },
                    label = {
                        Text(
                            if (seconds == 0) stringResource(R.string.mipay_kit_launch_delay_now)
                            else stringResource(R.string.mipay_kit_launch_delay_label, seconds)
                        )
                    }
                )
            }
        }
        KitSwitchRow(
            title = stringResource(R.string.mipay_kit_launch_on_charge_title),
            description = stringResource(R.string.mipay_kit_launch_on_charge_desc),
            checked = launchOnCharge,
            onCheckedChange = {
                launchOnCharge = it
                onSaveLaunchConfig(MiPayKitLaunchConfig(launchPkg, launchCls, launchDelay, launchOnCharge))
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = {
                    val pkg = launchPkg.trim()
                    val cls = launchCls.trim()
                    onSaveLaunchConfig(MiPayKitLaunchConfig(pkg, cls, launchDelay, launchOnCharge))
                    onTriggerLaunch(pkg, cls, selectedCardKey, launchDelay)
                },
                enabled = launchPkg.isNotBlank() && launchCls.isNotBlank(),
                shape = CircleShape
            ) {
                Text(stringResource(R.string.mipay_kit_launch_button))
            }
            pendingLaunchRemainingSec?.let { remain ->
                OutlinedButton(onClick = onCancelPendingLaunch, shape = CircleShape) {
                    Text(stringResource(R.string.mipay_kit_launch_cancel, remain))
                }
            }
        }
    }
}
