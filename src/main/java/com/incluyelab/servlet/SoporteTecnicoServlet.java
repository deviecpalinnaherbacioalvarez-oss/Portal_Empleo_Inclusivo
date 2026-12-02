package com.incluyelab.servlet;

import com.incluyelab.dao.AuditoriaSoporteDAO;
import com.incluyelab.dao.DAOFactory;
import com.incluyelab.dao.IncidenciaSoporteDAO;
import com.incluyelab.model.IncidenciaSoporte;
import com.incluyelab.model.Usuario;
import com.incluyelab.security.Passwords;
import com.incluyelab.security.RateLimiter;
import com.incluyelab.service.Configuracion;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Collections;
import java.util.UUID;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet({ "/soporte", "/soporte-tecnico" })
public class SoporteTecnicoServlet extends HttpServlet {

    private final IncidenciaSoporteDAO incidenciaDao = DAOFactory.incidenciaSoporte();
    private final AuditoriaSoporteDAO auditoriaDao = DAOFactory.auditoriaSoporte();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        if (req.getSession().getAttribute("soporteCsrf") == null) {
            req.getSession().setAttribute("soporteCsrf", UUID.randomUUID().toString());
        }
        if ("/soporte".equals(req.getServletPath())) {
            req.getRequestDispatcher("/WEB-INF/soporte.jsp").forward(req, res);
            return;
        }
        if (req.getSession().getAttribute("notifCsrf") == null) {
            req.getSession().setAttribute("notifCsrf", UUID.randomUUID().toString());
        }
        Usuario u = usuario(req);
        if (u == null || !"SOPORTE_TECNICO".equals(u.getRol())) {
            res.sendError(403);
            return;
        }
        try {
            req.setAttribute("incidencias", incidenciaDao.listarPorResponsable(u.getIdUsuario()));
            req.setAttribute("notificaciones", DAOFactory.notificacion().listarPorUsuario(u.getIdUsuario()));
            req.setAttribute("historial", auditoriaDao.listarPorResponsable(u.getIdUsuario()));

            String buscar = req.getParameter("buscarUsuario");
            req.setAttribute("usuariosSoporte", buscar == null || buscar.trim().isEmpty()
                    ? Collections.emptyList()
                    : incidenciaDao.buscarUsuariosAfectados(u.getIdUsuario(), buscar));

            req.setAttribute("minutosClaveTemporal",
                    Math.max(10, Configuracion.getInt(Configuracion.CLAVE_TEMPORAL_MINUTOS_VIGENCIA, 30)));
            Object correoTemporal = req.getSession().getAttribute("correoTemporal");
            if (correoTemporal != null) {
                req.setAttribute("correoTemporal", correoTemporal);
                req.setAttribute("expiraTemporal", req.getSession().getAttribute("expiraTemporal"));
                req.getSession().removeAttribute("correoTemporal");
                req.getSession().removeAttribute("expiraTemporal");
            }
            req.getRequestDispatcher("/WEB-INF/soporte-tecnico.jsp").forward(req, res);
        } catch (SQLException ex) {
            log("No se pudo cargar soporte", ex);
            res.sendError(503);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        Object token = req.getSession().getAttribute("soporteCsrf");
        if (token == null || !token.equals(req.getParameter("csrf"))) {
            res.sendError(403);
            return;
        }
        Usuario u = usuario(req);
        try {
            if ("/soporte".equals(req.getServletPath())) {
                long espera = RateLimiter.verificarYRegistrarReporteSoporte(RateLimiter.extraerIp(req));
                if (espera > 0) {
                    req.setAttribute("error", "Has enviado demasiados reportes en poco tiempo. Espera "
                            + RateLimiter.formatearEspera(espera) + " antes de enviar otro.");
                    res.setStatus(429);
                    req.getRequestDispatcher("/WEB-INF/soporte.jsp").forward(req, res);
                    return;
                }
                IncidenciaSoporte externa = new IncidenciaSoporte();
                externa.setIdCreador(u == null ? null : u.getIdUsuario());
                externa.setCorreo(req.getParameter("correo"));
                externa.setCategoria(req.getParameter("categoria"));
                externa.setTitulo(req.getParameter("titulo"));
                externa.setDescripcion(req.getParameter("descripcion"));
                incidenciaDao.registrarExterna(externa);
                req.getSession().setAttribute("soporteCsrf", UUID.randomUUID().toString());
                res.sendRedirect(req.getContextPath() + "/soporte?ok=1");
                return;
            }
            if (u == null || !"SOPORTE_TECNICO".equals(u.getRol())) {
                res.sendError(403);
                return;
            }

            String accion = req.getParameter("accion");
            if (accion == null || accion.isEmpty()) {
                accion = "actualizar";
            }
            int id = "crear".equals(accion) ? 0 : numero(req, "id");

            if ("crear".equals(accion)) {
                IncidenciaSoporte nueva = new IncidenciaSoporte();
                nueva.setCategoria(req.getParameter("categoria"));
                nueva.setTitulo(req.getParameter("titulo"));
                nueva.setDescripcion(req.getParameter("descripcion"));
                nueva.setPrioridad(req.getParameter("prioridad"));
                incidenciaDao.crearInterna(nueva, u.getIdUsuario());
            } else if ("actualizar".equals(accion)) {
                IncidenciaSoporte editada = new IncidenciaSoporte();
                editada.setIdIncidencia(id);
                editada.setTitulo(req.getParameter("titulo"));
                editada.setDescripcion(req.getParameter("descripcion"));
                editada.setCategoria(req.getParameter("categoria"));
                editada.setPrioridad(req.getParameter("prioridad"));
                editada.setDecision(req.getParameter("decision"));
                editada.setEstado(req.getParameter("estado"));
                editada.setSolucion(req.getParameter("solucion"));
                incidenciaDao.actualizar(editada, u.getIdUsuario());
            } else if ("eliminar".equals(accion)) {
                incidenciaDao.eliminar(id, u.getIdUsuario());
            } else if ("verificar".equals(accion)) {
                incidenciaDao.verificarIdentidad(
                        u.getIdUsuario(), id, numero(req, "idUsuario"),
                        req.getParameter("metodoVerificacion"), req.getParameter("motivoAccion"),
                        req.getParameter("correoConfirmado"), "1".equals(req.getParameter("identidadConfirmada")));
            } else if ("desbloquear".equals(accion)) {
                incidenciaDao.desbloquearCuenta(u.getIdUsuario(), id);
            } else if ("notificar".equals(accion)) {
                incidenciaDao.enviarNotificacion(u.getIdUsuario(), id, req.getParameter("mensaje"));
            } else if ("restablecer".equals(accion)) {
                String claveTemp = Passwords.temporary();
                String correo = incidenciaDao.restablecerClave(u.getIdUsuario(), id, claveTemp);
                int minutosVigencia = Math.max(10,
                        Configuracion.getInt(Configuracion.CLAVE_TEMPORAL_MINUTOS_VIGENCIA, 30));
                req.getSession().setAttribute("correoTemporal", correo);
                req.getSession().setAttribute("expiraTemporal", minutosVigencia + " minutos");
            } else {
                throw new IllegalArgumentException("Acción de soporte no permitida.");
            }
            res.sendRedirect(req.getContextPath() + "/soporte-tecnico?ok=1");
        } catch (IllegalArgumentException ex) {
            req.setAttribute("error", ex.getMessage());
            res.setStatus(400);
            doGet(req, res);
        } catch (IllegalStateException ex) {
            log("No se pudo enviar la contraseña temporal por correo", ex);
            req.setAttribute("error", "No se pudo enviar la contraseña temporal al correo registrado del titular. " + ex.getMessage());
            res.setStatus(503);
            doGet(req, res);
        } catch (SQLException ex) {
            if (SqlBusinessErrors.isBusinessRule(ex)) {
                req.setAttribute("error", SqlBusinessErrors.message(ex, "La operación fue rechazada."));
                res.setStatus(400);
                doGet(req, res);
            } else {
                log("No se pudo guardar la incidencia", ex);
                res.sendError(503, "No se pudo conectar con la base de datos.");
            }
        }
    }

    private Usuario usuario(HttpServletRequest req) {
        HttpSession s = req.getSession(false);
        return s == null ? null : (Usuario) s.getAttribute("usuario");
    }

    private int numero(HttpServletRequest req, String campo) {
        try {
            int n = Integer.parseInt(req.getParameter(campo));
            if (n > 0) {
                return n;
            }
        } catch (Exception ex) {
            // Valor inválido; controlado abajo.
        }
        throw new IllegalArgumentException("Selecciona una incidencia válida.");
    }
}
