# IncluyeLab: definición funcional por rol y medición de avance

Actualizado: 11 de noviembre de 2026 (Perú). Rúbrica T3, criterio
"Definición funcional por cada rol - medición de avance".

## 1. Cómo se mide el avance

Cada rol tiene una lista cerrada de funciones. Cada función se marca con un estado:

| Estado | Valor | Significado |
| --- | --- | --- |
| Implementada | 1 | El código existe, está conectado a MySQL y es accesible desde el panel del rol |
| Parcial | 0,5 | Existe una parte, pero falta algo declarado en la columna Observación |
| Pendiente | 0 | Definida, pero todavía no construida |

**Avance del rol = suma de valores ÷ número de funciones.**

Qué mide y qué no mide: el porcentaje mide cobertura funcional según la revisión del
código (servlets, DAO, JSP y scripts SQL). No es un resultado de pruebas. Verificado el
11 de noviembre de 2026 en el navegador: inicio de sesión, redirección y carga del panel
de los cinco roles, con su sidebar y sus tarjetas de resumen. El resto de funciones se
respalda con el archivo indicado y con las pruebas de `tools/` y `database/tests/`
descritas en `docs/VERIFICACION_RUBRICA.md`.

## 2. Resumen de avance

| Rol | Panel | Funciones | Valor | Avance |
| --- | --- | ---: | ---: | ---: |
| Administrador | `/admin` | 7 | 7 | 100 % |
| Empresa | `/empresa` | 9 | 9 | 100 % |
| Postulante | `/postulante` | 10 | 8,5 | 85 % |
| Recursos Humanos | `/recursos-humanos` | 6 | 5,5 | 92 % |
| Soporte Técnico | `/soporte-tecnico` | 8 | 8 | 100 % |
| Transversales (todos los roles) | varias | 6 | 4 | 67 % |
| **Total** | | **46** | **42** | **91 %** |

Nota: el 100 % de un rol significa que cubrió todas las funciones que se le definieron en
esta lista, no que el producto esté terminado. Lo que sigue pendiente aparece en la
sección 9.

## 3. Administrador

Objetivo: gobernar cuentas internas y supervisar la plataforma sin intervenir en
operaciones que pertenecen a otros roles.

| N.º | Función | Estado | Evidencia |
| --- | --- | --- | --- |
| A1 | Acceso por rol y panel con métricas globales | Implementada | `admin.jsp`, `AdminServlet`, `SesionFilter` |
| A2 | Crear, editar, dar de baja y eliminar cuentas internas | Implementada | `AdminServlet` (`guardar`, `dar_baja`, `eliminar`), `AdminDAO`, `admin-form.jsp`, `admin-delete.jsp` |
| A3 | Revisar fichas de empresa: aprobar o rechazar con motivo | Implementada | `RevisionEmpresaServlet`, `EmpresaDAO.revisar`, `empresa-revision.jsp` |
| A4 | Consultar ofertas | Implementada | `AdminServlet`, `OfertaDAO.listarTodas` |
| A5 | Consultar postulaciones | Implementada | `AdminServlet`, `PostulacionDAO.listarTodas` |
| A6 | Consultar evaluaciones de RR. HH. e incidencias | Implementada | `RecursosHumanosDAO.listarTodas`, `IncidenciaDAO.listarTodas` |
| A7 | Cambiar su propia contraseña | Implementada | `PerfilServlet`, `perfil.jsp`, `UsuarioDAO` |

Sidebar: Resumen, Usuarios, Crear cuenta interna, Empresas, Ofertas, Recursos Humanos,
Soporte e incidencias, Postulaciones, Ver portal.

## 4. Empresa

Objetivo: presentar la empresa, publicar ofertas inclusivas y gestionar a los candidatos.

| N.º | Función | Estado | Evidencia |
| --- | --- | --- | --- |
| E1 | Registro con RUC y ficha pendiente de aprobación | Implementada | `RegistroServlet`, `registro.jsp`, `EmpresaDAO.guardarFicha` |
| E2 | Editar la presentación de la empresa | Implementada | `FichaEmpresaServlet`, `empresa-ficha.jsp` |
| E3 | Publicar, editar, cerrar y eliminar ofertas (solo empresa aprobada) | Implementada | `OfertaServlet`, `OfertaDAO.registrar/actualizar/eliminar` |
| E4 | Declarar apoyos y adaptaciones por oferta | Implementada | `ApoyosOferta`, `apoyos-form.jspf` |
| E5 | Ver candidatos y su perfil | Implementada | `CandidatoServlet`, `candidato.jsp` |
| E6 | Cambiar el estado o eliminar una postulación | Implementada | `SeguimientoPostulacionServlet`, `PostulacionDAO` |
| E7 | Conversar con el candidato | Implementada | `ConversacionServlet`, `ConversacionDAO` |
| E8 | Notificaciones | Implementada | `NotificacionServlet`, `NotificacionDAO` |
| E9 | Dashboard con resumen de ofertas y candidatos | Implementada | `empresa.jsp` (tarjetas agregadas el 11-nov-2026) |

Sidebar: Candidatos, Notificaciones, Mis ofertas, Nueva oportunidad, Presentación de mi
empresa, Ver portal de empleos.

## 5. Postulante

Objetivo: encontrar ofertas con los apoyos que necesita, postular y mantener su perfil.

