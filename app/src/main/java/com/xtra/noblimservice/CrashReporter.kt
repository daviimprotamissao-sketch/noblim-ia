package com.xtra.noblimservice

import android.content.Context
import android.graphics.Typeface
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal object CrashReporter {
    private const val FILE_NAME = "noblim_startup_crash.txt"

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                context.openFileOutput(FILE_NAME, Context.MODE_PRIVATE).bufferedWriter().use { writer ->
                    writer.write("Noblim startup/runtime crash\n")
                    writer.write("Android SDK: ${android.os.Build.VERSION.SDK_INT}\n")
                    writer.write("Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n\n")
                    writer.write(android.util.Log.getStackTraceString(error))
                }
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun read(context: Context): String? = runCatching {
        context.openFileInput(FILE_NAME).bufferedReader().use { it.readText() }
    }.getOrNull()?.takeIf { it.isNotBlank() }

    fun clear(context: Context) {
        context.deleteFile(FILE_NAME)
    }
}

@Composable
internal fun CrashReportScreen(report: String) {
    val clipboard = LocalClipboardManager.current
    val context = androidx.compose.ui.platform.LocalContext.current
    MaterialTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Relatório de falha do Noblim", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("O Android encerrou o app na inicialização. Copie este relatório e envie aqui para identificarmos a causa.", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { clipboard.setText(AnnotatedString(report)) }) { Text("Copiar relatório") }
                    OutlinedButton(onClick = {
                        CrashReporter.clear(context)
                        (context as? android.app.Activity)?.recreate()
                    }) { Text("Tentar abrir novamente") }
                }
                Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                    Text(report, Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
