package com.incluyelab.servlet;

import com.incluyelab.dao.DAOFactory;
import com.incluyelab.dao.EvaluacionRrhhDAO;
import com.incluyelab.dao.PostulacionDAO;
import com.incluyelab.model.Postulacion;
import com.incluyelab.model.Usuario;
import java.io.IOException;
import java.sql.SQLException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet({"/empresa/candidato", "/recursos-humanos/candidato"})
public class CandidatoServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        Usuario u = (Usuario) req.getSession().getAttribute("usuario");
        if (u == null) {
            res.sendError(403);
            return;
        }
        boolean rutaRrhh = "/recursos-humanos/candidato".equals(req.getServletPath());
        boolean rrhh = rutaRrhh && "RECURSOS_HUMANOS".equals(u.getRol());
        boolean empresa = !rutaRrhh && "EMPRESA".equals(u.getRol());
        if (!rrhh && !empresa) {
            res.sendError(403);
            return;
        }
        try {
            int id = Integer.parseInt(req.getParameter("id"));
            EvaluacionRrhhDAO evaluacionDao = DAOFactory.evaluacionRrhh();
            PostulacionDAO postulacionDao = DAOFactory.postulacion();
            if (rrhh && !evaluacionDao.puedeConsultarExpediente(u.getIdUsuario(), id)) {
                res.sendError(403, "Debes registrar una evaluación antes de consultar el expediente privado.");
                return;
            }
            Postulacion p = rrhh
                    ? postulacionDao.buscarPorId(id)
                    : postulacionDao.obtenerParaEmpresa(id, u.getIdUsuario());
            if (p == null) {
                res.sendError(404);
                return;
            }
            com.incluyelab.model.PerfilPostulante perfilProfesional = DAOFactory.perfilPostulante().buscarPorUsuario(p.getIdUsuario());
            if (perfilProfesional == null) {
                res.sendError(404);
                return;
            }
            req.setAttribute("vistaRrhh", rrhh);
            req.setAttribute("postulacion", p);
            req.setAttribute("perfilProfesional", perfilProfesional);
            if (!rrhh) {
                req.setAttribute("evaluacionesRrhh",
                        evaluacionDao.listarPublicadasPorPostulacion(id, u.getIdUsuario()));
            }
            req.getRequestDispatcher("/WEB-INF/candidato.jsp").forward(req, res);
        } catch (NumberFormatException ex) {
            res.sendError(404);
        } catch (SQLException ex) {
            log("No se pudo abrir candidato", ex);
            res.sendError(503);
        }
    }
}
