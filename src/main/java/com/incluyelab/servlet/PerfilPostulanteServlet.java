package com.incluyelab.servlet;

import com.incluyelab.dao.CertificacionPostulanteDAO;
import com.incluyelab.dao.DAOFactory;
import com.incluyelab.dao.EducacionPostulanteDAO;
import com.incluyelab.dao.ExperienciaPostulanteDAO;
import com.incluyelab.dao.PerfilPostulanteDAO;
import com.incluyelab.model.PerfilPostulante;
import com.incluyelab.model.PerfilPostulante.Certificacion;
import com.incluyelab.model.PerfilPostulante.Educacion;
import com.incluyelab.model.PerfilPostulante.Experiencia;
import com.incluyelab.model.Usuario;
import com.incluyelab.service.ImagenSegura;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.sql.SQLException;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.Part;

@WebServlet("/perfil-profesional")
@MultipartConfig(maxFileSize = 5 * 1024 * 1024, maxRequestSize = 6 * 1024 * 1024)
public class PerfilPostulanteServlet extends HttpServlet {

    private final PerfilPostulanteDAO perfilDao = DAOFactory.perfilPostulante();
    private final ExperienciaPostulanteDAO experienciaDao = DAOFactory.experienciaPostulante();
    private final EducacionPostulanteDAO educacionDao = DAOFactory.educacionPostulante();
    private final CertificacionPostulanteDAO certificacionDao = DAOFactory.certificacionPostulante();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        Usuario u = usuario(req);
        if (u == null) {
            res.sendError(403);
            return;
        }
        if (req.getSession().getAttribute("perfilCsrf") == null) {
            req.getSession().setAttribute("perfilCsrf", UUID.randomUUID().toString());
        }
        try {
            req.setAttribute("perfilProfesional", perfilDao.buscarPorUsuario(u.getIdUsuario()));
            req.getRequestDispatcher("/WEB-INF/perfil-postulante.jsp").forward(req, res);
        } catch (SQLException ex) {
            log("No se pudo cargar el perfil profesional", ex);
            res.sendError(503, "No se pudo cargar el perfil.");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        Usuario u = usuario(req);
        if (u == null) {
            res.sendError(403);
            return;
        }
        Object token = req.getSession().getAttribute("perfilCsrf");
        if (token == null || !token.equals(req.getParameter("csrf"))) {
            res.sendError(403);
            return;
        }

        String accion = v(req, "accion");
        try {
            switch (accion) {
                case "resumen":
                    PerfilPostulante perfil = new PerfilPostulante();
                    perfil.setIdUsuario(u.getIdUsuario());
                    perfil.setNombre(v(req, "nombre"));
                    perfil.setTelefono(v(req, "telefono"));
                    perfil.setTitular(v(req, "titular"));
                    perfil.setUbicacion(v(req, "ubicacion"));
                    perfil.setAcercaDe(v(req, "acercaDe"));
                    perfil.setHabilidades(v(req, "habilidades"));
                    perfil.setAdaptacionRequerida(v(req, "adaptacion"));
                    perfilDao.guardarResumen(perfil);
                    u.setNombre(v(req, "nombre"));
                    req.getSession().setAttribute("usuario", u);
                    break;
                case "experiencia":
                    experienciaDao.guardar(u.getIdUsuario(), construirExperiencia(req, 0));
                    break;
                case "educacion":
                    educacionDao.guardar(u.getIdUsuario(), construirEducacion(req, 0));
                    break;
                case "certificacion":
                    certificacionDao.guardar(u.getIdUsuario(), construirCertificacion(req, 0));
                    break;
                case "editarExperiencia":
                    experienciaDao.actualizar(u.getIdUsuario(), construirExperiencia(req, id(req)));
                    break;
                case "editarEducacion":
                    educacionDao.actualizar(u.getIdUsuario(), construirEducacion(req, id(req)));
                    break;
                case "editarCertificacion":
                    certificacionDao.actualizar(u.getIdUsuario(), construirCertificacion(req, id(req)));
                    break;
                case "eliminar":
                    eliminarElemento(u.getIdUsuario(), v(req, "tipo"), id(req));
                    break;
                case "cv":
                    guardarCv(req, u);
                    break;
                case "foto":
                    guardarFoto(req, u);
                    break;
                default:
                    throw new IllegalArgumentException("Accion no valida.");
            }
            req.getSession().setAttribute("profileNotice", "Perfil actualizado correctamente.");
            res.sendRedirect(req.getContextPath() + "/perfil-profesional");
        } catch (IllegalArgumentException ex) {
            req.setAttribute("error", ex.getMessage());
            res.setStatus(400);
            doGet(req, res);
        } catch (SQLException ex) {
            log("No se pudo actualizar el perfil", ex);
            req.setAttribute("error", "No se pudo guardar el cambio.");
            res.setStatus(503);
            doGet(req, res);
        }
    }

    private void eliminarElemento(int idUsuario, String tipo, int idElemento) throws SQLException {
        switch (tipo) {
            case "experiencia":
                experienciaDao.eliminar(idElemento, idUsuario);
                break;
            case "educacion":
                educacionDao.eliminar(idElemento, idUsuario);
                break;
            case "certificacion":
                certificacionDao.eliminar(idElemento, idUsuario);
                break;
            default:
                throw new IllegalArgumentException("Seccion no valida.");
        }
    }

    private Experiencia construirExperiencia(HttpServletRequest req, int idExperiencia) {
        Experiencia e = new Experiencia();
        e.setId(idExperiencia);
        e.setCargo(v(req, "cargo"));
        e.setOrganizacion(v(req, "organizacion"));
        e.setInicio(v(req, "inicio"));
        e.setFin(v(req, "fin"));
        e.setDescripcion(v(req, "descripcion"));
        return e;
    }

