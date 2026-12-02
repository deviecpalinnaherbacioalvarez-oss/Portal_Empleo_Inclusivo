package com.incluyelab.servlet;

import com.incluyelab.dao.DAOFactory;
import com.incluyelab.model.Empresa;
import java.io.IOException;
import java.sql.SQLException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/empresa-publica")
public class EmpresaPublicaServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        try {
            String parametro = req.getParameter("id");
            if (parametro == null || !parametro.matches("[0-9]{1,9}")) {
                res.sendError(404);
                return;
            }
            int id = Integer.parseInt(parametro);
            Empresa e = DAOFactory.empresa().obtenerPublica(id);
            if (e == null) {
                res.sendError(404, "Empresa no disponible.");
                return;
            }
            req.setAttribute("ficha", e);
            req.setAttribute("ofertasEmpresa", DAOFactory.oferta().listarPublicasPorEmpresa(id));
            req.getRequestDispatcher("/WEB-INF/empresa-publica.jsp").forward(req, res);
        } catch (NumberFormatException ex) {
            res.sendError(404);
        } catch (SQLException ex) {
            log("Error al consultar empresa", ex);
            res.sendError(503);
        }
    }
}
