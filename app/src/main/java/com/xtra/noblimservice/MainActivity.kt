package com.xtra.noblimservice

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import com.xtra.noblimservice.engine.*
import com.xtra.noblimservice.security.ApiKeyVault
import org.json.JSONObject

private val Black = Color(0xFF000000)
private val Panel = Color(0xFF111111)
private val Muted = Color(0xFF9A9A9A)
private val Accent = Color(0xFF58D6B0)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent { NoblimTheme { NoblimApp() } }
    }
}

@Composable
private fun NoblimTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent, secondary = Accent, background = Black, surface = Panel,
            onBackground = Color.White, onSurface = Color.White
        ),
        content = content
    )
}

private data class ChatLine(val role: String, val text: String)

@Composable
private fun NoblimApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }
    var firebaseUser by remember { mutableStateOf(auth.currentUser) }
    var authBusy by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf("") }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseUser = it.currentUser }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    if (firebaseUser == null) {
        AuthScreen(
            busy = authBusy,
            error = authError,
            onEmailAuth = { email, password, displayName, register ->
                scope.launch {
                    authBusy = true
                    authError = ""
                    try {
                        val result = if (register) auth.createUserWithEmailAndPassword(email.trim(), password).await()
                            else auth.signInWithEmailAndPassword(email.trim(), password).await()
                        val user = result.user ?: error("O Firebase não retornou o usuário.")
                        if (register && displayName.isNotBlank()) {
                            user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(displayName.trim()).build()).await()
                        }
                        saveUserProfile(firestore, user, "password")
                    } catch (e: Exception) {
                        authError = e.localizedMessage ?: "Não foi possível autenticar."
                    } finally {
                        authBusy = false
                    }
                }
            },
            onGoogleToken = { idToken ->
                scope.launch {
                    authBusy = true
                    authError = ""
                    try {
                        val credential = GoogleAuthProvider.getCredential(idToken, null)
                        val user = auth.signInWithCredential(credential).await().user
                            ?: error("O Google não retornou um usuário.")
                        saveUserProfile(firestore, user, "google")
                    } catch (e: Exception) {
                        authError = e.localizedMessage ?: "Falha no login com Google."
                    } finally {
                        authBusy = false
                    }
                }
            }
        )
        return
    }

    val prefs = remember { context.getSharedPreferences("noblim_settings", 0) }
    val vault = remember { ApiKeyVault(context) }
    var screen by rememberSaveable { mutableStateOf("home") }
    var drawer by rememberSaveable { mutableStateOf(false) }
    var prompt by rememberSaveable { mutableStateOf("") }
    var userName by rememberSaveable { mutableStateOf(prefs.getString("user_name", "") ?: "") }
    var providerName by rememberSaveable { mutableStateOf(prefs.getString("provider_name", "Groq") ?: "Groq") }
    var providerId by rememberSaveable { mutableStateOf(prefs.getString("provider_id", "groq") ?: "groq") }
    var baseUrl by rememberSaveable { mutableStateOf(prefs.getString("base_url", "https://api.groq.com/openai/v1") ?: "") }
    var model by rememberSaveable { mutableStateOf(prefs.getString("model", "llama-3.3-70b-versatile") ?: "") }
    var apiKey by rememberSaveable { mutableStateOf("") }
    var savedKey by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Configure um provedor para começar.") }
    val messages = remember { mutableStateListOf<ChatLine>() }

    Box(Modifier.fillMaxSize().background(Black)) {
        Column(
            Modifier.fillMaxSize().padding(
                start = 20.dp, end = 20.dp,
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 10.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 12.dp
            )
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { drawer = !drawer }) {
                    Icon(Icons.Outlined.Menu, "Abrir menu", tint = Color.White)
                }
                Spacer(Modifier.width(8.dp))
                NoblimMark()
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("NOBLIM", fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text("by xTra Soluções", color = Muted, fontSize = 11.sp)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { messages.clear(); screen = "home" }) {
                    Icon(Icons.Outlined.Add, "Nova conversa", tint = Color.White)
                }
            }

            if (drawer) {
                Card(Modifier.fillMaxWidth().padding(top = 12.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                    Column(Modifier.padding(12.dp)) {
                        DrawerItem("Início") { screen = "home"; drawer = false }
                        DrawerItem("Conversas") { screen = "chat"; drawer = false }
                        DrawerItem("Perfil e usuário") { screen = "profile"; drawer = false }
                        DrawerItem("Provedores e modelos") { screen = "providers"; drawer = false }
                        DrawerItem("Configurações") { screen = "settings"; drawer = false }
                        DrawerItem("Sair da conta") { auth.signOut(); drawer = false }
                    }
                }
            } else when (screen) {
                "providers" -> ProviderScreen(
                    providerName, { providerName = it }, providerId, { providerId = it },
                    baseUrl, { baseUrl = it }, model, { model = it }, apiKey, { apiKey = it },
                    savedKey, status,
                    onSave = {
                        try {
                            require(providerId.matches(Regex("[a-z0-9][a-z0-9._-]{1,63}"))) { "ID inválido: use letras minúsculas, números, ponto ou hífen." }
                            require(baseUrl.startsWith("https://")) { "O endereço precisa começar com https://" }
                            require(model.isNotBlank()) { "Informe o identificador do modelo." }
                            if (apiKey.isNotBlank()) vault.put(providerId, apiKey)
                            savedKey = vault.get(providerId) != null
                            prefs.edit().putString("provider_name", providerName).putString("provider_id", providerId)
                                .putString("base_url", baseUrl).putString("model", model).apply()
                            apiKey = ""
                            status = if (savedKey) "Provedor salvo com chave protegida neste dispositivo." else "Dados salvos. Informe uma chave para enviar mensagens."
                        } catch (e: Exception) { status = e.message ?: "Não foi possível salvar." }
                    },
                    onBack = { screen = "home" }
                )
                "profile" -> ProfileScreen(userName, { userName = it }, onSave = {
                    prefs.edit().putString("user_name", userName.trim()).apply()
                    status = "Perfil salvo neste dispositivo."
                }, onBack = { screen = "home" })
                "settings" -> Column(Modifier.fillMaxWidth().padding(top = 24.dp)) {
                    Text("Configurações", fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    Text("O Noblim está em desenvolvimento. Integrações de terminal, skills, plugins e dispositivos ainda não estão implementadas.", color = Muted)
                    TextButton(onClick = { screen = "home" }) { Text("Voltar") }
                }
                else -> {
                    if (messages.isEmpty()) {
                        Spacer(Modifier.height(32.dp))
                        Text("Seu espaço.", fontSize = 32.sp, lineHeight = 39.sp, fontWeight = FontWeight.SemiBold)
                        Text("Suas ferramentas.", fontSize = 32.sp, lineHeight = 39.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(12.dp))
                        Text("Um ambiente de trabalho inteligente, extensível e sob seu controle.", color = Muted, fontSize = 15.sp, lineHeight = 22.sp)
                        Spacer(Modifier.height(26.dp))
                        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                            Column(Modifier.padding(18.dp)) {
                                Text("NÚCLEO NOBLIM", color = Accent, fontSize = 11.sp, letterSpacing = 1.5.sp)
                                Spacer(Modifier.height(10.dp))
                                Text(if (savedKey) "Provedor configurado" else "Configure seu provedor", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(6.dp))
                                Text(status, color = Muted, fontSize = 14.sp)
                                TextButton(onClick = { screen = "providers" }) { Text("Configurar provedor") }
                            }
                        }
                        Spacer(Modifier.height(25.dp))
                        Text("FERRAMENTAS", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                        Spacer(Modifier.height(12.dp))
                        Text("Terminal     Skills     Plugins", color = Muted)
                        Spacer(Modifier.height(12.dp))
                        Text("Memória     Dispositivos", color = Muted)
                    } else {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(messages) { line ->
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (line.role == "Você") Alignment.End else Alignment.Start) {
                                    Text(line.role, color = Accent, fontSize = 11.sp)
                                    Surface(color = Panel, shape = RoundedCornerShape(14.dp)) {
                                        Text(line.text, Modifier.padding(13.dp), color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f, fill = false))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = prompt, onValueChange = { prompt = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("O que vamos construir?", color = Muted) },
                            shape = RoundedCornerShape(18.dp), maxLines = 5,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Accent, unfocusedBorderColor = Color.DarkGray,
                                focusedTextColor = Color.White, unfocusedTextColor = Color.White
                            )
                        )
                        IconButton(enabled = !busy && prompt.isNotBlank(), onClick = {
                            val question = prompt.trim()
                            prompt = ""
                            messages.add(ChatLine("Você", question))
                            screen = "chat"
                            val key = runCatching { vault.get(providerId) }.getOrNull()
                            if (key.isNullOrBlank()) {
                                messages.add(ChatLine("Noblim", "Nenhuma chave válida está salva. Abra Provedores e modelos no menu para configurar sua API key."))
                            } else {
                                busy = true
                                scope.launch {
                                    val provider = OpenAiCompatibleProvider(OpenAiProviderConfig(providerId, providerName, baseUrl, model, key))
                                    val registry = ProviderRegistry().apply { register(provider) }
                                    val history = messages.dropLast(1).mapNotNull {
                                        when (it.role) {
                                            "Você" -> ChatMessage(ChatMessage.Role.USER, it.text)
                                            "Noblim" -> ChatMessage(ChatMessage.Role.ASSISTANT, it.text)
                                            else -> null
                                        }
                                    }
                                    val result = AgentEngine(registry, ToolRegistry()).respond(
                                        AgentRequest(ConversationId("main"), question), providerId, history
                                    )
                                    messages.add(ChatLine("Noblim", result.text))
                                    busy = false
                                }
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Outlined.Send, "Enviar", tint = if (prompt.isNotBlank()) Accent else Muted)
                        }
                    }
                    if (busy) { Spacer(Modifier.height(8.dp)); LinearProgressIndicator(Modifier.fillMaxWidth(), color = Accent) }
                }
            }
        }

        if (drawer) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clickable { drawer = false }.padding(16.dp)) {
                Text("Fechar menu", color = Muted)
            }
        }
    }
}

