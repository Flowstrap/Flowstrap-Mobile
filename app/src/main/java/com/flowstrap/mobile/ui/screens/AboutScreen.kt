package com.flowstrap.mobile.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.flowstrap.mobile.domain.model.MainDestination
import com.flowstrap.mobile.ui.FlowstrapUiState
import com.flowstrap.mobile.ui.FlowstrapViewModel
import com.flowstrap.mobile.ui.components.FlowstrapMark
import com.flowstrap.mobile.ui.components.LocalAdaptiveLayoutTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

@Composable
fun AboutScreen(state: FlowstrapUiState, viewModel: FlowstrapViewModel, contentPadding: PaddingValues) {
    val wide = LocalAdaptiveLayoutTier.current.preferTwoColumns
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
        CreditsScreen(padding) { credits = false }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        if (wide) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Box(Modifier.weight(1f)) { AboutCard { credits = true } }
                    Box(Modifier.weight(1.4f)) { UpdatesSection(state, viewModel) }
                }
            }
        } else {
            item { AboutCard { credits = true } }
            item { UpdatesSection(state, viewModel) }
        }
    }
}

@Composable
private fun AboutCard(onCredits: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowstrapMark(size = 48.dp)
                Column {
                    Text("Flowstrap Mobile", style = MaterialTheme.typography.titleLarge)
                    Text("由 Yatmt 开发", style = MaterialTheme.typography.bodyMedium)
                }
            }
            FilledTonalButton(onClick = onCredits) { Text("鸣谢") }
        }
    }
}

private suspend fun fetchCredits(): List<String>? = withContext(Dispatchers.IO) {
    val connection = URL("https://flowstrap.app/api/supporters").openConnection() as HttpsURLConnection
    try {
        connection.connectTimeout = 5000
        connection.readTimeout = 12000
        connection.instanceFollowRedirects = false
        if (connection.responseCode != 200) throw IOException()
        val data = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        when (data.getString("status")) {
            "ready" -> data.getJSONArray("names").let { names -> List(names.length()) { names.getString(it) } }
            "unconfigured" -> null
            else -> throw IOException()
        }
    } finally {
        connection.disconnect()
    }
}

@Composable
private fun CreditsScreen(padding: PaddingValues, onBack: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var names by remember { mutableStateOf(emptyList<String>()) }
    var message by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(attempt) {
        loading = true
        try {
            val result = fetchCredits()
            names = result.orEmpty()
            message = when {
                result == null -> "鸣谢名单尚未开放。"
                result.isEmpty() -> "目前还没有公开署名。"
                else -> ""
            }
        } catch (e: IOException) {
            message = "暂时无法获取名单，请稍后重试。"
        } catch (e: org.json.JSONException) {
            message = "暂时无法获取名单，请稍后重试。"
        } finally {
            loading = false
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            TextButton(onClick = onBack) { Text("返回关于") }
            Text("鸣谢", style = MaterialTheme.typography.headlineLarge)
            Text("感谢在爱发电支持 Flowstrap 的朋友。", modifier = Modifier.padding(vertical = 12.dp))
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            else {
                if (message.isNotEmpty()) Text(message)
                FilledTonalButton(onClick = { attempt++ }) { Text("刷新名单") }
            }
        }
        items(names) { name ->
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(name, Modifier.fillMaxWidth().padding(16.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
