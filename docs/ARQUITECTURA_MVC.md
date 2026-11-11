# IncluyeLab: arquitectura MVC

Actualizado: 11 de noviembre de 2026 (Perú). Rúbrica T3, criterio "Implementación de MVC".

## 1. Capas y responsabilidades

| Capa | Paquete / carpeta | Responsabilidad | Regla que cumple |
| --- | --- | --- | --- |
| Modelo (datos) | `com.incluyelab.model` (20 clases) | JavaBeans: `Usuario`, `Oferta`, `Postulacion`, `Empresa`, `ResumenEmpresa`... | Solo estado y getters/setters |
| Acceso a datos | `com.incluyelab.dao` (12 clases) + `config/Conexion` | Todo el SQL y los procedimientos almacenados (`CallableStatement`) | Ninguna otra capa abre conexiones |
| Servicio | `com.incluyelab.service` | Reglas de aplicación y cálculos: `ResumenPanelService`, `CorreoOtpService`, `AlmacenCarnetConadis` | La vista no calcula totales |
| Controlador | `com.incluyelab.servlet` (28 servlets) + `filter/SesionFilter` | Recibe la petición, valida rol y CSRF, llama a DAO/servicio, publica atributos y reenvía al JSP | Sin SQL ni JDBC |
| Vista | `webapp/*.jsp`, `WEB-INF/*.jsp`, `WEB-INF/jspf/` | Muestra los atributos recibidos | Sin acceso a datos |

## 2. Flujo de una petición (ejemplo: panel de Empresa)

1. El navegador pide `GET /empresa`.
2. `SesionFilter` comprueba sesión, rol y que la cuenta siga activa en MySQL.
3. `EmpresaServlet` pide los datos a `EmpresaDAO`, `OfertaDAO`, `PostulacionDAO` y `NotificacionDAO`.
4. `ResumenPanelService.empresa(...)` calcula los totales y devuelve un `ResumenEmpresa`.
5. El servlet publica `ofertas`, `candidatos`, `notificaciones` y `resumen` con `request.setAttribute`.
6. `empresa.jsp` muestra los datos. Las tarjetas leen `${resumen.ofertas}`, `${resumen.candidatos}`, etc.

## 3. Cambios de esta iteración (11 de noviembre de 2026)

- **El JDBC salió de los controladores.** `CvServlet`, `FotoPerfilServlet` y
  `ConadisFotoServlet` tenían consultas SQL directas. Ahora usan
  `PostulacionDAO` (`idPostulanteDe`, `empresaTienePostulante`, `existePostulacionDe`),
  `PerfilPostulanteDAO` (`archivoCv`, `archivoFoto`) y `VerificacionConadisDAO`
  (`archivoCarnet`). Las reglas de permiso y la entrega del archivo no cambiaron.
- **Los cálculos salieron de las vistas.** Los totales de los dashboards de Empresa,
  Recursos Humanos y Soporte (y el filtro de cuentas internas de Administración) los
  calcula `ResumenPanelService`. Los JSP solo los leen.
- **Sidebar común** en `WEB-INF/jspf/sidebar.jspf`, alimentado por cada panel.

## 4. Cómo comprobarlo

Búsqueda sin resultados esperados (ninguna vista ni controlador usa JDBC):

```powershell
Get-ChildItem src\main\webapp -Recurse -Include *.jsp,*.jspf | Select-String -Pattern 'java\.sql|Conexion|prepareStatement'
Get-ChildItem src\main\java\com\incluyelab\servlet -Filter *.java | Select-String -Pattern 'prepareStatement|prepareCall|Conexion\.'
```

Prueba funcional el 11 de noviembre de 2026, en el navegador con cuentas de prueba:
los paneles de Administración, Empresa, Recursos Humanos y Soporte muestran los mismos
totales que antes del cambio. Los endpoints `/cv`, `/foto-perfil` y `/conadis-foto`
devuelven 200 al titular o a quien tiene permiso y 403 a quien no lo tiene.

## 5. Deuda declarada

- Los JSP siguen teniendo cientos de scriptlets (recorridos de listas con `for`,
  conversiones de tipo y formato). No se usa JSTL; el escape de HTML se hace con el
  método `h()` de `helpers.jspf`. Migrarlos a JSTL/EL es la mejora pendiente más
  grande de esta capa.
- Los servlets crean sus DAO directamente; no hay una capa de servicio para cada caso de
  uso. Las reglas de negocio de escritura (transiciones de estado, permisos de
  propietario) viven en los DAO y en procedimientos almacenados.
- `index.jsp`, `postulante.jsp`, `perfil-postulante.jsp` y otras vistas siguen
  preparando algunos datos en el propio JSP.
