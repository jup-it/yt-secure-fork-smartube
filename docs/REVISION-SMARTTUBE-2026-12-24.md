# YT Secure para Android TV · 24 de diciembre de 2026

## Qué incluye la aplicación

La referencia previa de develop es 5cd92271f37ed34070812afbe79c56d254b9beff9e78400f5a986778b751aefe (Git SHA-256). Esta revisión conserva 32.99 (2489), minSdk 29, target 34, org.ytsecure.tv y las variantes .beta y .fdroid. La firma local es independiente. La versión declarada por SmartTube en desarrollo no identifica nuestro APK.

- smarttubetv, leanbackassistant y leanback-1.0.0 proporcionan interfaz y navegación con mando. common coordina perfiles, reproducción, búsquedas, listas, subtítulos, directos, Shorts y control remoto. MediaServiceCore obtiene medios y datos de clientes. SharedModules aporta utilidades. ExoPlayer Amazon 2.10.6 incluye las rutas DASH y SABR.
- Las cuentas se guardan fuera del respaldo en noBackupFilesDir. La exportación voluntaria puede contener datos personales. Conservar límites de restauración, validación ZIP, TLS, certificados del sistema, manifiesto protegido y separación de la ejecución JS de firmas. BotGuard y PO Token requieren pruebas reales con WebView. La simulación Node solo cubre el contrato de mensajes.
- DIAL se desactiva por defecto. Usa SSDP y HTTP 8090 en una interfaz LAN, valida subred, Host y Origin y exige permiso de emparejamiento de un uso por dos minutos. El tráfico HTTP es observable. La opción de enlace por código puede mantener el servicio activo aunque DIAL esté apagado. El cambio de esta revisión reconcilia el listener durante la vida del servicio y conserva el cierre en onDestroy.
- Original desactiva el procesador local. Cine y Nocturno son preferencias por perfil. En automático se busca una pista DRC equivalente por identidad, idioma, etiqueta, códec, canales, frecuencia y flags. DRC comprime el rango dinámico. VB realza voz, aparece identificado y se evita en automático cuando hay alternativa adecuada. La selección explícita tiene prioridad y VB sigue disponible si es la única pista. Los conjuntos ordenados conservan las variantes con bitrate idéntico. El campo 12 guarda VB y se migran las preferencias de 9, 10 y 11 campos.
- El estabilizador opera sobre PCM16 mono o estéreo con techo de muestra de −1 dBFS. Omite Shorts, túnel, passthrough, flotante, multicanal y selecciones que contengan DRC o VB. Probar HDMI, Bluetooth, 5.1, cambios de perfil, pausa y búsqueda temporal. Comprobar la sincronía y ausencia de doble compresión.
- La ventana SABR uniforme de directos representa cada inicio como inicio base más índice por duración. Conserva el último segmento inclusivo. Para 48 horas a dos segundos son 86 401 posiciones lógicas sin reservar un objeto por cada una. Las listas de duración variable mantienen su tratamiento previo. Medir RAM, pausas, DVR y arranque en TV antes de cuantificar la mejora.

## Procedencia y comparación reproducible

La importación inicial permanece fijada en [upstream.lock.json](../security/upstream.lock.json). Los parches se adaptaron selectivamente. Mantener MIT de yuliskov, contribuciones GPLv3 del proyecto y avisos por componente. Los cambios SABR citan electriceel y edgan. Revisar su procedencia por archivo antes de ampliar el alcance.

