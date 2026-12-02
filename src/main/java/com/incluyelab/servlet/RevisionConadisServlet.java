package com.incluyelab.servlet;

import com.incluyelab.dao.DAOFactory;
import com.incluyelab.dao.HistorialConadisDAO;
import com.incluyelab.dao.VerificacionConadisDAO;
import com.incluyelab.model.Usuario;
import com.incluyelab.model.VerificacionConadis;
import java.io.IOException;
import java.sql.SQLException;
import java.util.UUID;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/revision-conadis")
public class RevisionConadisServlet extends HttpServlet {
    private final VerificacionConadisDAO dao = DAOFactory.verificacionConadis();
    private final HistorialConadisDAO historialDao = DAOFactory.historialConadis();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        Usuario actor = (Usuario) req.getSession().getAttribute("usuario");
        if (actor == null) {
            res.sendRedirect(req.getContextPath() + "/login?sesion=requerida");
            return;
        }
        if (!"RECURSOS_HUMANOS".equals(actor.getRol())) {
            res.sendError(403, "Acceso exclusivo para Recursos Humanos.");
            return;
        }

        try {
            int usuarioId = Integer.parseInt(req.getParameter("id"));
            VerificacionConadis verif = dao.buscarPorUsuario(usuarioId);
            if (verif == null) {
                res.sendError(404, "No se encontró la verificación de CONADIS solicitada.");
                return;
            }

            if (req.getSession().getAttribute("revisionConadisCsrf") == null) {
                req.getSession().setAttribute("revisionConadisCsrf", UUID.randomUUID().toString());
            }

            req.setAttribute("verificacion", verif);
            req.setAttribute("historial", historialDao.listarPorVerificacion(verif.getIdVerificacion()));
            req.setAttribute("discapacidades", dao.listarDiscapacidades());
            req.getRequestDispatcher("/WEB-INF/conadis-revision.jsp").forward(req, res);
        } catch (NumberFormatException ex) {
            res.sendError(404);
        } catch (SQLException ex) {
            log("Error al cargar revisión de carnet CONADIS", ex);
            res.sendError(503);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        Usuario actor = (Usuario) req.getSession().getAttribute("usuario");
        if (actor == null || !"RECURSOS_HUMANOS".equals(actor.getRol())) {
            res.sendError(403);
            return;
        }

        Object token = req.getSession().getAttribute("revisionConadisCsrf");
        if (token == null || !token.equals(req.getParameter("csrf"))) {
            res.sendError(403, "Token de seguridad no válido.");
            return;
        }

        try {
            int usuarioId = Integer.parseInt(req.getParameter("id"));
            String decision = req.getParameter("decision");
            String motivo = req.getParameter("motivo");
            Integer idDiscapacidad = null;
            String discParam = req.getParameter("idDiscapacidad");
            if (discParam != null && !discParam.trim().isEmpty()) {
                try {
                    idDiscapacidad = Integer.parseInt(discParam.trim());
                } catch (NumberFormatException ignored) {
                    // Validación delegada al DAO.
                }
            }

            dao.revisar(usuarioId, decision, motivo, actor.getIdUsuario(),
                    req.getParameter("rui"), req.getParameter("dni"),
                    req.getParameter("apellidos"), req.getParameter("nombres"),
                    req.getParameter("fechaCaducidad"), idDiscapacidad);

            req.getSession().setAttribute("rrhhNotice",
                    "Decisión guardada con éxito. El postulante verá el resultado al ingresar a la plataforma.");
            res.sendRedirect(req.getContextPath() + "/recursos-humanos#conadis");
        } catch (IllegalArgumentException ex) {
            req.setAttribute("error", ex.getMessage());
            doGet(req, res);
        } catch (SQLException ex) {
            log("Error al registrar revisión de carnet CONADIS", ex);
            String msg = SqlBusinessErrors.isBusinessRule(ex)
                    ? SqlBusinessErrors.message(ex, "La revisión no pudo aplicarse por reglas de negocio.")
                    : ex.getErrorCode() == 1062
                            ? "El RUI o DNI ingresado ya pertenece a otra cuenta."
                            : "Error al guardar la revisión en la base de datos.";
            req.setAttribute("error", msg);
            doGet(req, res);
        }
    }
}
