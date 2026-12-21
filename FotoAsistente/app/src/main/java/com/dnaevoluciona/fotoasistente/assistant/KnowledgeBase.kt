package com.dnaevoluciona.fotoasistente.assistant

data class Lesson(
    val id: String,
    val title: String,
    val origin: String,
    val body: String
)

/**
 * Lecciones cortas que explican el "por qué" de cada consejo.
 * Resumen en palabras propias del documento de conocimiento (secciones 1 a 5).
 */
object KnowledgeBase {

    val lessons: List<Lesson> = listOf(
        Lesson(
            "thirds", "Regla de tercios (y cuándo romperla)", "Composición clásica",
            "Divide el cuadro en una cuadrícula de 3×3 y lleva el interés a las líneas o a sus cuatro intersecciones: " +
                "el ojo se siente cómodo ahí y la imagen gana equilibrio y tensión.\n\n" +
                "Es una guía, no una ley. Los profesionales rara vez clavan el sujeto exactamente sobre la línea; " +
                "lo colocan cerca y ajustan a ojo. Centrar es válido cuando buscas simetría, solemnidad o impacto directo. " +
                "Rompe la regla, pero sabiendo por qué."
        ),
        Lesson(
            "level", "Horizonte y verticales", "Fundamentos",
            "Un horizonte torcido distrae aunque el espectador no sepa decir por qué. Nivela antes de disparar; " +
                "la app usa el acelerómetro del teléfono para medir la inclinación.\n\n" +
                "Si inclinas la cámara hacia arriba o abajo, las líneas verticales de edificios convergen. " +
                "En arquitectura mantén el teléfono vertical y recorta después. " +
                "Una inclinación muy marcada y evidente puede ser una decisión expresiva (el ángulo holandés del cine), " +
                "pero solo funciona si se nota que es intencional."
        ),
        Lesson(
            "exposure", "Exposición, histograma y luces", "Ansel Adams y fundamentos técnicos",
            "La exposición se reparte entre apertura, tiempo e ISO; en un teléfono el control práctico es la compensación " +
                "de exposición (EV), el enfoque táctil y dónde mides.\n\n" +
                "Las luces quemadas no se recuperan; las sombras se levantan con algo de ruido. Por eso, en digital, " +
                "se protegen primero las luces. Ansel Adams previsualizaba qué tono tendría cada zona de la escena " +
                "antes de disparar: haz lo mismo y decide qué sacrificas.\n\n" +
                "Si el histograma se pega a la derecha, baja el EV; si se pega a la izquierda y la escena no es " +
                "intencionalmente oscura, súbelo o busca luz."
        ),
        Lesson(
            "light", "La luz lo es todo", "McCurry, Leibovitz, Deakins",
            "Steve McCurry organiza su día alrededor de la luz. Annie Leibovitz imita la luz natural y, si añade luz, " +
                "la pone en la dirección de la que ya viene la existente. Roger Deakins insiste en la luz motivada: " +
                "que parezca venir de una fuente creíble de la escena.\n\n" +
                "Luz frontal = plana. Luz lateral = volumen y textura. Contraluz = siluetas y halos. " +
                "La hora dorada (primeras y últimas horas del sol) da luz baja, cálida y lateral. " +
                "Si la luz no ayuda: muévete, espera o vuelve a otra hora.\n\n" +
                "En contraluz con personas, toca sobre el rostro para exponer por él, o gira para que la luz entre de lado."
        ),
        Lesson(
            "portrait", "Retrato: ojos, aire y fondo", "Retrato",
            "Los ojos mandan: enfoca sobre ellos y colócalos hacia el tercio superior del cuadro. " +
                "Deja aire sobre la cabeza y no cortes el rostro con el borde. Revisa el fondo: " +
                "un poste o rama que 'sale' de la cabeza arruina el retrato.\n\n" +
                "Espera el gesto. La expresión sin guardia suele ser la foto buena, y los ojos cerrados " +
                "se resuelven con paciencia y un par de disparos extra."
        ),
        Lesson(
            "sharp", "Nitidez y estabilidad", "Técnica",
            "La regla clásica: no uses un tiempo de obturación más lento que 1 / distancia focal equivalente. " +
                "La estabilización óptica ayuda, pero no congela el movimiento del sujeto.\n\n" +
                "Codos pegados al cuerpo, apoyo contra una superficie, respirar y disparar al exhalar. " +
                "Toca la pantalla sobre el sujeto para enfocar. Y limpia la lente: la grasa de los dedos " +
                "causa halos y falta de contraste, la 'mejora' más barata que existe."
        ),
        Lesson(
            "lens", "Elegir lente: 0,5×, 1×, 3×", "Cinematografía y óptica",
            "Cada lente cuenta algo distinto. El gran angular (0,5×, ≈12 mm) exagera la profundidad y deforma los bordes: " +
                "excelente para paisaje y espacios, mala idea para rostros cercanos. La principal (1×, ≈24 mm) " +
                "es versátil. El teleobjetivo (3×, ≈70 mm) comprime planos, aísla al sujeto y favorece el retrato.\n\n" +
                "Elige la lente por el efecto que buscas, no por comodidad. Por encima de 3× el zoom es digital: " +
                "acércate físicamente siempre que puedas."
        ),
        Lesson(
            "horizon", "Dónde poner el horizonte", "Paisaje",
            "El horizonte en el centro parte la imagen en dos y suele verse estático. " +
                "Si el cielo es el protagonista (nubes, atardecer), deja el horizonte en el tercio inferior. " +
                "Si el protagonista es el suelo o el agua, llévalo al tercio superior.\n\n" +
                "Añade un primer plano (roca, camino, persona) para dar escala y profundidad."
        ),
        Lesson(
            "depth", "Profundidad por planos", "Composición",
            "Una foto plana se vuelve tridimensional con tres capas: primer plano, plano medio y fondo. " +
                "Agáchate o acércate a un elemento cercano con el gran angular, y deja que las líneas guía " +
                "lleven la mirada hacia el sujeto.\n\n" +
                "Las líneas guía deben llevar a algo: un camino que no conduce a ningún sitio distrae."
        ),
        Lesson(
            "geometry", "Geometría y bordes", "Henri Cartier-Bresson",
            "Cartier-Bresson hablaba de la mezcla de emoción y geometría en un solo instante. " +
                "Prepara el cuadro (líneas, formas, bordes limpios) y espera a que el sujeto entre en él.\n\n" +
                "Cuida los bordes: o dejas aire claro alrededor del sujeto o lo cortas con decisión. " +
                "Lo que queda a medias, rozando el borde, inquieta."
        ),
        Lesson(
            "moment", "El momento decisivo", "Henri Cartier-Bresson",
            "En fotografía no puedes repetir el instante: una vez que pasó, no vuelve. " +
                "A veces es cuestión de reflejos y otras de esperar con paciencia, con el encuadre ya preparado.\n\n" +
                "Por eso la app te avisa con '¡AHORA!' cuando la imagen está estable, nivelada, bien expuesta " +
                "y compuesta: dispara en ese instante y no antes ni después."
        ),
        Lesson(
            "color", "Color y temperatura", "Cinematografía",
            "El color es una decisión, no un accidente. Los tonos cálidos (naranja) acercan y acogen; los fríos (azul) alejan. " +
                "Un sujeto cálido sobre fondo frío (o al revés) se separa solo.\n\n" +
                "Tungsteno ≈ 3000 K, luz de día ≈ 5500 K; la sombra y el nublado son más fríos. " +
                "Mezclar fuentes crea dominantes difíciles: a veces conviene aceptarlas como parte del ambiente."
        ),
        Lesson(
            "previs", "Previsualiza y simplifica", "Ansel Adams, Dorothea Lange",
            "Antes de disparar, imagina la foto terminada: qué quieres que sienta quien la vea, " +
                "una sola idea. Si no puedes decirla en una frase, simplifica: acércate, elimina lo que no aporta, limpia el fondo.\n\n" +
                "Dorothea Lange decía que la cámara enseña a ver sin cámara. Entrena la mirada todos los días, " +
                "dispara mucho y edita con criterio severo."
        )
    )

    fun byId(id: String?): Lesson? = lessons.firstOrNull { it.id == id }

    fun indexOf(id: String?): Int = lessons.indexOfFirst { it.id == id }.coerceAtLeast(0)
}
