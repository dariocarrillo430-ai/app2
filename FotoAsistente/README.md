# Foto Asistente β1

Asistente de fotografía en tiempo real para Android, probado en **HONOR Magic 7 Pro** (Snapdragon 8 Elite, Android 15 / MagicOS 9).

Al abrir la app se activa la cámara trasera y el asistente analiza cada cuadro en el propio teléfono: mide exposición, nitidez, nivel y composición, detecta rostros y objetos, y te dice en pantalla **dónde colocar el encuadre** y **cuándo disparar**. Todo es local: la app no tiene permiso de internet.

La teoría que alimenta las reglas está en el documento *Base de conocimiento: Asistente de fotografía (Beta 1)*.

## Qué hace la Beta 1

| Función | Cómo funciona |
|---|---|
| Vista previa 4:3 + captura | CameraX (Camera2 por debajo). Preview, análisis y foto comparten proporción, así el overlay coincide con lo que ves. |
| Análisis en tiempo real | `FrameMath`: histograma, luces quemadas, sombras, contraste, nitidez (varianza del Laplaciano), tono cálido/frío, saliencia, horizonte. 640×480, ~30 fps. |
| Rostros y objetos | ML Kit en el dispositivo, cada 3.er cuadro (`Tuning.ML_EVERY_N_FRAMES`). Ojos cerrados, rostro cortado, aire sobre la cabeza. |
| Nivel y estabilidad | Acelerómetro (inclinación) y giroscopio (temblor). |
| Guía de composición | Marcador pulsante en el punto fuerte de tercios y flecha desde el sujeto. Mensajes del tipo «Mueve la cámara a la izquierda y hacia arriba». |
| Consejos de luz y exposición | Contraluz, luces quemadas, escena oscura, luz plana. Botón **Aplicar EV** con la compensación sugerida. |
| Puntuación 0–100 | Exposición 30 %, nitidez 25 %, composición 20 %, nivel 15 %, luz 10 %. |
| **¡AHORA!** | Puntuación ≥ 82, sin avisos, nivelado y estable ~0,5 s: borde verde del obturador y vibración. |
| Escenas | Auto (retrato/paisaje/calle/detalle, con histéresis) o manual. |
| Lentes | Botones 0,5× / 1× / 2× / 3× / 5× según el rango de zoom que **el teléfono exponga**. Pellizco para zoom, toque para enfocar y medir. |
| Aprende | 13 lecciones cortas; cada consejo tiene un «¿Por qué?». |
| Info | Informe de diagnóstico de cámara (ver abajo). |

Las fotos se guardan en `Imágenes/FotoAsistente` (JPEG, máxima calidad).

## Compilar e instalar

Requisitos: Android Studio Ladybug (2024.2) o más nuevo, JDK 17.

1. Abre la carpeta `FotoAsistente` en Android Studio y deja que sincronice Gradle.
   - Las versiones (AGP 8.7.3, Kotlin 2.0.21, CameraX 1.4.1, Compose BOM 2024.10.01, ML Kit) son de finales de 2024. Si Android Studio propone actualizarlas, acepta; no usa APIs obsoletas.
2. En el Magic 7 Pro: *Ajustes → Acerca del teléfono →* toca 7 veces «Versión de compilación» (opciones de desarrollador) y activa **Depuración USB**.
3. Conecta por USB, selecciona el teléfono y pulsa **Run** (o `./gradlew installDebug`).
4. La app se instala como «Foto Asistente β1» (id `com.dnaevoluciona.fotoasistente.beta`).

> **Estado de verificación:** este proyecto se escribió sin poder compilarlo en el entorno donde se generó (sin Android SDK ni acceso a los repositorios de Google/Maven). Se revisó la sintaxis y la lógica de coordenadas, pero **el primer build puede arrojar ajustes menores de importaciones o versiones**. Si aparece algún error de compilación, pégalo y se corrige.

## Primera prueba en el Magic 7 Pro (lista de verificación)

1. **Info → Copiar informe.** Revisa qué expone el teléfono a apps de terceros: cámaras visibles, rango de zoom (¿llega a 0,5× y 3×?), aperturas, nivel Camera2, RAW. Con eso se decide la Beta 2.
2. **Nivel:** gira el teléfono; la línea del centro debe girar al revés y ponerse verde a ±1°.
3. **Retrato:** apunta a una persona; debe aparecer el cuadro del rostro, el marcador en el tercio superior y consejos de ojos/aire.
4. **Contraluz:** persona frente a una ventana; debe avisar de contraluz.
5. **Luces quemadas:** apunta al cielo; debe sugerir bajar EV y aparecer «Aplicar EV».
6. **Paisaje:** horizonte al centro → aviso; en un tercio → «Horizonte en un tercio».
7. **¡AHORA!:** compón bien y quédate quieto ~0,5 s.
8. **Rendimiento y temperatura:** 10 minutos de uso continuo; revisa calor y fluidez (hay reportes de calentamiento del equipo bajo carga intensa).
9. **Calibración:** si algún consejo salta de más o de menos, ajusta el umbral en `assistant/Tuning.kt`; todos están ahí.

