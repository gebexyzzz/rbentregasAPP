# RB Scanner · primeira etapa Android

Protótipo nativo para leitura **contínua** das etiquetas impressas. Abra `android-scanner` no Android Studio, sincronize o Gradle e execute em um Android com câmera. O projeto não contém um APK compilado e ainda precisa de teste em aparelho real.

## Fluxo implementado

1. Pedir permissão da câmera e manter a prévia aberta (CameraX).
2. Analisar quadros sucessivos com reconhecimento de texto local (ML Kit); não usa o código de barras.
3. Só aceitar uma etiqueta quando número grande da encomenda, destinatário, CEP/cidade/UF e rua/número aparecerem em três leituras consecutivas iguais.
4. Emitir bip, vibrar, incrementar contador e continuar com a câmera aberta.
5. Não cadastrar novamente o mesmo número de encomenda; guardar a lista localmente no aparelho.

Não lê os dados manuscritos da seção de comprovante. O parser considera o layout de etiqueta fornecido como exemplo e não tem garantia de leitura em rótulos danificados. Nenhuma foto da etiqueta, documento ou dado pessoal foi incluído neste repositório.

## Para colocar na operação

Validar câmera/OCR com caixas ainda não entregues, verificar leitura de outros CEPs e etiquetas amassadas, ligar cada leitura ao funcionário autenticado e ao banco compartilhado, permitir revisão de endereços incertos, e integrar roteirização/Waze e comprovante. Até haver persistência no servidor, a detecção de duplicatas vale somente no aparelho atual.
