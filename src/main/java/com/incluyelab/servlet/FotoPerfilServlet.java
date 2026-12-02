package com.incluyelab.servlet;

import com.incluyelab.dao.DAOFactory;
import com.incluyelab.dao.PostulacionDAO;
import com.incluyelab.model.Usuario;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/foto-perfil")
public class FotoPerfilServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        Usuario actor = (Usuario) req.getSession().getAttribute("usuario");
        int postulante;
        try {
            postulante = Integer.parseInt(req.getParameter("usuario"));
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
            if ("POSTULANTE".equals(actor.getRol()) && actor.getIdUsuario() != postulante) {
                res.sendError(403);
                return;
            }
            if ("EMPRESA".equals(actor.getRol())
                    && !postulacionDao.empresaTieneAccesoPostulante(postulante, actor.getIdUsuario())) {
                res.sendError(403);
                return;
            }
            if ("RECURSOS_HUMANOS".equals(actor.getRol())
                    && !postulacionDao.tienePostulacionUsuario(postulante)) {
                res.sendError(403);
                return;
            }

            String archivo = DAOFactory.perfilPostulante().obtenerFotoPorUsuario(postulante);
            if (archivo == null || archivo.isEmpty() || archivo.startsWith("asset:")) {
                res.sendError(404);
                return;
            }
            Path dir = Paths.get(System.getProperty("user.home"), "IncluyeLab", "fotos");
            Path file = dir.resolve(archivo).normalize();
            if (!file.startsWith(dir) || !Files.exists(file)) {
                res.sendError(404);
                return;
            }
            res.setContentType("image/jpeg");
            res.setHeader("Cache-Control", "private, max-age=300");
            res.setContentLengthLong(Files.size(file));
            Files.copy(file, res.getOutputStream());
        } catch (SQLException ex) {
            log("No se pudo abrir la foto de perfil", ex);
            res.sendError(503);
        }
    }
}
