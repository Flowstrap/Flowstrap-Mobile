package com.flowstrap.mobile.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowstrap.mobile.R
import com.flowstrap.mobile.domain.model.MainDestination
import com.flowstrap.mobile.ui.FlowstrapUiState
import com.flowstrap.mobile.ui.FlowstrapViewModel
import com.flowstrap.mobile.ui.components.FlowstrapMark
import com.flowstrap.mobile.ui.components.LocalAdaptiveLayoutTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import com.flowstrap.mobile.i18n.AppStrings

private const val MOBILE_WEBSITE_URL = "https://flowstrap.app/mobile/"
private const val MOBILE_GITHUB_URL = "https://github.com/Flowstrap/Flowstrap-Mobile"
private const val MOBILE_LICENSE_URL = "https://github.com/Flowstrap/Flowstrap-Mobile/blob/main/LICENSE"
private const val AFDIAN_URL = "https://afdian.com/a/Yatmt"
private const val QQ_GROUP_URL = "https://qm.qq.com/q/bBTqDm2XL2"

@Composable
fun AboutScreen(state: FlowstrapUiState, viewModel: FlowstrapViewModel, contentPadding: PaddingValues) {
    val wide = LocalAdaptiveLayoutTier.current.preferTwoColumns
    val uriHandler = LocalUriHandler.current
    val openUrl: (String) -> Unit = { url -> runCatching { uriHandler.openUri(url) } }
    var credits by rememberSaveable { mutableStateOf(false) }
    BackHandler {
        if (credits) credits = false else viewModel.navigateTo(MainDestination.HOME)
    }
    val padding = PaddingValues(
        start = if (wide) 24.dp else 16.dp, end = if (wide) 24.dp else 16.dp,
        top = contentPadding.calculateTopPadding() + 12.dp,
        bottom = contentPadding.calculateBottomPadding() + 24.dp
    )
    if (credits) {
        CreditsScreen(padding, onOpenAfdian = { openUrl(AFDIAN_URL) }) { credits = false }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (wide) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        AboutHeroCard(onOpenUrl = openUrl)
                        SupportCard(onCredits = { credits = true }, onOpenUrl = openUrl)
                        LicenseCard(onOpenUrl = openUrl)
                    }
                    Column(
                        modifier = Modifier.weight(1.2f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        OfficialLinksSection(onOpenUrl = openUrl)
                        UpdatesSection(state, viewModel)
                    }
                }
            }
        } else {
            item { AboutHeroCard(onOpenUrl = openUrl) }
            item { SupportCard(onCredits = { credits = true }, onOpenUrl = openUrl) }
            item { OfficialLinksSection(onOpenUrl = openUrl) }
            item { UpdatesSection(state, viewModel) }
            item { LicenseCard(onOpenUrl = openUrl) }
        }
    }
}

@Composable
private fun AboutHeroCard(onOpenUrl: (String) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomEnd = 28.dp, bottomStart = 12.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    ) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.10f)
                ) {
                    Box(Modifier.padding(8.dp)) { FlowstrapMark(size = 44.dp) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Flowstrap Mobile",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        AppStrings.get(R.string.scr_about_1a8940, "开源 Android Roblox 启动器"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onOpenUrl(MOBILE_WEBSITE_URL) }) {
                    Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(AppStrings.get(R.string.scr_about_3b042c, "访问官网"))
                }
                FilledTonalButton(onClick = { onOpenUrl(QQ_GROUP_URL) }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_brand_qq),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(AppStrings.get(R.string.scr_about_902b84, "加入 QQ 群"))
                }
            }
        }
    }
}

@Composable
private fun SupportCard(onCredits: () -> Unit, onOpenUrl: (String) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 42.dp, bottomEnd = 28.dp, bottomStart = 14.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
    ) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                AppStrings.get(R.string.scr_about_d7cc5b, "支持与鸣谢"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                AppStrings.get(R.string.scr_about_16d809, "开源项目，随缘更新。"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.88f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onCredits) {
                    Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(AppStrings.get(R.string.scr_about_22b34d, "查看鸣谢名单"))
                }
                FilledTonalButton(onClick = { onOpenUrl(AFDIAN_URL) }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_brand_afdian),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(AppStrings.get(R.string.scr_about_c984ec, "去爱发电"))
                }
            }
        }
    }
}

