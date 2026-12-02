package com.incluyelab.servlet;

import com.incluyelab.dao.DAOFactory;
import com.incluyelab.dao.EvaluacionRrhhDAO;
import com.incluyelab.dao.PostulacionDAO;
import com.incluyelab.dao.VerificacionConadisDAO;
import com.incluyelab.model.EvaluacionRRHH;
import com.incluyelab.model.Usuario;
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

@WebServlet("/recursos-humanos")
public class RecursosHumanosServlet extends HttpServlet {
    private final EvaluacionRrhhDAO evaluacionDao = DAOFactory.evaluacionRrhh();
    private final PostulacionDAO postulacionDao = DAOFactory.postulacion();
    private final VerificacionConadisDAO conadisDao = DAOFactory.verificacionConadis();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        Usuario u = usuario(req);
        if (u == null || !"RECURSOS_HUMANOS".equals(u.getRol())) {
            res.sendError(403);
            return;
        }
        if (req.getSession().getAttribute("rrhhCsrf") == null) {
            req.getSession().setAttribute("rrhhCsrf", UUID.randomUUID().toString());
        }
        try {
            req.setAttribute("verificacionesConadis",
                    conadisDao.listar(req.getParameter("estadoConadis"), req.getParameter("buscarConadis")));
            req.setAttribute("candidatos", postulacionDao.listarCandidatos());
            req.setAttribute("evaluaciones", evaluacionDao.listarPorEvaluador(u.getIdUsuario()));
            req.getRequestDispatcher("/WEB-INF/recursos-humanos.jsp").forward(req, res);
        } catch (IllegalArgumentException ex) {
            req.setAttribute("error", ex.getMessage());
            res.setStatus(400);
            req.setAttribute("verificacionesConadis", Collections.emptyList());
            try {
                req.setAttribute("candidatos", postulacionDao.listarCandidatos());
                req.setAttribute("evaluaciones", evaluacionDao.listarPorEvaluador(u.getIdUsuario()));
                req.getRequestDispatcher("/WEB-INF/recursos-humanos.jsp").forward(req, res);
            } catch (SQLException sql) {
                log("No se pudo cargar Recursos Humanos", sql);
                res.sendError(503);
            }
        } catch (SQLException ex) {
            log("No se pudo cargar Recursos Humanos", ex);
            res.sendError(503);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException, ServletException {
        Usuario u = usuario(req);
        Object token = req.getSession().getAttribute("rrhhCsrf");
        if (u == null || !"RECURSOS_HUMANOS".equals(u.getRol())
                || token == null || !token.equals(req.getParameter("csrf"))) {
            res.sendError(403);
            return;
        }
        try {
            String accion = req.getParameter("accion");
            if ("eliminar".equals(accion)) {
                evaluacionDao.eliminar(numero(req, "id"), u.getIdUsuario());
            } else {
                EvaluacionRRHH evaluacion = new EvaluacionRRHH();
                evaluacion.setIdEvaluacion(numeroOpcional(req, "id"));
                evaluacion.setIdPostulacion(numero(req, "postulacion"));
                evaluacion.setObservaciones(req.getParameter("observaciones"));
                evaluacion.setRetroalimentacion(valor(req, "retroalimentacion"));
                evaluacion.setResultado(req.getParameter("resultado"));
                evaluacion.setEstado(req.getParameter("estado"));
                evaluacion.setEtapa(req.getParameter("etapa"));
                evaluacion.setPuntajeCv(porcentaje(req, "puntajeCv"));
                evaluacion.setPuntajeEntrevista(porcentaje(req, "puntajeEntrevista"));
                evaluacion.setPuntajeDesempeno(porcentaje(req, "puntajeDesempeno"));
                evaluacion.setPorcentajeCompatibilidad(porcentaje(req, "compatibilidad"));
                evaluacionDao.guardar(evaluacion, u.getIdUsuario());
            }
            res.sendRedirect(req.getContextPath() + "/recursos-humanos?ok=1");
        } catch (IllegalArgumentException ex) {
            req.setAttribute("error", ex.getMessage());
            res.setStatus(400);
            doGet(req, res);
        } catch (SQLException ex) {
            if (SqlBusinessErrors.isBusinessRule(ex)) {
                req.setAttribute("error", SqlBusinessErrors.message(ex, "La operación fue rechazada."));
                res.setStatus(400);
                doGet(req, res);
            } else {
                log("No se pudo guardar la evaluación", ex);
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
        throw new IllegalArgumentException("Selecciona un registro válido.");
    }

    private int numeroOpcional(HttpServletRequest req, String campo) {
        String v = req.getParameter(campo);
        return v == null || v.isEmpty() ? 0 : numero(req, campo);
    }

    private int porcentaje(HttpServletRequest req, String campo) {
        try {
            return Integer.parseInt(valor(req, campo));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Completa todos los porcentajes.");
        }
    }

    private String valor(HttpServletRequest req, String campo) {
        String v = req.getParameter(campo);
        return v == null ? "" : v.trim();
    }
}
