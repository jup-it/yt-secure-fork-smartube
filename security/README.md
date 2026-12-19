# Security gates

The upstream candidate is untrusted until reviewed. Never execute upstream Gradle scripts on a workstation with production keys or credentials. Use an isolated disposable environment with restricted network and no signing secrets. Verify the Gradle wrapper and dependencies independently before invoking it.

Required evidence per release: source commit and submodule SHAs; reviewed dependency verification metadata; SBOM; SAST/SCA/secret-scan reports; merged Android manifest; inventory of APK native libraries and hashes; dynamic network tests; manual review; APK signature and SHA-256. Signing happens separately after review. No claim of security solely from passing scanners.

The import script creates only a local branch; no automatic push, merge, submodule execution, or build. The existing main branch remains unchanged.

The development APK is a locally signed release-variant test build. Android TV playback and dependency findings still require review before publication. Gradle-generated verification metadata is candidate evidence until its artifact checksums are independently reviewed.
