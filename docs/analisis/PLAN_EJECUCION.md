# Plan de ejecución: el trabajo de tres personas, hecho por dos

Reparto: **Claude** escribe el código, las pruebas y los documentos. **Denise** prueba en el teléfono, aporta decisiones y datos reales, y revisa cada cambio. Se trabaja en bloques pequeños para gastar pocos tokens y dejar presupuesto para la documentación final.

## Lo que solo puede hacer Denise
- Dar acceso de escritura al repositorio (o crear un fork) y pasar nombre y correo de GitHub para que los commits salgan a su nombre, sin coautor.
- Confirmar la lista exacta de las 10 señas.
- Instalar y probar el APK en un teléfono y enviar capturas o video.
- Grabar las señas reales con el modo Entrenar.
- Revisar con una persona sorda o un intérprete, si es posible.

## Regla de trabajo
Claude no puede compilar Android en su entorno. Por eso el CI de GitHub (bloque 0) compila y corre las pruebas en cada cambio; si falla, se corrige con el error a la vista. Cada bloque es una rama y un PR pequeño.

## Bloques
| # | Bloque | Qué se entrega | Quién | Costo |
|---|---|---|---|---|
| 0 | **Base de trabajo** | Acceso al repo, identidad de commits, CI que compila (`assembleDebug`) y corre las pruebas existentes | Denise (acceso) + Claude (CI) | Bajo |
| 1 | **Vocabulario único** | Una lista de 10 señas usada por IA, base de datos, UI y avatar; ortografía corregida (BAÑO); diccionario leyendo de Room | Claude | Medio |
| 2 | **Navegación, tema y Ajustes** | Barra inferior, tema unificado, tamaños mínimos de 14 sp, Ajustes accesible y guardado | Claude | Medio |
| 3 | **Que todo funcione** | Micrófono, repetir, diccionario que muestra la seña al tocar, coincidencia exacta de señas, historial guardado, lectura automática en voz alta según Ajustes | Claude | Medio |
| 4 | **Frase a secuencia** | Traducción simple en Kotlin (quitar palabras vacías y buscar en el diccionario) y reproducción en secuencia con la mano actual | Claude | Medio |
| 5 | **Datos reales y medición** | Protocolo de captura con el modo Entrenar, reentrenamiento, unificación a un solo clasificador y medición de latencia y precisión | Denise (grabar) + Claude (protocolo y script) | Medio |
| 6 | **Pantalla de reconocimiento limpia** | Estado de mano, seña, certeza real e historial; Entrenar y Test movidos a «Herramientas del equipo» | Claude | Bajo |
| 7 | **Cierre** | APK probado, capturas reales para el informe, actualización de `docs/analisis` | Denise + Claude | Bajo |
| Extra | **Avatar 3D completo** | Carga del `.glb` de cinco dedos con Sceneview y animaciones portadas | Claude, solo si sobra presupuesto | Alto |

Orden recomendado: 0, 1, 3, 2, 4, 5, 6, 7. Los bloques 1 y 3 dan lo más visible (que todo funcione) con menos trabajo.

## Cómo ahorrar tokens
- Un bloque por conversación corta, con el enlace a este plan.
- Ediciones puntuales en lugar de reescribir archivos.
- No volver a leer todo el repo: los hallazgos ya están en `ANALISIS_FRONT.md` y `ANALISIS_BACK.md`.
- Dejar rendimiento, más vocabulario y validación con personas sordas como trabajo futuro (ver `PLAN_PROXIMA_ENTREGA.md`).

## Riesgos
- Sin compilar localmente, cada error aparece recién en el CI; por eso el bloque 0 va primero.
- Si los datos reales dan poca precisión con 10 señas, se ajusta el vocabulario o se capturan más repeticiones antes de tocar el modelo.
- El modelo 3D completo puede no entrar; la entrega no debe depender de él.
