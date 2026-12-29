# CI/CD — Build, Assinatura e Publicação de APK (GitHub Releases)

O repositório inclui dois workflows em `.github/workflows/`:

1. **`ci.yml`** (`pull_request` em `main`/`master` e `workflow_dispatch`):
   - Executa todos os testes unitários e Robolectric (`./gradlew :app:testDebugUnitTest`).
   - Compila o APK de debug (`./gradlew :app:assembleDebug`).

2. **`release-apk.yml`** (`push` em `main`/`master`, `push` de tag `v*` ou execução manual `workflow_dispatch`):
   - Roda a suíte de testes antes de empacotar.
   - Injeta `GOOGLE_MAPS_API_KEY` em `.env` caso o secret exista no GitHub.
   - Decodifica o keystore de release a partir do GitHub Secret (ou gera keystore temporário de CI caso os secrets ainda não estejam configurados) e injeta `KEYSTORE_PATH`, `STORE_PASSWORD` e `KEY_PASSWORD` usados por `app/build.gradle.kts` (`signingConfigs.release`, alias `upload`).
   - Compila os APKs **Debug** e **Release assinado** (`./gradlew :app:assembleDebug :app:assembleRelease`).
   - Verifica as assinaturas com `apksigner verify` e gera checksums `.sha256`.
   - Cria automaticamente a **GitHub Release** com os APKs prontos para download (`precos-ao-vivo-<tag>-release.apk` e `precos-ao-vivo-<tag>-debug.apk`).

## Configuração dos Secrets no GitHub

1. Gere o keystore de upload (obrigatório usar `-alias upload`, conforme `app/build.gradle.kts`):
   ```bash
   keytool -genkeypair -v \
     -keystore my-upload-key.jks \
     -alias upload \
     -keyalg RSA -keysize 2048 -validity 10000
   ```

2. Converta o keystore para Base64:
   ```bash
   base64 -w 0 my-upload-key.jks
   ```

3. No repositório do GitHub, acesse **Settings → Secrets and variables → Actions** e configure:
   - `RELEASE_KEYSTORE_BASE64`: conteúdo Base64 do `my-upload-key.jks`
   - `STORE_PASSWORD`: senha do keystore
   - `KEY_PASSWORD`: senha da chave `upload`
   - `GOOGLE_MAPS_API_KEY` (opcional): chave da Google Places API para matching de comércios no APK gerado pelo CI

4. Como baixar o APK:
   - A cada `push` em `main`/`master`, ou ao criar uma tag `v*` (`git tag v1.0.0 && git push origin v1.0.0`), acesse a aba **Releases** do repositório no GitHub e baixe o `.apk` diretamente.
   - Também é possível disparar manualmente em **Actions → Build, Sign & Publish APK Release → Run workflow**.
