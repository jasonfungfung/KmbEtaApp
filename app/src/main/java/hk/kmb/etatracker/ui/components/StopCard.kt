package hk.kmb.etatracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hk.kmb.etatracker.data.BusOperator
import hk.kmb.etatracker.data.EtaEntry
import hk.kmb.etatracker.data.RouteStopUi
import hk.kmb.etatracker.ui.theme.BusYellowDarkSoft
import hk.kmb.etatracker.ui.theme.BusYellowSoft
import hk.kmb.etatracker.ui.theme.CtbBlue
import hk.kmb.etatracker.ui.theme.CtbBlueDark
import hk.kmb.etatracker.ui.theme.KmbRed
import hk.kmb.etatracker.ui.theme.NearestGreen
import hk.kmb.etatracker.ui.theme.NearestGreenDarkSoft
import hk.kmb.etatracker.ui.theme.NearestGreenSoft
import hk.kmb.etatracker.util.GeoUtils

@Composable
fun StopCard(
    stop: RouteStopUi,
    isFirst: Boolean,
    isLast: Boolean,
    isNearest: Boolean,
    fullFare: String?,
    onStopClick: (RouteStopUi) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val cardBg = when {
        isNearest -> if (isDark) NearestGreenDarkSoft else NearestGreenSoft
        else -> MaterialTheme.colorScheme.surface
    }
    val borderStroke = when {
        isNearest -> BorderStroke(2.dp, NearestGreen)
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    }

    val isSectionFare = stop.fare != null &&
        fullFare != null &&
        stop.fare != fullFare &&
        (stop.fare.toDoubleOrNull() ?: 999.0) < (fullFare.toDoubleOrNull() ?: 0.0)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left route spine & sequence node
        Box(
            modifier = Modifier
                .width(34.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .weight(1f)
                        .background(
                            if (isFirst) Color.Transparent else KmbRed.copy(alpha = 0.45f)
                        )
                )
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (isNearest) NearestGreen else KmbRed),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stop.seq.toString(),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .weight(1f)
                        .background(
                            if (isLast) Color.Transparent else KmbRed.copy(alpha = 0.45f)
                        )
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        // Stop card
        Surface(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 4.dp),
            shape = RoundedCornerShape(12.dp),
            color = cardBg,
            border = borderStroke
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                // Header: clickable stop name (opens Google Maps walking) + fare badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onStopClick(stop) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stop.nameTc,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.DirectionsWalk,
                            contentDescription = "用 Google Maps 步行導航",
                            tint = KmbRed,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    when {
                        stop.isLastStop -> {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "終點站",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        stop.fare != null -> {
                            val fareBg = when {
                                isSectionFare -> if (isDark) BusYellowDarkSoft else BusYellowSoft
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                            val fareFg = when {
                                isSectionFare -> if (isDark) Color(0xFFFDE68A) else Color(0xFF92400E)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(fareBg)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (isSectionFare) "分段 $${stop.fare}" else "$${stop.fare}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = fareFg,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Distance / nearest indicator
                if (isNearest || stop.distanceMeters != null) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isNearest) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(NearestGreen)
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = "最近車站",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        if (stop.distanceMeters != null) {
                            Text(
                                text = "距離 ${GeoUtils.formatDistance(stop.distanceMeters)}",
                                fontSize = 11.sp,
                                fontWeight = if (isNearest) FontWeight.Bold else FontWeight.Normal,
                                color = if (isNearest) {
                                    if (isDark) Color(0xFF86EFAC) else NearestGreen
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(7.dp))

                // Real-time ETAs (up to 3 buses)
                if (stop.etas.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        stop.etas.forEach { eta ->
                            EtaPill(eta = eta, isDark = isDark)
                        }
                    }
                } else {
                    Text(
                        text = stop.statusNote ?: if (stop.isLastStop) "落車站" else "暫無班次資料",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun EtaPill(
    eta: EtaEntry,
    isDark: Boolean
) {
    val opColor = when (eta.operator) {
        BusOperator.KMB -> KmbRed
        BusOperator.CTB -> if (isDark) CtbBlueDark else CtbBlue
    }
    val opTextColor = when {
        eta.operator == BusOperator.CTB && isDark -> Color(0xFF00213D)
        else -> Color.White
    }
    val pillBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.9f else 0.7f)
    val isScheduled = eta.remark.contains("原定")

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(pillBg)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(opColor)
                .padding(horizontal = 5.dp, vertical = 1.dp)
        ) {
            Text(
                text = eta.operator.label,
                color = opTextColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = if (eta.minutes <= 0L) "即將" else "${eta.minutes} 分",
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (eta.minutes <= 1L) KmbRed else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = eta.clockTime,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
        if (isScheduled) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "原定",
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
