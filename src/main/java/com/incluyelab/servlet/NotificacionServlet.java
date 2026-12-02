package com.incluyelab.servlet;

import com.incluyelab.dao.DAOFactory;
import com.incluyelab.filter.SesionFilter;
import com.incluyelab.model.Usuario;
import java.io.IOException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet("/notificacion")
public class NotificacionServlet extends HttpServlet {
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        HttpSession sesion = req.getSession(false);
        Usuario usuario = sesion == null ? null : (Usuario) sesion.getAttribute("usuario");
        if (usuario == null) {
            res.sendError(403);
            return;
        }
        Object token = sesion.getAttribute("notifCsrf");
        if (token == null || !token.equals(req.getParameter("csrf"))) {
            res.sendError(403);
            return;
        }
        try {
            int id = "todas".equals(req.getParameter("accion")) ? 0 : Integer.parseInt(req.getParameter("id"));
            if (id < 0) {
                throw new NumberFormatException();
            }
            DAOFactory.notificacion().marcarLeida(usuario.getIdUsuario(), id);
            res.sendRedirect(req.getContextPath() + SesionFilter.panel(usuario) + "#notificaciones");
        } catch (Exception ex) {
            res.sendError(400, "Notificación no válida.");
        }
    }
}
