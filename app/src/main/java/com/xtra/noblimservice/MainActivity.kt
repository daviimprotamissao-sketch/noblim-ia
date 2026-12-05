package com.xtra.noblimservice

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val NoblimBackground = Color(0xFF17151D)
private val NoblimPanel = Color(0xFF211E29)
private val NoblimAccent = Color(0xFF8E7BEA)
private val NoblimMint = Color(0xFF45D99A)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NoblimTheme { NoblimHome() } }
    }
}

@Composable
private fun NoblimTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = NoblimAccent,
            secondary = NoblimMint,
            background = NoblimBackground,
            surface = NoblimPanel,
            onBackground = Color(0xFFF5F2FA),
            onSurface = Color(0xFFF5F2FA)
        ),
        content = content
    )
}

@Composable
private fun NoblimHome() {
    var prompt by rememberSaveable { mutableStateOf("") }

    Surface(modifier = Modifier.fillMaxSize(), color = NoblimBackground) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {}) {
                        Icon(Icons.Outlined.Menu, contentDescription = "Menu")
                    }
                    Spacer(Modifier.width(8.dp))
                    NoblimMark()
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("NOBLIM", fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Text("by xTra Soluções", color = Color(0xFFAAA4B7), fontSize = 11.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = {}) {
                        Icon(Icons.Outlined.Add, contentDescription = "Nova conversa")
                    }
                }

                Spacer(Modifier.height(34.dp))
                Text(
                    "Seu espaço.
Suas ferramentas.",
                    fontSize = 31.sp,
                    lineHeight = 37.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Um ambiente de trabalho inteligente, extensível e sob seu controle.",
                    color = Color(0xFFAAA4B7),
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )

                Spacer(Modifier.height(26.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = NoblimPanel),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(17.dp)) {
                        Text("NÚCLEO NOBLIM", color = NoblimMint, fontSize = 10.sp, letterSpacing = 1.6.sp)
                        Spacer(Modifier.height(9.dp))
                        Text("Motor inicializado", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        Spacer(Modifier.height(5.dp))
                        Text(
                            "O ambiente está pronto. Configure um provedor de modelos para habilitar respostas inteligentes.",
                            color = Color(0xFFAAA4B7),
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))
                Text("FERRAMENTAS", color = Color(0xFFAAA4B7), fontSize = 10.sp, letterSpacing = 1.6.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    FeaturePill("Terminal")
                    FeaturePill("Skills")
                    FeaturePill("Plugins")
                }
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    FeaturePill("Memória")
                    FeaturePill("Dispositivos")
                }
            }

            Column {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("O que vamos construir?") },
                    leadingIcon = {
                        Icon(Icons.Outlined.AttachFile, contentDescription = "Anexar")
                    },
                    trailingIcon = {
                        IconButton(onClick = { /* Chat submission is wired in the next milestone. */ }) {
                            Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Enviar")
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    maxLines = 5
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "NOBLIM CORE  •  PROVEDORES OPCIONAIS",
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    color = Color(0xFF777181),
                    fontSize = 9.sp,
                    letterSpacing = 1.sp
                )
            }
        }
    }
}

@Composable
private fun NoblimMark() {
    Box(
        modifier = Modifier
            .size(38.dp)
            .background(
                Brush.linearGradient(listOf(NoblimAccent, Color(0xFF69CDBB), NoblimMint)),
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Text("N", color = Color(0xFF17151D), fontWeight = FontWeight.Black, fontSize = 21.sp)
    }
}

@Composable
private fun FeaturePill(label: String) {
    Surface(color = NoblimPanel, shape = RoundedCornerShape(50)) {
        Text(label, modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp), fontSize = 12.sp)
    }
}
