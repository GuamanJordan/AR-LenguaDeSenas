# Cambios implementados (bloques 1, 3, 4 y parte del 2 y 6)

**Estado: escritos pero sin compilar ni probar.** No hay compilador de Kotlin ni SDK de Android en el entorno donde se escribieron. Antes de unirlos hay que compilar (`./gradlew assembleDebug testDebugUnitTest`) y probar en un teléfono.

| Hallazgo | Cambio |
|---|---|
| B3 vocabulario único | Nuevo `domain/model/LsecVocabulary.kt` con las 14 señas del clasificador actual. Lo usan el avatar, el diccionario, los chips y la lista de prueba. No se tocó el modelo ni sus pesos. |
| B4 frase a señas | `LsecVocabulary.translate()` convierte una frase en una secuencia (expresiones largas primero, palabras vacías omitidas) y avisa de las palabras sin seña. Pruebas en `LsecVocabularyTest.kt`. |
| F3 / F-0 micrófono | `TextToSignArScreen` pide el permiso, usa `SpeechRecognizerHelper` y traduce lo dictado. Mensajes visibles si no hay permiso, no se entiende o el teléfono no tiene dictado. |
| F-0 repetir | Reinicia la secuencia completa desde la primera seña. |
| F2 secuencia | El avatar reproduce las señas una tras otra, con pausa y velocidad; cada seña reinicia su animación (`Hand3DRenderer.restart()`). |
| F-0 coincidencia exacta | El renderer ya no usa `contains`: «SI» o «NO» dentro de otra palabra no disparan señas equivocadas. |
| F7 diccionario | Búsqueda; al tocar una seña se abre su vista 3D con Repetir y Escuchar. |
| F1 / F9 Ajustes | Nueva entrada «4. Ajustes» en Inicio; `SettingsStore` guarda los valores. Se eliminó el interruptor de alto contraste porque no hacía nada. |
| F9 efecto real | Vibración y lectura automática al reconocer una seña. |
| F4 / F6 reconocimiento | Entrenar y Test solo se ven con «Herramientas del equipo». La certeza ya no aparece hasta que se detecta una mano. |

## Pendiente de esta lista
- Historial de interacciones (`saveInteraction`) y diccionario leyendo de Room.
- Barra de navegación inferior, tema unificado y tamaños de texto.
- Datos reales y medición (bloque 5), CI que compile (bloque 0), avatar 3D completo.
- Las señas que no están en el vocabulario (por ejemplo, un nombre propio) se informan en pantalla pero no se deletrean.
