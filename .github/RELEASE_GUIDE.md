# HashtagCMS Java — Release & Deployment Guide

This guide documents the Continuous Integration, artifact signing, repository distribution, and Go-To-Market (GTM) deployment strategy for HashtagCMS Java.

---

## 1. Architecture & GTM Distribution Strategy

HashtagCMS Java is open source (Apache 2.0). The primary distribution channel is Maven Central (Option B); GitHub Packages (Option A) remains available for snapshots or private mirrors.

### Option A: GitHub Packages
* **Target:** `https://maven.pkg.github.com/hashtagcms/hashtagcms-java`
* **Audience:** Snapshot builds, private mirrors, internal teams.
* **Access Control:** Requires a GitHub PAT or deploy token with `read:packages` permission.
* **Config in `pom.xml`:**
  ```xml
  <hashtagcms.releases.id>hashtagcms-releases</hashtagcms.releases.id>
  <hashtagcms.releases.url>https://maven.pkg.github.com/hashtagcms/hashtagcms-java</hashtagcms.releases.url>
  ```

### Option B: Public Registry (Maven Central / Sonatype OSSRH) — **Default Strategy**
* **Target:** `https://oss.sonatype.org` or Central Portal
* **Audience:** Everyone.
* **Access Control:** Publicly accessible.
* **Requirements:** Strict Sonatype rules: signed with GPG key registered with keyserver, `-sources` and `-javadoc` jars for every published artifact.
* **Config override in CI or settings.xml:**
  ```bash
  mvn -Prelease clean deploy \
    -Dhashtagcms.releases.id=central \
    -Dhashtagcms.releases.url=https://s01.oss.sonatype.org/service/local/staging/deploy/maven2/
  ```

---

## 2. GitHub Actions Workflows

Two workflows are configured in `.github/workflows/`:

1. **`ci.yml` (Continuous Integration):**
   - Triggers on every push and pull request to `main`, `master`, and `with_javel`.
   - Compiles all 11 modules with Java 21 and Node.js 20.
   - Runs full unit and integration tests (`mvn clean verify`).

2. **`release.yml` (Automated Release & Deploy):**
   - Triggers on tag pushes matching `v*` (e.g., `git tag v1.0.0 && git push origin v1.0.0`) or via manual `workflow_dispatch`.
   - Automatically synchronizes reactor POM versions across all 11 modules using `versions-maven-plugin` (`v1.0.0` -> POM version `1.0.0`).
   - Supports manual `workflow_dispatch` with an optional explicit `version` parameter and a `dry_run` flag (runs `verify` and signing without uploading).
   - Generates dynamic `~/.m2/settings.xml` with server credentials mapped to GitHub environment secrets.
   - Imports GPG signing keys and executes `mvn -B clean deploy -Prelease -DskipTests`.
   - Reference consumer app (`examples/consumer-app`) has `<maven.deploy.skip>true</maven.deploy.skip>` configured to prevent leaking demo code to artifact registries.
   - Generates GitHub Release notes and attaches release binaries (executable bundle jars).

---

## 3. Required GitHub Secrets

To enable automated release deployment in GitHub Actions, configure the following repository secrets:

| Secret Name | Description | Required For |
|---|---|---|
| `GITHUB_TOKEN` | Automatically provided by GitHub Actions for GitHub Packages | GitHub Packages Deploy |
| `GPG_PRIVATE_KEY` | ASCII-armored private GPG key (`gpg --armor --export-secret-keys <KEY-ID>`) | Artifact Signing |
| `GPG_PASSPHRASE` | Passphrase for the private GPG key | Artifact Signing |
| `OSSRH_USERNAME` | Sonatype / Maven Central account username | Maven Central (Option B) |
| `OSSRH_PASSWORD` | Sonatype / Maven Central user token / password | Maven Central (Option B) |

---

## 4. Local Developer Deployment & Dry-Run

### A. Performing a Local Dry-Run (Verification Only)
To test signing, javadoc, and sources jar generation without publishing:
```bash
mvn clean verify -Prelease -Dgpg.skip=true -DskipTests
```

### B. Publishing Locally
To publish artifacts directly from a local machine:

1. Configure `~/.m2/settings.xml`:
   ```xml
   <settings>
     <servers>
       <server>
         <id>hashtagcms-releases</id>
         <username>your-github-username</username>
         <password>your-github-personal-access-token</password>
       </server>
     </servers>
     <profiles>
       <profile>
         <id>gpg</id>
         <properties>
           <gpg.keyname>your-key-id</gpg.keyname>
           <gpg.passphrase>your-passphrase</gpg.passphrase>
         </properties>
       </profile>
     </profiles>
   </settings>
   ```

2. Set target release version across reactor:
   ```bash
   mvn versions:set -DnewVersion=1.0.0 -DgenerateBackupPoms=false
   ```

3. Execute release deploy:
   ```bash
   mvn -Prelease clean deploy -DskipTests
   ```

4. Revert to next SNAPSHOT for development:
   ```bash
   mvn versions:set -DnewVersion=1.0.1-SNAPSHOT -DgenerateBackupPoms=false
   ```
