# YT Secure

Proyecto experimental de endurecimiento de SmartTube para Android TV. No hay APK aprobado todavía.

## Inicio

Desde un clon limpio en Windows, con Git y PowerShell:

```powershell
git switch develop
.\scripts\import-upstream.ps1
```

El script importa el historial a una rama local sin ejecutar código upstream. Consulta `security/upstream.lock.json` para la referencia fijada y `docs/BASELINE.md` para hallazgos pendientes.

## Licencias

El archivo LICENSE existente (GPLv3) se conserva para las contribuciones propias, sujeto a revisión. El código upstream mantiene sus avisos y licencia MIT según el commit seleccionado; copia en `licenses/SmartTube-MIT.txt`. Los componentes de terceros conservan sus propias licencias. No se afirma que todas las dependencias estén auditadas.

## Seguridad

Consulta `security/README.md` y `docs/ROADMAP.md`. No almacenar claves de firma en GitHub ni desactivar Play Protect.
