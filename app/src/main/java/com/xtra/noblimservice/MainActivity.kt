package com.xtra.noblimservice

import android.os.Bundle
import android.content.Context
import android.net.Uri
import android.view.WindowManager
import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image as ComposeImage
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID
import java.io.ByteArrayOutputStream
import java.io.IOException
import com.xtra.noblimservice.network.OnepipeApiClient

private val Accent = Color(0xFF58D6B0)
private val DarkBackground = Color(0xFF101114)
private val DarkPanel = Color(0xFF191B20)
private val DarkSurface = Color(0xFF20232A)
private val LightBackground = Color(0xFFF5F6F8)
private val LightPanel = Color(0xFFFFFFFF)
private val LightSurface = Color(0xFFE9ECF1)


private const val MAX_MEDIA_UPLOAD_BYTES = 20 * 1024 * 1024

private fun readMediaBytes(context: Context, uri: Uri): ByteArray {
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IOException("Não foi possível abrir o arquivo selecionado.")
    input.use { stream ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            total += count
            if (total > MAX_MEDIA_UPLOAD_BYTES) {
                throw IOException("O arquivo ultrapassa o limite de 20 MiB.")
            }
            output.write(buffer, 0, count)
        }
        if (total == 0) throw IOException("O arquivo selecionado está vazio.")
        return output.toByteArray()
    }
}

private fun mediaUploadName(kind: String, mimeType: String): String {
    val extension = when (mimeType.lowercase()) {
        "audio/wav", "audio/x-wav" -> "wav"
        "audio/mpeg" -> "mp3"
        "audio/mp4", "audio/x-m4a" -> "m4a"
        "audio/ogg" -> "ogg"
        "audio/flac" -> "flac"
        "audio/aac" -> "aac"
        "video/mp4" -> "mp4"
        "video/quicktime" -> "mov"
        "video/x-matroska" -> "mkv"
        "video/webm" -> "webm"
        "video/x-msvideo" -> "avi"
        else -> "media"
    }
    return "$kind-upload.$extension"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val previousCrash = CrashReporter.read(this)
        if (previousCrash != null) {
            setContent { CrashReportScreen(previousCrash) }
            return
        }
        CrashReporter.install(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        setContent { NoblimApp() }
    }
}

