# CI/CD — Build, Assinatura e Publicação de APK (GitHub Releases)

O repositório inclui dois workflows em `.github/workflows/`:

1. **`ci.yml`** (`push` em `main`/`master` e `pull_request`):
   - Executa todos os testes unitários e Robolectric (`./gradlew :app:testDebugUnitTest`).
   - Compila o APK de debug (`./gradlew :app:assembleDebug`).

2. **`release-apk.yml`** (`push` de tag `v*` ou execução manual `workflow_dispatch`):
   - Roda a suíte de testes antes de empacotar.
   - Decodifica o keystore de release a partir do GitHub Secret e injeta `KEYSTORE_PATH`, `STORE_PASSWORD` e `KEY_PASSWORD` usados por `app/build.gradle.kts` (`signingConfigs.release`, alias `upload`).
   - Compila e assina o APK (`./gradlew :app:assembleRelease`).
   - Verifica a assinatura com `apksigner verify` e gera checksum `.sha256`.
   - Cria a Release no GitHub anexando `precos-ao-vivo-<tag>.apk` e `precos-ao-vivo-<tag>.apk.sha256`.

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

3. No repositório do GitHub, acesse **Settings → Secrets and variables → Actions** e crie os 3 secrets:
   - `RELEASE_KEYSTORE_BASE64`: conteúdo Base64 do `my-upload-key.jks`
   - `STORE_PASSWORD`: senha do keystore
   - `KEY_PASSWORD`: senha da chave `upload`

4. Para publicar uma release automaticamente:
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```
   Ou execute manualmente pela aba **Actions → Build, Sign & Publish Release APK → Run workflow**.
