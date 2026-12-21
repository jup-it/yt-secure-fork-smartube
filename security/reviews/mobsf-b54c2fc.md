# MobSF candidate review, b54c2fc

The existing MobSF report for APK SHA-256 `ca625bd230f04b28fab2930a36fa902afeCDC7a24139ce067a50cfe50e61db70` listed 61 candidates. The earlier 62-entry report provides stable candidate numbers for the following review. Candidate 61 (a test playlist identifier) disappeared in b54c2fc, so numbering below refers to the earlier report.

The remaining 13 previously unresolved candidates were traced in the existing APK. Values are deliberately omitted.

| Previous index | Location / evidence | Disposition |
|---:|---|---|
| 44 | Cronet `.rodata`; character lookup alphabet with decimal digits, mixed hexadecimal characters, X/x and punctuation | Noncredential lookup alphabet |
| 45 | Cronet `.rodata` on both architectures; decimal sequence of 40 characters within a larger binary block; no associated class or symbol resolved | Undetermined; no credential confirmed |
| 46 | Cronet `.rodata`; decoded bytes are exactly the ordered byte table 0 through 255 | Noncredential byte lookup table |
| 47 | Cronet `.rodata`; exact decimal lookup table of 00 through 99 | Noncredential decimal lookup table |
| 48 | Cronet `.rodata`; both 16-character halves enumerate the hexadecimal alphabet | Noncredential hexadecimal lookup table |
| 49 | Cronet and J2V8 `.rodata`; exact mixed-case hexadecimal character alphabet | Noncredential hexadecimal lookup table |
| 50 | Cronet and J2V8 `.rodata`; character class for numeric parsing, including hexadecimal digits and X/x | Noncredential parsing alphabet |
| 51 | Guava `BigIntegerMath` static initializer | Mathematical constant |
| 52 | OkHttp `WebSocketProtocol.ACCEPT_MAGIC` and WebSocket handshake use | Public protocol constant |
| 53 | WorkManager `WorkDatabase_Impl.createOpenHelper` | Generated database schema identity |
| 55 | WorkManager `WorkDatabase_Impl.createOpenHelper` and `createAllTables` | Generated database schema identity |
| 57 | Cronet `ApiVersion.LAST_CHANGE` and `ImplVersion.LAST_CHANGE` | Library revision metadata |
| 59 | J2V8 `.dynstr`; substring of 11 dynamic symbols on each architecture | Native symbol metadata |

Twelve candidates have a concrete noncredential context. Index 45 remains undetermined and requires provenance review of the pinned Cronet native library; it is a static binary sequence and its purpose has not been proven. No private credential was confirmed. The other previously classified candidates remain unchanged.

The verification used the existing MobSF report and local inspection of the existing APK only. It did not run a new DevSecOps scan, trust or modify candidate values, suppress rules, or replace pinned third-party libraries. Gitleaks remained at zero in the previous authorized report.