| Referencia SHA-1 | SmartTube | MediaServiceCore | SharedModules |
|---|---|---|---|
| [Beta 32.99](https://github.com/yuliskov/SmartTube/releases/tag/32.99) 17 dic y [estable 32.99s](https://github.com/yuliskov/SmartTube/releases/tag/32.99s) 18 dic | c056940aa7074b767f610992f6b4c1b0c6f49c24 | 7fb6662bf655696d34906db906a0a3f766f5d934 | 3ba376dd50714984705314680d9a28a24c06a96d |
| Importación original | f611787705c663da945f6d8184ca7b6c92cf252a | 451229f55c9ff7b602baf637661371cbd0d5eeef | 99908a9e0a310dfd99d17591bbf51edb502d6dca |
| master consultado, 33.02 (2492) sin publicación | 004262a120d95d906e7746d002360b1096e67dea | 4e0f0f40370836c3388721b7b781da6d5ece173b | 4307bd0c20928bd4c0820c7a45fbfb73ee92a248 |

Las tres bases eran ancestros de master. Diferencias acumuladas de [SmartTube](https://github.com/yuliskov/SmartTube/compare/f611787...004262a) 8 commits y 43 archivos, [MediaServiceCore](https://github.com/yuliskov/MediaServiceCore/compare/451229f...4e0f0f4) 5 y 5, [SharedModules](https://github.com/yuliskov/SharedModules/compare/99908a9...4307bd0) 1 y 1. Ambos master de módulos coincidían con los gitlinks y con el SharedModules anidado. SmartTube solo tenía master. Las ramas experiments de 2020 de MediaServiceCore (5148007fa2e5fb5312eb9d0054ca2ad98893d6c8, antepasado) y SharedModules (01eaf49c4c58a83d0e99eb7f8d360c702efe0a7e, divergente) no se incorporaron. Los tags literales beta y latest eran históricos.

## Registro de decisiones para la próxima revisión

Las referencias # corresponden a [SmartTube](https://github.com/yuliskov/SmartTube/issues), MSC a [MediaServiceCore](https://github.com/yuliskov/MediaServiceCore/issues). Los estados describen la consulta del día 24, antes de los cambios locales.

| Tema y evidencia | Decisión local | Qué verificar la próxima vez |
|---|---|---|
| 03e17e3, LiveSegmentTimeline | Adaptada en cda4827 | Comparar índices, duración desconocida y comportamiento DVR con la próxima estable. |
| [#6713](https://github.com/yuliskov/SmartTube/pull/6713) abierta | Solución propia en 914478d | Ver si se integró, probar encendido y apagado con enlace por código, Ethernet y Wi-Fi simultáneos. |
| 004262a, #6329, MSC #57 y 1ad8eb4 | Formatos en 7b47ca1 y selección en este ciclo | PR cerradas sin merge formal, contenido presente. Revisar migración antigua, #6306, #6258 y selección de variantes con igual itag. |
| 03e17e3 y 1f65878, #6515 | Aplazados fin de pista, inicialización, seeks y tiempos por cabeceras | Buscar reversiones y pruebas contra truncamiento, respuestas vacías, 4K60 y desajustes A/V. |
| 1f65878, MSC 8532d68, SharedModules 4307bd0 | Pendiente coherencia de cliente Android VR y Locale.ROOT | Validar modelo, fabricante y SDK ausentes, solicitudes TV, Android e iOS y fallback. |
| 1f65878, renovación y CDN | Aplazado | Buscar llamadas reales a setSessionRefresher, SabrInitRetryDataSource y CrawlCutDataSource. Revisar HTTPS, destinos, registros de URL y aislamiento por cuenta. La caché y límites de reintento no demuestran recuperación. |
| 35e610d, puerto 8765 | Conservar 8090 | Exigir evidencia de conflicto y comprobar URL anunciada, autoridad y clientes. |
| MSC 4e0f0f4, final=1 en cada ping largo | Excluido | Revisar si se mantuvo, efecto en privacidad y posición entre dispositivos. |
| 6ba3952 y 1f65878 revertidos por 5d8b966 y c8d25e6 | Descartados roles de subtítulos | Revisar si vuelven, PR #6272 abierta, traducción, doblaje y sincronía. |
| #6440 abierta | Aplazar precarga de Shorts | Medir tráfico, sesiones, memoria y exclusiones PCM. |
| #6624 cerrada, MSC #83 y #86 integradas, #6449 cerrada | Cubiertos paginado filtrado, límite de 50 páginas de Inicio y código de vinculación | Verificar ContinuationSkipper, detección de ciclos y vinculación real. |
| #4287 y acceso a YouTube | Sin nueva solución integrada confirmada | Comparar cuentas, búsqueda, BotGuard, PO Token, firma JS y compatibilidad de clientes. No extrapolar cambios de errores SABR al generador. |
| 011d23a y configuración de distribución | Excluidos | No importar numeración, actualizador, telemetría, binarios, secretos o firma. Revisar dependencias y licencia de cada cambio. |

En la próxima consulta comprobar las releases y tags por canal, ramas y SHA. Resolver .gitmodules y cada gitlink, comparar primero con la fila master del 24 y después con el lock y el HEAD real del fork. Usar objetos SHA-1 aislados, sin ejecutar upstream. Verificar ancestros, diffs netos, PR y reversiones. Añadir una fila fechada por decisión con evidencia del destino, estado mantenido, retirado, sustituido o pendiente, y pruebas que motivan la recomendación. Una PR cerrada o un cambio de versión por sí solos no acreditan presencia en el código publicado.

## Verificación y riesgos

Compilar el archivo Git del HEAD con JDK 17, Gradle 7.5 offline, SDK 34 y variante ststableRelease. Comprobar los 35 locks y scripts/release-scope.py antes de firmar. Mantener los controles de contenido, sin excluir símbolos productivos por contener test. Usar la identidad independiente fuera del contenedor y verificar v2, v3, certificado y alineación. Cada ciclo requiere autorización propia.

Como referencia histórica de 5cd9227, Sonar Gate OK con S9342 y S2975 justificadas localmente, MobSF 48/100 con 21 advertencias y 60 candidatos sin credencial privada confirmada, Semgrep con HTTP LAN residual y cuatro libj2v8.so fuera por tamaño, Trivy sin HIGH/CRITICAL en 113 dependencias runtime y Gitleaks sin fugas en 87 commits. No trasladar resultados a builds nuevos. Conservar la alerta externa aplazada sin reclasificarla. Véanse [alcance](../security/reviews/release-scope-370f4a5.md) y [riesgos](../security/reviews/pendientes-3900ac5.md). La distribución requiere revisión de resultados propios y validación física de reproducción, cuentas, WebView, restauración, red y audio.
