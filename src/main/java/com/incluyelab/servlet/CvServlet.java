package com.incluyelab.servlet;

import com.incluyelab.dao.DAOFactory;
import com.incluyelab.dao.PerfilPostulanteDAO.ArchivoCv;
import com.incluyelab.dao.PostulacionDAO;
import com.incluyelab.model.Usuario;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/cv")
public class CvServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        Usuario actor = (Usuario) req.getSession().getAttribute("usuario");
        int postulante = 0;
        int postulacion = 0;
        try {
            if (req.getParameter("postulacion") != null) {
                postulacion = Integer.parseInt(req.getParameter("postulacion"));
                if (postulacion <= 0) {
                    res.sendError(404);
                    return;
                }
            } else {
                postulante = Integer.parseInt(req.getParameter("usuario"));
                if (postulante <= 0) {
                    res.sendError(404);
                    return;
                }
            }
        } catch (Exception ex) {
            res.sendError(404);
            return;
        }

        if (actor == null || (!"POSTULANTE".equals(actor.getRol())
                && !"EMPRESA".equals(actor.getRol())
                && !"RECURSOS_HUMANOS".equals(actor.getRol()))) {
            res.sendError(403);
            return;
        }

        try {
            PostulacionDAO postulacionDao = DAOFactory.postulacion();
            if ("RECURSOS_HUMANOS".equals(actor.getRol())) {
                if (postulacion <= 0 || !DAOFactory.evaluacionRrhh().puedeConsultarExpediente(actor.getIdUsuario(), postulacion)) {
                    res.sendError(403, "Debes registrar una evaluación antes de consultar el expediente privado.");
                    return;
                }
            }
            if (postulacion > 0) {
                Integer idPostulante = postulacionDao.obtenerIdUsuarioPorPostulacion(postulacion);
                if (idPostulante == null) {
                    res.sendError(404);
                    return;
                }
                postulante = idPostulante;
            }

            if ("POSTULANTE".equals(actor.getRol()) && actor.getIdUsuario() != postulante) {
                res.sendError(403);
                return;
            }
            if ("EMPRESA".equals(actor.getRol())
                    && !postulacionDao.empresaTieneAccesoPostulante(postulante, actor.getIdUsuario())) {
                res.sendError(403);
                return;
            }

            ArchivoCv cv = DAOFactory.perfilPostulante().obtenerCvPorUsuario(postulante);
            String archivo = cv == null ? null : cv.getArchivo();
            String nombre = cv == null ? null : cv.getNombre();
            if (archivo == null || archivo.isEmpty()) {
                res.sendError(404, "El postulante no ha adjuntado un CV.");
                return;
            }
            String nombreCodificado = codificarNombreArchivo(nombre);

            if (archivo.startsWith("demo:")) {
                String recurso = archivo.substring("demo:".length());
                if (!recurso.matches("cv-[a-z0-9-]+\\.pdf")) {
                    res.sendError(404);
                    return;
                }
                try (InputStream in = getServletContext().getResourceAsStream("/WEB-INF/demo/" + recurso)) {
                    if (in == null) {
                        res.sendError(404);
                        return;
                    }
                    enviarPdf(res, in, nombreCodificado, -1L);
                }
                return;
            }

            Path dir = Paths.get(System.getProperty("user.home"), "IncluyeLab", "cv");
            Path file = dir.resolve(archivo).normalize();
            if (!file.startsWith(dir) || !Files.exists(file)) {
                res.sendError(404);
                return;
            }
            try (InputStream in = Files.newInputStream(file)) {
                enviarPdf(res, in, nombreCodificado, Files.size(file));
            }
        } catch (SQLException ex) {
            log("No se pudo abrir el CV", ex);
            res.sendError(503);
        }
    }

    private String codificarNombreArchivo(String nombre) throws IOException {
        String limpio = (nombre == null || nombre.trim().isEmpty()) ? "cv.pdf" : nombre.trim();
        return URLEncoder.encode(limpio, "UTF-8").replace("+", "%20");
    }

    private void enviarPdf(HttpServletResponse res, InputStream in, String nombreCodificado, long size)
            throws IOException {
        res.setContentType("application/pdf");
        res.setHeader("X-Content-Type-Options", "nosniff");
        res.setHeader("Cache-Control", "private, no-store");
        res.setHeader("Content-Disposition", "inline; filename*=UTF-8''" + nombreCodificado);
        if (size >= 0) {
            res.setContentLengthLong(size);
        }
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            res.getOutputStream().write(buffer, 0, read);
        }
    }
}
