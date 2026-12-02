package com.incluyelab.servlet;

import com.incluyelab.dao.DAOFactory;
import com.incluyelab.model.Empresa;
import com.incluyelab.model.Oferta;
import com.incluyelab.model.Usuario;
import java.io.IOException;
import java.util.UUID;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet(name = "EmpresaServlet", urlPatterns = {"/empresa"})
public class EmpresaServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        Usuario usuario = (Usuario) request.getSession().getAttribute("usuario");
        if (usuario == null) {
            response.sendRedirect("login?sesion=requerida");
            return;
        }
        if (!"EMPRESA".equals(usuario.getRol())) {
            response.sendError(403, "Acceso exclusivo para empresas.");
            return;
        }
        try {
            cargarDatosPanel(request, usuario);
            Empresa empresa = (Empresa) request.getAttribute("empresa");

            String editar = request.getParameter("editar");
            if (empresa != null && editar != null && editar.matches("[0-9]{1,9}")) {
                Oferta ofertaEditar = DAOFactory.oferta().obtenerPorEmpresa(Integer.parseInt(editar), empresa.getIdEmpresa());
                if (ofertaEditar == null) {
                    response.sendError(404, "La oferta no existe o no pertenece a tu empresa.");
                    return;
                }
                request.setAttribute("ofertaEditar", ofertaEditar);
            }
        } catch (Exception ex) {
            log("No se pudo cargar la empresa", ex);
            request.setAttribute("error", "No se pudo cargar el panel. Intenta nuevamente.");
        }
        request.getRequestDispatcher("/empresa.jsp").forward(request, response);
    }

    static void cargarDatosPanel(HttpServletRequest request, Usuario usuario) throws java.sql.SQLException {
        if (request.getSession().getAttribute("empresaCsrf") == null) {
            request.getSession().setAttribute("empresaCsrf", UUID.randomUUID().toString());
        }
        if (request.getSession().getAttribute("notifCsrf") == null) {
            request.getSession().setAttribute("notifCsrf", UUID.randomUUID().toString());
        }
        Empresa empresa = DAOFactory.empresa().buscarPorUsuario(usuario.getIdUsuario());
        request.setAttribute("empresa", empresa);
        request.setAttribute("ofertas", empresa == null ? null : DAOFactory.oferta().listarPorEmpresa(empresa.getIdEmpresa()));
        request.setAttribute("candidatos", empresa == null ? null : DAOFactory.postulacion().listarPorEmpresa(usuario.getIdUsuario()));
        request.setAttribute("evaluacionesRrhh", empresa == null ? null : DAOFactory.evaluacionRrhh().listarPublicadasPorEmpresa(usuario.getIdUsuario()));
        request.setAttribute("notificaciones", DAOFactory.notificacion().listarPorUsuario(usuario.getIdUsuario()));
    }
}
