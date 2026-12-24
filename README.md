# YT Secure

Proyecto experimental de endurecimiento de SmartTube para Android TV. No hay APK aprobado todavía.

## Referencia técnica y seguimiento de SmartTube

La aplicación estable de desarrollo usa el paquete org.ytsecure.tv, versión 32.99 (2489), con target 34. Las variantes beta y F-Droid tienen identidades separadas. El APK de validación se firma por separado. La prueba en TV y la aprobación de distribución siguen pendientes.

Consulta la [ficha funcional, técnica y comparativa de diciembre de 2026](docs/REVISION-SMARTTUBE-2026-12-24.md) antes de actualizar el código original. El roadmap y la línea base describen fases históricas.

## Inicio

El código upstream está integrado en `develop` con las revisiones fijadas en `security/upstream.lock.json`.

Requisitos: JDK 17, Android SDK 34, Build Tools 30.0.3 y NDK 21.0.6113669. La aplicación requiere Android 10 (API 29) como mínimo.

```powershell
.\gradlew.bat :smarttubetv:assembleStstableRelease
```

El APK de variante release se genera en `smarttubetv/build/outputs/apk/ststable/release/`. Se firma por separado con una clave local. El pipeline en develop genera un certificado efímero para el análisis y ejecuta las comprobaciones sin claves de producción. Los identificadores de cliente upstream requieren variables locales `YT_API_KEY_1` a `YT_API_KEY_4` si la funcionalidad correspondiente las necesita.


## Licencias

El archivo LICENSE existente (GPLv3) se conserva para las contribuciones propias, sujeto a revisión. El código upstream mantiene sus avisos y licencia MIT según el commit seleccionado; copia en `licenses/SmartTube-MIT.txt`. Los componentes de terceros conservan sus propias licencias. No se afirma que todas las dependencias estén auditadas.

## Seguridad

Consulta `security/README.md` y `docs/ROADMAP.md`. No almacenar claves de firma en GitHub ni desactivar Play Protect.
