package uz.astrafolio.adshield

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// ==============================
// ASTRA AD SHIELD COLORS
// ==============================

private val Back = Color(0xFF08070E)
private val CardBg = Color(0xFF15121F)
private val Purple = Color(0xFF9B5CFF)
private val Mint = Color(0xFF35D07F)
private val White = Color.White
private val Gray = Color.LightGray

// ==============================
// MAIN ACTIVITY
// ==============================

class MainActivity : ComponentActivity() {

    private val permission = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            startShield()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            ShieldScreen(
                enable = {
                    val ask = VpnService.prepare(this)

                    if (ask != null) {
                        permission.launch(ask)
                    } else {
                        startShield()
                    }
                },
                disable = {
                    stopService(
                        Intent(
                            this,
                            ShieldVpnService::class.java
                        )
                    )
                },
                update = {
                    ShieldVpnService.updateHosts(this)
                }
            )
        }
    }

    private fun startShield() {
        val intent = Intent(
            this,
            ShieldVpnService::class.java
        ).setAction(ShieldVpnService.START)

        startForegroundService(intent)
    }
}

// ==============================
// MAIN UI
// ==============================

@Composable
private fun ShieldScreen(
    enable: () -> Unit,
    disable: () -> Unit,
    update: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current

    var active by remember {
        mutableStateOf(ShieldVpnService.active)
    }

    var blocked by remember {
        mutableStateOf(ShieldVpnService.blocked)
    }

    var mode by remember {
        mutableStateOf(
            context.getSharedPreferences("astra", 0)
                .getString("mode", "BALANCED")
                ?: "BALANCED"
        )
    }

    // Live status
    LaunchedEffect(Unit) {
        while (true) {
            active = ShieldVpnService.active

            blocked = context.getSharedPreferences("astra", 0)
                .getInt("blocked", 0)

            delay(900)
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Purple,
            background = Back,
            surface = CardBg
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Back
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {

                // HEADER
                item {
                    Header()
                }

                // PROTECTION CARD
                item {
                    ProtectionCard(
                        active = active,
                        enable = enable,
                        disable = disable
                    )
                }

                // STATS
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Stat(
                            title = "BLOCKED DNS",
                            value = blocked.toString(),
                            modifier = Modifier.weight(1f)
                        )

                        Stat(
                            title = "FILTER MODE",
                            value = mode,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // FILTER PROFILE
                item {
                    FilterProfile(
                        mode = mode,
                        active = active,
                        onModeChange = { newMode ->
                            mode = newMode

                            context.getSharedPreferences("astra", 0)
                                .edit()
                                .putString("mode", newMode)
                                .apply()
                        },
                        update = update
                    )
                }

                // COVERAGE
                item {
                    CoverageCard()
                }

                // FOOTER
                item {
                    Text(
                        text = "ASTRA AD SHIELD · Privacy-first DNS protection",
                        fontSize = 11.sp,
                        color = Color.Gray,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp)
                    )
                }
            }
        }
    }
}

// ==============================
// HEADER
// ==============================

@Composable
private fun Header() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Shield,
            contentDescription = "ASTRA Shield",
            tint = Purple,
            modifier = Modifier.size(36.dp)
        )

        Spacer(modifier = Modifier.width(10.dp))

        Column {
            Text(
                text = "ASTRA",
                fontSize = 25.sp,
                fontWeight = FontWeight.Black,
                color = White
            )

            Text(
                text = "AD SHIELD · DNS FIREWALL",
                fontSize = 10.sp,
                color = Purple,
                letterSpacing = 2.sp
            )
        }
    }
}

// ==============================
// PROTECTION CARD
// ==============================

@Composable
private fun ProtectionCard(
    active: Boolean,
    enable: () -> Unit,
    disable: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = CardBg
        ),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            // Shield icon
            Box(
                modifier = Modifier
                    .size(128.dp)
                    .background(
                        color = if (active) {
                            Color(0x2235D07F)
                        } else {
                            Color(0x229B5CFF)
                        },
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = "Protection",
                    tint = if (active) Mint else Purple,
                    modifier = Modifier.size(82.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Status
            Text(
                text = if (active) {
                    "PROTECTION ACTIVE"
                } else {
                    "PROTECTION OFF"
                },
                color = if (active) Mint else White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = if (active) {
                    "Local DNS filtering enabled"
                } else {
                    "Device-wide DNS filtering"
                },
                color = Gray,
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Toggle button
            Button(
                onClick = {
                    if (active) {
                        disable()
                    } else {
                        enable()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (active) {
                        Color(0xFF45244F)
                    } else {
                        Purple
                    }
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = if (active) {
                        "STOP PROTECTION"
                    } else {
                        "BLOCK ADS EVERYWHERE"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// ==============================
// STATS
// ==============================

@Composable
private fun Stat(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = CardBg
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(15.dp)
        ) {
            Text(
                text = title,
                fontSize = 10.sp,
                color = Color.Gray
            )

            Text(
                text = value,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                color = White
            )
        }
    }
}

// ==============================
// FILTER PROFILE
// ==============================

@Composable
private fun FilterProfile(
    mode: String,
    active: Boolean,
    onModeChange: (String) -> Unit,
    update: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = CardBg
        ),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            Text(
                text = "FILTER PROFILE",
                color = Purple,
                fontWeight = FontWeight.Bold
            )

            // Profile selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("BALANCED", "MAXIMUM").forEach { value ->

                    FilterChip(
                        selected = mode == value,
                        onClick = {
                            onModeChange(value)
                        },
                        label = {
                            Text(value)
                        }
                    )
                }
            }

            Feature(
                label = "Known advertising domains",
                enabled = active
            )

            Feature(
                label = "Trackers and analytics domains",
                enabled = active
            )

            Feature(
                label = "Local VPN, no remote server",
                enabled = active
            )

            Feature(
                label = "Embedded / same-domain ads",
                enabled = false
            )

            // Update list button
            OutlinedButton(
                onClick = update,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Update"
                )

                Spacer(modifier = Modifier.width(6.dp))

                Text("UPDATE FILTER LIST")
            }
        }
    }
}

// ==============================
// COVERAGE
// ==============================

@Composable
private fun CoverageCard() {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = CardBg
        ),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {

            Text(
                text = "PROTECTION COVERAGE",
                color = Purple,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            listOf(
                "Web browsers",
                "Many apps and games",
                "Ad network DNS requests",
                "Known tracker hostnames"
            ).forEach { label ->
                Feature(
                    label = label,
                    enabled = true
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "DNS blocking cannot remove ads embedded " +
                        "in content, served from the same domain, " +
                        "cached, or delivered through encrypted DNS " +
                        "used directly by an app. This prototype " +
                        "currently filters IPv4 DNS only.",
                fontSize = 11.sp,
                color = Gray
            )
        }
    }
}

// ==============================
// FEATURE ROW
// ==============================

@Composable
private fun Feature(
    label: String,
    enabled: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (enabled) {
                Icons.Default.CheckCircle
            } else {
                Icons.Default.Info
            },
            contentDescription = null,
            tint = if (enabled) {
                Mint
            } else {
                Color(0xFFFFB74D)
            },
            modifier = Modifier.size(18.dp)
        )

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = label,
            color = White,
            fontSize = 13.sp
        )
    }
}