private data class OfficialLinkItem(
    val title: String,
    val subtitle: String,
    val url: String,
    val vectorIcon: ImageVector? = null,
    @DrawableRes val brandDrawable: Int? = null,
    val tone: Int
)

@Composable
private fun OfficialLinksSection(onOpenUrl: (String) -> Unit) {
    val links = remember {
        listOf(
            OfficialLinkItem(AppStrings.get(R.string.scr_about_1dd7f0, "官方网站"), "flowstrap.app/mobile", MOBILE_WEBSITE_URL, vectorIcon = Icons.Rounded.Language, tone = 0),
            OfficialLinkItem(AppStrings.get(R.string.scr_about_591a84, "GitHub 仓库"), "Flowstrap-Mobile", MOBILE_GITHUB_URL, brandDrawable = R.drawable.ic_brand_github, tone = 1),
            OfficialLinkItem(AppStrings.get(R.string.scr_about_b5b067, "爱发电主页"), "afdian.com/a/Yatmt", AFDIAN_URL, brandDrawable = R.drawable.ic_brand_afdian, tone = 2),
            OfficialLinkItem(AppStrings.get(R.string.scr_about_46aaa6, "官方 QQ 群"), AppStrings.get(R.string.scr_about_70bc70, "Flowstrap启动器交流群"), QQ_GROUP_URL, brandDrawable = R.drawable.ic_brand_qq, tone = 0)
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            AppStrings.get(R.string.scr_about_c691dc, "官方与社区链接"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        links.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { item ->
                    val badgeBg: Color
                    val badgeFg: Color
                    when (item.tone) {
                        1 -> {
                            badgeBg = MaterialTheme.colorScheme.secondaryContainer
                            badgeFg = MaterialTheme.colorScheme.onSecondaryContainer
                        }
                        2 -> {
                            badgeBg = MaterialTheme.colorScheme.tertiaryContainer
                            badgeFg = MaterialTheme.colorScheme.onTertiaryContainer
                        }
                        else -> {
                            badgeBg = MaterialTheme.colorScheme.primaryContainer
                            badgeFg = MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    }
                    Surface(
                        onClick = { onOpenUrl(item.url) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = badgeBg,
                                    contentColor = badgeFg
                                ) {
                                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                        if (item.brandDrawable != null) {
                                            Icon(
                                                painter = painterResource(item.brandDrawable),
                                                contentDescription = null,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        } else if (item.vectorIcon != null) {
                                            Icon(
                                                imageVector = item.vectorIcon,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                                Icon(
                                    Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    item.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LicenseCard(onOpenUrl: (String) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "GNU General Public License v3.0（GPL-3.0）",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                AppStrings.get(R.string.scr_about_d4e61b, "独立第三方启动器，与 Roblox 无关。"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilledTonalButton(onClick = { onOpenUrl(MOBILE_LICENSE_URL) }) {
                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(AppStrings.get(R.string.scr_about_619f3f, "查看许可"))
            }
        }
    }
}

private data class SupporterCredit(
    val name: String,
    val robloxUsername: String? = null,
    val avatarBitmap: ImageBitmap? = null
)

private val ALLOWED_SUPPORTER_AVATAR = Regex("^https://flowstrap\\.app/supporters/\\d+\\.(?:png|webp)$")

private fun downloadSupporterAvatar(url: String): ImageBitmap? {
    if (!ALLOWED_SUPPORTER_AVATAR.matches(url)) return null
    val conn = (URL(url).openConnection() as? HttpsURLConnection) ?: return null
    return try {
        conn.connectTimeout = 5000
        conn.readTimeout = 8000
        conn.instanceFollowRedirects = false
        if (conn.responseCode != 200) return null
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        conn.inputStream.use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                if (out.size() + read > 512 * 1024) return null
                out.write(buf, 0, read)
            }
        }
        val bytes = out.toByteArray()
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (_: IOException) {
        null
    } finally {
        conn.disconnect()
    }
}

private suspend fun fetchCredits(): List<SupporterCredit>? = withContext(Dispatchers.IO) {
    val connection = URL("https://flowstrap.app/api/supporters").openConnection() as HttpsURLConnection
    try {
        connection.connectTimeout = 5000
        connection.readTimeout = 12000
        connection.instanceFollowRedirects = false
        if (connection.responseCode != 200) throw IOException()
        val data = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        when (data.getString("status")) {
            "ready" -> {
                val rich = data.optJSONArray("supporters")
                if (rich != null) {
                    List(rich.length()) { index ->
                        val item = rich.getJSONObject(index)
                        val name = item.optString("name", "").trim()
                        val robloxUsername = item.optString("robloxUsername", "").trim().ifEmpty { null }
                        val avatarUrl = item.optString("avatarUrl", "").trim()
                        val avatarBitmap = if (avatarUrl.isNotEmpty()) downloadSupporterAvatar(avatarUrl) else null
                        SupporterCredit(name = name, robloxUsername = robloxUsername, avatarBitmap = avatarBitmap)
                    }.filter { it.name.isNotEmpty() }
                } else {
                    val names = data.getJSONArray("names")
                    List(names.length()) { SupporterCredit(name = names.getString(it)) }
                }
            }
            "unconfigured" -> null
            else -> throw IOException()
        }
    } finally {
        connection.disconnect()
    }
}

@Composable
private fun CreditsScreen(padding: PaddingValues, onOpenAfdian: () -> Unit, onBack: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var supporters by remember { mutableStateOf(emptyList<SupporterCredit>()) }
    var message by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(attempt) {
        loading = true
        try {
            val result = fetchCredits()
            supporters = result.orEmpty()
            message = when {
                result == null -> AppStrings.get(R.string.scr_about_de8308, "暂未开放")
                result.isEmpty() -> AppStrings.get(R.string.scr_about_06ac58, "暂无署名")
                else -> AppStrings.get(R.string.scr_about_1e934d, "共 ${result.size} 位支持者", result.size)
            }
        } catch (e: IOException) {
            message = AppStrings.get(R.string.scr_about_611b75, "加载失败，请重试")
        } catch (e: org.json.JSONException) {
            message = AppStrings.get(R.string.scr_about_611b75, "加载失败，请重试")
        } finally {
            loading = false
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(AppStrings.get(R.string.scr_about_f54598, "返回关于"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { attempt++ }, enabled = !loading) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(AppStrings.get(R.string.scr_about_3586fa, "刷新名单"))
                    }
                    Button(onClick = onOpenAfdian) { Text(AppStrings.get(R.string.scr_about_e409b1, "爱发电")) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 42.dp, bottomEnd = 28.dp, bottomStart = 14.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        AppStrings.get(R.string.scr_about_7d22ec, "感谢每一位在爱发电支持的朋友"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (loading) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else if (message.isNotEmpty()) {
                        Text(
                            message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.88f)
                        )
                    }
                }
            }
        }
        itemsIndexed(supporters) { index, supporter ->
            val cardBg: Color
            val cardFg: Color
            val badgeBg: Color
            val badgeFg: Color
            when (index % 3) {
                1 -> {
                    cardBg = MaterialTheme.colorScheme.tertiaryContainer
                    cardFg = MaterialTheme.colorScheme.onTertiaryContainer
                    badgeBg = MaterialTheme.colorScheme.tertiary
                    badgeFg = MaterialTheme.colorScheme.onTertiary
                }
                2 -> {
                    cardBg = MaterialTheme.colorScheme.primaryContainer
                    cardFg = MaterialTheme.colorScheme.onPrimaryContainer
                    badgeBg = MaterialTheme.colorScheme.primary
                    badgeFg = MaterialTheme.colorScheme.onPrimary
                }
                else -> {
                    cardBg = MaterialTheme.colorScheme.secondaryContainer
                    cardFg = MaterialTheme.colorScheme.onSecondaryContainer
                    badgeBg = MaterialTheme.colorScheme.secondary
                    badgeFg = MaterialTheme.colorScheme.onSecondary
                }
            }
            Surface(
                shape = RoundedCornerShape(topStart = 30.dp, bottomStart = 30.dp, topEnd = 18.dp, bottomEnd = 18.dp),
                color = cardBg,
                contentColor = cardFg
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (supporter.avatarBitmap != null) {
                        Surface(
                            modifier = Modifier.size(46.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Image(
                                bitmap = supporter.avatarBitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))
                            )
                        }
                    } else {
                        Surface(
                            modifier = Modifier.size(42.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = badgeBg,
                            contentColor = badgeFg
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    supporter.name.firstOrNull()?.toString() ?: "F",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            supporter.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (supporter.robloxUsername != null) {
                            Text(
                                "@${supporter.robloxUsername}",
                                style = MaterialTheme.typography.bodySmall,
                                color = cardFg.copy(alpha = 0.78f)
                            )
                        }
                    }
                }
            }
        }
    }
}
