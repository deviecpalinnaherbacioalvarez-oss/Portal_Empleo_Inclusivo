package com.incluyelab.servlet;

import com.incluyelab.dao.ConfiguracionDAO;
import com.incluyelab.dao.DAOFactory;
import com.incluyelab.dao.DiscapacidadDAO;
import com.incluyelab.dao.UsuarioDAO;
import com.incluyelab.model.ConfiguracionSistema;
import com.incluyelab.model.Discapacidad;
import com.incluyelab.model.Usuario;
import com.incluyelab.security.Passwords;
import com.incluyelab.security.Roles;
import com.incluyelab.service.Configuracion;
import java.io.IOException;
import java.sql.SQLException;
import java.util.*;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;

@WebServlet(name = "AdminServlet", urlPatterns = {"/admin"})
public class AdminServlet extends HttpServlet {
    private final UsuarioDAO usuarioDao = DAOFactory.usuario();
    private final ConfiguracionDAO configuracionDao = DAOFactory.configuracion();
    private final DiscapacidadDAO discapacidadDao = DAOFactory.discapacidad();
    private static final Set<String> ENTIDADES = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList("usuarios", "configuracion", "discapacidades")));

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        if (!autorizar(req, res)) {
            return;
        }
        if (req.getSession().getAttribute("adminCsrf") == null) {
            req.getSession().setAttribute("adminCsrf", UUID.randomUUID().toString());
        }
        String accion = valor(req, "accion");
        if (accion.isEmpty()) {
            try {
                cargar(req);
            } catch (SQLException ex) {
                log("Error al consultar el panel", ex);
                req.setAttribute("error", "No se pudo cargar el panel.");
            }
            req.getRequestDispatcher("/admin.jsp").forward(req, res);
            return;
        }
        try {
            String entidad = entidad(req);
            if (!Arrays.asList("nuevo", "editar").contains(accion)) {
                throw new IllegalArgumentException("Accion no valida.");
            }
            if ("configuracion".equals(entidad)) {
                if (!"editar".equals(accion)) {
                    throw new IllegalArgumentException("Solo se pueden editar parámetros existentes.");
                }
                int id = positivo(valor(req, "id"));
                ConfiguracionSistema cfg = configuracionDao.buscarPorId(id);
                if (cfg == null) {
                    throw new IllegalArgumentException("El parámetro no existe.");
                }
                req.setAttribute("configItem", cfg);
                preparar(req, entidad, id, valoresConfiguracion(cfg));
                req.getRequestDispatcher("/WEB-INF/admin-form.jsp").forward(req, res);
                return;
            }
            if ("discapacidades".equals(entidad)) {
                int id = "nuevo".equals(accion) ? 0 : positivo(valor(req, "id"));
                Map<String, String> valores = new HashMap<>();
                if (id > 0) {
                    Discapacidad d = discapacidadDao.buscarPorId(id);
                    if (d == null) {
                        throw new IllegalArgumentException("La discapacidad no existe.");
                    }
                    valores.put("codigo", d.getCodigo());
                    valores.put("nombre", d.getNombre());
                    valores.put("etiqueta", d.getNombre());
                }
                preparar(req, entidad, id, valores);
                req.getRequestDispatcher("/WEB-INF/admin-form.jsp").forward(req, res);
                return;
            }

            int id = "nuevo".equals(accion) ? 0 : positivo(valor(req, "id"));
            cargar(req);
            Map<String, String> valores = registroUsuario(req, id);
            if ("EMPRESA".equals(valores.get("rol"))) {
                res.sendError(403, "Las cuentas empresariales son administradas por sus representantes.");
                return;
            }
            preparar(req, entidad, id, valores);
            req.getRequestDispatcher("/WEB-INF/admin-form.jsp").forward(req, res);
        } catch (SecurityException ex) {
            res.sendError(403, ex.getMessage());
        } catch (IllegalArgumentException ex) {
            res.sendError(404, "Registro o accion no disponible.");
        } catch (SQLException ex) {
            log("Error al abrir formulario", ex);
            res.sendError(503, "No se pudo consultar la base de datos.");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        if (!autorizar(req, res)) {
            return;
        }
        Object token = req.getSession().getAttribute("adminCsrf");
        if (token == null || !token.equals(req.getParameter("csrf"))) {
            res.sendError(403, "Formulario vencido. Vuelve al panel.");
            return;
        }

        String entidad;
        String accion = valor(req, "accion");
        int id;
        try {
            entidad = entidad(req);
            id = Integer.parseInt(valor(req, "id"));
            if (id < 0 || (!"guardar".equals(accion) && !"dar_baja".equals(accion) && !"eliminar".equals(accion))) {
                throw new IllegalArgumentException();
            }
        } catch (SecurityException ex) {
            res.sendError(403, ex.getMessage());
            return;
        } catch (IllegalArgumentException ex) {
            res.sendError(400, "Solicitud no valida.");
            return;
        }

        Usuario actor = (Usuario) req.getSession().getAttribute("usuario");

        if ("configuracion".equals(entidad)) {
            procesarConfiguracion(req, res, actor, accion, id);
            return;
        }
        if ("discapacidades".equals(entidad)) {
            procesarDiscapacidad(req, res, actor, accion, id);
            return;
        }

        if ("dar_baja".equals(accion)) {
            try {
                usuarioDao.desactivar(id, actor.getIdUsuario());
                req.getSession().setAttribute("adminNotice", "Cuenta desactivada. El historial se conserva.");
                res.sendRedirect(req.getContextPath() + "/admin#usuarios");
            } catch (IllegalArgumentException ex) {
                res.sendError(400, ex.getMessage());
            } catch (SQLException ex) {
                manejarErrorSql(req, res, ex, "No se pudo desactivar la cuenta", "usuarios");
            }
            return;
        }

        if ("eliminar".equals(accion)) {
            try {
                usuarioDao.eliminar(id, actor.getIdUsuario());
                req.getSession().setAttribute("adminNotice", "Cuenta eliminada definitivamente.");
                res.sendRedirect(req.getContextPath() + "/admin#usuarios");
            } catch (IllegalArgumentException ex) {
                req.getSession().setAttribute("adminError", ex.getMessage());
                res.sendRedirect(req.getContextPath() + "/admin#usuarios");
            } catch (SQLException ex) {
                manejarErrorSql(req, res, ex, "No se pudo eliminar la cuenta", "usuarios");
            }
            return;
        }

        Map<String, String> valores = new HashMap<>();
        for (String campo : Arrays.asList("nombre", "correo", "rol", "estado")) {
            valores.put(campo, valor(req, campo));
        }
        String contrasena = req.getParameter("contrasena") == null ? "" : req.getParameter("contrasena");

        try {
            cargar(req);
            if (id > 0 && "EMPRESA".equals(registroUsuario(req, id).get("rol"))) {
                res.sendError(403, "Las cuentas empresariales son administradas por sus representantes.");
                return;
            }
            validarUsuario(id, valores, contrasena);

            Usuario objetivo = new Usuario();
            objetivo.setIdUsuario(id);
            objetivo.setNombre(valores.get("nombre"));
            objetivo.setCorreo(valores.get("correo"));
            objetivo.setContrasena(contrasena);
            objetivo.setRol(valores.get("rol"));
            objetivo.setEstado(valores.get("estado"));

            if (id == 0) {
                usuarioDao.crearInterno(objetivo, actor.getIdUsuario());
            } else {
                usuarioDao.actualizarInterno(objetivo, actor.getIdUsuario());
            }

            if (id == actor.getIdUsuario()) {
                actor.setNombre(objetivo.getNombre());
                actor.setCorreo(objetivo.getCorreo());
            }
            req.getSession().setAttribute("adminNotice", "Cambios guardados correctamente.");
            res.sendRedirect(req.getContextPath() + "/admin#" + entidad);
        } catch (IllegalArgumentException | SQLException ex) {
            String mensaje = mensajeErrorGuardado(ex, "Ese correo ya esta registrado. Usa otro correo.");
            req.setAttribute("error", mensaje);
            try {
                cargar(req);
                Map<String, String> guardado = registroUsuario(req, id);
                guardado.putAll(valores);
                preparar(req, entidad, id, guardado);
                req.getRequestDispatcher("/WEB-INF/admin-form.jsp").forward(req, res);
            } catch (IllegalArgumentException missing) {
                res.sendError(404, "El registro ya no existe.");
            } catch (SQLException unavailable) {
                log("Error al recargar formulario", unavailable);
                res.sendError(503);
            }
        }
    }

    private void procesarConfiguracion(
            HttpServletRequest req,
            HttpServletResponse res,
            Usuario actor,
            String accion,
            int id) throws ServletException, IOException {
        if (!"guardar".equals(accion) || id <= 0) {
            res.sendError(400, "Acción no permitida para configuración.");
            return;
        }
        String nuevoValor = valor(req, "valor");
        ConfiguracionSistema cfg = null;
        try {
            cfg = configuracionDao.buscarPorId(id);
            if (cfg == null) {
                res.sendError(404, "El parámetro de configuración ya no existe.");
                return;
            }
            validarValorConfiguracion(cfg, nuevoValor);
            configuracionDao.actualizar(id, nuevoValor, actor.getIdUsuario());
            Configuracion.recargar();
            req.getSession().setAttribute("adminNotice",
                    "Parámetro '" + cfg.getClave() + "' actualizado correctamente.");
            res.sendRedirect(req.getContextPath() + "/admin#configuracion");
        } catch (IllegalArgumentException | SQLException ex) {
            req.setAttribute("error", mensajeErrorGuardado(ex, "No se pudo actualizar el parámetro."));
            if (cfg == null) {
                res.sendError(503);
                return;
            }
            Map<String, String> vals = valoresConfiguracion(cfg);
            vals.put("valor", nuevoValor);
            req.setAttribute("configItem", cfg);
            preparar(req, "configuracion", id, vals);
            res.setStatus(400);
            req.getRequestDispatcher("/WEB-INF/admin-form.jsp").forward(req, res);
        }
    }

    private void procesarDiscapacidad(
            HttpServletRequest req,
            HttpServletResponse res,
            Usuario actor,
            String accion,
            int id) throws ServletException, IOException {
        if ("eliminar".equals(accion)) {
            if (id <= 0) {
                res.sendError(400, "Selecciona una discapacidad válida.");
                return;
            }
            try {
                discapacidadDao.eliminar(id, actor.getIdUsuario());
                req.getSession().setAttribute("adminNotice", "Discapacidad eliminada del catálogo.");
                res.sendRedirect(req.getContextPath() + "/admin#discapacidades");
            } catch (IllegalArgumentException ex) {
                req.getSession().setAttribute("adminError", ex.getMessage());
                res.sendRedirect(req.getContextPath() + "/admin#discapacidades");
            } catch (SQLException ex) {
                manejarErrorSql(req, res, ex, "No se pudo eliminar la discapacidad", "discapacidades");
            }
            return;
        }
        if (!"guardar".equals(accion)) {
            res.sendError(400, "Acción no válida para el catálogo.");
            return;
        }
        Map<String, String> valores = new HashMap<>();
        valores.put("codigo", valor(req, "codigo").toLowerCase());
        valores.put("nombre", valor(req, "nombre"));
        try {
            if (id == 0) {
                discapacidadDao.crear(valores.get("codigo"), valores.get("nombre"), actor.getIdUsuario());
                req.getSession().setAttribute("adminNotice", "Discapacidad agregada al catálogo correctamente.");
            } else {
                discapacidadDao.actualizar(id, valores.get("codigo"), valores.get("nombre"), actor.getIdUsuario());
                req.getSession().setAttribute("adminNotice", "Discapacidad actualizada correctamente.");
            }
            res.sendRedirect(req.getContextPath() + "/admin#discapacidades");
        } catch (IllegalArgumentException | SQLException ex) {
            req.setAttribute("error", mensajeErrorGuardado(ex, "El código o nombre ya existe en el catálogo."));
            valores.put("etiqueta", valores.get("nombre"));
            preparar(req, "discapacidades", id, valores);
            res.setStatus(400);
            req.getRequestDispatcher("/WEB-INF/admin-form.jsp").forward(req, res);
        }
    }

    private void validarValorConfiguracion(ConfiguracionSistema cfg, String val) {
        if (val == null || val.trim().isEmpty()) {
            throw new IllegalArgumentException("El valor del parámetro es obligatorio.");
        }
        String limpio = val.trim();
        if (cfg.isEntero()) {
            int numero;
            try {
                numero = Integer.parseInt(limpio);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Ingresa un número entero válido.");
            }
            if ((cfg.getValorMinimo() != null && numero < cfg.getValorMinimo())
                    || (cfg.getValorMaximo() != null && numero > cfg.getValorMaximo())) {
                throw new IllegalArgumentException(
                        "El valor debe estar entre " + cfg.getValorMinimo() + " y " + cfg.getValorMaximo() + ".");
            }
        } else if (cfg.isBooleano()) {
            if (!"true".equalsIgnoreCase(limpio) && !"false".equalsIgnoreCase(limpio)) {
                throw new IllegalArgumentException("Selecciona Sí o No.");
            }
        } else if (limpio.length() > 255) {
            throw new IllegalArgumentException("El texto no debe superar los 255 caracteres.");
        }
    }

    private Map<String, String> valoresConfiguracion(ConfiguracionSistema cfg) {
        Map<String, String> m = new HashMap<>();
        m.put("clave", cfg.getClave());
        m.put("valor", cfg.getValor());
        m.put("tipo", cfg.getTipo());
        m.put("descripcion", cfg.getDescripcion());
        m.put("valorMinimo", cfg.getValorMinimo() == null ? "" : String.valueOf(cfg.getValorMinimo()));
        m.put("valorMaximo", cfg.getValorMaximo() == null ? "" : String.valueOf(cfg.getValorMaximo()));
        m.put("etiqueta", cfg.getClave());
        return m;
    }

    private String mensajeErrorGuardado(Exception ex, String mensajeDuplicado) {
        if (ex instanceof SQLException) {
            SQLException sql = (SQLException) ex;
            int codigo = sql.getErrorCode();
            log("Operacion administrativa rechazada", ex);
            if (SqlBusinessErrors.isBusinessRule(sql)) {
                return SqlBusinessErrors.message(sql, "La operación fue rechazada.");
            }
            if (codigo == 1451) {
                return "No se puede eliminar: existen registros relacionados.";
            }
            if (codigo == 1062) {
                return mensajeDuplicado;
            }
            return "No se pudo guardar el cambio. Intenta nuevamente.";
        }
        return ex.getMessage();
    }

    private boolean autorizar(HttpServletRequest req, HttpServletResponse res) throws IOException {
        HttpSession session = req.getSession(false);
        Usuario u = session == null ? null : (Usuario) session.getAttribute("usuario");
        try {
            if (u != null && "ADMIN".equals(u.getRol()) && usuarioDao.esAdministradorActivo(u.getIdUsuario())) {
                return true;
            }
        } catch (SQLException ex) {
            log("No se pudo verificar el acceso", ex);
            res.sendError(503);
            return false;
        }
        if (u == null && "GET".equals(req.getMethod())) {
            res.sendRedirect(req.getContextPath() + "/login?sesion=requerida");
        } else {
            res.sendError(403, "Acceso exclusivo para el Administrador Central.");
        }
        return false;
    }

    private void manejarErrorSql(
            HttpServletRequest req,
            HttpServletResponse res,
            SQLException ex,
            String logMessage,
            String seccion) throws IOException {
        if (SqlBusinessErrors.isBusinessRule(ex) || ex.getErrorCode() == 1451) {
            String fallback1451 = "discapacidades".equals(seccion)
                    ? "No se puede eliminar: está en uso"
                    : "No se puede eliminar esta cuenta porque conserva información relacionada. Puedes desactivarla sin perder el historial.";
            String message = ex.getErrorCode() == 1451
                    ? fallback1451
                    : SqlBusinessErrors.message(ex, "La operación fue rechazada.");
            req.getSession().setAttribute("adminError", message);
            res.sendRedirect(req.getContextPath() + "/admin#" + seccion);
        } else {
            log(logMessage, ex);
            res.sendError(503, "No se pudo conectar con la base de datos.");
        }
    }

    private void cargar(HttpServletRequest req) throws SQLException {
        // Los cinco CRUD se consultan por la misma interfaz CrudDAO (método listar).
        req.setAttribute("usuarios", usuarioDao.listar());
        req.setAttribute("empresas", DAOFactory.empresa().listarTodos());
        req.setAttribute("ofertas", DAOFactory.oferta().listar());
        req.setAttribute("postulaciones", DAOFactory.postulacion().listar());
        req.setAttribute("evaluacionesRRHH", DAOFactory.evaluacionRrhh().listar());
        req.setAttribute("incidenciasSoporte", DAOFactory.incidenciaSoporte().listar());
        req.setAttribute("configuraciones", configuracionDao.listarTodos());
        req.setAttribute("discapacidades", discapacidadDao.listarTodos());
    }

    private void preparar(HttpServletRequest req, String entidad, int id, Map<String, String> valores) {
        req.setAttribute("entidad", entidad);
        req.setAttribute("registroId", id);
        req.setAttribute("valores", valores);
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> registroUsuario(HttpServletRequest req, int id) {
        Map<String, String> v = new HashMap<>();
        if (id == 0) {
            return v;
        }
        for (Usuario u : (List<Usuario>) req.getAttribute("usuarios")) {
            if (u.getIdUsuario() == id) {
                v.put("nombre", u.getNombre());
                v.put("correo", u.getCorreo());
                v.put("rol", u.getRol());
                v.put("estado", u.getEstado());
                v.put("etiqueta", u.getNombre());
                return v;
            }
        }
        throw new IllegalArgumentException("El registro ya no existe.");
    }

    private String entidad(HttpServletRequest req) {
        String e = valor(req, "entidad");
        if ("ofertas".equals(e) || "postulaciones".equals(e) || "empresas".equals(e)) {
            throw new SecurityException("El Administrador Central solo consulta estos registros; la gestion corresponde a su propietario.");
        }
        if (!ENTIDADES.contains(e)) {
            throw new IllegalArgumentException("Seccion no valida.");
        }
        return e;
    }

    private String valor(HttpServletRequest req, String campo) {
        String v = req.getParameter(campo);
        return v == null ? "" : v.trim();
    }

    private int positivo(String s) {
        try {
            int n = Integer.parseInt(s);
            if (n > 0) {
                return n;
            }
        } catch (NumberFormatException ex) {
            // Valor inválido; se lanza excepción controlada abajo.
        }
        throw new IllegalArgumentException("Selecciona un registro valido.");
    }

    private void texto(String valor, String etiqueta, int max) {
        if (valor == null || valor.isEmpty() || valor.length() > max) {
            throw new IllegalArgumentException(etiqueta + ": completa el campo (maximo " + max + " caracteres).");
        }
    }

    private void opcion(String valor, String campo, String... opciones) {
        if (!Arrays.asList(opciones).contains(valor)) {
            throw new IllegalArgumentException("Selecciona una opcion valida para " + campo + ".");
        }
    }

    private void validarUsuario(int id, Map<String, String> v, String contrasena) {
        texto(v.get("nombre"), "Nombre", 120);
        texto(v.get("correo"), "Correo", 150);
        if (!v.get("correo").matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("Ingresa un correo valido.");
        }
        if (id == 0 || !contrasena.isEmpty()) {
            Passwords.requireStrong(contrasena);
        }
        if (id == 0 && !Roles.esInterno(v.get("rol"))) {
            throw new IllegalArgumentException("El Administrador Central solo crea cuentas internas.");
        }
        opcion(v.get("rol"), "rol",
                Roles.ADMINISTRADOR_CENTRAL, Roles.POSTULANTE, Roles.RECURSOS_HUMANOS, Roles.SOPORTE_TECNICO);
        opcion(v.get("estado"), "estado", "activo", "inactivo");
    }
}
