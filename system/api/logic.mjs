export const FAILURE_REASONS = [
 'Ausente','Número não localizado','Local fechado ou ausente','Entrega prejudicada pelo horário',
 'Mercadoria devolvida para o remetente','Recebedor recusa ou não aceita',
 'Funcionário não autorizado para receber mercadorias','Recusa por falta de pedido de compra ou pedido cancelado',
 'Excesso de chuvas ou catástrofes naturais','Cliente mudou de endereço','Insucesso na coleta de devolução'
];

// Deliberately conservative: incomplete OCR never becomes a routable address.
export function parseLabel(raw) {
 const text=String(raw??'').normalize('NFKC').replace(/\r/g,'');
 const lines=text.split('\n').map(s=>s.trim()).filter(Boolean);
 const zip=text.match(/\b\d{5}[- ]?\d{3}\b/);
 const postalIndex=lines.findIndex(s=>/\b\d{5}[- ]?\d{3}\b/.test(s));
 const street=lines.find(s=>/^(?:R(?:UA)?\.?|AV(?:ENIDA)?\.?|TRAVESSA|ALAMEDA|ESTRADA|RODOVIA|PRAÇA)\s+.{4,}/i.test(s));
 const number=street?.match(/(?:,|\s+n[ºo°.]?\s*|\s+)(\d{1,6})(?=\b|\s|,)/i);
 const state=text.match(/\b(?:PR|SC|SP|RS|RJ|MG|MS|MT|GO|DF|ES|BA)\b/i);
 const nameLine=lines.find(s=>/^(?:DESTINAT[ÁA]RIO|RECEBEDOR|NOME)\s*:/i.test(s));
 const unlabeled=postalIndex>0?lines.slice(Math.max(0,postalIndex-3),postalIndex).reverse().find(s=>/^[\p{L} .'-]{3,120}$/u.test(s)&&!/(botic[aá]rio|transportes|entregas|pizzatto)/i.test(s)):null;
 const recipient=nameLine?.split(':').slice(1).join(':').trim() || unlabeled || '';
 if(!zip||!street||!number||!state||recipient.length<3||/\d|\b(?:CPF|RG|CNPJ)\b/i.test(recipient)) return {ok:false,reason:'NÃO IDENTIFICADO. Tente novamente.'};
 const cityLine=lines[postalIndex]?.replace(zip[0],'').replace(/\/?\b[A-Z]{2}\b\s*$/i,'').trim();
 const city=cityLine&&/^[\p{L} .'-]{3,90}$/u.test(cityLine)?cityLine:'';
 const address=`${street}, ${city?city+', ':''}${zip[0]}, ${state[0].toUpperCase()}`;
 return {ok:true,recipient:recipient.slice(0,120),address:address.slice(0,250),cep:zip[0].replace(/\D/g,'').replace(/^(\d{5})/,'$1-'),state:state[0].toUpperCase()};
}

// Matrix is road travel time in seconds. A precedence relation prevents delivery before pickup.
export function optimizeStops(stops,matrix) {
 if(!Array.isArray(stops)||!Array.isArray(matrix)||matrix.length!==stops.length+1) throw Error('Matriz incompleta');
 if(matrix.some(row=>!Array.isArray(row)||row.length!==matrix.length||row.some(v=>!Number.isFinite(v)||v<0))) throw Error('Matriz inválida');
 const pending=new Set(stops.map((_,i)=>i)), ordered=[]; let at=0;
 while(pending.size){
  const possible=[...pending].filter(i=>stops[i].kind!=='delivery'||!stops.some((s,j)=>s.serviceId===stops[i].serviceId&&s.kind==='pickup'&&pending.has(j)));
  if(!possible.length) throw Error('Dependência de parada inválida');
  possible.sort((a,b)=> (matrix[at][a+1]-(stops[a].priority||0)*60)-(matrix[at][b+1]-(stops[b].priority||0)*60));
  const i=possible[0];ordered.push(i);pending.delete(i);at=i+1;
 }
 return ordered;
}

export function validCoords(lat,lon){return Number.isFinite(lat)&&Number.isFinite(lon)&&lat>=-90&&lat<=90&&lon>=-180&&lon<=180&&!(lat===0&&lon===0)}
