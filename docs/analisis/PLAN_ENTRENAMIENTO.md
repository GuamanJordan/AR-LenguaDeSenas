# Plan de implementación: entrenamiento confiable y medible (fase de pruebas)

Corresponde al **bloque 5** de [`PLAN_EJECUCION.md`](PLAN_EJECUCION.md): datos reales y medición del reconocimiento Sordo → Oyente.

## Por qué
El canal Oyente → Sordo ya funciona de punta a punta. El canal Sordo → Oyente reconoce y lee en voz alta, pero hoy no se puede confiar en lo que reconoce:

| # | Problema | Dónde |
|---|---|---|
| P1 | El modelo base se entrenó con datos aleatorios, no con señas reales. | `ai_engine/training/train_lsec_nn.py` (`np.random`) |
| P2 | Las grabaciones de Entrenar se borran después de calibrar; no queda un conjunto de datos. | `LsecTrainingManager.currentSamples` |
| P3 | Cada calibración entrena con una sola seña y la red «olvida» las demás. | `LsecNeuralClassifier.fineTuneOnSamples` |
| P4 | No se mide nada: la meta de 85 % de precisión y 150 ms no tiene evidencia. | — |
| P5 | Entrenar está escondido: hay que activar Ajustes → Herramientas del equipo y luego buscar una etiqueta pequeña en la cámara. | `SettingsScreen`, `SignToTextScreen` |

## Alcance
**Entra:** guardar las grabaciones, entrenar con todas las señas a la vez, medir precisión y latencia, una pantalla de entrenamiento clara y marcada como fase de pruebas, y pruebas automáticas que no necesitan teléfono.

**No entra:** reconocer el movimiento de la seña (secuencias de cuadros), ARCore, dactilología ni ampliar el vocabulario de 14 señas. El reconocimiento de movimiento sería la mejora siguiente, cuando los números muestren qué señas se confunden.

## Cómo queda para quien lo usa
Ajustes tendrá una sección **«Fase de pruebas»** con el botón **«Laboratorio de entrenamiento»** y la etiqueta *Experimental*. Abre una pantalla propia con tres pasos:

1. **Grabar.** Las 14 señas en una cuadrícula, cada una con su avance (por ejemplo, «3 de 5 grabaciones») y una marca cuando está completa. Al tocar una seña se ve la guía, la cuenta regresiva y la grabación de 5 segundos, como hoy. Al terminar: **Guardar** o **Descartar**.
2. **Entrenar.** Un botón «Entrenar con todas las señas», activo cuando cada seña tiene el mínimo de grabaciones. Muestra el progreso y, al terminar, la precisión obtenida. También habrá **«Volver al modelo original»**.
3. **Resultados.** Precisión total, precisión por seña en barras, las confusiones más frecuentes (por ejemplo, «HOLA se confunde con CHAO 30 %») y la latencia medida. Un botón exporta los datos y el informe.

El acceso rápido «Entrenar» de la cámara se mantiene para el equipo y lleva a la misma pantalla.

## Trabajo técnico
| Fase | Qué se hace | Resuelve |
|---|---|---|
| **1. Guardar muestras** | Nueva clase `LsecSampleStore`: guarda cada grabación en el teléfono (seña, fecha, cuadros con sus 128 valores). Permite contar, borrar y exportar en CSV compatible con `ai_engine`. | P2 |
| **2. Entrenar con todo** | `trainOnDataset()` en el clasificador: entrena con las muestras de las 14 señas mezcladas y balanceadas, en segundo plano con progreso. Se conserva el modelo de fábrica para poder volver a él. | P1, P3 |
| **3. Medir** | Separar grabaciones completas para evaluar (no cuadros sueltos, porque los cuadros de una misma grabación son casi iguales y la precisión saldría inflada). Calcular precisión por seña y matriz de confusión. Medir la latencia real de MediaPipe más la red durante el reconocimiento (promedio y p95). | P4 |
| **4. Pantalla** | Laboratorio de entrenamiento descrito arriba, con el tema y los íconos del rediseño. Entrada desde Ajustes → Fase de pruebas. | P5 |
| **5. Pruebas automáticas** | Pruebas en la computadora (sin teléfono): guardar y leer muestras, separación por grabación, que entrenar con datos de prueba bien separados supere el 90 % sin olvidar clases, y que las métricas y la matriz se calculen bien. Para esto, el clasificador podrá cargar pesos sin depender de Android. | Confianza en el código |

Cada fase es un commit en la rama `feat/entrenamiento-pruebas`. Al final se compila y se corren las pruebas en esta computadora.

## Fase de pruebas en el teléfono
La computadora no puede grabar señas reales: hace falta la cámara y MediaPipe. Se usará el teléfono de un compañero que soporte la librería (Mesías ya probó la cámara RA en el suyo).

**Protocolo sugerido** (unos 40 minutos):
1. Instalar el APK y activar Ajustes → Fase de pruebas.
2. Grabar las 14 señas, **5 grabaciones de 5 segundos cada una**, con buena luz y la mano completa en el cuadro. Si es posible, que graben dos personas distintas.
3. Entrenar con todas las señas.
4. Abrir Resultados, tomar captura y exportar los datos.
5. Hacer cada seña 3 veces en la pantalla normal de reconocimiento y anotar si acierta.

Con eso habrá números reales para el informe y sabremos qué señas fallan.

## Riesgos
- **Señas con movimiento.** El clasificador mira una sola foto de la mano. HOLA, CHAO o GRACIAS pueden confundirse entre sí; los resultados lo mostrarán y justificarán la siguiente mejora.
- **Pocas personas.** Si graba una sola persona, el modelo aprende su forma de signar y puede fallar con otras.
- **Teléfonos lentos.** Entrenar con todas las muestras puede tardar; se hará en segundo plano con progreso visible.

## Criterios para dar la fase por cumplida
- Las grabaciones siguen ahí al cerrar y abrir la app.
- Entrenar una seña nueva no empeora el reconocimiento de las demás.
- La pantalla muestra precisión por seña, confusiones y latencia, y se pueden exportar.
- Compila y pasan todas las pruebas automáticas.
- El equipo puede llegar a Entrenar sin que nadie le explique dónde está.