    private Educacion construirEducacion(HttpServletRequest req, int idEducacion) {
        Educacion e = new Educacion();
        e.setId(idEducacion);
        e.setInstitucion(v(req, "institucion"));
        e.setCarrera(v(req, "carrera"));
        e.setInicio(v(req, "inicio"));
        e.setFin(v(req, "fin"));
        e.setDescripcion(v(req, "descripcion"));
        return e;
    }

    private Certificacion construirCertificacion(HttpServletRequest req, int idCertificacion) {
        Certificacion c = new Certificacion();
        c.setId(idCertificacion);
        c.setNombre(v(req, "nombreCert"));
        c.setEmisor(v(req, "emisor"));
        c.setFecha(v(req, "fecha"));
        c.setUrl(v(req, "url"));
        return c;
    }

    private void guardarCv(HttpServletRequest req, Usuario u) throws IOException, ServletException, SQLException {
        Part part = req.getPart("cv");
        if (part == null || part.getSize() == 0) {
            throw new IllegalArgumentException("Selecciona un archivo PDF.");
        }
        if (part.getSize() > 5 * 1024 * 1024 || !"application/pdf".equalsIgnoreCase(part.getContentType())) {
            throw new IllegalArgumentException("El CV debe ser un PDF de hasta 5 MB.");
        }
        String supplied = Paths.get(part.getSubmittedFileName()).getFileName().toString();
        if (!supplied.toLowerCase().endsWith(".pdf")) {
            throw new IllegalArgumentException("El CV debe tener extension PDF.");
        }
        String file = "cv-" + u.getIdUsuario() + "-" + System.currentTimeMillis() + ".pdf";
        Path dir = Paths.get(System.getProperty("user.home"), "IncluyeLab", "cv");
        Files.createDirectories(dir);
        Path target = dir.resolve(file).normalize();
        if (!target.startsWith(dir)) {
            throw new IllegalArgumentException("Nombre de archivo no valido.");
        }
        try (InputStream in = part.getInputStream()) {
            byte[] signature = new byte[5];
            if (in.read(signature) != 5 || signature[0] != '%' || signature[1] != 'P'
                    || signature[2] != 'D' || signature[3] != 'F' || signature[4] != '-') {
                throw new IllegalArgumentException("El archivo seleccionado no es un PDF valido.");
            }
            try (OutputStream out = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW)) {
                out.write(signature);
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
            }
        }
        try {
            perfilDao.guardarCv(u.getIdUsuario(), supplied, file);
        } catch (SQLException ex) {
            Files.deleteIfExists(target);
            throw ex;
        }
    }

    private void guardarFoto(HttpServletRequest req, Usuario u) throws IOException, ServletException, SQLException {
        Part part = req.getPart("foto");
        if (part == null || part.getSize() == 0) {
            throw new IllegalArgumentException("Selecciona una imagen.");
        }
        if (part.getSize() > 5 * 1024 * 1024
                || !("image/jpeg".equalsIgnoreCase(part.getContentType())
                        || "image/png".equalsIgnoreCase(part.getContentType()))) {
            throw new IllegalArgumentException("La foto debe ser JPG o PNG y pesar hasta 5 MB.");
        }
        BufferedImage source;
        try (InputStream in = part.getInputStream()) {
            source = ImagenSegura.leerValidandoDimensiones(
                    in, 160, 160, 5000, 5000, 25_000_000L,
                    "El archivo no contiene una imagen JPG o PNG válida.",
                    "La imagen debe medir entre 160 y 5000 pixeles por lado.");
        }
        BufferedImage clean = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = clean.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, clean.getWidth(), clean.getHeight());
        g.drawImage(source, 0, 0, null);
        g.dispose();

        String file = "perfil-" + u.getIdUsuario() + "-" + System.currentTimeMillis() + ".jpg";
        Path dir = Paths.get(System.getProperty("user.home"), "IncluyeLab", "fotos");
        Files.createDirectories(dir);
        Path target = dir.resolve(file).normalize();
        if (!target.startsWith(dir)) {
            throw new IllegalArgumentException("Nombre de imagen no valido.");
        }
        if (!ImageIO.write(clean, "jpg", target.toFile())) {
            throw new IOException("No se pudo procesar la imagen.");
        }
        String anterior = perfilDao.obtenerFotoPorUsuario(u.getIdUsuario());
        try {
            perfilDao.guardarFoto(u.getIdUsuario(), file);
        } catch (SQLException ex) {
            Files.deleteIfExists(target);
            throw ex;
        }
        if (anterior != null && !anterior.isEmpty() && !anterior.startsWith("asset:")) {
            Path old = dir.resolve(anterior).normalize();
            if (old.startsWith(dir)) {
                Files.deleteIfExists(old);
            }
        }
    }

    private Usuario usuario(HttpServletRequest req) {
        Object x = req.getSession().getAttribute("usuario");
        return x instanceof Usuario && "POSTULANTE".equals(((Usuario) x).getRol()) ? (Usuario) x : null;
    }

    private String v(HttpServletRequest req, String k) {
        String x = req.getParameter(k);
        return x == null ? "" : x.trim();
    }

    private int id(HttpServletRequest req) {
        try {
            int id = Integer.parseInt(v(req, "id"));
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException ex) {
            // Valor inválido; controlado abajo.
        }
        throw new IllegalArgumentException("Selecciona un elemento válido.");
    }
}