@Composable
private fun NoblimTheme(dark: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val window = (context as? Activity)?.window
    SideEffect {
        window?.let {
            it.statusBarColor = android.graphics.Color.TRANSPARENT
            it.navigationBarColor = android.graphics.Color.TRANSPARENT
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                it.isStatusBarContrastEnforced = false
                it.isNavigationBarContrastEnforced = false
            }
            WindowCompat.getInsetsController(it, it.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val scheme = if (dark) darkColorScheme(
        primary = Accent,
        secondary = Accent,
        background = DarkBackground,
        surface = DarkPanel,
        surfaceVariant = DarkSurface,
        onBackground = Color(0xFFF4F5F7),
        onSurface = Color(0xFFF4F5F7),
        onSurfaceVariant = Color(0xFFB8BDC7),
        onPrimary = Color(0xFF07110E)
    ) else lightColorScheme(
        primary = Color(0xFF167D67),
        secondary = Color(0xFF167D67),
        background = LightBackground,
        surface = LightPanel,
        surfaceVariant = LightSurface,
        onBackground = Color(0xFF17191D),
        onSurface = Color(0xFF17191D),
        onSurfaceVariant = Color(0xFF555D69),
        onPrimary = Color.White
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

private data class ChatLine(val id: String, val role: String, val text: String)
private data class ConversationItem(val id: String, val title: String)

@Composable
private fun NoblimApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("noblim_settings", 0) }
    var darkTheme by remember { mutableStateOf(prefs.getBoolean("dark_theme", true)) }
    NoblimTheme(darkTheme) {
        val auth = remember { FirebaseAuth.getInstance() }
        val db = remember { FirebaseFirestore.getInstance() }
        val scope = rememberCoroutineScope()
        var user by remember { mutableStateOf(auth.currentUser) }
        var authBusy by remember { mutableStateOf(false) }
        var authError by remember { mutableStateOf("") }

        DisposableEffect(auth) {
            val listener = FirebaseAuth.AuthStateListener { user = it.currentUser }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }

        if (user == null) {
            AuthScreen(
                busy = authBusy,
                error = authError,
                onEmailAuth = { email, password, displayName, register ->
                    scope.launch {
                        authBusy = true
                        authError = ""
                        try {
                            val result = if (register) {
                                auth.createUserWithEmailAndPassword(email.trim(), password).await()
                            } else {
                                auth.signInWithEmailAndPassword(email.trim(), password).await()
                            }
                            val signedUser = result.user ?: error("O Firebase não retornou a conta.")
                            if (register && displayName.isNotBlank()) {
                                signedUser.updateProfile(
                                    UserProfileChangeRequest.Builder().setDisplayName(displayName.trim()).build()
                                ).await()
                            }
                            saveUserProfile(db, signedUser, "password")
                        } catch (e: Exception) {
                            authError = readableAuthError(e)
                        } finally {
                            authBusy = false
                        }
                    }
                },
                onGoogleToken = { token ->
                    scope.launch {
                        authBusy = true
                        authError = ""
                        try {
                            val credential = GoogleAuthProvider.getCredential(token, null)
                            val signedUser = auth.signInWithCredential(credential).await().user
                                ?: error("O Firebase não retornou a conta Google.")
                            saveUserProfile(db, signedUser, "google")
                        } catch (e: Exception) {
                            authError = readableAuthError(e)
                        } finally {
                            authBusy = false
                        }
                    }
                },
                onGoogleError = { authError = it }
            )
        } else {
            MainWorkspace(
                user = user!!,
                db = db,
                auth = auth,
                darkTheme = darkTheme,
                onThemeChange = {
                    darkTheme = it
                    prefs.edit().putBoolean("dark_theme", it).apply()
                }
            )
        }
    }
}

private fun readableAuthError(error: Exception): String {
    val code = (error as? com.google.firebase.auth.FirebaseAuthException)?.errorCode.orEmpty()
    val raw = error.localizedMessage ?: error.javaClass.simpleName
    return when {
        code.contains("INVALID_EMAIL") -> "O formato do e-mail é inválido."
        code.contains("USER_NOT_FOUND") -> "Não existe uma conta cadastrada com esse e-mail."
        code.contains("WRONG_PASSWORD") || code.contains("INVALID_LOGIN_CREDENTIALS") -> "E-mail ou senha incorretos. Confira os dados e tente novamente."
        code.contains("EMAIL_ALREADY_IN_USE") -> "Este e-mail já possui uma conta. Use a opção Entrar."
        code.contains("WEAK_PASSWORD") -> "A senha precisa ter pelo menos 6 caracteres."
        code.contains("OPERATION_NOT_ALLOWED") -> "O método de autenticação está desativado no Firebase Console."
        code.contains("TOO_MANY_REQUESTS") -> "Muitas tentativas. Aguarde alguns minutos antes de tentar novamente."
        code.contains("NETWORK") || raw.contains("network", true) -> "Sem conexão estável. Verifique a internet e tente novamente."
        code.contains("ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL") -> "Este e-mail já está vinculado a outro método de login."
        raw.contains("credential", true) -> "O Google não validou a credencial. Confira o OAuth Web Client ID e as impressões SHA no Firebase."
        else -> "Falha de autenticação ($code): $raw"
    }
}

private suspend fun saveUserProfile(db: FirebaseFirestore, user: FirebaseUser, provider: String) {
    val data = hashMapOf<String, Any>(
        "uid" to user.uid,
        "email" to (user.email ?: ""),
        "displayName" to (user.displayName ?: ""),
        "nickname" to (user.displayName ?: "Coruja"),
        "provider" to provider,
        "updatedAt" to FieldValue.serverTimestamp()
    )
    // Authentication success must not be misreported as a login failure if profile sync is temporarily unavailable.
    runCatching { db.collection("users").document(user.uid).set(data, SetOptions.merge()).await() }
}

@Composable
private fun AuthScreen(
    busy: Boolean,
    error: String,
    onEmailAuth: (String, String, String, Boolean) -> Unit,
    onGoogleToken: (String) -> Unit,
    onGoogleError: (String) -> Unit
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
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        // Google Sign-In can return RESULT_CANCELED for both user cancellation and OAuth failures.
        // Always inspect the returned intent first so the actual Google status is not hidden.
        if (result.data == null) {
            onGoogleError(
                "O Google não concluiu a seleção da conta (resultado ${result.resultCode}, sem detalhes retornados). Tente novamente."
            )
        } else {
            try {
                val account = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                    .getResult(ApiException::class.java)
                val token = account.idToken
                if (token.isNullOrBlank()) {
                    onGoogleError(
                        "O Google selecionou a conta, mas não retornou o token OAuth. Confira o cliente Web no Firebase."
                    )
                } else {
                    onGoogleToken(token)
                }
            } catch (e: ApiException) {
                val detail = e.statusMessage ?: e.localizedMessage ?: "sem descrição"
                onGoogleError(
                    "Falha no Google Sign-In (código ${e.statusCode}; resultado ${result.resultCode}): $detail."
                )
            } catch (e: Exception) {
                onGoogleError(
                    "Não foi possível concluir o login Google (resultado ${result.resultCode}): ${e.localizedMessage ?: "erro inesperado"}."
                )
            }
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 26.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            NoblimLogo(58)
            Spacer(Modifier.height(14.dp))
            Text("NOBLIM", fontSize = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text("by xTra Soluções", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            Spacer(Modifier.height(30.dp))
            Text(if (register) "Crie sua conta" else "Entre na sua conta", fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
            Text("Seu espaço de trabalho, em todos os seus dispositivos.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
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
            AnimatedVisibility(error.isNotBlank()) {
                Text(error, Modifier.fillMaxWidth().padding(top = 10.dp), color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onEmailAuth(email, password, displayName, register) },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy && email.contains("@") && password.length >= 6 && (!register || displayName.isNotBlank())
            ) { Text(if (busy) "Aguarde..." else if (register) "Criar conta" else "Entrar") }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { launcher.launch(googleClient.signInIntent) }, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
                Text("Continuar com Google")
            }
            TextButton(onClick = { register = !register; }) {
                Text(if (register) "Já tenho uma conta — entrar" else "Não tenho conta — criar")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainWorkspace(
    user: FirebaseUser,
    db: FirebaseFirestore,
    auth: FirebaseAuth,
    darkTheme: Boolean,
    onThemeChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferenceStore = remember { context.getSharedPreferences("noblim_settings", 0) }
    var responseStyle by rememberSaveable { mutableStateOf(preferenceStore.getString("response_style", "Equilibrado") ?: "Equilibrado") }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    var section by rememberSaveable { mutableStateOf("Início") }
    var prompt by rememberSaveable { mutableStateOf("") }
    var currentConversation by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Conecte o servidor próprio Onepipe para conversar.") }
    var nickname by rememberSaveable { mutableStateOf(user.displayName ?: "Coruja") }
    val messages = remember { mutableStateListOf<ChatLine>() }
    var conversations by remember { mutableStateOf<List<ConversationItem>>(emptyList()) }
    val listState = rememberLazyListState()


    suspend fun processPickedMedia(uri: Uri, kind: String) {
        busy = true
        status = if (kind == "audio") "Preparando áudio…" else "Extraindo quadros do vídeo…"
        try {
            val bytes = readMediaBytes(context, uri)
            val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val fileName = mediaUploadName(kind, mimeType)
            val idToken = user.getIdToken(false).await().token
                ?: error("O Firebase não retornou um token de acesso.")
            val api = OnepipeApiClient()
            val result = if (kind == "audio") {
                api.prepareAudio(BuildConfig.NOBLIM_API_BASE_URL, idToken, fileName, mimeType, bytes)
            } else {
                api.extractVideoKeyframes(BuildConfig.NOBLIM_API_BASE_URL, idToken, fileName, mimeType, bytes)
            }
            val summary = if (kind == "audio") {
                val duration = result.optDouble("duration_seconds", 0.0)
                "Áudio preparado: ${"%.1f".format(duration)} s, convertido para WAV mono 16 kHz. A transcrição ainda não está disponível no Onepipe."
            } else {
                val frames = result.optInt("frame_count", 0)
                val duration = result.optDouble("duration_seconds", 0.0)
                "Vídeo processado: ${"%.1f".format(duration)} s, ${frames} quadro(s) extraído(s). A compreensão das cenas ainda não está disponível no Onepipe."
            }
            if (currentConversation.isBlank()) currentConversation = UUID.randomUUID().toString()
            messages.add(ChatLine(UUID.randomUUID().toString(), "Noblim", summary))
            section = "Conversa"
            status = summary
        } catch (error: Exception) {
            val message = error.localizedMessage ?: "erro desconhecido"
            status = "Falha ao processar mídia: $message"
            messages.add(ChatLine(UUID.randomUUID().toString(), "Noblim", status))
            section = "Conversa"
        } finally {
            busy = false
        }
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch { processPickedMedia(uri, "audio") }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch { processPickedMedia(uri, "video") }
    }

    suspend fun refreshConversations() {
        val result = db.collection("users").document(user.uid).collection("conversations")
            .orderBy("updatedAt", Query.Direction.DESCENDING).limit(60).get().await()
        conversations = result.documents.map { ConversationItem(it.id, it.getString("title") ?: "Nova conversa") }
    }

    LaunchedEffect(user.uid) {
        runCatching {
            refreshConversations()
            val profile = db.collection("users").document(user.uid).get().await()
            nickname = profile.getString("nickname")?.takeIf { it.isNotBlank() }
                ?: user.displayName?.takeIf { it.isNotBlank() } ?: "Coruja"
        }
    }
    LaunchedEffect(messages.size, busy) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    suspend fun openConversation(id: String) {
        currentConversation = id
        section = "Conversa"
        messages.clear()
        val result = db.collection("users").document(user.uid).collection("conversations")
            .document(id).collection("messages").orderBy("createdAt", Query.Direction.ASCENDING).get().await()
        result.documents.forEach { doc ->
            val role = doc.getString("role") ?: return@forEach
            val text = doc.getString("text") ?: return@forEach
            messages.add(ChatLine(doc.id, role, text))
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.fillMaxHeight().width(310.dp),
                drawerContainerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 14.dp)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                        NoblimLogo(42)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("NOBLIM", fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                            Text(user.displayName ?: user.email ?: "Conta", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                    Text("ESPAÇO DE TRABALHO", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, letterSpacing = 1.4.sp, modifier = Modifier.padding(start = 12.dp, bottom = 6.dp))
                    DrawerNav("Ferramentas", section, Icons.Outlined.AutoAwesome) { section = it; scope.launch { drawerState.close() } }
                    DrawerNav("Artefatos", section, Icons.Outlined.FolderOpen) { section = it; scope.launch { drawerState.close() } }
                    DrawerNav("Imagens", section, Icons.Outlined.Image) { section = it; scope.launch { drawerState.close() } }
                    DrawerNav("Bibliotecas", section, Icons.Outlined.Collections) { section = it; scope.launch { drawerState.close() } }
                    DrawerNav("Personalizar", section, Icons.Outlined.Tune) { section = it; scope.launch { drawerState.close() } }
                    DrawerNav("Configurações e Contas", section, Icons.Outlined.Settings) { section = it; scope.launch { drawerState.close() } }
                    HorizontalDivider(Modifier.padding(vertical = 12.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Conversas", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        IconButton(onClick = {
                            currentConversation = UUID.randomUUID().toString()
                            messages.clear()
                            section = "Início"
                            scope.launch { drawerState.close() }
                        }) { Icon(Icons.Outlined.Add, "Nova conversa") }
                    }
                    LazyColumn(Modifier.weight(1f)) {
                        if (conversations.isEmpty()) {
                            item { Text("Suas conversas aparecerão aqui.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(12.dp)) }
                        }
                        items(conversations, key = { it.id }) { item ->
                            NavigationDrawerItem(
                                label = { Text(item.title, maxLines = 1) },
                                selected = currentConversation == item.id,
                                onClick = {
                                    scope.launch {
                                        runCatching { openConversation(item.id) }
                                            .onFailure { status = "Não foi possível abrir a conversa: ${it.localizedMessage}" }
                                        drawerState.close()
                                    }
                                },
                                modifier = Modifier.padding(vertical = 2.dp),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 10.dp))
                    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Sair da conta", Modifier.weight(1f).clickable { auth.signOut() }.padding(12.dp), color = MaterialTheme.colorScheme.error)
                        Text("xTra Soluções", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    }
                }
            }
        }
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize().imePadding(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NoblimLogo(32)
                            Spacer(Modifier.width(9.dp))
                            Text("NOBLIM", fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, fontSize = 16.sp)
                        }
                    },
                    navigationIcon = { IconButton(onClick = { scope.launch { drawerState.open() } }) { Icon(Icons.Outlined.Menu, "Abrir navegação") } },
                    actions = {
                        IconButton(onClick = {
                            currentConversation = UUID.randomUUID().toString()
                            messages.clear()
                            section = "Início"
                        }) { Icon(Icons.Outlined.Add, "Nova conversa") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
            },
            bottomBar = {
                if (section == "Início" || section == "Conversa") {
                    Surface(color = MaterialTheme.colorScheme.background, tonalElevation = 2.dp) {
                        Row(
                            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            IconButton(enabled = !busy, onClick = { audioPicker.launch("audio/*") }) {
                                Icon(Icons.Outlined.FolderOpen, contentDescription = "Enviar áudio")
                            }
                            IconButton(enabled = !busy, onClick = { videoPicker.launch("video/*") }) {
                                Icon(Icons.Outlined.Collections, contentDescription = "Enviar vídeo")
                            }
                            OutlinedTextField(
                                value = prompt,
                                onValueChange = { prompt = it },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text("Pergunte ao Noblim…") },
                                shape = RoundedCornerShape(22.dp),
                                maxLines = 6,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                    focusedBorderColor = Accent,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                )
                            )
                            Spacer(Modifier.width(8.dp))
                            FilledIconButton(
                                enabled = prompt.isNotBlank() && !busy,
                                onClick = {
                                    val question = prompt.trim()
                                    prompt = ""
                                    if (currentConversation.isBlank()) currentConversation = UUID.randomUUID().toString()
                                    val conversationId = currentConversation
                                    val userLine = ChatLine(UUID.randomUUID().toString(), "Você", question)
                                    messages.add(userLine)
                                    section = "Conversa"
                                    busy = true
                                    status = "Salvando sua mensagem…"
                                    scope.launch {
                                        val userRef = db.collection("users").document(user.uid)
                                        val conversationRef = userRef.collection("conversations").document(conversationId)
                                        try {
                                            conversationRef.set(
                                                mapOf("title" to question.take(64), "updatedAt" to FieldValue.serverTimestamp()),
                                                SetOptions.merge()
                                            ).await()
                                            conversationRef.collection("messages").document(userLine.id).set(
                                                mapOf("role" to "Você", "text" to question, "createdAt" to FieldValue.serverTimestamp())
                                            ).await()
                                                val idToken = user.getIdToken(false).await().token
                                                    ?: error("O Firebase não retornou um token de acesso.")
                                                val history = messages.dropLast(1).takeLast(12).joinToString("\n") {
                                                    val role = if (it.role == "Você") "Usuário" else "Noblim"
                                                    "$role: ${it.text}"
                                                }.takeLast(7500)
                                                val fullPrompt = buildString {
                                                    append("Você é Onepipe, o modelo próprio do Noblim. ")
                                                    append(responseStyleInstruction(responseStyle))
                                                    if (history.isNotBlank()) append("\n\nHistórico recente:\n").append(history)
                                                    append("\n\nUsuário: ").append(question.takeLast(3500)).append("\nOnepipe:")
                                                }
                                                status = "Consultando o Onepipe…"
                                                val answer = OnepipeApiClient().generate(BuildConfig.NOBLIM_API_BASE_URL, idToken, fullPrompt)
                                                val assistantLine = ChatLine(UUID.randomUUID().toString(), "Noblim", answer)
                                                messages.add(assistantLine)
                                                conversationRef.collection("messages").document(assistantLine.id).set(
                                                    mapOf("role" to "Noblim", "text" to answer, "createdAt" to FieldValue.serverTimestamp())
                                                ).await()
                                                conversationRef.update(
                                                    mapOf("updatedAt" to FieldValue.serverTimestamp(), "title" to question.take(72))
                                                ).await()
                                            refreshConversations()
                                        } catch (e: Exception) {
                                            status = "Falha ao salvar ou responder: ${e.localizedMessage ?: "erro desconhecido"}"
                                            messages.add(ChatLine(UUID.randomUUID().toString(), "Noblim", status))
                                        } finally {
                                            busy = false
                                        }
                                    }
                                }
                            ) { Icon(Icons.AutoMirrored.Outlined.Send, "Enviar") }
                        }
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                AnimatedContent(
                    targetState = section,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(160))
                    },
                    label = "workspace-section"
                ) { target ->
                    when (target) {
                        "Início", "Conversa" -> {
                            if (messages.isEmpty()) HomeContent(nickname)
                            else LazyColumn(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                                state = listState,
                                contentPadding = PaddingValues(top = 12.dp, bottom = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                items(messages, key = { it.id }) { line ->
                                    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (line.role == "Você") Alignment.End else Alignment.Start) {
                                        Text(if (line.role == "Você") nickname else "Noblim", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        Surface(
                                            color = if (line.role == "Você") MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier.fillMaxWidth(if (line.role == "Você") 0.88f else 1f)
                                        ) {
                                            FormattedMessage(line.text, Modifier.padding(14.dp))
                                        }
                                    }
                                }
                                if (busy) item { NoblimThinking(status) }
                            }
                        }
                        "Ferramentas" -> ToolsHubScreen { selected -> status = "$selected ainda precisa de um provedor de mídia compatível." }
                        "Personalizar" -> PersonalizeScreen(darkTheme, onThemeChange, responseStyle) { style ->
                            responseStyle = style
                            preferenceStore.edit().putString("response_style", style).apply()
                        }
                        "Configurações e Contas" -> AccountSettings(user, nickname, { name, nick ->
                            scope.launch {
                                try {
                                    user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build()).await()
                                    db.collection("users").document(user.uid).set(
                                        mapOf("displayName" to name, "nickname" to nick, "updatedAt" to FieldValue.serverTimestamp()),
                                        SetOptions.merge()
                                    ).await()
                                    nickname = nick
                                    status = "Perfil atualizado."
                                } catch (e: Exception) { status = "Falha ao salvar perfil: ${e.localizedMessage}" }
                            }
                        }, onSignOut = { auth.signOut() })
                        "Artefatos" -> EmptyFeatureScreen("Artefatos", "Seus documentos e resultados gerados ficarão organizados aqui.", Icons.Outlined.FolderOpen)
                        "Imagens" -> EmptyFeatureScreen("Imagens", "A galeria de imagens geradas ficará disponível aqui.", Icons.Outlined.Image)
                        "Bibliotecas" -> EmptyFeatureScreen("Bibliotecas", "Skills, arquivos de referência e materiais ficarão organizados aqui.", Icons.Outlined.Collections)
                        else -> HomeContent(user.displayName ?: "Coruja")
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeContent(nickname: String) {
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val greeting = when (hour) { in 5..11 -> "Bom dia"; in 12..17 -> "Boa tarde"; else -> "Boa noite" }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("$greeting, $nickname.", fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        Text("O que vamos criar hoje?", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
        Spacer(Modifier.height(26.dp))
        Text("Ferramentas", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        listOf(
            "Gerador de Imagens" to "Criar imagens a partir de texto",
            "Gerador de Áudio" to "Criar voz e áudio",
            "Speech-to-Text" to "Transcrever gravações",
            "Gerador de Vídeo" to "Produção de vídeo",
            "Pesquisa na Web" to "Pesquisar e resumir fontes",
            "Código e Arquivos" to "Analisar e formatar código"
        ).forEach { (title, subtitle) ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            ) {
                Column(Modifier.padding(15.dp)) {
                    Text(title, fontWeight = FontWeight.SemiBold)
                    Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DrawerNav(label: String, selected: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: (String) -> Unit) {
    NavigationDrawerItem(
        icon = { Icon(icon, null) },
        label = { Text(label) },
        selected = selected == label,
        onClick = { onClick(label) },
        modifier = Modifier.padding(vertical = 2.dp),
        shape = RoundedCornerShape(12.dp)
    )
}

@Composable
private fun PersonalizeScreen(dark: Boolean, onThemeChange: (Boolean) -> Unit, responseStyle: String, onResponseStyleChange: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Personalizar", fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        Text("Escolha a aparência do Noblim.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Tema escuro LCD", fontWeight = FontWeight.SemiBold)
                    Text("Fundo grafite, sem preto AMOLED.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
                Switch(checked = dark, onCheckedChange = onThemeChange)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ThemePreview("Escuro", true, dark, Modifier.weight(1f)) { onThemeChange(true) }
            ThemePreview("Claro", false, dark, Modifier.weight(1f)) { onThemeChange(false) }
        }
        Text("Como o Noblim deve responder?", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Text("Essa preferência orienta o tom das respostas.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        listOf("Equilibrado", "Cordial", "Direto", "Formal", "Didático", "Criativo").forEach { style ->
            Row(Modifier.fillMaxWidth().clickable { onResponseStyleChange(style) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = responseStyle == style, onClick = { onResponseStyleChange(style) })
                Text(style, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

private fun responseStyleInstruction(style: String): String = when (style) {
    "Cordial" -> "Responda com cordialidade, empatia e educação, sem exagerar nos elogios."
    "Direto" -> "Responda de forma objetiva, franca e concisa, sem rodeios."
    "Formal" -> "Use linguagem formal, precisa e profissional."
    "Didático" -> "Explique por etapas, com clareza e exemplos quando forem úteis."
    "Criativo" -> "Use abordagem criativa e original, mantendo precisão."
    else -> "Use tom natural, claro e equilibrado."
}

@Composable
private fun ThemePreview(label: String, dark: Boolean, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = if (dark) DarkPanel else LightPanel),
        border = if (selected == dark) androidx.compose.foundation.BorderStroke(2.dp, Accent) else null
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(label, color = if (dark) Color.White else Color(0xFF17191D), fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(if (dark) DarkSurface else LightSurface))
        }
    }
}

@Composable
private fun AccountSettings(
    user: FirebaseUser,
    nickname: String,
    onSaveProfile: (String, String) -> Unit,
    onSignOut: () -> Unit
) {
    var displayName by rememberSaveable(user.uid) { mutableStateOf(user.displayName ?: "") }
    var nicknameInput by rememberSaveable(user.uid) { mutableStateOf(nickname) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Configurações e Contas", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp)) {
                Text("Seu perfil", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                OutlinedTextField(displayName, { displayName = it }, Modifier.fillMaxWidth(), label = { Text("Nome") }, singleLine = true)
                OutlinedTextField(nicknameInput, { nicknameInput = it }, Modifier.fillMaxWidth(), label = { Text("Apelido nas conversas") }, singleLine = true)
                Button(onClick = { onSaveProfile(displayName.trim(), nicknameInput.trim().ifBlank { displayName.trim() }) }, enabled = displayName.isNotBlank()) { Text("Salvar perfil") }
                Text(user.email ?: "", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Conta autenticada pelo Firebase", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                TextButton(onClick = onSignOut) { Text("Sair da conta") }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Motor próprio Onepipe", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Text("O Noblim usa o endpoint oficial configurado na compilação. O token Firebase nunca é enviado para um endereço editável dentro do aplicativo.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                Text(BuildConfig.NOBLIM_API_BASE_URL, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ToolsHubScreen(onSelect: (String) -> Unit) {
    val entries = listOf(
        "Conversa com IA" to "Modelos de linguagem e assistente",
        "Gerador de Imagens" to "Criação visual a partir de prompts",
        "Gerador de Áudio" to "Geração de voz e áudio",
        "Speech-to-Text" to "Transcrição de áudio em texto",
        "Gerador de Vídeo" to "Criação e edição de vídeos",
        "Pesquisa na Web" to "Pesquisa, fontes e síntese",
        "Código e Arquivos" to "Análise, execução autorizada e formatação"
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Ferramentas do Noblim", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        Text("Cada recurso terá seu próprio provedor e configuração.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        entries.forEach { (name, description) ->
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onSelect(name) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(name, fontWeight = FontWeight.SemiBold)
                        Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                    Text("›", color = MaterialTheme.colorScheme.primary, fontSize = 24.sp)
                }
            }
        }
    }
}

@Composable
private fun EmptyFeatureScreen(title: String, description: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(46.dp))
        Spacer(Modifier.height(14.dp))
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
        Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NoblimThinking(status: String) {
    val transition = rememberInfiniteTransition(label = "thinking-dots")
    val angle by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(1100, easing = androidx.compose.animation.core.LinearEasing)
        ), label = "rotation"
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(Modifier.size(28.dp)) {
            rotate(angle) {
                val radius = size.minDimension * 0.34f
                repeat(8) { index ->
                    val theta = (index * Math.PI / 4.0)
                    val alpha = 0.2f + (index / 8f) * 0.8f
                    drawCircle(Accent.copy(alpha = alpha), radius = size.minDimension * 0.075f,
                        center = Offset(size.width / 2 + kotlin.math.cos(theta).toFloat() * radius, size.height / 2 + kotlin.math.sin(theta).toFloat() * radius))
                }
            }
        }
        Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
    }
}

@Composable
private fun FormattedMessage(text: String, modifier: Modifier = Modifier) {
    val lines = text.split("\n")
    var inCode = false
    val code = StringBuilder()
    val fence = 96.toChar().toString().repeat(3)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        lines.forEach { line ->
            if (line.trimStart().startsWith(fence)) {
                if (inCode) {
                    Surface(color = Color(0xFF151922), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(code.toString().trimEnd(), Modifier.padding(12.dp), color = Color(0xFFE6EAF2), fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 12.sp)
                    }
                    code.clear()
                }
                inCode = !inCode
            } else if (inCode) code.append(line).append("\n")
            else if (line.isBlank()) Spacer(Modifier.height(3.dp))
            else {
                val heading = line.startsWith("#")
                val clean = line.replace(Regex("^#{1,4}\\s*"), "").replace(Regex("^[-*]\\s+"), "• ")
                Text(inlineMarkdown(clean), color = MaterialTheme.colorScheme.onSurface, fontSize = if (heading) 16.sp else 14.sp, fontWeight = if (heading) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
        if (inCode && code.isNotEmpty()) Surface(color = Color(0xFF151922), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
            Text(code.toString().trimEnd(), Modifier.padding(12.dp), color = Color(0xFFE6EAF2), fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 12.sp)
        }
    }
}

@Composable
private fun inlineMarkdown(source: String): androidx.compose.ui.text.AnnotatedString {
    return androidx.compose.ui.text.buildAnnotatedString {
        val tick = 96.toChar()
        val regex = Regex("(\\*\\*.+?\\*\\*|[" + tick + "][^" + tick + "]+[" + tick + "]|\\*[^*]+\\*)")
        var cursor = 0
        regex.findAll(source).forEach { match ->
            append(source.substring(cursor, match.range.first))
            val token = match.value
            when {
                token.startsWith("**") -> { pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold)); append(token.removePrefix("**").removeSuffix("**")); pop() }
                token.first() == tick -> { pushStyle(androidx.compose.ui.text.SpanStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, background = MaterialTheme.colorScheme.surfaceVariant)); append(token.trim(tick)); pop() }
                else -> { pushStyle(androidx.compose.ui.text.SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)); append(token.trim('*')); pop() }
            }
            cursor = match.range.last + 1
        }
        append(source.substring(cursor))
    }
}

@Composable
private fun NoblimLogo(size: Int) {
    ComposeImage(
        painter = painterResource(R.drawable.noblim_brand_vector),
        contentDescription = "Logotipo oficial do Noblim",
        modifier = Modifier.height(size.dp).width((size * 1.615f).dp),
        contentScale = ContentScale.Fit
    )
}
