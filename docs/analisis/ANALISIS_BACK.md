# Análisis del back (IA, datos y lógica)

| # | Hallazgo y ubicación | Prioridad |
|---|---|---|
| B1 | **El clasificador parece entrenado con datos sintéticos.** `ai_engine/training/train_lsec_nn.py` genera landmarks con `np.random` y `ai_engine/assets/generate_mock_model.py` entrena con datos aleatorios. Salvo que los pesos se hayan reentrenado con capturas reales (la app tiene un modo Entrenar), no hay evidencia en el repo de la precisión real. | Alta |
| B2 | **Capa de dominio y datos sin conectar a la UI.** `TranslateTextToLsecUseCase`, `RecognizeSignUseCase`, `SpeechRecognizerHelper` y `saveInteraction` no se usan desde las pantallas. Room existe pero nada lo consulta. | Alta |
| B3 | **Vocabulario no unificado.** Acotarlo es una decisión del equipo (calidad antes que cantidad; hoy unas 10 señas, la app lista 14). Falta una lista única: Android reconoce 14 saludos, `ai_engine/config.py` define 13 clases estáticas y 12 dinámicas, y la base de datos siembra letras y números. | Alta |
| B4 | **Gramática LSEC solo en Python.** `core_logic/gloss_mapper.py` y `grammar_rule_engine.py` reordenan el español a glosas, pero la app solo hace una búsqueda de texto. Las glosas no coinciden entre ambos lados («BUENO DIA» frente a «BUENOS DÍAS»). | Alta |
| B5 | **Dos clasificadores en paralelo.** `LsecNeuralClassifier` (pesos en `.bin`, entrada de 128 valores) y `TFLiteClassifier` (sin uso); Python define entradas de 63 y 126 valores. | Media |
| B6 | **Clips de animación inexistentes.** La base de datos referencia nombres como `sign_dact_a` que la app no tiene. | Media |
| B7 | **El CI no ejecuta pruebas.** `ci_pipelines/android_ci.yml` solo imprime un mensaje; las pruebas de `LandmarkNormalizer` y `TemporalVotingBuffer` no se corren. | Media |
| B8 | **Métricas sin medir.** La meta de 150 ms y 85% de precisión no tiene medición ni conjunto de evaluación real. | Media |
| B9 | **Validación lingüística pendiente.** No hay evidencia de revisión de las señas por personas sordas o intérpretes, que la propuesta exige. | Media |

## A favor (conservar)
Arquitectura limpia, votación temporal para suavizar resultados, modo de entrenamiento en el dispositivo y un esquema de base de datos bien pensado.
