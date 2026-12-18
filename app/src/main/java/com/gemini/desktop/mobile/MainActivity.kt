package com.gemini.desktop.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val Back = Color(0xFF131314)
private val Panel = Color(0xFF1E1F20)
private val TextMain = Color(0xFFE3E3E3)
private val Muted = Color(0xFFAEB0B3)
private val Accent = Color(0xFFA8C7FA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(19,19,20)
        window.navigationBarColor = android.graphics.Color.rgb(19,19,20)
        setContent { GeminiDesktop() }
    }
}

@Composable
private fun GeminiDesktop() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("gemini", 0) }
    var apiKey by remember { mutableStateOf(prefs.getString("api_key", "") ?: "") }
    var prompt by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("gemini-2.5-pro") }
    var showSettings by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val chats = remember { mutableStateListOf<Pair<String,String>>() }
    val scope = rememberCoroutineScope()

    MaterialTheme(colorScheme = darkColorScheme(background=Back, surface=Panel, primary=Accent, onBackground=TextMain, onSurface=TextMain)) {
        Row(Modifier.fillMaxSize().background(Back).padding(10.dp)) {
            Column(Modifier.width(218.dp).fillMaxHeight().background(Panel, RoundedCornerShape(22.dp)).padding(14.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("✦", color=Accent, fontSize=28.sp, fontWeight=FontWeight.Bold)
                    Spacer(Modifier.width(9.dp))
                    Text("Gemini", color=TextMain, fontSize=20.sp, fontWeight=FontWeight.SemiBold)
                }
                Spacer(Modifier.height(22.dp))
                SideButton("＋  Nova conversa") { chats.clear(); error="" }
                SideButton("⌕  Explorar") { }
                SideButton("▧  Gems") { }
                Spacer(Modifier.weight(1f))
                SideButton("⚙  Configurações") { showSettings=true }
                Text("Gemini Desktop Mobile", color=Muted, fontSize=10.sp, modifier=Modifier.padding(8.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).fillMaxHeight().background(Back).padding(horizontal=20.dp)) {
                Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment=Alignment.CenterVertically) {
                    Text("Gemini", color=TextMain, fontSize=16.sp, fontWeight=FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick={showSettings=true}) { Text("Configurações") }
                    TextButton(onClick={ model = if(model=="gemini-2.5-pro") "gemini-2.5-flash" else "gemini-2.5-pro" }) { Text(model.removePrefix("gemini-")) }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment=if(chats.isEmpty()) Alignment.Center else Alignment.TopCenter) {
                    if (chats.isEmpty()) {
                        Column(horizontalAlignment=Alignment.CenterHorizontally) {
                            Text("Olá, como posso ajudar?", color=TextMain, fontSize=30.sp, fontWeight=FontWeight.Medium)
                            Spacer(Modifier.height(10.dp))
                            Text("Seu espaço de trabalho com o Gemini", color=Muted, fontSize=15.sp)
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxWidth().padding(vertical=12.dp), verticalArrangement=Arrangement.spacedBy(18.dp)) {
                            items(chats) { item ->
                                Column(Modifier.fillMaxWidth()) {
                                    Text("Você", color=Accent, fontSize=12.sp, fontWeight=FontWeight.Bold)
                                    Text(item.first, color=TextMain, fontSize=15.sp)
                                    Spacer(Modifier.height(8.dp))
                                    Text("Gemini", color=Accent, fontSize=12.sp, fontWeight=FontWeight.Bold)
                                    Text(item.second, color=TextMain, fontSize=15.sp, lineHeight=23.sp)
                                }
                            }
                            if (busy) item { CircularProgressIndicator(color=Accent, modifier=Modifier.size(24.dp)) }
                        }
                    }
                }
                if (error.isNotBlank()) Text(error, color=Color(0xFFFF8A80), fontSize=12.sp, modifier=Modifier.padding(8.dp))
                Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(28.dp)).padding(horizontal=18.dp, vertical=10.dp), verticalAlignment=Alignment.CenterVertically) {
                    OutlinedTextField(value=prompt, onValueChange={prompt=it}, modifier=Modifier.weight(1f), placeholder={Text("Pergunte ao Gemini", color=Muted)}, maxLines=4, colors=OutlinedTextFieldDefaults.colors(focusedBorderColor=Color.Transparent, unfocusedBorderColor=Color.Transparent, focusedTextColor=TextMain, unfocusedTextColor=TextMain))
                    Spacer(Modifier.width(8.dp))
                    Button(enabled=prompt.isNotBlank() && !busy, onClick={
                        val q=prompt.trim(); prompt=""; error=""; busy=true
                        scope.launch {
                            try {
                                val answer = withContext(Dispatchers.IO) { askGemini(apiKey, model, q) }
                                chats.add(q to answer)
                            } catch (e: Exception) { error=e.message ?: "Falha ao consultar o Gemini" }
                            busy=false
                        }
                    }, shape=RoundedCornerShape(50)) { Text("↑") }
                }
                Text("O Gemini pode cometer erros. Verifique as respostas importantes.", color=Muted, fontSize=10.sp, modifier=Modifier.align(Alignment.CenterHorizontally).padding(7.dp))
            }
        }
        if (showSettings) AlertDialog(
            onDismissRequest={showSettings=false},
            title={Text("Configurações do Gemini")},
            text={ Column {
                Text("Chave da Gemini Developer API", color=Muted, fontSize=12.sp)
                OutlinedTextField(value=apiKey, onValueChange={apiKey=it}, placeholder={Text("Cole sua chave API")}, singleLine=true)
                Spacer(Modifier.height(8.dp))
                Text("A chave fica armazenada localmente neste dispositivo.", color=Muted, fontSize=11.sp)
            }},
            confirmButton={ TextButton(onClick={prefs.edit().putString("api_key",apiKey).apply(); showSettings=false}) { Text("Salvar") } },
            dismissButton={ TextButton(onClick={showSettings=false}) { Text("Cancelar") } },
            containerColor=Panel, titleContentColor=TextMain, textContentColor=TextMain
        )
    }
}

@Composable
private fun SideButton(label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical=3.dp).background(Color.Transparent, RoundedCornerShape(24.dp)).clickable(onClick=onClick).padding(horizontal=12.dp, vertical=12.dp), verticalAlignment=Alignment.CenterVertically) {
        Text(label, color=TextMain, fontSize=13.sp)
    }
}

private fun askGemini(key: String, model: String, prompt: String): String {
    require(key.isNotBlank()) { "Adicione sua chave da Gemini Developer API em Configurações." }
    val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key")
    val connection = (url.openConnection() as HttpURLConnection).apply {
        requestMethod="POST"; connectTimeout=20000; readTimeout=60000; doOutput=true
        setRequestProperty("Content-Type","application/json")
    }
    val body = JSONObject().put("contents", org.json.JSONArray().put(JSONObject().put("parts", org.json.JSONArray().put(JSONObject().put("text",prompt))))).toString()
    connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
    val stream = if(connection.responseCode in 200..299) connection.inputStream else connection.errorStream
    val response = stream.bufferedReader().use { it.readText() }
    if(connection.responseCode !in 200..299) error("Gemini API: $response")
    val root=JSONObject(response)
    root.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
}
