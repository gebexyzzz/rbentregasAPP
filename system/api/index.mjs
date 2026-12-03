import {parseLabel,optimizeStops,validCoords,FAILURE_REASONS} from './logic.mjs';

const J={'content-type':'application/json; charset=utf-8','cache-control':'no-store','x-content-type-options':'nosniff'};
const id=()=>crypto.randomUUID();
const now=()=>new Date().toISOString();
const json=(v,status=200,headers={})=>new Response(JSON.stringify(v),{status,headers:{...J,...headers}});
const fail=(message,status=400)=>json({error:message},status);
const enc=new TextEncoder();
const hex=bytes=>[...new Uint8Array(bytes)].map(b=>b.toString(16).padStart(2,'0')).join('');
async function digest(value){return hex(await crypto.subtle.digest('SHA-256',enc.encode(value)))}
async function passHash(password,salt){const key=await crypto.subtle.importKey('raw',enc.encode(password),'PBKDF2',false,['deriveBits']);return hex(await crypto.subtle.deriveBits({name:'PBKDF2',salt:enc.encode(salt),iterations:310000,hash:'SHA-256'},key,256))}
function equal(a,b){if(!a||!b||a.length!==b.length)return false;let n=0;for(let i=0;i<a.length;i++)n|=a.charCodeAt(i)^b.charCodeAt(i);return n===0}
const sql=(db,q,...args)=>db.prepare(q).bind(...args);
const audit=(db,actor,action,subject,details='')=>sql(db,'INSERT INTO audit VALUES (?,?,?,?,?,?)',id(),actor,action,subject,now(),details);
async function body(req){if(Number(req.headers.get('content-length')||0)>20000)throw Error('Corpo grande demais');const raw=await req.text();if(raw.length>20000)throw Error('Corpo grande demais');return JSON.parse(raw)}
function authHeader(req){const b=req.headers.get('authorization');return b?.startsWith('Bearer ')?b.slice(7):req.headers.get('cookie')?.match(/(?:^|;\s*)rb_session=([^;]+)/)?.[1]}
async function actor(req,db){let token=authHeader(req);if(!token)return null;let row=await sql(db,"SELECT u.id,u.username,u.display_name,u.role FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.token_hash=? AND s.expires_at>? AND u.active=1",await digest(token),now()).first();return row||null}
function allow(user,...roles){return user&&roles.includes(user.role)}
function cookie(req,token){return req.headers.get('x-rb-client')==='android'?{}:{'set-cookie':`rb_session=${token}; HttpOnly; Secure; SameSite=Strict; Path=/api; Max-Age=43200`}}
function ensureOrigin(req){if(!['POST','PUT','PATCH','DELETE'].includes(req.method)||req.headers.get('authorization')||req.headers.get('x-rb-client')==='android')return true;const origin=req.headers.get('origin');return (!req.headers.get('cookie')&&!origin)||origin===new URL(req.url).origin}
function coord(x){return typeof x==='number'?x:undefined}
function requireText(x,max=250){return typeof x==='string'&&x.trim().length>0&&x.length<=max}
function money(x){return Number.isSafeInteger(x)&&x>=0&&x<=100000000}
function servingId(path,pattern){return path.match(pattern)?.[1]}

async function geocode(address,env){
 if(!env.GOOGLE_MAPS_KEY)return null;
 const u=new URL('https://maps.googleapis.com/maps/api/geocode/json');u.searchParams.set('address',address);u.searchParams.set('components','country:BR');u.searchParams.set('key',env.GOOGLE_MAPS_KEY);
 const r=await fetch(u);if(!r.ok)throw Error('Geocodificação indisponível');const data=await r.json();const best=data.results?.[0];
 if(data.status==='ZERO_RESULTS'||!best)return null;
 if(data.status!=='OK')throw Error('Geocodificação indisponível');
 if(best.geometry?.location_type!=='ROOFTOP')return null;
 const {lat,lng}=best.geometry.location;return validCoords(lat,lng)?{lat,lon:lng,address:best.formatted_address}:null;
}
async function roadMatrix(stops,start,env){
 if(!env.GOOGLE_MAPS_KEY)throw Error('Roteirização por vias ainda não configurada');
 const points=[start,...stops.map(s=>({lat:s.lat,lon:s.lon}))];
 if(points.length>25)throw Error('Rota com mais de 24 paradas exige particionamento e validação');
 const waypoints=points.map(p=>({waypoint:{location:{latLng:{latitude:p.lat,longitude:p.lon}}}}));
 const r=await fetch('https://routes.googleapis.com/distanceMatrix/v2:computeRouteMatrix',{method:'POST',headers:{'content-type':'application/json','X-Goog-Api-Key':env.GOOGLE_MAPS_KEY,'X-Goog-FieldMask':'originIndex,destinationIndex,duration,distanceMeters,status'},body:JSON.stringify({origins:waypoints,destinations:waypoints,travelMode:'DRIVE',routingPreference:'TRAFFIC_UNAWARE'})});
 if(!r.ok)throw Error('Serviço de trajetos indisponível');const elements=await r.json();const matrix=points.map(()=>points.map(()=>Infinity));
 for(const e of elements){if(e.status?.code)continue;const seconds=Number(String(e.duration||'').replace(/s$/,''));if(Number.isFinite(seconds))matrix[e.originIndex][e.destinationIndex]=seconds}
 for(let i=0;i<points.length;i++)matrix[i][i]=0;
 if(matrix.some((row,i)=>row.some((v,j)=>i!==j&&!Number.isFinite(v))))throw Error('Nem todos os trajetos foram encontrados');
 return matrix;
}

