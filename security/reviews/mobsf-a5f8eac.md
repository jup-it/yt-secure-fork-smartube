# MobSF candidate review for a5f8eac

The signed APK SHA-256 is `71ff429ac2ba0d7255ca6aae2463e200ec18a7ddbd86c34a2df3b8334844672a`.
MobSF 4.7.1 listed the same 61 ordered entries as a43babc. Numbers below
are one-based within a5f8eac only. Never use an index alone across builds.

| Entries | Provenance and action |
|---|---|
| 1–43 | All 43 name/value pairs map to 14 compiled Android string resources in the APK resource table, including translated labels, prompts and preference identifiers. Preserve localization and preference keys. |
| 44, 46–50 | Native lookup tables and character alphabets. See the [earlier review](mobsf-b54c2fc.md). |
| 45 | Decimal slice of a repeated Base64 alphabet in Cronet. Evidence below resolves the earlier unknown. |
| 51–53, 55, 57, 59 | Guava arithmetic constant, WebSocket protocol constant, WorkManager schema identities, Cronet revision and J2V8 symbol metadata. See the earlier review. |
| 54 | BrowseApiHelper liked-music continuation parameter. Used for navigation. Its presence alone does not establish account access. |
| 56, 60 | DASH/HLS DRM system identifiers used for format selection. |
| 58 | Example inside the snapshot documentation in po_token2.html. Remove the example from the packaged asset while retaining the function and its contract. |
| 61 | Substring of an input to the local checkSigData probe in BasePlayerDataExtractor. Preserve the functional check. |

## Evidence for entry 45

In the pinned Cronet 105.5195.68 library, generate the standard Base64
alphabet in order, repeating each character four times. The complete
256-byte sequence matches at file offsets 703256 (arm64-v8a) and 490640
(armeabi-v7a). The reported decimal sequence is exactly bytes [208,248)
of that table on both ABIs. The previous build verification also matched
both native binaries byte for byte against the pinned AAR.

The review compared existing reports, the signed artifact and local sources
without testing any value against a service. No private credential was
confirmed. Resource names and code context cannot establish the absence
of other credentials or resolve a separate external alert. Verify the new
candidate count only in the next authorized report.
