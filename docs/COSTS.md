# Serviços externos e custos estimados (consulta em dezembro de 2026)

| Serviço | Uso no projeto | Limite/condição pesquisada |
| --- | --- | --- |
| Cloudflare Workers Free | API/ativos | 100 mil requisições/dia; 10 ms de CPU por chamada, sujeito a validação do hashing de senhas. [Limites](https://developers.cloudflare.com/workers/platform/limits/) |
| D1 Free | Banco | 5 milhões de linhas lidas/dia, 100 mil escritas/dia e 5 GB de armazenamento total; banco individual até 500 MB. [Preços](https://developers.cloudflare.com/d1/platform/pricing/) · [Limites](https://developers.cloudflare.com/d1/platform/limits/) |
| R2 Standard | Comprovantes | 10 GB-mês, 1 milhão de operações classe A e 10 milhões classe B/mês gratuitos; excedente gera cobrança. R2 ainda precisa ser habilitado nesta conta. [Preços](https://developers.cloudflare.com/r2/pricing/) |
| ML Kit | OCR no Android | Modelo local processa a imagem no aparelho. [Documentação](https://developers.google.com/ml-kit/vision/text-recognition/v2/android) |
| Google Geocoding | Endereço → coordenada | 10 mil eventos mensais antes de cobrança por volume, mas ativação exige faturamento no Google Maps Platform. [Tabela](https://developers.google.com/maps/billing-and-pricing/pricing) · [Condições](https://developers.google.com/maps/documentation/geocoding/usage-and-billing) |
| Google Routes Matrix | Tempo de viagem por vias | 5 mil elementos mensais incluídos no SKU Essentials; acima do limite, faixa inicial de US$ 10/1.000 elementos. [Tabela](https://developers.google.com/maps/billing-and-pricing/pricing) |
| Waze Deep Links | Navegar até uma parada | Abertura do Waze por URL; não calcula sequência de muitas entregas. [Documentação](https://developers.google.com/waze/deeplinks) |

**Exemplo de consumo:** 5 entregadores × 20 paradas, com a base incluída, produzem 5 × 21 × 21 = **2.205 elementos de matriz por dia**. Em 30 dias seriam 66.150 elementos; 61.150 acima da faixa incluída, ou cerca de **US$ 611,50/mês** pela tarifa inicial Essentials, antes de variações de uso/impostos e sem contar geocodificação. É uma projeção do algoritmo atual, não uma cobrança contratada. Uma alternativa de roteamento com custo menor precisa ser avaliada antes da produção. Nenhum serviço pago foi ativado.

O D1 possui recuperação por até 7 dias no plano gratuito, mas isso não substitui política de backup dos objetos R2 nem restauração testada. [Time Travel](https://developers.cloudflare.com/d1/reference/time-travel/)
