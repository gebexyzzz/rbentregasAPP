# Implantação planejada

## Pré-requisitos

Cloudflare com permissão de Workers, D1, R2 privado e ativos estáticos; API Google Maps Platform somente após aprovação de faturamento; Android Studio com SDK 36; domínio HTTPS; pessoa responsável por administrar acessos. Não copie chaves para o Git.

Na conta conectada, a leitura de buckets R2 retornou a exigência de habilitar R2 pelo painel. O único D1 encontrado tem nome de outro projeto e **não deve ser reutilizado**. Não foi feita criação remota.

## Recursos necessários

- Um Worker com módulo `system/api/index.mjs`, módulo relativo `logic.mjs` e assets de `system/web/`.
- Binding D1 `DB`, criado exclusivamente para RB Entregas; executar `system/schema/0001_initial.sql` após criar o banco.
- Binding R2 privado `PROOFS`, sem domínio público e sem listagem anônima. Para distribuir o APK, habilitar um bucket privado separado `APK_PRIVATE` e só inserir `android/rb-entregas.apk` depois de compilar, assinar e testar o arquivo. A API libera o download apenas para contas autenticadas.
- Segredos `BOOTSTRAP_TOKEN` (aleatório e longo), `BARCODE_SECRET` (aleatório e independente) e, somente depois de aprovada a cobrança, `GOOGLE_MAPS_KEY` restrita a Geocoding e Routes no backend.
- Páginas `/`, `/painel.html`, `/logo.png`; endpoints `/api/*` no mesmo host, sem CORS aberto. A raiz abre o painel. Entregadores autenticados veem a área de download; a administração gerencia contas na seção **Funcionários**.
- Provisionar a primeira conta via `POST /api/bootstrap` com header `x-bootstrap-token`; após a primeira conta a rota rejeita novas criações de administrador. Rotacione/remova o token depois.

O primeiro administrador usa senha longa (mínimo 14 caracteres). Somente ele pode criar funcionários no painel, com usuário individual e PIN de exatamente oito números. O servidor armazena o hash do PIN e limita tentativas por conta e por origem. Nunca publique PINs em código, telas de exemplo ou mensagens públicas. Se o funcionário esquecer o PIN, o administrador precisará redefini-lo por um fluxo seguro ainda pendente; não compartilhe uma conta entre funcionários.

Teste primeiro com dados fictícios. Bloqueie o tráfego público de APIs durante os testes e confirme que imagens e localização retornam `403` a outros funcionários. Faça backup/exportação segura do D1 e teste restauração; R2 requer política separada de recuperação. Defina prazo de retenção para GPS, fotos e assinaturas e implemente rotina de exclusão antes da produção.

O projeto Android usa `-PrbApiBase=https://HOST-CONFIRMADO`; o valor padrão `https://example.invalid` bloqueia requisições. Gere uma chave de assinatura guardada fora do repositório. Só publique arquivo e tamanho reais depois da compilação e verificação em celular.

## Regra de operação

Sem a chave Google, o cadastro fica `needs_review` e um administrador pode confirmar coordenadas, mas a matriz viária continua desativada. O scanner não adiciona caixa à rota sem geocodificação confiável. Não use ordenação em linha reta como substituta silenciosa. Serviços de entrega individual não são redistribuídos pelo cálculo.