### Ajustes de MagicOS recomendados
- *Batería → Inicio de aplicaciones →* Foto Asistente: gestionar manualmente y permitir ejecución en segundo plano (evita que el sistema pause la app).
- Desactiva el ahorro de batería extremo mientras pruebas el rendimiento.

## Arquitectura

```
app/src/main/java/com/dnaevoluciona/fotoasistente/
├── MainActivity.kt            Permiso de cámara y raíz de Compose
├── camera/
│   ├── CameraEngine.kt        CameraX: preview + ImageAnalysis + ImageCapture, zoom, EV, enfoque táctil
│   └── DeviceProfile.kt       Diagnóstico Camera2 del teléfono
├── analysis/
│   ├── FrameMath.kt           Métricas de imagen sobre el plano Y (YUV_420_888)
│   ├── FrameAnalyzer.kt       Analizador: métricas + ML Kit (rostros/objetos) → FrameAnalysis
│   └── MotionSensor.kt        Nivel (acelerómetro) y estabilidad (giroscopio)
├── assistant/
│   ├── GuidanceEngine.kt      Reglas: métricas → consejos + puntuación + punto fuerte objetivo
│   ├── Tuning.kt              Todos los umbrales
│   ├── TipStabilizer.kt       Histéresis para que los consejos no parpadeen
│   └── KnowledgeBase.kt       Lecciones («¿Por qué?»)
├── model/Models.kt            Tipos de datos
└── ui/
    ├── AssistantViewModel.kt  Une análisis + sensores + reglas; suaviza y limita a ~10 Hz
    ├── CameraScreen.kt        Pantalla principal
    ├── GuidanceOverlay.kt     Cuadrícula, nivel, cajas, flecha y marcador
    └── Screens.kt             Lecciones, diagnóstico, permiso
```

Flujo: `ImageAnalysis (hilo propio, KEEP_ONLY_LATEST) → FrameAnalyzer → StateFlow → ViewModel (suavizado EMA + reglas + estabilizador) → Compose`.

### Por qué es «nativa» y eficiente en este hardware
- Kotlin + Jetpack Compose + CameraX/Camera2; APK solo `arm64-v8a`.
- El análisis usa 640×480 y muestrea el plano Y cada 4 píxeles (~19 mil muestras por cuadro); sin conversiones a Bitmap ni copias.
- ML Kit corre en el dispositivo (acelerado por GPU/NNAPI cuando el sistema lo decide) y solo cada 3.er cuadro.
- La interfaz se refresca a ~10 Hz con métricas suavizadas; los hilos de cámara y UI no se bloquean entre sí.

## Limitaciones conocidas de la Beta 1

- **Resolución y cámaras:** CameraX abre la cámara lógica trasera. Que se pueda usar la resolución completa de 50 MP, los 200 MP del teleobjetivo o las cámaras físicas por separado depende de lo que Honor exponga a apps de terceros; el informe de «Info» lo dirá. El motor de IA propietario de Honor (zoom con IA, etc.) no está disponible para terceros.
- **Sin RAW/DNG, sin HDR propio, sin modo noche propio.** Se usa el procesamiento de la cámara del sistema.
- **Horizonte en la imagen:** es una heurística de brillo (mayor transición vertical); falla en escenas sin horizonte claro. El nivel del teléfono sí es fiable.
- **Retratos:** la estimación de la línea de ojos usa la caja del rostro (40 % desde arriba), no puntos de referencia.
- **Orientación:** solo vertical por ahora.
- **Idioma:** textos en español dentro del código (no en `strings.xml`).
- Sin pruebas unitarias todavía.

## Hoja de ruta (Beta 2)

1. Camera2 directo para resolución máxima (50 MP) y **RAW/DNG**, y selección de cámara física si el diagnóstico lo permite.
2. Modelo de estética propio (LiteRT) en la NPU para puntuar la composición de forma aprendida, no solo con reglas.
3. Hora dorada/azul con posición solar (requiere ubicación; hoy el asistente solo mira el tono de la imagen).
4. Orientación horizontal, vídeo con guía de cinematografía (planos, movimiento, luz motivada).
5. Pruebas unitarias del `GuidanceEngine` y calibración de umbrales con un conjunto de fotos reales.
6. Retroalimentación tras el disparo: qué se hizo bien y qué mejorar en esa foto.

## Privacidad

- Solo permiso `CAMERA`. Sin `INTERNET`: ningún cuadro ni foto sale del teléfono.
- No hay analítica, cuentas ni almacenamiento de datos personales. Las fotos solo se guardan en la galería cuando pulsas el obturador.