| N.º | Función | Estado | Evidencia / Observación |
| --- | --- | --- | --- |
| P1 | Registro con verificación del correo por código OTP | Implementada | `RegistroServlet`, `VerificacionCorreoServlet`, `OtpDAO` |
| P2 | Verificación CONADIS: solicitud y carnet | Implementada | `VerificacionConadisServlet`, `ConadisFotoServlet` |
| P3 | Buscar y filtrar ofertas por apoyos | Implementada | `InicioServlet`, `OfertaDAO.buscarPublicas`, `index.jsp` |
| P4 | Postular y retirar una postulación | Implementada | `PostularServlet`, `PostulacionDAO` |
| P5 | Perfil profesional y CV: experiencia, educación y certificaciones | Implementada | `PerfilPostulanteServlet`, `CvServlet`, `PerfilPostulanteDAO` |
| P6 | Conversar con la empresa | Implementada | `ConversacionServlet` |
| P7 | Notificaciones | Implementada | `NotificacionServlet` |
| P8 | Ofertas guardadas | Parcial | Los favoritos viven en el navegador, no están sincronizados con MySQL |
| P9 | Ayudas de accesibilidad (13 necesidades) | Implementada | `AccesibilidadServlet`, `visual.js`, `docs/ACCESIBILIDAD.md` |
| P10 | Apoyos de empleo estructurado y neurodivergencia (fase 2) | Pendiente | Declarada como fase 2 en `docs/VERIFICACION_RUBRICA.md` |

Sidebar: Mis postulaciones, Ofertas disponibles, Notificaciones, Ofertas guardadas, Mi
perfil y CV, Buscar empleo.

## 6. Recursos Humanos

Objetivo: evaluar candidatos con criterios de compatibilidad y validar documentos
CONADIS.

| N.º | Función | Estado | Evidencia / Observación |
| --- | --- | --- | --- |
| H1 | Pipeline de candidatos postulados | Implementada | `RecursosHumanosServlet`, `RecursosHumanosDAO.candidatos` |
| H2 | Consultar expediente y CV del candidato | Implementada | `CandidatoServlet` (`/recursos-humanos/candidato`) |
| H3 | Crear, editar y eliminar evaluaciones (borradores propios) | Implementada | `RecursosHumanosDAO.guardar/eliminar`, procedimientos `sp_evaluacion_*` |
| H4 | Porcentaje de compatibilidad y dictamen | Implementada | `EvaluacionRRHH`, `recursos-humanos.jsp` |
| H5 | Revisar solicitudes CONADIS: aprobar o rechazar | Implementada | `RevisionConadisServlet`, `conadis-revision.jsp` |
| H6 | Validar el carnet contra el servicio oficial de CONADIS | Parcial | Existe la interfaz `VerificadorConadisOficial`, pero no hay servicio configurado (`VerificadorConadisNoConfigurado`); la revisión es manual |

Sidebar: Pipeline de candidatos, Historial de evaluaciones, Formulario de evaluación,
Verificación CONADIS.

## 7. Soporte Técnico

Objetivo: atender incidencias y proteger el acceso a las cuentas con acciones auditadas.

| N.º | Función | Estado | Evidencia |
| --- | --- | --- | --- |
| S1 | Recibir reportes públicos | Implementada | `IncidenciaDAO.registrarExterna` |
| S2 | Crear, actualizar y eliminar incidencias internas | Implementada | `SoporteTecnicoServlet`, procedimientos `sp_incidencia_*` |
| S3 | Buscar cuentas con correos parcialmente ocultos | Implementada | `IncidenciaDAO.buscarUsuarios` |
| S4 | Verificar la identidad antes de acciones sensibles | Implementada | `IncidenciaDAO.verificarIdentidad` |
| S5 | Desbloquear cuentas | Implementada | `IncidenciaDAO.desbloquearCuenta` |
| S6 | Restablecer una clave temporal (30 minutos) | Implementada | `IncidenciaDAO.restablecerClave` |
| S7 | Enviar notificación a un usuario | Implementada | `IncidenciaDAO.enviarNotificacion` |
| S8 | Historial de auditoría | Implementada | `IncidenciaDAO.historial` |

Sidebar: Buscar cuentas, Nueva incidencia, Tickets, Auditoría, Notificaciones.

## 8. Funciones transversales

| N.º | Función | Estado | Evidencia / Observación |
| --- | --- | --- | --- |
| T1 | Inicio de sesión con redirección por rol | Implementada | `LoginServlet`, `SesionFilter` |
| T2 | Cierre de sesión y expiración por inactividad (30 min) | Implementada | `LogoutServlet`, `web.xml` |
| T3 | Mi perfil y cambio de contraseña | Implementada | `PerfilServlet`, `UsuarioDAO` |
| T4 | Control de acceso por rol y token CSRF en escrituras | Implementada | `SesionFilter`, formularios con `csrf` |
| T5 | Recuperación de contraseña por autoservicio | Pendiente | Hoy la recuperación es asistida por Soporte Técnico (S6) |
| T6 | HTTPS y endurecimiento para publicación real | Pendiente | `docs/VERIFICACION_RUBRICA.md`, sección 6: proyecto académico local |

## 9. Pendientes declarados

- Fase 2 de filtros: empleo con apoyo, entornos estructurados y neurodivergencia (P10).
- Fase 3: coincidencia voluntaria con preferencias guardadas del postulante.
- Sincronizar favoritos con MySQL (P8).
- Validación oficial de CONADIS con un servicio real (H6).
- Recuperación de contraseña por autoservicio y HTTPS (T5, T6).
- Pruebas con lectores de pantalla reales y dispositivos braille; el portal no acredita
  certificación de accesibilidad.

## 10. Cómo actualizar esta medición

1. Cambia el estado de la función en su tabla (Implementada = 1, Parcial = 0,5,
   Pendiente = 0).
2. Recalcula: suma de valores ÷ número de funciones del rol.
3. Actualiza la tabla de la sección 2 y la fecha del encabezado.
