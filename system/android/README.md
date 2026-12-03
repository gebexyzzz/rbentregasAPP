# Aplicativo Android

Fonte Kotlin com CameraX, OCR local ML Kit, integração Waze, serviços e avisos atribuídos, comunicação interna, confirmação de entregas e serviço de GPS em primeiro plano. Ainda **não foi compilado** e **não há APK**. O ambiente utilizado não inclui Android SDK, Gradle ou aparelho Android.

A tela inicial usa a identidade amarela e preta da RB: logo original, quatro ações grandes, paradas retornadas pela API e navegação inferior. Sem rota, ela mostra o estado vazio; sem conexão, informa que está usando as paradas previamente salvas. A referência visual não foi copiada como dados reais nem contém o nome Pizzattolog no aplicativo.

Para compilar após implantar a API HTTPS: abrir esta pasta no Android Studio, instalar SDK 36, configurar `rbApiBase` no Gradle do usuário fora do Git ou passar `-PrbApiBase=https://seu-dominio`, então executar `:app:assembleDebug`. Para distribuir, assinar build de release e testar permissões, scanner, câmera, tela bloqueada, Waze e rede em Android real. O arquivo de assinatura não pertence ao repositório.

A leitura OCR e a geração de novas rotas ainda exigem conexão. As paradas consultadas são guardadas criptografadas no aparelho; em perda de rede, um comprovante, insucesso ou encerramento da jornada pode ser guardado com identificador estável em arquivo criptografado no armazenamento sem backup. O GPS local para ao encerrar a jornada, mesmo sem conexão; o encerramento no servidor fica pendente até sincronizar. WorkManager tenta enviar a fila quando houver rede. A interface indica explicitamente quando algo está apenas no aparelho. A fila pertence à conta do funcionário que a criou; ele deve entrar novamente nessa conta para sincronizá-la. Ainda faltam testes em aparelho real, tratamento de conflito administrativo e captura de foto em resolução plena antes de uso operacional.

A verificação automatizada compila um APK de desenvolvimento com `https://example.invalid`; essa compilação verifica o código e não libera o aplicativo para uso operacional.
