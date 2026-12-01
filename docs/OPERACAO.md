# Guia de operação da versão em desenvolvimento

## Administração

Abra `/painel.html` no futuro ambiente HTTPS. Uma conta administrativa é criada apenas por inicialização segura do servidor. Cadastre entregadores em **Funcionários** e atribua serviços em **Serviços**. Megatech preenche o endereço fixo; confirme no painel as coordenadas da entrada correta antes de liberar a rota. Outros endereços sem geocodificação vão para conferência e precisam ter ambos os pontos confirmados.

O painel lista serviços, empresas, última localização recebida, comprovantes, valores registrados, despesas e mensagens. **O envio de push e WhatsApp não está implementado**: uma solicitação aparece no aplicativo quando o funcionário consultar o servidor, sem confirmação de notificação push. O status "registrado" no financeiro não significa "pago".

## Entregador

Entre com sua conta individual e inicie o expediente para permitir localização. Com o veículo parado, abra **Escanear entregas** e aponte a câmera para nome, CEP e rua da etiqueta. Bip verde significa que o servidor confirmou a leitura e o endereço; erro vermelho significa que a caixa não foi adicionada. Depois toque **Finalizar e gerar rota**. Abra cada parada no Waze e, ao chegar, registre a foto, o recebedor e a assinatura. Em coleta seguida de entrega, confirme a retirada antes da entrega.

No código atual, **a conexão é necessária** para registrar operações; não prometa que registros de entrega funcionem offline. Se a conexão falhar, mantenha a mercadoria sob controle da equipe e avise a administração por outro meio. Encerre o expediente para cessar o compartilhamento de GPS. Em uma emergência real, acione o serviço de emergência apropriado.
