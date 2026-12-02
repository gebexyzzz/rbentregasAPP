# Aplicativo Android

Fonte Kotlin com CameraX, OCR local ML Kit, integração Waze, confirmação de entregas e serviço de GPS em primeiro plano. Ainda **não foi compilado** e **não há APK**. O ambiente utilizado não inclui Android SDK, Gradle ou aparelho Android.

Para compilar após implantar a API HTTPS: abrir esta pasta no Android Studio, instalar SDK 36, configurar `rbApiBase` no Gradle do usuário fora do Git ou passar `-PrbApiBase=https://seu-dominio`, então executar `:app:assembleDebug`. Para distribuir, assinar build de release e testar permissões, scanner, câmera, tela bloqueada, Waze e rede em Android real. O arquivo de assinatura não pertence ao repositório.

A versão inicial precisa de conexão para salvar comprovantes e leituras. A captura atual da foto usa um preview da câmera; substituir por captura de resolução plena e fila offline criptografada antes da operação real.

A verificação automatizada compila um APK de desenvolvimento com `https://example.invalid`; essa compilação verifica o código e não libera o aplicativo para uso operacional.
