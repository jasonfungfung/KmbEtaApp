package hk.kmb.etatracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import hk.kmb.etatracker.data.LoadedRouteData
import hk.kmb.etatracker.data.RouteVariant
import hk.kmb.etatracker.ui.theme.BusYellow
import hk.kmb.etatracker.ui.theme.CtbBlue
import hk.kmb.etatracker.ui.theme.CtbBlueDark
import hk.kmb.etatracker.ui.theme.CtbBlueSoft
import hk.kmb.etatracker.ui.theme.KmbRed
import hk.kmb.etatracker.ui.theme.SpecialOrange
import hk.kmb.etatracker.ui.theme.SpecialOrangeDarkSoft
import hk.kmb.etatracker.ui.theme.SpecialOrangeSoft

@Composable
fun RouteHeaderAndTabs(
    variants: List<RouteVariant>,
    selectedVariantKey: String?,
    routeData: LoadedRouteData?,
    isFavorite: Boolean,
    isRefreshingEta: Boolean,
    isLocating: Boolean,
    secondsToRefresh: Int,
    onSelectVariant: (RouteVariant) -> Unit,
    onToggleFavorite: () -> Unit,
    onRefreshClick: () -> Unit,
    onLocateClick: () -> Unit,
    onScrollToTimetable: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val currentVariant = routeData?.variant ?: variants.firstOrNull { it.key == selectedVariantKey }

    Column(modifier = modifier.fillMaxWidth()) {
        // Direction & service type switcher
        if (variants.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                variants.forEach { variant ->
                    val selected = variant.key == selectedVariantKey
                    VariantCard(
                        variant = variant,
                        isSelected = selected,
                        isDark = isDark,
                        onClick = { onSelectVariant(variant) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Route summary card
        if (currentVariant != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(KmbRed)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = currentVariant.route,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 22.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "往 ${currentVariant.displayDest}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "由 ${currentVariant.origTc}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(onClick = onToggleFavorite) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = if (isFavorite) "取消收藏" else "收藏路線",
                                tint = if (isFavorite) BusYellow else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Info badges row (single-line scrollable)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = currentVariant.serviceLabel,
                            bg = if (currentVariant.isRegular) {
                                MaterialTheme.colorScheme.surfaceVariant
                            } else {
                                if (isDark) SpecialOrangeDarkSoft else SpecialOrangeSoft
                            },
                            fg = if (currentVariant.isRegular) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                SpecialOrange
                            }
                        )

                        if (routeData?.fullFare != null) {
                            StatusPill(
                                text = "全程 $${routeData.fullFare}",
                                bg = MaterialTheme.colorScheme.primaryContainer,
                                fg = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }

                        if (routeData?.isJointRoute == true && routeData.ctbMatchedCount > 0) {
                            StatusPill(
                                text = "九巴／城巴聯營",
                                bg = if (isDark) Color(0xFF10324E) else CtbBlueSoft,
                                fg = if (isDark) CtbBlueDark else CtbBlue
                            )
                        }

                        if (routeData != null && routeData.stops.isNotEmpty()) {
                            StatusPill(
                                text = "共 ${routeData.stops.size} 站",
                                bg = MaterialTheme.colorScheme.surfaceVariant,
                                fg = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Action links row (kept single-line on phones!)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ActionChip(
                            label = if (isLocating) "定位中…" else "📍 最近車站",
                            isBusy = isLocating,
                            bg = MaterialTheme.colorScheme.surfaceVariant,
                            fg = MaterialTheme.colorScheme.onSurface,
                            borderColor = MaterialTheme.colorScheme.outline,
                            onClick = onLocateClick
                        )

                        ActionChip(
                            label = "🕐 班次時間表 ↓",
                            isBusy = false,
                            bg = MaterialTheme.colorScheme.surfaceVariant,
                            fg = MaterialTheme.colorScheme.onSurface,
                            borderColor = MaterialTheme.colorScheme.outline,
                            onClick = onScrollToTimetable
                        )

                        Surface(
                            onClick = onRefreshClick,
                            enabled = !isRefreshingEta,
                            shape = RoundedCornerShape(20.dp),
                            color = KmbRed
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isRefreshingEta) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(13.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isRefreshingEta) "更新中" else "更新 (${secondsToRefresh}s)",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val updatedLabel = if (!routeData?.lastUpdatedText.isNullOrBlank()) {
                        "最後更新：${routeData?.lastUpdatedText} • 每 30 秒自動更新"
                    } else {
                        "正在取得實時到站時間…"
                    }
                    Text(
                        text = updatedLabel,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (!routeData?.ctbWarning.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isDark) SpecialOrangeDarkSoft else SpecialOrangeSoft)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = SpecialOrange,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = routeData?.ctbWarning.orEmpty(),
                                fontSize = 12.sp,
                                color = if (isDark) Color(0xFFFCD34D) else Color(0xFF92400E),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VariantCard(
    variant: RouteVariant,
    isSelected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val bgColor = if (isSelected) KmbRed else MaterialTheme.colorScheme.surface
    val borderColor = if (isSelected) KmbRed else MaterialTheme.colorScheme.outline
    val titleColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
    val subColor = if (isSelected) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant

    val badgeBg = when {
        isSelected && variant.isRegular -> Color.White.copy(alpha = 0.2f)
        isSelected && !variant.isRegular -> BusYellow
        !variant.isRegular -> if (isDark) SpecialOrangeDarkSoft else SpecialOrangeSoft
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeFg = when {
        isSelected && variant.isRegular -> Color.White
        isSelected && !variant.isRegular -> Color(0xFF1C1917)
        !variant.isRegular -> SpecialOrange
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "往 ${variant.displayDest}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeBg)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = variant.serviceLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "由 ${variant.origTc}",
                fontSize = 11.sp,
                color = subColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun StatusPill(
    text: String,
    bg: Color,
    fg: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ActionChip(
    label: String,
    isBusy: Boolean,
    bg: Color,
    fg: Color,
    borderColor: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = bg,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 2.dp,
                    color = fg
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = label,
                color = fg,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
