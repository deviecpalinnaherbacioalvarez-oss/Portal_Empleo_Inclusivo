package com.incluyelab.servlet;

import com.incluyelab.dao.DAOFactory;
import com.incluyelab.model.Usuario;
import com.incluyelab.service.AlmacenCarnetConadis;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/conadis-foto")
public class ConadisFotoServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        Usuario actor = (Usuario) req.getSession().getAttribute("usuario");
        int postulanteId;
        try {
            postulanteId = Integer.parseInt(req.getParameter("usuario"));
        } catch (Exception ex) {
            res.sendError(404);
            return;
        }
        if (actor == null) {
            res.sendError(403);
            return;
        }
        // Solo el titular o Recursos Humanos pueden consultar el archivo privado.
        if ("POSTULANTE".equals(actor.getRol()) && actor.getIdUsuario() != postulanteId) {
            res.sendError(403);
            return;
        }
        if (!"POSTULANTE".equals(actor.getRol()) && !"RECURSOS_HUMANOS".equals(actor.getRol())) {
            res.sendError(403);
            return;
        }

        try {
            String archivo = DAOFactory.verificacionConadis().obtenerArchivoCarnet(postulanteId);
            if (archivo == null || archivo.trim().isEmpty()) {
                res.sendError(404);
                return;
            }
            String limpio = archivo.trim();
            if (limpio.startsWith("demo:")) {
                String rutaDemo = AlmacenCarnetConadis.resolverRutaDemo(limpio);
                if (rutaDemo == null) {
                    res.sendError(404);
                    return;
                }
                try (InputStream in = getServletContext().getResourceAsStream(rutaDemo)) {
                    if (in == null) {
                        res.sendError(404);
                        return;
                    }
                    boolean esPng = rutaDemo.endsWith(".png");
                    res.setContentType(esPng ? "image/png" : "image/jpeg");
                    res.setHeader("X-Content-Type-Options", "nosniff");
                    res.setHeader("Content-Disposition", "inline; filename=\"carnet-conadis."
                            + (esPng ? "png" : "jpg") + "\"");
                    res.setHeader("Cache-Control", "private, no-store");
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        res.getOutputStream().write(buffer, 0, read);
                    }
                }
                return;
            }
            Path file = AlmacenCarnetConadis.resolverLecturaDisponible(limpio);
            if (file == null) {
                res.sendError(404);
                return;
            }

            res.setContentType("image/jpeg");
            res.setHeader("X-Content-Type-Options", "nosniff");
            res.setHeader("Content-Disposition", "inline; filename=\"carnet-conadis.jpg\"");
            res.setHeader("Cache-Control", "private, no-store");
            res.setContentLengthLong(Files.size(file));
            Files.copy(file, res.getOutputStream());
        } catch (SQLException ex) {
            log("No se pudo servir la foto del carnet CONADIS", ex);
            res.sendError(503);
        }
    }
}
