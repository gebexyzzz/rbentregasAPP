# RB Entregas · nova plataforma (em desenvolvimento)

Este branch contém uma base de código para um backend Cloudflare Workers, painel administrativo, site institucional, esquema D1 e aplicativo Android nativo. **Ainda não é um sistema pronto para operar com dados reais.** Não há APK compilado, ambiente de produção configurado nem testes em aparelhos. O antigo Streamlit e seus CSVs foram retirados somente deste branch; o branch principal e qualquer implantação existente não foram modificados.

## Estrutura

- `system/api/`: API Worker. Login individual, controle de acesso no servidor, serviços, OCR validado, rota por matriz rodoviária, jornada/GPS, comprovantes privados, finanças básicas, mensagens e frota.
- `system/schema/0001_initial.sql`: 18 tabelas D1 e cinco empresas iniciais.
- `system/web/`: site público e painel responsivo; usa a logo original em `system/web/logo.png`.
- `system/android/`: projeto Kotlin nativo, CameraX, ML Kit local, GPS com serviço em primeiro plano e Waze.
- `system/tests/`: testes locais com banco SQLite em memória e provedores simulados.
- `docs/`: implantação, custos, operação e pendências.

## Verificação local

```bash
node --test system/tests/integration.mjs
node --check system/api/index.mjs
node --check system/web/panel.js
```

O teste usa **dados inventados**. APIs externas são simuladas; passar no teste não valida OCR com câmera, custo, rota em vias reais ou GPS em segundo plano.

## Antes da produção

1. Trocar todas as senhas reutilizadas no aplicativo antigo. Uma senha fixa estava no código do repositório público, inclusive no histórico do Git; remover o arquivo neste branch **não remove o histórico**.
2. Confirmar responsável pela operação, contas dos cinco funcionários, política de dados, endereço de contato e ponto de entrada da Megatech.
3. Escolher e autorizar um serviço de geocodificação e matriz de trajetos com limite de gastos. O código possui adaptador para Google Geocoding/Routes, mas nenhuma chave ou cobrança foi ativada.
4. Habilitar armazenamento privado R2, vincular D1/Worker/Static Assets, configurar segredos e testar limites. A conta Cloudflare consultada ainda exige habilitar R2.
5. Compilar e assinar o APK, testar em Android real com etiquetas anonimizadas, rede instável, permissões e retomada do Waze. Implementar as pendências descritas em `docs/STATUS.md`.

Não se deve importar dados reais de clientes nem divulgar download de APK enquanto essas etapas estiverem pendentes.
