# Situação verificada em 2 de dezembro de 2026

| Área | Entregue neste branch | Pendência antes de uso real |
| --- | --- | --- |
| Identidade | Site/painel amarelo e preto com logo original | Revisão visual em dispositivos variados |
| Banco | 18 tabelas e cinco empresas cadastradas por migration | Criar D1 remoto, executar migration e testar recuperação |
| Acesso | PBKDF2, sessão individual, admin/entregador, PIN individual de 8 números para funcionários, tentativas limitadas por conta e origem, filtro no backend | Reset de PIN, expiração/revogação administrada, testar CPU no Workers Free |
| Serviços | Cadastro, atribuição individual, confirmação administrativa de coordenadas, reatribuição auditada | Tela de reatribuição; valores para múltiplos volumes; empresas adicionais |
| Scanner | CameraX, ML Kit local, envio de campos filtrados, confirmação por geocodificação e sinalização de falha | Teste com etiquetas anonimizadas; orientação/perspectiva; conferência de caixa ilegível; volume múltiplo |
| Rotas | Matriz Google Routes por vias, até 24 paradas por cálculo e precedência coleta/entrega | Credencial e faturamento aprovados, particionar rotas maiores, recálculo de pendentes, trânsito e ETA |
| Waze | Deep link por coordenada para cada parada | Teste em dispositivo e retorno automático seguro |
| Comprovantes | Foto e assinatura recebidas na API, R2 privado, faturamento idempotente | Habilitar R2; foto em resolução plena; testar no Android real; exportar PDF |
| GPS | Serviço Android de localização em primeiro plano, endpoint durante jornada e última posição administrativa | Testar tela bloqueada e versões Android; mapa; prazo de retenção configurado |
| Financeiro | Receita por serviço concluído, despesas manuais, pago separado de registrado | Marcar pagamentos, salários e fechamento mensal |
| Mensagens | Mensagens no banco consultáveis no painel | Notificação sonora, push, confirmação de leitura e socorro |
| Offline | Código Android para cache criptografado da rota consultada, comprovantes, insucessos e encerramento da jornada em fila, reenvio com WorkManager e identificação de pendências | Compilar e testar em dispositivo; resolução de conflitos, coleta offline, scanner offline e duração da sessão |
| Site | Página institucional pronta em HTML/CSS, download honestamente indisponível | Contato confirmado, publicação autorizada, APK assinado |
| Android | Código fonte Kotlin nativo | SDK/Gradle ausentes aqui; compilação, assinatura e testes físicos |

**Não implantado:** nenhum Worker, D1, bucket R2 ou APK criado neste trabalho. Os testes locais passaram com SQLite e mocks; não comprovam integração real na Cloudflare.