@Composable
private fun DrawerItem(label: String, action: () -> Unit) {
    Text(label, Modifier.fillMaxWidth().clickable { action() }.padding(vertical = 14.dp, horizontal = 8.dp), color = Color.White)
}

@Composable
private fun ProviderScreen(
    name: String, setName: (String) -> Unit, id: String, setId: (String) -> Unit,
    url: String, setUrl: (String) -> Unit, model: String, setModel: (String) -> Unit,
    key: String, setKey: (String) -> Unit, saved: Boolean, status: String,
    onSave: () -> Unit, onBack: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, null); Text(" Voltar") }
        Text("Provedores e modelos", fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
        Text("Compatível com APIs no formato OpenAI. Cada serviço exige sua própria chave e respeita seus limites.", color = Muted)
        OutlinedTextField(name, setName, Modifier.fillMaxWidth(), label = { Text("Nome do provedor") }, singleLine = true)
        OutlinedTextField(id, setId, Modifier.fillMaxWidth(), label = { Text("ID interno (ex.: groq)") }, singleLine = true)
        OutlinedTextField(url, setUrl, Modifier.fillMaxWidth(), label = { Text("URL base HTTPS") }, singleLine = true)
        OutlinedTextField(model, setModel, Modifier.fillMaxWidth(), label = { Text("Modelo (ex.: llama-3.3-70b-versatile)") }, singleLine = true)
        OutlinedTextField(key, setKey, Modifier.fillMaxWidth(), label = { Text(if (saved) "Nova API key (opcional para substituir)" else "API key") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
        Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) { Text("Salvar provedor") }
        Text(status, color = Muted)
        Text("A chave é armazenada cifrada pelo Android Keystore neste aparelho. Ela não é enviada ao repositório.", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun ProfileScreen(name: String, setName: (String) -> Unit, onSave: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TextButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, null); Text(" Voltar") }
        Text("Perfil e usuário", fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
        Text("Nome de exibição local. Cadastro com conta e sincronização entre aparelhos exigem backend e ainda não estão disponíveis.", color = Muted)
        OutlinedTextField(name, setName, Modifier.fillMaxWidth(), label = { Text("Nome de usuário") }, singleLine = true)
        Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) { Text("Salvar perfil") }
    }
}


