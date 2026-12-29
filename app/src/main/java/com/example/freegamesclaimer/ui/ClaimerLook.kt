@file:Suppress("ComposableCallWithoutComposePlugin")

package com.example.freegamesclaimer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.example.freegamesclaimer.ui.theme.FreeGamesClaimerTheme
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.freegamesclaimer.data.FreeOffer
import com.example.freegamesclaimer.notification.ClaimNotifier

internal val Ink = Color(0xFF0B0F1A)
internal val CardInk = Color(0xFF141B2D)
internal val Muted = Color(0xFF94A3B8)
private val Violet = Color(0xFF7C3AED)
private val Fuchsia = Color(0xFFD946EF)
internal val Mint = Color(0xFF34D399)

internal fun dollars(raw: String?): Double? {
    val text = moneyText(raw).removePrefix("$").replace(",", "")
    return text.toDoubleOrNull()
}

internal fun moneyText(raw: String?): String {
    val text = raw?.trim().orEmpty()
    if (text.isBlank()) return "Sale"
    val amount = Regex(""""amount"\s*:\s*"([0-9.]+)"""").find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    if (amount != null) return "$" + "%.2f".format(amount)
    if (text.equals("free", true)) return "Free"
    return if (text.startsWith("$") || text.startsWith("-")) text else text
}

@Composable
internal fun ClaimerNav(selected: Int, onSelect: (Int) -> Unit) {
    val labels = listOf("Offers", "Logins", "Activity", "Keys", "Settings")
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF0E1424))
            .padding(top = 8.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        labels.forEachIndexed { index, label ->
            val on = index == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { onSelect(index) }.padding(horizontal = 4.dp)
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (on) Brush.horizontalGradient(listOf(Violet, Fuchsia))
                            else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                        )
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        navGlyph(index),
                        color = if (on) Color.White else Color(0xFF64748B),
                        fontSize = 16.sp
                    )
                }
                Text(
                    label,
                    color = if (on) Color.White else Color(0xFF64748B),
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 11.sp
                )
            }
        }
    }
}

private fun navGlyph(index: Int) = when (index) {
    0 -> "⌂"
    1 -> "▣"
    2 -> "⚡"
    3 -> "⚿"
    else -> "⚙"
}

@Composable
internal fun HeroHeader(status: String, busy: Boolean, onFind: () -> Unit, onClaim: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(listOf(Color(0xFF312E81), Color(0xFF6D28D9), Color(0xFF155E75)))
            )
            .padding(16.dp)
    ) {
        Text(
            "Local Vault  ·  Sessions stay on this phone",
            color = Mint,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0x2634D399))
                .border(1.dp, Color(0x5534D399), RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
        Spacer(Modifier.height(10.dp))
        Text("Free Games Claimer", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
        Text(status, color = Color(0xFFCBD5E1), fontSize = 12.sp)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GradientButton("Find free", listOf(Color(0xFF7C3AED), Color(0xFF4F46E5)), Modifier.weight(1f), !busy, onFind)
            GradientButton("Claim now", listOf(Mint, Color(0xFF22D3EE)), Modifier.weight(1f), !busy, onClaim, Color(0xFF042F2E))
        }
    }
}

@Composable
internal fun GradientButton(
    label: String,
    colors: List<Color>,
    modifier: Modifier,
    enabled: Boolean,
    onClick: () -> Unit,
    textColor: Color = Color.White
) {
    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(colors))
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = textColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
internal fun StoreChip(store: String) {
    val (bg, fg) = when (store) {
        "epic" -> Color(0x407C3AED) to Color(0xFFE9D5FF)
        "steam" -> Color(0x402563EB) to Color(0xFFBAE6FD)
        "gog" -> Color(0x40DB2777) to Color(0xFFFBCFE8)
        else -> Color(0x400D9488) to Color(0xFF99F6E4)
    }
    Text(
        ClaimNotifier.storeLabel(store),
        color = fg,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
internal fun GameArt(url: String?, title: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val imageUrl = url?.trim()?.takeIf {
        it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF1E293B)),
        contentAlignment = Alignment.Center
    ) {
        // Keep a visible fallback underneath the image so broken or missing artwork
        // never leaves an empty tile.
        Text(
            title.trim().firstOrNull()?.uppercase() ?: "?",
            color = Color(0xFFCBD5E1),
            fontWeight = FontWeight.Black,
            fontSize = 22.sp
        )
        if (imageUrl != null) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

@Composable
internal fun SaleRow(offer: FreeOffer, owned: Boolean, ineligible: Boolean, onClick: () -> Unit) {
    val sale = dollars(if (offer.free) "0" else offer.priceLabel)
    val normal = offer.worthUsd
    val showNormal = normal != null && (sale == null || normal > sale + 0.05)
    val discountPct: Int? = offer.discountPercent?.takeIf { it > 0 }
        ?: if (offer.free) 100
        else if (normal != null && sale != null && normal > sale && normal > 0.0) {
            (((normal - sale) / normal) * 100).toInt().coerceIn(1, 99)
        } else null
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(CardInk)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GameArt(offer.imageUrl, offer.title, Modifier.size(56.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(offer.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StoreChip(offer.store)
                if (offer.dlcFor != null) {
                    Text(
                        "DLC",
                        color = Color(0xFFFDE68A),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x40D97706))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (offer.dlcFor != null) {
                Text(
                    if (offer.missingBaseGame) "You don't own ${offer.dlcFor}" else "For ${offer.dlcFor}",
                    color = Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (ineligible || owned) {
            Text(
                if (ineligible) "Not eligible" else "Owned",
                color = if (ineligible) Color(0xFFFCA5A5) else Color(0xFFCBD5E1),
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x22FFFFFF))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (offer.free) Color(0x2234D399) else Color(0x22F59E0B)
                    )
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                if (discountPct != null && discountPct > 0) {
                    Text(
                        "-$discountPct%",
                        color = if (offer.free || discountPct == 100) Color(0xFF042F2E) else Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (offer.free || discountPct == 100) Mint else Color(0xFFE11D48))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (showNormal) {
                        Text(
                            "$" + "%.2f".format(normal),
                            color = Color(0xFF94A3B8),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Normal,
                            textDecoration = TextDecoration.LineThrough
                        )
                    }
                    Text(
                        if (offer.free) "Free" else moneyText(offer.priceLabel),
                        color = if (offer.free) Mint else Color(0xFFFCD34D),
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
internal fun SectionTitle(title: String, badge: String? = null, trailing: String? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        if (badge != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                badge,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF7C3AED))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
        Spacer(Modifier.weight(1f))
        if (trailing != null) Text(trailing, color = Color(0xFF22D3EE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Preview(showBackground = true)
@Composable
private fun ClaimerNavPreview() {
    FreeGamesClaimerTheme {
        ClaimerNav(selected = 0, onSelect = {})
    }
}
