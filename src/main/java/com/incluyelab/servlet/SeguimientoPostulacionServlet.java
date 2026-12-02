package com.incluyelab.servlet;

import com.incluyelab.dao.DAOFactory;
import com.incluyelab.model.Usuario;
import java.io.IOException;
import java.sql.SQLException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/empresa/postulacion")
public class SeguimientoPostulacionServlet extends HttpServlet {
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        Usuario u = (Usuario) req.getSession().getAttribute("usuario");
        Object token = req.getSession().getAttribute("empresaCsrf");
        if (u == null || !"EMPRESA".equals(u.getRol()) || token == null || !token.equals(req.getParameter("csrf"))) {
            res.sendError(403);
            return;
        }
        try {
            int id = Integer.parseInt(req.getParameter("id"));
            if ("eliminar".equals(req.getParameter("accion"))) {
                DAOFactory.postulacion().eliminarPorEmpresa(id, u.getIdUsuario());
                req.getSession().setAttribute("empresaNotice", "La postulación fue eliminada.");
            } else {
                String estado = req.getParameter("estado");
                DAOFactory.postulacion().actualizarEstadoEmpresa(id, u.getIdUsuario(), estado);
                req.getSession().setAttribute("empresaNotice", "rechazado".equals(estado)
                        ? "El candidato quedó como no seleccionado. La postulación se conserva en el historial."
                        : "Estado de la postulación actualizado.");
            }
            res.sendRedirect(req.getContextPath() + "/empresa#candidatos");
        } catch (IllegalArgumentException | SQLException ex) {
            log("No se pudo actualizar la postulacion", ex);
            req.getSession().setAttribute("empresaError",
                    ex instanceof IllegalArgumentException ? ex.getMessage() : "No se pudo guardar el cambio.");
            res.sendRedirect(req.getContextPath() + "/empresa#candidatos");
        }
    }
}
