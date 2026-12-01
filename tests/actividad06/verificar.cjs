const fs=require('fs'),path=require('path'),assert=require('assert/strict'),{spawnSync}=require('child_process');
const {chromium}=require(process.env.ECOCOMPRA_PLAYWRIGHT_MODULE||'playwright');
const root=path.resolve(__dirname,'../..'),out=process.env.ECOCOMPRA_EVIDENCIAS||path.join(root,'.local/pruebas06');fs.mkdirSync(out,{recursive:true});
const config=JSON.parse(fs.readFileSync(path.join(root,'.local/demo-config.json'),'utf8').replace(/^\uFEFF/,''));
const cases=[],trace=[];let auth='',browser,client,cat;let created=[];
function check(name,expected,got,ok){cases.push({id:'A06-'+String(cases.length+1).padStart(2,'0'),prueba:name,esperado:expected,obtenido:got,resultado:ok?'Correcto':'Falló'});assert.ok(ok,name+': '+got);}
async function api(method,url,data,expected=200,token=auth){
 const r=await fetch('http://localhost:8080'+url,{method,headers:{...(token?{Authorization:'Bearer '+token}:{}),...(data?{'Content-Type':'application/json'}:{})},...(data?{body:JSON.stringify(data)}:{})});
 let body;try{body=await r.json()}catch{body=null}
 trace.push({metodo:method,ruta:url,estado:r.status,jwtAdjunto:!!token});assert.equal(r.status,expected,method+' '+url);return body;
}
async function snapshot(name){
 const a=await api('GET','/api/productos/'+created[0].idProducto),b=await api('GET','/api/productos/'+created[1].idProducto);
 const sales=await api('GET','/api/ventas/cliente/'+client.idCliente);
 const data={stocks:[a.stock,b.stock],ventas:sales.map(v=>({id:v.idVenta,detalles:v.detalles.map(d=>({id:d.idDetalle,producto:d.producto.idProducto,cantidad:d.cantidad,precio:d.precioUnitario}))}))};
 fs.writeFileSync(path.join(out,name+'.json'),JSON.stringify(data,null,2));
 const sql=`SELECT id_producto,nombre,precio,stock FROM producto WHERE id_producto IN (${created[0].idProducto},${created[1].idProducto}) ORDER BY id_producto; SELECT v.id_venta,v.id_cliente,d.id_detalle,d.id_producto,d.cantidad,d.precio_unitario FROM venta v LEFT JOIN detalle_venta d ON d.id_venta=v.id_venta WHERE v.id_cliente=${client.idCliente} ORDER BY d.id_detalle;`;
 const java=process.env.JAVA_HOME?path.join(process.env.JAVA_HOME,'bin/java.exe'):'java';
 const jar=path.join(process.env.USERPROFILE,'.m2/repository/com/h2database/h2/2.4.240/h2-2.4.240.jar');
 const shell=spawnSync(java,['-cp',jar,'org.h2.tools.Shell','-url','jdbc:h2:file:./.local/campo/ecocompra06;MODE=MySQL;AUTO_SERVER=TRUE;IFEXISTS=TRUE','-user','sa','-password','','-sql',sql],{cwd:root,encoding:'utf8'});
 assert.equal(shell.status,0,shell.stderr);assert.ok(!shell.stdout.includes('Exception'),shell.stdout);
 fs.writeFileSync(path.join(out,name+'.sql'),sql);fs.writeFileSync(path.join(out,name+'.log'),shell.stdout);return data;
}
(async()=>{
 const r=await fetch('http://localhost:8080/api/auth/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'admin',password:config.AdminPassword})});assert.equal(r.status,200);auth=(await r.json()).accessToken;
 const catalog=await api('GET','/api/productos');assert.equal(catalog.length,3,'El ensayo requiere una base de practica con los tres productos iniciales y sin otros productos.');
 const categories=await api('GET','/api/categorias');assert.ok(!categories.some(c=>c.nombre==='Practica A06'),'Ya existe el conjunto A06. Use su base de practica o retire sus propios datos antes de repetir.');
 cat=await api('POST','/api/categorias',{nombre:'Practica A06',descripcion:'Datos ficticios para paginacion y rollback'},201);
 client=await api('POST','/api/clientes',{nombre:'Cliente Practica 06',correo:'practica06@example.com'},201);
 for(let i=1;i<=13;i++)created.push(await api('POST','/api/productos',{idCategoria:cat.idCategoria,nombre:i===13?'Z A06 Extra 100%_':'A06 Equipo '+String(i).padStart(2,'0'),precio:i===1?100:i===2?200:100+i*10,stock:i===2?0:10},201));
 fs.writeFileSync(path.join(out,'ids-prueba.json'),JSON.stringify({categoria:cat.idCategoria,cliente:client.idCliente,productos:created.map(p=>p.idProducto)},null,2));
 const docs=await api('GET','/v3/api-docs',null,200,'');fs.writeFileSync(path.join(out,'openapi.json'),JSON.stringify(docs,null,2));
 check('OpenAPI generado con seguridad Bearer','Endpoint paginado y esquema JWT','OpenAPI disponible',!!docs.paths['/api/productos/paginados']&&docs.components.securitySchemes.bearerAuth.scheme==='bearer');
 check('Login documentado sin exigir JWT','security vacío','security '+JSON.stringify(docs.paths['/api/auth/login'].post.security),docs.paths['/api/auth/login'].post.security?.length===0);
 const filtered=await api('GET','/api/productos/paginados?size=5&q=A06&idCategoria='+cat.idCategoria);
 check('JPQL combina nombre y categoria','13 coincidencias, 5 filas','Total '+filtered.totalElements+', filas '+filtered.content.length,filtered.totalElements===13&&filtered.content.length===5);
 const literal=await api('GET','/api/productos/paginados?q='+encodeURIComponent('%_'));
 check('JPQL trata comodines como texto literal','Una coincidencia','Total '+literal.totalElements,literal.totalElements===1);
 await api('GET','/api/productos/paginados?size=51',null,400);check('API limita tamaño de pagina','HTTP 400','HTTP 400',true);
 await api('GET','/api/productos/paginados',null,401,'');check('API paginada mantiene JWT','HTTP 401 sin token','HTTP 401',true);
 browser=await chromium.launch({channel:'msedge',headless:true});const ctx=await browser.newContext({viewport:{width:1440,height:1100},locale:'es-PE'}),page=await ctx.newPage();const errors=[];
 page.on('pageerror',e=>errors.push(e.message));
 const shot=(name,locator=page)=>locator.screenshot({path:path.join(out,name+'.png'),fullPage:locator===page});
 const login=async p=>{await p.goto('http://localhost:4200/login');await p.locator('#username').fill('admin');await p.locator('#password').fill(config.AdminPassword);await p.getByRole('button',{name:/Entrar al sistema/}).click();await p.waitForURL('**/inicio');await p.waitForLoadState('networkidle');};
 const nav=async name=>{await page.getByRole('link',{name:new RegExp(name)}).click();await page.waitForURL('**/'+name.toLowerCase());await page.waitForLoadState('networkidle');};
 const waitPage=async action=>{const response=page.waitForResponse(r=>r.url().includes('/api/productos/paginados'));await action();const r=await response;assert.equal(r.status(),200);await page.waitForLoadState('networkidle');return r.json();};
 await login(page);await nav('Productos');await page.getByText('Página 1 de 4',{exact:false}).waitFor();
 check('Angular muestra pagina inicial','5 filas, total 16 y Anterior bloqueado','Página 1 de 4',await page.locator('tbody tr').count()===5&&await page.getByRole('button',{name:'Anterior',exact:true}).isDisabled());await shot('01-paginacion-inicial');
 const firstIds=await page.locator('tbody strong').allTextContents();
 await waitPage(()=>page.getByRole('button',{name:'Siguiente',exact:true}).click());const secondNames=await page.locator('tbody strong').allTextContents();
 check('Navegacion a pagina siguiente','5 filas diferentes a la primera','Página 2',secondNames.length===5&&secondNames.every(n=>!firstIds.includes(n)));await shot('02-paginacion-siguiente');
 await waitPage(()=>page.getByRole('button',{name:'Última página',exact:true}).click());
 check('Ultima pagina parcial','Una fila y Siguiente bloqueado','Página 4 de 4',await page.locator('tbody tr').count()===1&&await page.getByRole('button',{name:'Siguiente',exact:true}).isDisabled());await shot('03-ultima-pagina');
 await page.getByRole('button',{name:'Eliminar Z A06 Extra 100%_',exact:true}).click();
 const deleted=page.waitForResponse(r=>r.request().method()==='DELETE'&&r.url().includes('/api/productos/'));await page.getByRole('button',{name:'Confirmar',exact:true}).click();assert.equal((await deleted).status(),204);await page.getByText('Página 3 de 3',{exact:false}).waitFor();await page.waitForLoadState('networkidle');
 check('Eliminar unica fila ajusta pagina','Retrocede a pagina valida, 15 resultados','Página 3 de 3',await page.locator('tbody tr').count()===5);await shot('04-reajuste-pagina');
 await page.locator('#busqueda').fill('Equipo 01');await waitPage(()=>page.getByRole('button',{name:'Aplicar filtros',exact:true}).click());
 check('Busqueda se ejecuta en servidor y reinicia pagina','Una fila, pagina 1','Una coincidencia',await page.locator('tbody strong').count()===1&&await page.locator('tbody').innerText().then(s=>s.includes('A06 Equipo 01')));await shot('05-busqueda-jpql');
 await page.locator('#busqueda').fill('no-existe-A06');await waitPage(()=>page.getByRole('button',{name:'Aplicar filtros',exact:true}).click());
 check('Busqueda vacia','0 resultados, controles deshabilitados','Página 0 de 0',await page.getByRole('button',{name:'Siguiente',exact:true}).isDisabled()&&await page.getByText('Página 0 de 0',{exact:false}).count()===1);await shot('06-sin-resultados');
 await waitPage(()=>page.getByRole('button',{name:'Limpiar filtros',exact:true}).click());await page.locator('#filtro-categoria').selectOption({label:'Practica A06'});await waitPage(()=>page.getByRole('button',{name:'Aplicar filtros',exact:true}).click());
 check('Filtro de categoria','12 resultados de la categoria','12 resultados',await page.getByText('12 resultados',{exact:false}).count()===1);await shot('07-filtro-categoria');
 await waitPage(()=>page.locator('#tamano-pagina').selectOption({label:'10'}));
 check('Cambio de tamaño de pagina','10 filas y pagina 1','10 filas',await page.locator('tbody strong').count()===10);await shot('08-tamano-pagina');
 await page.locator('#orden').selectOption('precio,desc');const ordered=await waitPage(()=>page.getByRole('button',{name:'Aplicar filtros',exact:true}).click());
 check('Orden por precio desde servidor','Precios descendentes','Orden descendente',ordered.content.every((p,i,a)=>i===0||a[i-1].precio>=p.precio));await shot('09-orden-precio');
 // Ensayo transaccional: la primera linea es valida y la segunda falla.
 await nav('Ventas');await page.locator('#vc').selectOption({label:client.nombre});
 await page.locator('#vp0').selectOption({label:created[0].nombre+' · 10 disponibles'});await page.locator('#vq0').fill('2');
 await page.getByRole('button',{name:'+ Agregar producto',exact:true}).click();await page.locator('#vp1').selectOption({label:created[1].nombre+' · 0 disponibles'});await page.locator('#vq1').fill('1');await page.locator('#vq1').press('Tab');
 const original=await snapshot('10-antes-transaccion');await shot('10-formulario-dos-lineas');
 let response=page.waitForResponse(r=>r.url().endsWith('/api/ventas')&&r.request().method()==='POST');await page.getByRole('button',{name:'Guardar venta',exact:true}).click();assert.equal((await response).status(),409);await page.getByRole('alert').waitFor();await shot('11-rollback-alta');
 const afterFailure=await snapshot('11-despues-rollback-alta');check('Rollback de alta con segunda linea sin stock','Ningun cambio en stock, venta ni detalles','Estado SQL y API conservado',JSON.stringify(original)===JSON.stringify(afterFailure));
 await api('PUT','/api/productos/'+created[1].idProducto,{idCategoria:cat.idCategoria,nombre:created[1].nombre,precio:created[1].precio,stock:5});
 response=page.waitForResponse(r=>r.url().endsWith('/api/ventas')&&r.request().method()==='POST');await page.getByRole('button',{name:'Guardar venta',exact:true}).click();const commitResponse=await response;assert.equal(commitResponse.status(),201);const sale=await commitResponse.json();await page.getByRole('status').waitFor();await page.waitForLoadState('networkidle');
 const committed=await snapshot('12-despues-commit');check('Venta de dos lineas confirma transaccion','Stock 8 y 4; una venta y dos detalles','Stocks '+committed.stocks.join(', '),committed.stocks[0]===8&&committed.stocks[1]===4&&committed.ventas.length===1&&committed.ventas[0].detalles.length===2);
 let row=page.getByRole('row').filter({hasText:client.nombre});await row.getByRole('button',{name:'Ver detalle',exact:true}).click();await shot('12-transaccion-exitosa');
 await row.getByRole('button',{name:'Editar',exact:true}).click();await page.getByRole('heading',{name:'Editar venta',exact:true}).waitFor();await page.locator('#vq0').fill('3');await page.locator('#vq1').fill('99');await page.locator('#vq1').press('Tab');
 response=page.waitForResponse(r=>r.url().endsWith('/api/ventas/'+sale.idVenta)&&r.request().method()==='PUT');await page.getByRole('button',{name:'Guardar venta',exact:true}).click();assert.equal((await response).status(),409);await page.getByRole('alert').waitFor();await shot('13-rollback-edicion');
 const editRollback=await snapshot('13-despues-rollback-edicion');check('Rollback de edicion restaura detalles borrados y stock','Mismos IDs, cantidades, precios y stocks','Estado anterior completo conservado',JSON.stringify(committed)===JSON.stringify(editRollback));
 await api('DELETE','/api/ventas/'+sale.idVenta,null,204);const final=await snapshot('14-despues-eliminar');check('Eliminar venta repone el inventario','Stock 10 y 5; ninguna venta del cliente','Stocks '+final.stocks.join(', '),final.stocks[0]===10&&final.stocks[1]===5&&final.ventas.length===0);
 // Swagger UI: ejecutar el mismo endpoint sin token y con Authorize.
 await page.goto('http://localhost:8080/swagger-ui/index.html');await page.waitForSelector('.opblock');const op=page.locator('.opblock').filter({has:page.locator('[data-path="/api/productos/paginados"]')});
 assert.equal(await op.count(),1);await op.locator('.opblock-summary').click();await op.locator('.opblock-body').waitFor();
 if(await op.getByRole('button',{name:'Try it out',exact:true}).count())await op.getByRole('button',{name:'Try it out',exact:true}).click();
 await op.evaluate(e=>e.scrollIntoView({block:'start'}));await page.screenshot({path:path.join(out,'15-swagger-parametros.png'),fullPage:false});
 response=page.waitForResponse(r=>r.url().includes('/api/productos/paginados'));await op.getByRole('button',{name:'Execute',exact:true}).click();const unauth=await response;check('Swagger ejecuta endpoint sin JWT','HTTP 401','HTTP '+unauth.status(),unauth.status()===401);await op.locator('.live-responses-table').waitFor();await shot('16-swagger-401',op.locator('.live-responses-table'));
 await page.getByRole('button',{name:'Authorize',exact:true}).first().click();await page.locator('.dialog-ux input').fill(auth);await page.locator('.dialog-ux').getByRole('button',{name:'Apply credentials',exact:true}).click();await page.locator('.dialog-ux').getByRole('button',{name:'Close',exact:true}).click();
 response=page.waitForResponse(r=>r.url().includes('/api/productos/paginados'));await op.getByRole('button',{name:'Execute',exact:true}).click();const authenticated=await response;check('Swagger Authorize permite consumir paginacion','HTTP 200 con JWT','HTTP '+authenticated.status(),authenticated.status()===200);
 await op.locator('.live-responses-table').getByText('200',{exact:true}).first().waitFor();await shot('17-swagger-200',op.locator('.live-responses-table'));
 // Una comprobacion de ancho movil, sin afirmar cobertura completa de dispositivos.
 const mobile=await browser.newContext({viewport:{width:390,height:844}}),mp=await mobile.newPage();await login(mp);await mp.getByRole('link',{name:/Productos/}).click();await mp.waitForURL('**/productos');await mp.waitForLoadState('networkidle');
 const overflow=await mp.evaluate(()=>document.documentElement.scrollWidth>innerWidth);check('Pantalla de productos a 390px','Sin desbordamiento horizontal global','Desbordamiento '+overflow,!overflow);await shot('18-vista-movil',mp.locator('.panel').first());await mobile.close();
 check('Navegador sin excepciones de pagina','Cero excepciones',errors.length+' excepciones',errors.length===0);
 // Retirar solo los registros del conjunto de esta prueba; guardar sus evidencias antes.
 for(const p of created.slice(0,12))await api('DELETE','/api/productos/'+p.idProducto,null,204);
 await api('DELETE','/api/clientes/'+client.idCliente,null,204);await api('DELETE','/api/categorias/'+cat.idCategoria,null,204);
 check('Limpieza de datos de prueba','Sin productos A06','0 coincidencias',(await api('GET','/api/productos/paginados?q=A06')).totalElements===0);
 console.log(JSON.stringify({casos:cases.length,fallos:0}));
})().catch(e=>{console.error(e);process.exitCode=1}).finally(async()=>{
 fs.writeFileSync(path.join(out,'casos.json'),JSON.stringify(cases,null,2));fs.writeFileSync(path.join(out,'http-control.json'),JSON.stringify(trace,null,2));if(browser)await browser.close();
});
