package com.incluyelab.servlet;

import com.incluyelab.dao.DAOFactory;
import com.incluyelab.dao.OfertaDAO;
import com.incluyelab.model.ApoyosOferta;
import com.incluyelab.model.Empresa;
import com.incluyelab.model.Oferta;
import com.incluyelab.model.Usuario;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet(name = "OfertaServlet", urlPatterns = {"/oferta"})
public class OfertaServlet extends HttpServlet {
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        Usuario usuario = (Usuario) request.getSession().getAttribute("usuario");
        if (usuario == null) {
            response.sendRedirect("login?sesion=requerida");
            return;
        }
        if (!"EMPRESA".equals(usuario.getRol())) {
            response.sendError(403, "Acceso exclusivo para empresas.");
            return;
        }
        Object csrf = request.getSession().getAttribute("empresaCsrf");
        if (csrf == null || !csrf.equals(request.getParameter("csrf"))) {
            response.sendError(403);
            return;
        }

        try {
            Empresa empresa = DAOFactory.empresa().buscarPorUsuario(usuario.getIdUsuario());
            if (empresa == null) {
                response.sendRedirect("empresa?error=empresa");
                return;
            }
            if (!empresa.isAprobada()) {
                response.sendError(403, "Tu empresa requiere aprobacion antes de publicar.");
                return;
            }

            OfertaDAO dao = DAOFactory.oferta();
            String accion = request.getParameter("accion");
            if (accion == null || accion.isEmpty()) {
                accion = "crear";
            }
            if ("eliminar".equals(accion) || "cerrar".equals(accion)) {
                int id = parseOfertaId(request.getParameter("id"));
                dao.cerrar(id, empresa.getIdEmpresa());
                request.getSession().setAttribute("empresaNotice",
                        "La oferta fue cerrada. Sus postulaciones se conservan en el historial y ya no se aceptan nuevas solicitudes.");
                response.sendRedirect("empresa#publicadas");
                return;
            }
            if (!"crear".equals(accion) && !"editar".equals(accion)) {
                throw new IllegalArgumentException("Accion no valida.");
            }

            Oferta oferta = new Oferta();
            oferta.setIdEmpresa(empresa.getIdEmpresa());
            oferta.setTitulo(request.getParameter("titulo"));
            oferta.setModalidad(request.getParameter("modalidad"));
            oferta.setUbicacion(request.getParameter("ubicacion"));
            oferta.setAdaptaciones(request.getParameter("adaptaciones"));
            oferta.setApoyos(ApoyosOferta.validar(request.getParameterValues("apoyos")));
            oferta.setDescripcion(request.getParameter("descripcion"));
            oferta.setSalario(parseSalario(request.getParameter("salario")));

            if ("editar".equals(accion)) {
                oferta.setIdOferta(parseOfertaId(request.getParameter("id")));
                oferta.setEstado("cerrada".equals(request.getParameter("estado")) ? "cerrada" : "activa");
                dao.actualizar(oferta);
                request.getSession().setAttribute("empresaNotice", "La oferta fue actualizada correctamente.");
                response.sendRedirect("empresa#publicadas");
            } else {
                dao.guardar(oferta);
                response.sendRedirect("empresa?ok=oferta");
            }
        } catch (Exception ex) {
            log("No se pudo registrar la oferta", ex);
            String mensaje = ex instanceof IllegalArgumentException
                    ? ex.getMessage()
                    : "No se pudo registrar la oferta. Intenta nuevamente.";
            if (ex instanceof SQLException && SqlBusinessErrors.isBusinessRule((SQLException) ex)) {
                mensaje = SqlBusinessErrors.message((SQLException) ex, "La operación fue rechazada.");
            }
            request.setAttribute("error", mensaje);
            try {
                EmpresaServlet.cargarDatosPanel(request, usuario);
                Empresa empresa = (Empresa) request.getAttribute("empresa");
                String idParam = request.getParameter("id");
                if (empresa != null && "editar".equals(request.getParameter("accion"))
                        && idParam != null && idParam.trim().matches("[0-9]{1,9}")) {
                    Oferta ofertaEditar = DAOFactory.oferta().obtenerPorEmpresa(
                            Integer.parseInt(idParam.trim()), empresa.getIdEmpresa());
                    if (ofertaEditar != null) {
                        request.setAttribute("ofertaEditar", ofertaEditar);
                    }
                }
            } catch (SQLException ignored) {
                log("No se pudo recargar el panel", ignored);
            }
            request.getRequestDispatcher("/empresa.jsp").forward(request, response);
        }
    }

    private int parseOfertaId(String raw) {
        if (raw == null || !raw.trim().matches("[0-9]{1,9}")) {
            throw new IllegalArgumentException("Selecciona una oferta válida.");
        }
        int id = Integer.parseInt(raw.trim());
        if (id <= 0) {
            throw new IllegalArgumentException("Selecciona una oferta válida.");
        }
        return id;
    }

    private BigDecimal parseSalario(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException("Ingresa un salario mensual referencial válido.");
        }
        try {
            BigDecimal salario = new BigDecimal(raw.trim());
            if (salario.compareTo(BigDecimal.ZERO) < 0 || salario.compareTo(new BigDecimal("99999999.99")) > 0) {
                throw new IllegalArgumentException("El salario debe estar entre S/ 0 y S/ 99,999,999.99.");
            }
            return salario;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Ingresa un salario mensual referencial válido.");
        }
    }
}