async function route(req,env){
 const db=env.DB,url=new URL(req.url),p=url.pathname,m=req.method;
 if(!ensureOrigin(req))return fail('Origem não permitida',403);
 if(p==='/api/health'&&m==='GET')return json({ok:true});
 if(p==='/api/bootstrap'&&m==='POST'){
  if(!env.BOOTSTRAP_TOKEN)return fail('Inicialização desativada',503);
  const count=await sql(db,'SELECT COUNT(*) n FROM users').first();if(count.n)return fail('Inicialização encerrada',409);
  const input=await body(req);if(!equal(req.headers.get('x-bootstrap-token'),env.BOOTSTRAP_TOKEN))return fail('Não autorizado',401);
  if(!requireText(input.username,80)||!requireText(input.password,200)||input.password.length<14)return fail('Informe usuário e senha com ao menos 14 caracteres');
  const salt=id(),uid=id();await sql(db,'INSERT INTO users (id,username,display_name,role,salt,password_hash,created_at) VALUES (?,?,?,?,?,?,?)',uid,input.username,input.display_name||'Administração','admin',salt,await passHash(input.password,salt),now()).run();return json({created:true},201);
 }
 if(p==='/api/login'&&m==='POST'){
  const input=await body(req);if(!requireText(input.username,80)||!requireText(input.password,200))return fail('Acesso inválido',401);
  const throttle=await digest((req.headers.get('cf-connecting-ip')||'unknown')+':'+input.username.toLowerCase());const accountThrottle=await digest('account:'+input.username.toLowerCase());
  const [rate,accountRate]=await Promise.all([sql(db,'SELECT attempts,until_at FROM login_throttle WHERE key_hash=?',throttle).first(),sql(db,'SELECT attempts,until_at FROM login_throttle WHERE key_hash=?',accountThrottle).first()]);
  if([rate,accountRate].some(x=>x&&x.until_at>now()&&x.attempts>=5))return fail('Muitas tentativas. Tente mais tarde.',429);
  const row=await sql(db,'SELECT * FROM users WHERE username=? AND active=1',input.username).first();
  if(!row||!equal(await passHash(input.password,row.salt),row.password_hash)){for(const [key,x] of [[throttle,rate],[accountThrottle,accountRate]]){const active=x?.until_at>now(),until=active?x.until_at:new Date(Date.now()+15*60000).toISOString(),attempts=active?x.attempts+1:1;await sql(db,'INSERT INTO login_throttle(key_hash,attempts,until_at) VALUES (?,?,?) ON CONFLICT(key_hash) DO UPDATE SET attempts=?,until_at=?',key,attempts,until,attempts,until).run()}return fail('Acesso inválido',401)}
  await db.batch([sql(db,'DELETE FROM login_throttle WHERE key_hash=?',throttle),sql(db,'DELETE FROM login_throttle WHERE key_hash=?',accountThrottle)]);
  const token=`${id()}${id()}`,sid=id();await sql(db,'INSERT INTO sessions VALUES (?,?,?,?,?)',sid,row.id,await digest(token),new Date(Date.now()+43200000).toISOString(),now()).run();
  return json({user:{id:row.id,name:row.display_name,role:row.role},...(req.headers.get('x-rb-client')==='android'?{token}: {})},200,cookie(req,token));
 }
 const user=await actor(req,db);if(!user)return fail('Sessão necessária',401);
 if(p==='/api/me'&&m==='GET')return json({user});
 if(p==='/api/app/release'&&m==='GET'){
  if(!allow(user,'admin','driver','base'))return fail('Sem permissão',403);
  const object=env.APK_PRIVATE?await env.APK_PRIVATE.head('android/rb-entregas.apk'):null;
  return json(object?{available:true,version:object.customMetadata?.version||'Versão não informada',size_bytes:object.size}:{available:false});
 }
 if(p==='/api/app/download'&&m==='GET'){
  if(!allow(user,'admin','driver','base'))return fail('Sem permissão',403);
  const object=env.APK_PRIVATE?await env.APK_PRIVATE.get('android/rb-entregas.apk'):null;
  if(!object)return fail('APK ainda não disponível',404);
  return new Response(object.body,{headers:{'content-type':'application/vnd.android.package-archive','content-disposition':'attachment; filename="RB-Entregas.apk"','cache-control':'private, no-store','x-content-type-options':'nosniff','content-length':String(object.size)}});
 }
 if(p==='/api/logout'&&m==='POST'){const token=authHeader(req);await sql(db,'DELETE FROM sessions WHERE token_hash=?',await digest(token)).run();return json({ok:true},200,{'set-cookie':'rb_session=; Max-Age=0; HttpOnly; Secure; SameSite=Strict; Path=/api'})}
 if(p==='/api/companies'&&m==='GET')return json({items:(user.role==='admin'?(await sql(db,'SELECT id,name,operation FROM companies WHERE active=1 ORDER BY name').all()).results:(await sql(db,'SELECT c.id,c.name,c.operation FROM companies c WHERE c.active=1 AND EXISTS (SELECT 1 FROM services s WHERE s.company_id=c.id AND s.driver_id=?) ORDER BY c.name',user.id).all()).results)});
 if(p==='/api/companies/megatech/location'&&m==='POST'){if(!allow(user,'admin'))return fail('Sem permissão',403);const v=await body(req);if(!validCoords(v.lat,v.lon))return fail('Coordenadas inválidas');await db.batch([sql(db,"UPDATE companies SET fixed_lat=?,fixed_lon=? WHERE id='megatech'",v.lat,v.lon),audit(db,user.id,'fixed_location_confirmed','megatech')]);return json({ok:true})}
 if(p==='/api/staff'&&m==='GET'){if(!allow(user,'admin'))return fail('Sem permissão',403);return json({items:(await sql(db,'SELECT id,username,display_name,role,active FROM users ORDER BY display_name').all()).results})}
 if(p==='/api/staff'&&m==='POST'){
  if(!allow(user,'admin'))return fail('Sem permissão',403);const v=await body(req);
  if(!['driver','base'].includes(v.role)||!requireText(v.username,80)||!requireText(v.display_name,120)||!/^\d{8}$/.test(v.password||''))return fail('Cadastro inválido: use um PIN de exatamente 8 números');
  const salt=id(),uid=id();await db.batch([sql(db,'INSERT INTO users VALUES (?,?,?,?,?,?,1,?)',uid,v.username,v.display_name,v.role,salt,await passHash(v.password,salt),now()),audit(db,user.id,'staff_created',uid)]);return json({id:uid},201);
 }
 if(p==='/api/services'&&m==='GET'){
  let rows=user.role==='admin'?(await sql(db,'SELECT s.*,c.name company_name FROM services s JOIN companies c ON c.id=s.company_id ORDER BY s.created_at DESC LIMIT 200').all()).results:
   user.role==='driver'?(await sql(db,'SELECT s.id,s.company_id,s.driver_id,s.kind,s.recipient,s.pickup_address,s.pickup_lat,s.pickup_lon,s.delivery_address,s.delivery_lat,s.delivery_lon,s.description,s.volumes,s.deadline,s.priority,s.status,s.created_at,s.updated_at,s.version,c.name company_name FROM services s JOIN companies c ON c.id=s.company_id WHERE s.driver_id=? ORDER BY s.created_at DESC LIMIT 200',user.id).all()).results:[];
  if(user.role==='driver')rows=rows.map(s=>s.kind==='pickup_delivery'&&s.status!=='picked_up'&&!['delivered','failed','returned'].includes(s.status)?{...s,delivery_address:null,delivery_lat:null,delivery_lon:null}:s);
  return json({items:rows});
 }
 if(p==='/api/services'&&m==='POST'){
  if(!allow(user,'admin'))return fail('Sem permissão',403);const v=await body(req),company=await sql(db,'SELECT * FROM companies WHERE id=? AND active=1',v.company_id).first(),driver=await sql(db,"SELECT id FROM users WHERE id=? AND role='driver' AND active=1",v.driver_id).first();
  if(!company||!driver||!['delivery','pickup','pickup_delivery'].includes(v.kind)||!money(v.price_cents??company.default_cents)||!Number.isInteger(v.volumes??1)||v.volumes>100||v.volumes<1)return fail('Dados do serviço inválidos');
  const pickup=v.pickup_address,delivery=company.id==='megatech'?company.fixed_delivery_address:v.delivery_address;
  if(v.kind!=='delivery'&&!requireText(pickup))return fail('Endereço de coleta obrigatório');if(v.kind!=='pickup'&&!requireText(delivery))return fail('Endereço de entrega obrigatório');
  const a=pickup?await geocode(pickup,env):null,b=company.id==='megatech'&&validCoords(company.fixed_lat,company.fixed_lon)?{lat:company.fixed_lat,lon:company.fixed_lon}:delivery?await geocode(delivery,env):null;
  const ready=(!pickup||a)&&(!delivery||b);const sid=id(),time=now(),price=v.price_cents??company.default_cents;
  await db.batch([sql(db,'INSERT INTO services (id,company_id,driver_id,kind,recipient,pickup_address,pickup_lat,pickup_lon,delivery_address,delivery_lat,delivery_lon,description,volumes,deadline,priority,status,price_cents,created_at,updated_at,created_by) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)',sid,company.id,driver.id,v.kind,v.recipient||null,pickup||null,a?.lat??null,a?.lon??null,delivery||null,b?.lat??null,b?.lon??null,v.description||null,v.volumes??1,v.deadline||null,v.priority??0,ready?'ready':'needs_review',price,time,time,user.id),sql(db,'INSERT INTO notifications VALUES (?,?,?,?,?,?)',id(),driver.id,`Novo serviço: ${company.name}`, 'pending',time,null),audit(db,user.id,'service_created',sid)]);
  return json({id:sid,status:ready?'ready':'needs_review'},201);
 }
 const confirm=servingId(p,/^\/api\/services\/([a-f0-9-]+)\/coordinates$/);
 if(confirm&&m==='POST'){
  if(!allow(user,'admin'))return fail('Sem permissão',403);const v=await body(req),s=await sql(db,"SELECT * FROM services WHERE id=? AND status='needs_review'",confirm).first();if(!s)return fail('Serviço indisponível',409);
  const pickLat=s.pickup_address?(validCoords(s.pickup_lat,s.pickup_lon)?s.pickup_lat:v.pickup_lat):null,pickLon=s.pickup_address?(validCoords(s.pickup_lat,s.pickup_lon)?s.pickup_lon:v.pickup_lon):null;
  const dropLat=s.delivery_address?(validCoords(s.delivery_lat,s.delivery_lon)?s.delivery_lat:v.delivery_lat):null,dropLon=s.delivery_address?(validCoords(s.delivery_lat,s.delivery_lon)?s.delivery_lon:v.delivery_lon):null;
  if(s.pickup_address&&!validCoords(pickLat,pickLon)||s.delivery_address&&!validCoords(dropLat,dropLon))return fail('Confirme coordenadas de todos os endereços');
  await db.batch([sql(db,"UPDATE services SET pickup_lat=?,pickup_lon=?,delivery_lat=?,delivery_lon=?,status='ready',updated_at=?,version=version+1 WHERE id=? AND status='needs_review'",pickLat,pickLon,dropLat,dropLon,now(),confirm),audit(db,user.id,'coordinates_confirmed',confirm)]);return json({ok:true});
 }
 const reassign=servingId(p,/^\/api\/services\/([a-f0-9-]+)\/reassign$/);
 if(reassign&&m==='POST'){
  if(!allow(user,'admin'))return fail('Sem permissão',403);const v=await body(req),driver=await sql(db,"SELECT id FROM users WHERE id=? AND role='driver' AND active=1",v.driver_id).first();if(!driver)return fail('Entregador inválido');
  const svc=await sql(db,"SELECT driver_id FROM services WHERE id=? AND status IN ('pending','ready','needs_review')",reassign).first();if(!svc)return fail('Serviço indisponível');
  await db.batch([sql(db,"UPDATE services SET driver_id=?,updated_at=?,version=version+1 WHERE id=? AND status IN ('pending','ready','needs_review')",driver.id,now(),reassign),audit(db,user.id,'service_reassigned',reassign,`${svc.driver_id} -> ${driver.id}`)]);return json({ok:true});
 }
 if(p==='/api/scan'&&m==='POST'){
  if(!allow(user,'driver'))return fail('Sem permissão',403);const v=await body(req);if(!requireText(v.ocr_text,3000)||!requireText(v.event_id,100))return fail('Leitura inválida');
  const previous=await sql(db,'SELECT service_id FROM scan_events WHERE event_id=? AND driver_id=?',v.event_id,user.id).first();if(previous)return json({id:previous.service_id,duplicate:true});
  const parsed=parseLabel(v.ocr_text);if(!parsed.ok)return fail(parsed.reason,422);
  if(!env.GOOGLE_MAPS_KEY)return fail('Geocodificação indisponível; envie para conferência administrativa',503);
  const location=await geocode(parsed.address,env);if(!location)return fail('NÃO IDENTIFICADO. Tente novamente.',422);
  let barcodeHash=null;if(requireText(v.barcode,120)){if(!env.BARCODE_SECRET)return fail('Deduplicação ainda não configurada',503);const key=await crypto.subtle.importKey('raw',enc.encode(env.BARCODE_SECRET),'HMAC',false,['sign']);barcodeHash=hex(await crypto.subtle.sign('HMAC',key,enc.encode(v.barcode)))}
  if(barcodeHash){const old=await sql(db,'SELECT id,driver_id FROM services WHERE barcode_hash=?',barcodeHash).first();if(old)return fail(old.driver_id===user.id?'Caixa já registrada':'Caixa registrada para outro funcionário',409)}
  const sid=id(),time=now();await db.batch([sql(db,"INSERT INTO services(id,company_id,driver_id,kind,recipient,delivery_address,delivery_lat,delivery_lon,volumes,barcode_hash,status,price_cents,created_at,updated_at,created_by) VALUES (?,'boticario',?,'delivery',?,?,?,?,?,?, 'ready',1000,?,?,?)",sid,user.id,parsed.recipient,location.address,location.lat,location.lon,1,barcodeHash,time,time,user.id),sql(db,'INSERT INTO scan_events VALUES (?,?,?)',v.event_id,sid,user.id),audit(db,user.id,'label_scanned',sid)]);
  return json({id:sid,address:location.address,recipient:parsed.recipient},201);
 }
 if(p==='/api/routes/generate'&&m==='POST'){
  if(!allow(user,'driver'))return fail('Sem permissão',403);const v=await body(req);
  const shift=await sql(db,'SELECT id FROM shifts WHERE driver_id=? AND ended_at IS NULL ORDER BY started_at DESC LIMIT 1',user.id).first();if(!shift)return fail('Inicie o expediente',409);
  const start={lat:Number(v.lat),lon:Number(v.lon)};if(!validCoords(start.lat,start.lon))return fail('Local inicial não disponível');
  const services=(await sql(db,"SELECT id,kind,pickup_lat,pickup_lon,delivery_lat,delivery_lon,priority FROM services WHERE driver_id=? AND status='ready' ORDER BY created_at",user.id).all()).results;
  if(services.length>24)return fail('Mais de 24 serviços: é necessário particionar a rota',409);
  if(!services.length)return fail('Nenhuma parada pronta',409);
  const stops=[];for(const s of services){if(s.kind!=='delivery'&&validCoords(s.pickup_lat,s.pickup_lon))stops.push({serviceId:s.id,kind:'pickup',lat:s.pickup_lat,lon:s.pickup_lon,priority:s.priority});if(s.kind!=='pickup'&&validCoords(s.delivery_lat,s.delivery_lon))stops.push({serviceId:s.id,kind:'delivery',lat:s.delivery_lat,lon:s.delivery_lon,priority:s.priority})}
  if(stops.length>24)return fail('Mais de 24 paradas: é necessário particionar a rota',409);
  if(!stops.length)return fail('Nenhuma coordenada validada',409);
  const matrix=await roadMatrix(stops,start,env),order=optimizeStops(stops,matrix),rid=id(),time=now();let at=0,total=0;
  for(const index of order){total+=matrix[at][index+1];at=index+1}
  await db.batch([sql(db,'INSERT INTO routes(id,driver_id,created_at,duration_s,matrix_provider) VALUES (?,?,?,?,?)',rid,user.id,time,Math.round(total),'google_routes'),...order.map((ix,i)=>{const s=stops[ix];return sql(db,"INSERT INTO stops(id,route_id,service_id,sequence,kind,lat,lon) VALUES (?,?,?,?,?,?,?)",id(),rid,s.serviceId,i+1,s.kind,s.lat,s.lon)}),...services.map(s=>sql(db,"UPDATE services SET status='in_route',updated_at=? WHERE id=? AND driver_id=? AND status='ready'",time,s.id,user.id)),audit(db,user.id,'route_generated',rid)]);
  return json({id:rid,stops:order.map(i=>{const stop=stops[i],service=services.find(s=>s.id===stop.serviceId);return stop.kind==='delivery'&&service.kind==='pickup_delivery'?{serviceId:stop.serviceId,kind:'delivery',locked:true}:stop}),duration_s:Math.round(total)},201);
 }
 if(p==='/api/routes'&&m==='GET'){
  const items=(await sql(db,`SELECT st.id,st.route_id,st.service_id,st.sequence,st.kind,st.lat,st.lon,st.status,s.recipient,s.pickup_address,s.delivery_address,s.kind service_kind,s.status service_status,c.name company_name FROM stops st JOIN routes r ON r.id=st.route_id JOIN services s ON s.id=st.service_id JOIN companies c ON c.id=s.company_id WHERE r.driver_id=? AND r.status='ready' ORDER BY r.created_at DESC,st.sequence LIMIT 200`,user.id).all()).results;
  return json({items:items.map(s=>s.kind==='delivery'&&s.service_kind==='pickup_delivery'&&s.service_status==='in_route'?{...s,lat:null,lon:null,delivery_address:null,locked:true}:s)});
 }
 if(p==='/api/shifts/start'&&m==='POST'){if(!allow(user,'driver'))return fail('Sem permissão',403);const active=await sql(db,'SELECT id FROM shifts WHERE driver_id=? AND ended_at IS NULL',user.id).first();if(active)return json({id:active.id});const sid=id();await sql(db,'INSERT INTO shifts(id,driver_id,started_at) VALUES (?,?,?)',sid,user.id,now()).run();return json({id:sid},201)}
 if(p==='/api/shifts/end'&&m==='POST'){if(!allow(user,'driver'))return fail('Sem permissão',403);await sql(db,'UPDATE shifts SET ended_at=? WHERE driver_id=? AND ended_at IS NULL',now(),user.id).run();return json({ok:true})}
 if(p==='/api/gps'&&m==='POST'){
  if(!allow(user,'driver'))return fail('Sem permissão',403);const v=await body(req),shift=await sql(db,'SELECT id FROM shifts WHERE driver_id=? AND ended_at IS NULL',user.id).first();if(!shift)return fail('Fora do expediente',409);
  if(!validCoords(v.lat,v.lon)||!Number.isFinite(v.accuracy_m)||v.accuracy_m<0||v.accuracy_m>5000)return fail('Localização inválida');await sql(db,'INSERT INTO gps_points VALUES (?,?,?,?,?,?,?)',id(),shift.id,user.id,v.lat,v.lon,v.accuracy_m,now()).run();return json({ok:true},201);
 }
 if(p==='/api/live'&&m==='GET'){
  if(!allow(user,'admin'))return fail('Sem permissão',403);
  const rows=(await sql(db,"SELECT u.id,u.display_name,v.kind vehicle_kind,g.lat,g.lon,g.accuracy_m,g.recorded_at FROM shifts sh JOIN users u ON u.id=sh.driver_id LEFT JOIN vehicles v ON v.id=sh.vehicle_id LEFT JOIN gps_points g ON g.id=(SELECT id FROM gps_points WHERE shift_id=sh.id ORDER BY recorded_at DESC LIMIT 1) WHERE sh.ended_at IS NULL").all()).results;
  return json({items:rows.map(x=>({...x,stale:!x.recorded_at||Date.now()-Date.parse(x.recorded_at)>60000}))});
 }
 if(p==='/api/finance'&&m==='GET'){
  if(!allow(user,'admin'))return fail('Sem permissão',403);
  return json({items:(await sql(db,'SELECT l.*,c.name company_name FROM ledger l LEFT JOIN services s ON s.id=l.service_id LEFT JOIN companies c ON c.id=s.company_id ORDER BY posted_at DESC LIMIT 250').all()).results});
 }
 if(p==='/api/expenses'&&m==='POST'){if(!allow(user,'admin'))return fail('Sem permissão',403);const v=await body(req);if(!money(v.amount_cents)||!requireText(v.category,80))return fail('Despesa inválida');const eid=id();await db.batch([sql(db,"INSERT INTO ledger(id,kind,category,amount_cents,posted_at,notes) VALUES (?,'expense',?,?,?,?)",eid,v.category,v.amount_cents,now(),String(v.notes||'').slice(0,500)),audit(db,user.id,'expense_created',eid)]);return json({id:eid},201)}
 if(p==='/api/messages'&&m==='GET'){const rows=(await sql(db,'SELECT id,sender_id,recipient_id,body,created_at,read_at FROM messages WHERE recipient_id=? OR (recipient_id IS NULL AND sender_id<>?) OR sender_id=? ORDER BY created_at DESC LIMIT 100',user.id,user.id,user.id).all()).results;return json({items:rows})}
 if(p==='/api/messages'&&m==='POST'){const v=await body(req);if(!requireText(v.body,1000))return fail('Mensagem inválida');if(user.role!=='admin'&&v.recipient_id)return fail('Sem permissão',403);
  const administrator=user.role==='admin'?null:await sql(db,"SELECT id FROM users WHERE role='admin' AND active=1 ORDER BY created_at LIMIT 1").first();if(user.role!=='admin'&&!administrator)return fail('Administração indisponível',503);
  const recipient=user.role==='admin'?v.recipient_id||null:administrator.id;if(recipient){const active=await sql(db,'SELECT id FROM users WHERE id=? AND active=1',recipient).first();if(!active)return fail('Destinatário inválido')}
  const mid=id();await sql(db,'INSERT INTO messages VALUES (?,?,?,?,?,?)',mid,user.id,recipient,v.body,now(),null).run();return json({id:mid},201)}
 if(p==='/api/notifications'&&m==='GET')return json({items:(await sql(db,'SELECT id,body,status,created_at,read_at FROM notifications WHERE user_id=? ORDER BY created_at DESC LIMIT 100',user.id).all()).results});
 if(p==='/api/vehicles'&&m==='GET'){if(!allow(user,'admin'))return fail('Sem permissão',403);return json({items:(await sql(db,'SELECT * FROM vehicles ORDER BY kind,plate').all()).results})}
 if(p==='/api/vehicles'&&m==='POST'){if(!allow(user,'admin'))return fail('Sem permissão',403);const v=await body(req);if(!['moto','carro'].includes(v.kind)||!requireText(v.plate,12))return fail('Veículo inválido');const vid=id();await sql(db,'INSERT INTO vehicles(id,kind,plate,model,odometer_km,driver_id) VALUES (?,?,?,?,?,?)',vid,v.kind,v.plate,v.model||null,v.odometer_km??null,v.driver_id||null).run();return json({id:vid},201)}
 if(p==='/api/attempts/failure'&&m==='POST'){
  if(!allow(user,'driver'))return fail('Sem permissão',403);const v=await body(req);if(!FAILURE_REASONS.includes(v.reason)||!requireText(v.event_id,100))return fail('Motivo inválido');
  const old=await sql(db,'SELECT id FROM attempts WHERE client_event_id=?',v.event_id).first();if(old)return json({id:old.id,duplicate:true});
  const svc=await sql(db,"SELECT id,status FROM services WHERE id=? AND driver_id=? AND status IN ('in_route','picked_up')",v.service_id,user.id).first();if(!svc)return fail('Entrega não atribuída ou já finalizada',409);
  const aid=id(),time=now();await db.batch([sql(db,'INSERT INTO attempts(id,service_id,driver_id,result,reason,notes,lat,lon,accuracy_m,occurred_at,client_event_id) VALUES (?,?,?,\'failure\',?,?,?,?,?,?,?)',aid,svc.id,user.id,v.reason,String(v.notes||'').slice(0,1000),validCoords(v.lat,v.lon)?v.lat:null,validCoords(v.lat,v.lon)?v.lon:null,Number.isFinite(v.accuracy_m)?v.accuracy_m:null,time,v.event_id),sql(db,"UPDATE services SET status='failed',updated_at=?,version=version+1 WHERE id=? AND driver_id=?",time,svc.id,user.id),sql(db,"UPDATE stops SET status='failed' WHERE service_id=? AND status='pending'",svc.id),audit(db,user.id,'delivery_failed',svc.id,v.reason)]);return json({id:aid},201);
 }
 if(p==='/api/services/pickup'&&m==='POST'){
  if(!allow(user,'driver'))return fail('Sem permissão',403);const v=await body(req);
  const svc=await sql(db,"SELECT id FROM services WHERE id=? AND driver_id=? AND kind='pickup_delivery' AND status='in_route'",v.service_id,user.id).first();if(!svc)return fail('Coleta indisponível',409);
  const time=now();await db.batch([sql(db,"UPDATE services SET status='picked_up',updated_at=?,version=version+1 WHERE id=? AND driver_id=?",time,svc.id,user.id),sql(db,"UPDATE stops SET status='done' WHERE service_id=? AND kind='pickup' AND status='pending'",svc.id),audit(db,user.id,'picked_up',svc.id)]);return json({ok:true});
 }
 if(p==='/api/attempts/success'&&m==='POST'){
  if(!allow(user,'driver'))return fail('Sem permissão',403);if(!env.PROOFS)return fail('Armazenamento privado indisponível',503);
  const form=await req.formData(),event=String(form.get('event_id')||''),sid=String(form.get('service_id')||''),receiver=String(form.get('receiver')||'').trim(),photo=form.get('photo'),signature=form.get('signature');
  if(!requireText(event,100)||!requireText(receiver,120)||!(photo instanceof File)||!(signature instanceof File)||!['image/jpeg','image/png'].includes(photo.type)||signature.type!=='image/png'||photo.size>4000000||signature.size>1000000||photo.size<100||signature.size<100)return fail('Comprovante incompleto ou inválido');
  const previous=await sql(db,'SELECT id FROM attempts WHERE client_event_id=? AND driver_id=?',event,user.id).first();if(previous)return json({id:previous.id,duplicate:true});
  const svc=await sql(db,"SELECT * FROM services WHERE id=? AND driver_id=? AND status IN ('in_route','picked_up')",sid,user.id).first();if(!svc||svc.kind==='pickup_delivery'&&svc.status!=='picked_up')return fail('Serviço não atribuível ou coleta ainda pendente',409);
  const aid=id(),key1=`proofs/${aid}/photo`,key2=`proofs/${aid}/signature`,time=now();
  await env.PROOFS.put(key1,await photo.arrayBuffer(),{httpMetadata:{contentType:photo.type}});
  try{await env.PROOFS.put(key2,await signature.arrayBuffer(),{httpMetadata:{contentType:'image/png'}})}catch(e){await env.PROOFS.delete(key1);throw e}
  try{
   const status=svc.kind==='pickup'?'collected':'delivered';
   await db.batch([sql(db,'INSERT INTO attempts(id,service_id,driver_id,result,receiver,relation,lat,lon,accuracy_m,occurred_at,client_event_id) VALUES (?,?,?,\'success\',?,?,?,?,?,?,?)',aid,sid,user.id,receiver,String(form.get('relation')||'').slice(0,80),Number(form.get('lat'))||null,Number(form.get('lon'))||null,Number(form.get('accuracy_m'))||null,time,event),sql(db,'INSERT INTO proofs VALUES (?,?,?,?,?,?)',id(),aid,'photo',key1,photo.type,time),sql(db,'INSERT INTO proofs VALUES (?,?,?,?,?,?)',id(),aid,'signature',key2,'image/png',time),sql(db,'UPDATE services SET status=?,updated_at=?,version=version+1 WHERE id=? AND driver_id=?',status,time,sid,user.id),sql(db,"UPDATE stops SET status='done' WHERE service_id=? AND status='pending'",sid),sql(db,"INSERT OR IGNORE INTO ledger(id,service_id,kind,category,amount_cents,posted_at) VALUES (?,?,'revenue','service',?,?)",id(),sid,svc.price_cents,time),audit(db,user.id,'service_completed',sid)]);
  }catch(e){await Promise.allSettled([env.PROOFS.delete(key1),env.PROOFS.delete(key2)]);throw e}
  return json({id:aid,status:'saved'},201);
 }
 if(p==='/api/proofs'&&m==='GET'){if(!allow(user,'admin'))return fail('Sem permissão',403);return json({items:(await sql(db,'SELECT p.id,p.attempt_id,p.kind,p.uploaded_at,a.service_id,a.receiver,a.occurred_at,s.company_id,s.driver_id FROM proofs p JOIN attempts a ON a.id=p.attempt_id JOIN services s ON s.id=a.service_id ORDER BY p.uploaded_at DESC LIMIT 200').all()).results})}
 const proof=servingId(p,/^\/api\/proofs\/([a-f0-9-]+)$/);if(proof&&m==='GET'){
  if(!allow(user,'admin'))return fail('Sem permissão',403);const row=await sql(db,'SELECT object_key,content_type FROM proofs WHERE id=?',proof).first();if(!row)return fail('Não encontrado',404);const object=await env.PROOFS.get(row.object_key);if(!object)return fail('Arquivo indisponível',404);return new Response(object.body,{headers:{'content-type':row.content_type,'cache-control':'private, no-store','x-content-type-options':'nosniff','content-disposition':'inline'}});
 }
 return fail('Rota não encontrada',404);
}
export default {async fetch(req,env){try{if(!new URL(req.url).pathname.startsWith('/api/'))return env.ASSETS?env.ASSETS.fetch(req):fail('Site não configurado',503);if(!env.DB)return fail('Banco não configurado',503);return await route(req,env)}catch(err){console.error('request error',err?.message);return fail('Não foi possível concluir a operação',500)}}};
