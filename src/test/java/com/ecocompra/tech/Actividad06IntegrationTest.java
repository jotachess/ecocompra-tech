package com.ecocompra.tech;

import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import jakarta.persistence.EntityManagerFactory;
import com.ecocompra.tech.security.*;
import com.ecocompra.tech.entity.*;
import com.ecocompra.tech.repository.*;
import com.ecocompra.tech.service.ProductoService;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc
@TestPropertySource(properties={"spring.jpa.properties.hibernate.generate_statistics=true","spring.jpa.properties.hibernate.session.events.log=false"})
class Actividad06IntegrationTest {
 @Autowired MockMvc mvc; @Autowired ObjectMapper mapper;
 @Autowired UsuarioRepository usuarios; @Autowired PasswordEncoder encoder;
 @Autowired ProductoRepository productos; @Autowired CategoriaRepository categorias;
 @Autowired ClienteRepository clientes; @Autowired VentaRepository ventas; @Autowired DetalleVentaRepository detalles;
 @Autowired ProductoService productoService; @Autowired EntityManagerFactory emf;
 String token;long category,client,first,second;
 @BeforeEach void setup() throws Exception {
  detalles.deleteAll();ventas.deleteAll();productos.deleteAll();categorias.deleteAll();clientes.deleteAll();usuarios.deleteAll();
  Usuario u=new Usuario();u.setUsername("admin");u.setRol(Rol.ADMIN);u.setPasswordHash(encoder.encode("ClaveTestSeguraA06!"));usuarios.saveAndFlush(u);
  var response=mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"admin\",\"password\":\"ClaveTestSeguraA06!\"}"))
    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();token=mapper.readTree(response).get("accessToken").asText();
  Categoria c=new Categoria();c.setNombre("Categoria A06");category=categorias.saveAndFlush(c).getIdCategoria();
  Cliente cl=new Cliente();cl.setNombre("Cliente A06");client=clientes.saveAndFlush(cl).getIdCliente();
  for(int i=0;i<12;i++) {
   Producto p=new Producto();p.setNombre("Equipo A06 "+String.format("%02d",i));p.setCategoria(c);p.setPrecio(new BigDecimal(i<6?"100.00":"200.00"));p.setStock(i==1?0:10);
   p=productos.saveAndFlush(p);if(i==0)first=p.getIdProducto();if(i==1)second=p.getIdProducto();
  }
 }
 org.springframework.test.web.servlet.ResultActions page(String query) throws Exception {
  return mvc.perform(get(java.net.URI.create("/api/productos/paginados"+query)).header("Authorization","Bearer "+token));
 }
 @Test void primeraPaginaYMetadatos() throws Exception {
  page("?page=0&size=5").andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(5))
    .andExpect(jsonPath("$.totalElements").value(12)).andExpect(jsonPath("$.totalPages").value(3))
    .andExpect(jsonPath("$.first").value(true)).andExpect(jsonPath("$.last").value(false));
 }
 @Test void paginasSinRepetirIdentificadores() throws Exception {
  Set<Long> ids=new HashSet<>();for(int i=0;i<3;i++) {
   var r=page("?page="+i+"&size=5").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
   for(var item:mapper.readTree(r).get("content"))assertTrue(ids.add(item.get("idProducto").asLong()));
  }assertEquals(12,ids.size());
 }
 @Test void ultimaPaginaParcialYFueraDeRango() throws Exception {
  page("?page=2&size=5").andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(2)).andExpect(jsonPath("$.last").value(true));
  page("?page=3&size=5").andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
 }
 @Test void filtroJpqlNombreYCategoria() throws Exception {
  page("?q=equipo%20a06%200&size=5&idCategoria="+category).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(10));
  page("?q=no-existe").andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
 }
 @Test void comodinesSeBuscanComoTextoLiteral() throws Exception {
  Producto p=productos.findById(first).orElseThrow();p.setNombre("Equipo 100%_local!");productos.saveAndFlush(p);
  page("?q=%25_").andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
 }
 @Test void rechazaLimitesYOrdenNoPermitido() throws Exception {
  for(String q:List.of("?page=-1","?size=0","?size=51","?sort=passwordHash","?direction=otro","?idCategoria=-2","?q="+"a".repeat(121)))
   page(q).andExpect(status().isBadRequest());
 }
 @Test void ordenTieneDesempatePorId() throws Exception {
  var r=page("?size=50&sort=precio&direction=desc").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
  var content=mapper.readTree(r).get("content");BigDecimal previous=null;long previousId=0;
  for(var item:content) {
   var price=item.get("precio").decimalValue();long id=item.get("idProducto").asLong();
   if(previous!=null){assertTrue(previous.compareTo(price)>=0);if(previous.compareTo(price)==0)assertTrue(id>previousId);}
   previous=price;previousId=id;
  }
 }
 @Test void sinTokenEs401() throws Exception {mvc.perform(get("/api/productos/paginados")).andExpect(status().isUnauthorized());}
 @Test void consultaPaginaConCategoriaUsaDosSentencias() {
  var stats=emf.unwrap(org.hibernate.SessionFactory.class).getStatistics();stats.clear();
  var page=productoService.paginar(0,5,"",null,"nombre","asc");assertEquals(5,page.content().size());
  page.content().forEach(p->assertNotNull(p.getCategoria().getNombre()));
  assertEquals(2,stats.getPrepareStatementCount(),"Contenido y count; no una consulta por cada categoria");
 }
 String sale(int qty1,int qty2) throws Exception {
  return mapper.writeValueAsString(Map.of("idCliente",client,"detalles",List.of(Map.of("idProducto",first,"cantidad",qty1),Map.of("idProducto",second,"cantidad",qty2))));
 }
 @Test void rollbackAltaDespuesDeDescontarPrimeraLinea() throws Exception {
  mvc.perform(post("/api/ventas").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(sale(2,1)))
    .andExpect(status().isConflict());
  assertEquals(10,productos.findById(first).orElseThrow().getStock());assertEquals(0,productos.findById(second).orElseThrow().getStock());
  assertEquals(0,ventas.count());assertEquals(0,detalles.count());
 }
 @Test void transaccionExitosaConDosLineas() throws Exception {
  var p=productos.findById(second).orElseThrow();p.setStock(5);productos.saveAndFlush(p);
  mvc.perform(post("/api/ventas").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(sale(2,1))).andExpect(status().isCreated());
  assertEquals(8,productos.findById(first).orElseThrow().getStock());assertEquals(4,productos.findById(second).orElseThrow().getStock());
  assertEquals(1,ventas.count());assertEquals(2,detalles.count());
 }
 @Test void rollbackEdicionRestauraDetallesYStock() throws Exception {
  var r=mvc.perform(post("/api/ventas").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON)
    .content(mapper.writeValueAsString(Map.of("idCliente",client,"detalles",List.of(Map.of("idProducto",first,"cantidad",1))))))
    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
  long id=mapper.readTree(r).get("idVenta").asLong();long detail=detalles.findByVentaIdVenta(id).getFirst().getIdDetalle();
  mvc.perform(put("/api/ventas/"+id).header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(sale(3,1))).andExpect(status().isConflict());
  assertEquals(9,productos.findById(first).orElseThrow().getStock());assertEquals(1,ventas.count());
  var old=detalles.findByVentaIdVenta(id);assertEquals(1,old.size());assertEquals(detail,old.getFirst().getIdDetalle());assertEquals(1,old.getFirst().getCantidad());
 }
 @Test void swaggerPublicoConEsquemaBearerYEndpointPaginado() throws Exception {
  mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
    .andExpect(jsonPath("$.paths['/api/productos/paginados'].get").exists());
  mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
 }
}
