# RB Scanner · primeira etapa Android

Protótipo nativo para leitura **contínua** das etiquetas impressas. Abra `android-scanner` no Android Studio, sincronize o Gradle e execute em um Android com câmera. O projeto não contém um APK compilado e ainda precisa de teste em aparelho real.

## Fluxo implementado

1. Pedir permissão da câmera e manter a prévia aberta (CameraX).
2. Analisar quadros sucessivos com reconhecimento de texto local (ML Kit); não usa o código de barras.
3. Só aceitar uma etiqueta quando número grande da encomenda, destinatário, CEP/cidade/UF e rua/número aparecerem em três leituras consecutivas iguais.
4. Emitir bip, vibrar, incrementar contador e continuar com a câmera aberta.
5. Não cadastrar novamente o mesmo número de encomenda; guardar a lista localmente no aparelho.

Não lê os dados manuscritos da seção de comprovante. O parser considera o layout de etiqueta fornecido como exemplo e não tem garantia de leitura em rótulos danificados. Nenhuma foto da etiqueta, documento ou dado pessoal foi incluído neste repositório.

## Paradas, Waze e registro

O botão de rota consulta o geocodificador do Android em segundo plano e confere **número exato da rua, CEP, cidade e nome da rua**. Se algum campo não bater, não sugere ordem. Quando todos batem, sugere uma sequência gulosa pela distância em linha reta desde a base RB. Essa sequência não considera ruas, trânsito, restrições ou tempo de viagem e **não deve ser chamada de rota mais rápida**. Geocodificação pode não estar disponível ou omitir o número, então o app rejeita essa parada em vez de escolher um ponto parecido.

Cada parada só abre o Waze se o geocodificador confirmar os campos exatos do endereço e depois de mostrar rua e número para conferência. O app passa as coordenadas verificadas, mas a posição do mapa ainda pode ser aproximada; confira o destino no Waze antes de dirigir. Entrega exige recebedor, vínculo, assinatura e foto do comprovante; insucesso exige motivo e confirmação. Foto, assinatura, status e horário ficam em armazenamento privado do aparelho. Na versão atual a lista não é compartilhada com o painel nem recuperável se o app for desinstalado.

## Para colocar na operação

Validar câmera/OCR com caixas ainda não entregues, verificar leitura de outros CEPs e etiquetas amassadas, ligar cada leitura ao funcionário autenticado e ao banco compartilhado, permitir revisão de endereços incertos e contratar um serviço de roteirização por ruas/trânsito para calcular a rota mais rápida. Até haver persistência no servidor, duplicatas e comprovantes valem somente no aparelho atual.
