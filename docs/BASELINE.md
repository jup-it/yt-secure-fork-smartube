# Baseline de seguridad — 2026-12-19

Referencia candidata: [SmartTube f611787](https://github.com/yuliskov/SmartTube/commit/f611787705c663da945f6d8184ca7b6c92cf252a), versión declarada 32.99 (2489). Commit sin firma verificada. No aprobado para distribución.

## Hallazgos por inspección parcial
| ID | Evidencia | Acción |
|---|---|---|
| B01 | settings.gradle prioriza directorios hermanos SharedModules y MediaServiceCore | Resolver únicamente submódulos internos fijados |
| B02 | Gradle wrapper 7.5 sin distributionSha256Sum | Verificar wrapper JAR y distribución por fuentes independientes |
| B03 | AGP 7.4.2; JitPack y jcenter en configuraciones | Inventariar repositorios y dependencias; evaluar migración |
| B04 | smarttubetv/build.gradle incluye Crashlytics en beta y stable | Auditar y retirar componentes no necesarios |
| B05 | Manifest principal permite cleartext y backup | Deshabilitar por defecto y probar compatibilidad |
| B06 | Permisos micrófono y multicast; actividades exportadas | Revisar necesidad e intents externos; inspeccionar manifest fusionado |
| B07 | IDs distintos por flavor, autoridades relacionadas | Revisar todos los IDs y autoridades antes de renombrar |
| B08 | BuildConfig TIMESTAMP usa reloj actual | Eliminar variabilidad para estudiar reproducibilidad |
| B09 | Dos submódulos Git y reproductor ExoPlayer incorporado | Auditar también código transitivo y binarios |
| B10 | Release y debug pueden compartir keystore | Separar firma de pruebas y producción |

El LICENSE del repositorio destino es GPLv3; upstream en el commit candidato declara MIT. Conservar avisos MIT y verificar licencias por archivo y dependencias antes de distribuir. No se ha realizado auditoría completa, compilación ni pruebas dinámicas.

## Referencias
- https://github.com/yuliskov/SmartTube/blob/f611787705c663da945f6d8184ca7b6c92cf252a/settings.gradle
- https://github.com/yuliskov/SmartTube/blob/f611787705c663da945f6d8184ca7b6c92cf252a/smarttubetv/build.gradle
- https://github.com/yuliskov/SmartTube/blob/f611787705c663da945f6d8184ca7b6c92cf252a/smarttubetv/src/main/AndroidManifest.xml