private suspend fun saveUserProfile(firestore: FirebaseFirestore, user: FirebaseUser, provider: String) {
    val profile = hashMapOf<String, Any>(
        "uid" to user.uid,
        "email" to (user.email ?: ""),
        "displayName" to (user.displayName ?: ""),
        "provider" to provider,
        "updatedAt" to FieldValue.serverTimestamp()
    )
    firestore.collection("users").document(user.uid).set(profile, SetOptions.merge()).await()
}

@Composable
private fun AuthScreen(
    busy: Boolean,
    error: String,
    onEmailAuth: (String, String, String, Boolean) -> Unit,
    onGoogleToken: (String) -> Unit
) {
    val context = LocalContext.current
    var register by rememberSaveable { mutableStateOf(false) }
    var displayName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    val googleClient = remember {
        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(context.getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        GoogleSignIn.getClient(context, options)
    }
    val googleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            try {
                val account = GoogleSignIn.getSignedInAccountFromIntent(result.data).getResult(ApiException::class.java)
                account.idToken?.takeIf { it.isNotBlank() }?.let(onGoogleToken)
            } catch (_: Exception) {
                // User can retry if Google account selection fails or is cancelled.
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Black), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 26.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            NoblimMark()
            Spacer(Modifier.height(16.dp))
            Text("NOBLIM", fontSize = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text("by xTra Soluções", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(30.dp))
            Text(if (register) "Crie sua conta" else "Entre na sua conta", fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
            Text("Sua conta sincroniza seu acesso ao Noblim.", color = Muted, fontSize = 14.sp)
            Spacer(Modifier.height(22.dp))
            if (register) {
                OutlinedTextField(displayName, { displayName = it }, Modifier.fillMaxWidth(), label = { Text("Nome") }, singleLine = true, enabled = !busy)
                Spacer(Modifier.height(10.dp))
            }
            OutlinedTextField(
                email, { email = it }, Modifier.fillMaxWidth(), label = { Text("E-mail") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), singleLine = true, enabled = !busy
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Senha") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), singleLine = true, enabled = !busy
            )
            if (error.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onEmailAuth(email, password, displayName, register) },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy && email.contains("@") && password.length >= 6 && (!register || displayName.isNotBlank())
            ) { Text(if (busy) "Aguarde..." else if (register) "Criar conta" else "Entrar") }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { googleLauncher.launch(googleClient.signInIntent) }, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
                Text("Continuar com Google")
            }
            TextButton(onClick = { register = !register }) {
                Text(if (register) "Já tenho uma conta — entrar" else "Não tenho conta — criar")
            }
            Text("Seu perfil é associado à sua conta Firebase.", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun NoblimMark() {
    Box(
        Modifier.size(40.dp).background(Brush.linearGradient(listOf(Color(0xFF8D7AE8), Color(0xFF58D6B0))), CircleShape),
        contentAlignment = Alignment.Center
    ) { Text("N", color = Black, fontWeight = FontWeight.Black, fontSize = 22.sp) }
}
