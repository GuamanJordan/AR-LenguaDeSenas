# Análisis del front (interfaz, navegación y AR)

## Pantallas actuales (reconstruidas del código)
| Inicio | Sordo a Oyente | Oyente a Sordo | Diccionario |
|---|---|---|---|
| ![](img/m2_a-home.png) | ![](img/m2_a-s2t.png) | ![](img/m2_a-t2s.png) | ![](img/m2_a-dic.png) |

## Hallazgos priorizados
| # | Hallazgo y ubicación | Prioridad |
|---|---|---|
| F1 | **Navegación por texto, sin barra inferior.** `MainActivity` alterna pantallas con un `String`. `SettingsScreen` existe pero ninguna ruta llega a ella. | Alta |
| F2 | **El avatar es una mano procedural** (`Hand3DRenderer`, `Hand3DMesh`). La pantalla Oyente a Sordo no usa cámara ni anclaje a planos, así que todavía no es AR. | Alta |
| F3 | **Oyente a Sordo no traduce frases.** El texto solo se pasa a mayúsculas (`activeGloss = text.uppercase()`). | Alta |
| F4 | **Pantalla de reconocimiento sobrecargada.** Entrenar, Test, cámara, volver, tarjeta 3D, resultado y TTS compiten por el espacio; las herramientas del equipo están a la vista del usuario final. | Alta |
| F5 | **Texto de 9 a 12 sp** en etiquetas clave. Contradice los criterios de `docs/WCAG_ACCESSIBILITY.md`. | Alta |
| F6 | **Estado engañoso.** Se muestra «Certeza 85%» antes de detectar nada (valor inicial fijo). | Media |
| F7 | **Diccionario estático.** Lista escrita en el código, sin búsqueda ni vista de la seña. Errores como «BANO» por «BAÑO». | Media |
| F8 | **Colores y emojis escritos a mano** en lugar de usar el tema y un set de iconos. | Media |
| F9 | **Ajustes sin efecto.** Los interruptores son estado local; no se guardan ni cambian el comportamiento. | Media |
| F10 | **Inicio sin jerarquía.** Tres botones iguales, sin iconos ni descripción. | Baja |

## Auditoría de funcionalidad (según el código, no probada en dispositivo)
| Elemento | Estado | Detalle |
|---|---|---|
| Inicio: 3 botones | Funciona | Navegan a sus pantallas. |
| Ajustes | No accesible | Sin ruta de entrada; no guarda valores. |
| Sordo a Oyente: cámara, cambiar cámara, Entrenar, Test | Funciona | Dependen del modelo (ver B1 en `ANALISIS_BACK.md`). |
| Sordo a Oyente: leer en voz alta | Funciona | Usa `TextToSpeechHelper`. |
| Oyente a Sordo: escribir y enviar | Parcial | Solo anima si coincide con una seña conocida; el renderer compara por fragmentos de texto (p. ej. «SI», «NO» dentro de otras palabras). |
| Oyente a Sordo: micrófono | No funciona | `onStartVoice` está vacío; `SpeechRecognizerHelper` no se usa. |
| Oyente a Sordo: repetir | No funciona | Reasigna el mismo valor y no reinicia la animación. |
| Oyente a Sordo: pausa y velocidad | Probable | Actualizan el estado del renderer; falta comprobar en dispositivo. |
| Diccionario: tocar una seña | No hace nada | Las tarjetas no son interactivas. |
| Historial de interacciones | No se guarda | `saveInteraction` nunca se invoca. |

## Propuesta de diseño
Mismo lenguaje de la app (fondo `#121212`, acento `#64B5F6`, verde azulado como secundario), con superficies planas, bordes finos, iconos de trazo fino (Lucide) y sin emojis.

| Inicio | Signar a texto | Escribir a señas | Diccionario | Ajustes |
|---|---|---|---|---|
| ![](img/m2_n-home.png) | ![](img/m2_n-s2t.png) | ![](img/m2_n-t2s.png) | ![](img/m2_n-dic.png) | ![](img/m2_n-set.png) |

## Modelo 3D de referencia
Capturas reales de `selector-modelos-3d`: ![](img/selector_1.png) ![](img/selector_manos.png) ![](img/selector_compare.png)
