package com.dnaevoluciona.fotoasistente.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dnaevoluciona.fotoasistente.assistant.KnowledgeBase
import com.dnaevoluciona.fotoasistente.camera.DeviceProfile

private val ScreenBg = Color(0xFF0E1014)
private val CardBg = Color(0xFF1A1D24)

/** Lecciones: el "por qué" de cada consejo. [focusId] desplaza la lista a la lección pedida. */
@Composable
fun LessonsScreen(focusId: String?, onClose: () -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(focusId) {
        if (focusId != null) state.scrollToItem(KnowledgeBase.indexOf(focusId) + 1)
    }
    Column(Modifier.fillMaxSize().background(ScreenBg).statusBarsPadding().navigationBarsPadding()) {
        Header("Aprende fotografía", onClose)
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    "Resumen del documento de conocimiento del proyecto: teoría de composición, luz, color, " +
                        "lentes y consejos de fotógrafos y cinematógrafos.",
                    color = Color(0xFF9AA0AD), fontSize = 13.sp
                )
            }
            itemsIndexed(KnowledgeBase.lessons) { _, lesson ->
                val highlighted = lesson.id == focusId
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(if (highlighted) Color(0xFF22303F) else CardBg, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(lesson.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(lesson.origin, color = ColorInfo, fontSize = 12.sp)
                    Text(lesson.body, color = Color(0xFFD5D8DF), fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
        }
    }
}

/** Qué expone realmente el teléfono a una app de terceros. Útil para calibrar en el Magic 7 Pro. */
@Composable
fun DiagnosticsScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val report = remember { DeviceProfile.collect(context) }
    Column(Modifier.fillMaxSize().background(ScreenBg).statusBarsPadding().navigationBarsPadding()) {
        Header("Información del dispositivo", onClose)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(onClick = { clipboard.setText(AnnotatedString(report)) }) { Text("Copiar informe") }
            Text(report, color = Color(0xFFD5D8DF), fontSize = 12.sp, fontFamily = FontFamily.Monospace, lineHeight = 17.sp)
        }
    }
}

@Composable
fun PermissionScreen(onRequest: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black).padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Foto Asistente β1", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(
                "Necesito la cámara para analizar lo que apuntas y guiarte en tiempo real. " +
                    "Todo el análisis ocurre en tu teléfono: no se envía ninguna imagen a internet.",
                color = Color(0xFFD5D8DF), fontSize = 15.sp, textAlign = TextAlign.Center
            )
            Button(onClick = onRequest) { Text("Permitir cámara") }
        }
    }
}

@Composable
private fun Header(title: String, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            "Cerrar",
            color = Color.Black,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .background(Color.White, RoundedCornerShape(50))
                .clickable(onClick = onClose)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}
