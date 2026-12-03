# Plan para la próxima entrega

## Hecho en esta ocasión
Lectura de la documentación y del código, captura del visor 3D, recorrido de UX/UI, clasificación de hallazgos (front y back), maquetas del rediseño y plan.

## Prioridad
Un producto pequeño pero bien hecho: cada botón funciona, se puede escuchar y se puede interpretar.

## Front
- **F-0 Que todo funcione:** micrófono, repetir, diccionario interactivo, Ajustes accesible, coincidencia exacta de señas, guardado de historial.
- **F-1 Estructura y tema:** Navigation Compose con barra inferior, tema único, tamaños mínimos de 14 sp, Ajustes con DataStore. (F1, F5, F8, F9, F10)
- **F-2 Avatar 3D:** cargar el `.glb` PBR (54 huesos) con Sceneview; secuencias con pausa, repetir y velocidad. (F2, F3)
- **F-3 Reconocimiento:** pantalla limpia; Entrenar y Test a «Herramientas del equipo». (F4, F6)
- **F-4 Diccionario:** leer de Room con búsqueda, categorías y vista previa. (F7)

## Back
- **B-1 Vocabulario único** para IA, base de datos, UI y avatar, fácil de ampliar. (B3)
- **B-2 Conectar dominio y datos** a las pantallas. (B2)
- **B-3 Traducción a glosas en Kotlin** portando el mapeador y las reglas, con pruebas. (B4)
- **B-4 Modelo real:** recolectar datos reales, reentrenar, unificar clasificador y medir. (B1, B5, B8)
- **B-5 Calidad:** CI que compile y corra pruebas; mapa glosa a animación; revisión con la comunidad sorda. (B6, B7, B9)

## Meta de la siguiente entrega
F-0, F-1, F-2, B-1, B-2 y B-3. Demostración: escribir «Hola, me llamo Denise» y ver al avatar signarlo en secuencia, con la navegación nueva y el diccionario real.

## A futuro: rendimiento
Hay lentitud en algunos teléfonos. Medir primero (Android Studio Profiler y Macrobenchmark) en un equipo de gama baja y uno de gama media.

| # | Causa probable | Mejora propuesta |
|---|---|---|
| R1 | MediaPipe en modo `IMAGE` (síncrono) y delegado por defecto (CPU) en `HandLandmarkerHelper`. | Pasar a `LIVE_STREAM` asíncrono y probar delegado GPU con respaldo a CPU. |
| R2 | Por fotograma: conversión a `Bitmap`, rotación con otra copia y reciclado. | Reutilizar buffers y evitar copias. |
| R3 | Cámara, MediaPipe, esqueleto y una segunda vista OpenGL a la vez. | Pausar o limitar el visor 3D mientras se reconoce. |
| R4 | Los 21 puntos son estado de Compose a nivel de pantalla; recompone toda la interfaz. | Aislar el estado y limitar la tasa de actualización. |
| R5 | La animación avanza por fotograma (`animationTime += 0.038f * velocidad`); en teléfonos lentos signa más despacio. | Usar el tiempo real (delta) y duración por seña. |
| R6 | `Log` por fotograma y resolución fija de 480x640. | Quitar logs en versión final; resolución adaptativa. |
| R7 | Modelo 3D de unos 10 MB cargado al abrir la pantalla. | Comprimir, cargar en segundo plano y mostrar estado de carga. |

## Decisiones abiertas
- Confirmar si Kotlin nativo es la línea oficial (la propuesta y `matriz-temaAR.txt` mencionan Flutter y Unity).
- Fijar la lista exacta de señas del MVP.
- Compilar un APK (otro equipo o GitHub Actions) para capturas reales.
