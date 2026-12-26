package com.akinachan.ecard.mipaykit.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.akinachan.ecard.R
import com.akinachan.ecard.ui.theme.ECardTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Exported landing page for testing MiPayHCEKit privileged Activity launch (`startActivity`). */
class MiPayKitLaunchTestActivity : ComponentActivity() {
    private var launchSource by mutableStateOf("")
    private var cardId by mutableStateOf<String?>(null)
    private var dispatchedAtMs by mutableLongStateOf(0L)
    private var arrivedAtMs by mutableLongStateOf(0L)

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readLaunchIntent(intent)
        setContent {
            ECardTheme {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.surface,
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            title = { Text(stringResource(R.string.mipay_kit_launch_test_title)) }
                        )
                    }
                ) { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.mipay_kit_launch_test_success),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Text(
                                    text = stringResource(
                                        R.string.mipay_kit_launch_test_source,
                                        launchSource.ifBlank {
                                            stringResource(R.string.mipay_kit_launch_test_source_unknown)
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = stringResource(
                                        R.string.mipay_kit_launch_test_component,
                                        "$packageName/${this@MiPayKitLaunchTestActivity.javaClass.name}"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace
                                )
                                cardId?.takeIf { it.isNotBlank() }?.let { id ->
                                    Text(
                                        text = stringResource(R.string.mipay_kit_launch_test_card_id, id),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                if (dispatchedAtMs > 0L) {
                                    Text(
                                        text = stringResource(
                                            R.string.mipay_kit_launch_test_sent_at,
                                            formatTime(dispatchedAtMs)
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        R.string.mipay_kit_launch_test_arrived_at,
                                        formatTime(arrivedAtMs)
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace
                                )
                                FilledTonalButton(
                                    onClick = { finish() },
                                    shape = CircleShape
                                ) {
                                    Text(stringResource(R.string.mipay_kit_launch_test_close))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readLaunchIntent(intent)
    }

    private fun readLaunchIntent(intent: Intent?) {
        launchSource = intent?.getStringExtra(EXTRA_LAUNCH_SOURCE).orEmpty()
        cardId = intent?.getStringExtra(EXTRA_CARD_ID)
        dispatchedAtMs = intent?.getLongExtra(EXTRA_LAUNCH_TIMESTAMP, 0L) ?: 0L
        arrivedAtMs = System.currentTimeMillis()
    }

    private fun formatTime(ts: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.CHINA).format(Date(ts))

    companion object {
        const val EXTRA_LAUNCH_SOURCE = "launch_source"
        const val EXTRA_CARD_ID = "card_id"
        const val EXTRA_LAUNCH_TIMESTAMP = "launch_timestamp"
    }
}
