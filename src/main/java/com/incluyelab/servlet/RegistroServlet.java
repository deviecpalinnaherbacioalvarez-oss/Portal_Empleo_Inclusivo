package com.incluyelab.servlet;

import com.incluyelab.dao.CodigoOtpDAO;
import com.incluyelab.dao.DAOFactory;
import com.incluyelab.dao.UsuarioDAO;
import com.incluyelab.model.RegistroPendiente;
import com.incluyelab.model.Usuario;
import com.incluyelab.security.ConadisValidator;
import com.incluyelab.security.Passwords;
import com.incluyelab.security.Roles;
import com.incluyelab.service.AlmacenCarnetConadis;
import com.incluyelab.service.Configuracion;
import com.incluyelab.service.CorreoOtpService;
import java.io.IOException;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.UUID;
import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

/**
 * Controlador del registro guiado paso a paso:
 * Paso 1: Datos de acceso (sin crear todavía en BD) ->
 * Paso 2: Verificación del correo mediante código OTP de 6 dígitos (crea automáticamente si es EMPRESA) ->
 * Paso 3 (POSTULANTE): Carnet CONADIS (RUI + fotografía) y creación definitiva automática de la cuenta.
 */
@WebServlet(name = "RegistroServlet", urlPatterns = {"/registro"})
@MultipartConfig(maxFileSize = 6 * 1024 * 1024, maxRequestSize = 8 * 1024 * 1024)
public class RegistroServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        HttpSession session = request.getSession(true);
        if (session.getAttribute("registroCsrf") == null) {
            session.setAttribute("registroCsrf", UUID.randomUUID().toString());
        }

        RegistroPendiente pendiente = (RegistroPendiente) session.getAttribute("registroPendiente");
        String paso;
        if (pendiente == null) {
            paso = "DATOS";
        } else if (!pendiente.isCorreoVerificado()) {
            paso = "OTP";
            request.setAttribute("correoEnmascarado", CorreoOtpService.enmascararCorreo(pendiente.getCorreo()));
            request.setAttribute("segundosRestantes", pendiente.segundosRestantesExpiracion());
            request.setAttribute("segundosReenvio", pendiente.segundosParaReenvio());
        } else if (Roles.POSTULANTE.equals(pendiente.getRol())) {
            paso = "CONADIS";
            request.setAttribute("correoEnmascarado", CorreoOtpService.enmascararCorreo(pendiente.getCorreo()));
        } else {
            session.removeAttribute("registroPendiente");
            paso = "DATOS";
        }

        consumirFlash(session, request, "registroAviso", "aviso");
        consumirFlash(session, request, "registroError", "error");
        request.setAttribute("registroEmpresasAbierto",
                Configuracion.getBoolean(Configuracion.REGISTRO_EMPRESAS_ABIERTO, true));
        request.setAttribute("registroPostulantesAbierto",
                Configuracion.getBoolean(Configuracion.REGISTRO_POSTULANTES_ABIERTO, true));
        request.setAttribute("correoContactoPortal",
                Configuracion.getString(Configuracion.PORTAL_CORREO_CONTACTO, "soporte@incluyelab.pe"));
        request.setAttribute("pasoActual", paso);
        request.setAttribute("registroPendiente", pendiente);
        request.getRequestDispatcher("/registro.jsp").forward(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        String accion = valor(request, "accion");
        if (accion.isEmpty()) {
            accion = "iniciar";
        }

        switch (accion) {
            case "reiniciar":
                reiniciarRegistro(request, response);
                break;
            case "reenviar_otp":
                reenviarOtp(request, response);
                break;
            case "verificar_otp":
                verificarOtp(request, response);
                break;
            case "completar_conadis":
                completarConadis(request, response);
                break;
            default:
                iniciarRegistro(request, response);
                break;
        }
    }

    private void reiniciarRegistro(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        if (!csrfValido(request)) {
            response.sendError(403, "Formulario vencido. Recarga la página e intenta nuevamente.");
            return;
        }
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.removeAttribute("registroPendiente");
        }
        response.sendRedirect(request.getContextPath() + "/registro");
    }

    private void iniciarRegistro(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (!csrfValido(request)) {
            response.sendError(403, "Formulario vencido. Recarga la página e intenta nuevamente.");
            return;
        }
        String rol = valor(request, "rol");
        String nombre = valor(request, "nombre");
        String correo = valor(request, "correo").toLowerCase();
        String clave = request.getParameter("contrasena");
        String confirmacion = request.getParameter("confirmarContrasena");
        String oferta = valor(request, "oferta");

        if (!Roles.esRegistroPublico(rol) || nombre.isEmpty() || nombre.length() > 120
                || correo.isEmpty() || !correo.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+") || correo.length() > 150) {
            request.setAttribute("error", "Revisa los campos e ingresa un nombre y correo electrónico válidos.");
            doGet(request, response);
            return;
        }
        String errorRegistroCerrado = mensajeRegistroCerrado(rol);
        if (errorRegistroCerrado != null) {
            request.setAttribute("error", errorRegistroCerrado);
            doGet(request, response);
            return;
        }
        String policyError = Passwords.policyError(clave);
        if (policyError != null) {
            request.setAttribute("error", policyError);
            doGet(request, response);
            return;
        }
        if (confirmacion == null || !clave.equals(confirmacion)) {
            request.setAttribute("error", "Las contraseñas no coinciden. Escríbelas nuevamente.");
            doGet(request, response);
            return;
        }
        String ruc = null;
        if (Roles.EMPRESA.equals(rol)) {
            ruc = valor(request, "ruc").replaceAll("[\\s-]", "");
            // Formato SUNAT: 11 dígitos, 10 (persona con negocio) o 20 (persona jurídica). No se consulta el padrón.
            if (!ruc.matches("(10|20)[0-9]{9}")) {
                request.setAttribute("error", "El RUC debe tener 11 dígitos y empezar con 10 o 20. Ejemplo: 20123456789.");
                doGet(request, response);
                return;
            }
        }

        try {
            if (DAOFactory.usuario().buscarPorCorreo(correo) != null) {
                request.setAttribute("error", "Ese correo ya tiene una cuenta. Ingresa o utiliza otro correo.");
                doGet(request, response);
                return;
            }
            if (ruc != null && DAOFactory.usuario().existeRuc(ruc)) {
                request.setAttribute("error", "Ese RUC ya pertenece a una empresa registrada. Ingresa con esa cuenta o revisa el número.");
                doGet(request, response);
                return;
            }

            RegistroPendiente pendiente = new RegistroPendiente();
            pendiente.setRol(rol);
            pendiente.setNombre(nombre);
            pendiente.setCorreo(correo);
            pendiente.setRuc(ruc);
            pendiente.setPasswordHash(Passwords.hash(clave));
            if (oferta.matches("[0-9]{1,9}")) {
                pendiente.setOfertaId(oferta);
            }

            int minutosOtp = Math.max(1, Configuracion.getInt(
                    Configuracion.OTP_MINUTOS_VIGENCIA, CodigoOtpDAO.MINUTOS_EXPIRACION));
            String codigoOtp = CorreoOtpService.generarCodigo6Digitos();
            pendiente.registrarNuevoOtp(Passwords.hash(codigoOtp), minutosOtp);

            HttpSession anterior = request.getSession(false);
            if (anterior != null) {
                anterior.invalidate();
            }
            HttpSession session = request.getSession(true);
            session.setMaxInactiveInterval(Math.max(15, minutosOtp + 10) * 60);
            session.setAttribute("registroCsrf", UUID.randomUUID().toString());
            session.setAttribute("registroPendiente", pendiente);

            enviarCodigoRegistro(session, correo, codigoOtp, minutosOtp);
            response.sendRedirect(request.getContextPath() + "/registro");
        } catch (SQLException ex) {
            log("No se pudo verificar disponibilidad del correo en registro", ex);
            request.setAttribute("error", "No pudimos validar tu correo en este momento. Intenta nuevamente.");
            doGet(request, response);
        }
    }

    private void reenviarOtp(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (!csrfValido(request)) {
            response.sendError(403, "Formulario vencido. Recarga la página e intenta nuevamente.");
            return;
        }
        HttpSession session = request.getSession(false);
        RegistroPendiente pendiente = session == null ? null : (RegistroPendiente) session.getAttribute("registroPendiente");
        if (pendiente == null || pendiente.isCorreoVerificado()) {
            response.sendRedirect(request.getContextPath() + "/registro");
            return;
        }

        int espera = pendiente.segundosParaReenvio();
        if (espera > 0) {
            session.setAttribute("registroError",
                    "Por seguridad, espera " + espera + " segundos antes de solicitar un nuevo código.");
            response.sendRedirect(request.getContextPath() + "/registro");
            return;
        }

        int minutosOtp = Math.max(1, Configuracion.getInt(
                Configuracion.OTP_MINUTOS_VIGENCIA, CodigoOtpDAO.MINUTOS_EXPIRACION));
        String codigoOtp = CorreoOtpService.generarCodigo6Digitos();
        pendiente.registrarNuevoOtp(Passwords.hash(codigoOtp), minutosOtp);
        enviarCodigoRegistro(session, pendiente.getCorreo(), codigoOtp, minutosOtp);
        response.sendRedirect(request.getContextPath() + "/registro?reenviado=ok");
    }

    private void verificarOtp(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (!csrfValido(request)) {
            response.sendError(403, "Formulario vencido. Recarga la página e intenta nuevamente.");
            return;
        }
        HttpSession session = request.getSession(false);
        RegistroPendiente pendiente = session == null ? null : (RegistroPendiente) session.getAttribute("registroPendiente");
        if (pendiente == null) {
            response.sendRedirect(request.getContextPath() + "/registro");
            return;
        }
        if (pendiente.isCorreoVerificado()) {
            response.sendRedirect(request.getContextPath() + "/registro");
            return;
        }

        String codigo = extraerCodigoOtp(request);
        if (!codigo.matches("\\d{6}")) {
            request.setAttribute("error", "Ingresa el código numérico completo de 6 dígitos.");
            doGet(request, response);
            return;
        }
        if (pendiente.isExpirado()) {
            request.setAttribute("error", "El código de 6 dígitos ha expirado. Presiona \"Reenviar código OTP\".");
            doGet(request, response);
            return;
        }
        int maxIntentosOtp = Math.max(1, Configuracion.getInt(
                Configuracion.OTP_MAX_INTENTOS, RegistroPendiente.MAX_INTENTOS_OTP));
        if (pendiente.getOtpIntentos() >= maxIntentosOtp) {
            request.setAttribute("error", "Has superado el máximo de " + maxIntentosOtp + " intentos. Solicita un nuevo código OTP.");
            doGet(request, response);
            return;
        }

        if (!Passwords.matches(codigo, pendiente.getOtpHash())) {
            int intentos = pendiente.incrementarIntentos();
            int restantes = maxIntentosOtp - intentos;
            request.setAttribute("error", restantes > 0
                    ? "Código incorrecto. Te quedan " + restantes + " intentos."
                    : "Has superado el máximo de intentos permitidos. Solicita un nuevo código OTP.");
            doGet(request, response);
            return;
        }

        try {
            String errorCerrado = mensajeRegistroCerrado(pendiente.getRol());
            if (errorCerrado != null) {
                session.removeAttribute("registroPendiente");
                session.setAttribute("registroError", errorCerrado);
                response.sendRedirect(request.getContextPath() + "/registro");
                return;
            }
            if (DAOFactory.usuario().buscarPorCorreo(pendiente.getCorreo()) != null) {
                session.removeAttribute("registroPendiente");
                session.setAttribute("registroError", "Ese correo ya tiene una cuenta. Ingresa o utiliza otro correo.");
                response.sendRedirect(request.getContextPath() + "/registro");
                return;
            }

            if (Roles.EMPRESA.equals(pendiente.getRol())) {
                Usuario empresa = crearObjetoUsuario(pendiente);
                UsuarioDAO usuarioDao = DAOFactory.usuario();
                int nuevoId = usuarioDao.registrarCuentaVerificada(empresa, pendiente.getPasswordHash(), null, null, pendiente.getRuc());
                Usuario creada = usuarioDao.obtenerActivo(nuevoId);
                if (creada == null) {
                    throw new IllegalArgumentException("No se pudo activar la cuenta empresarial.");
                }
                creada.setContrasena(null);

                session.invalidate();
                HttpSession sesionActiva = request.getSession(true);
                int minutosSesion = Math.max(5, Configuracion.getInt(Configuracion.SESION_MINUTOS_INACTIVIDAD, 30));
                sesionActiva.setMaxInactiveInterval(minutosSesion * 60);
                sesionActiva.setAttribute("usuario", creada);
                response.sendRedirect(request.getContextPath() + "/empresa?registro=ok");
                return;
            }

            pendiente.setCorreoVerificado(true);
            session.setAttribute("registroAviso",
                    "Correo verificado correctamente. Ahora acredita tu carnet CONADIS para crear tu cuenta.");
            response.sendRedirect(request.getContextPath() + "/registro");
        } catch (SQLIntegrityConstraintViolationException ex) {
            session.removeAttribute("registroPendiente");
            request.setAttribute("error", "Ese correo ya tiene una cuenta. Ingresa o utiliza otro correo.");
            doGet(request, response);
        } catch (IllegalArgumentException ex) {
            // Por ejemplo, otra empresa registró el mismo RUC mientras se verificaba el correo.
            session.removeAttribute("registroPendiente");
            session.setAttribute("registroError", ex.getMessage());
            response.sendRedirect(request.getContextPath() + "/registro");
        } catch (SQLException ex) {
            log("Error al completar verificación de correo en registro", ex);
            request.setAttribute("error", "No pudimos completar la verificación en este momento. Intenta nuevamente.");
            doGet(request, response);
        }
    }

    private void completarConadis(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (!csrfValido(request)) {
            response.sendError(403, "Formulario vencido. Recarga la página e intenta nuevamente.");
            return;
        }
        HttpSession session = request.getSession(false);
        RegistroPendiente pendiente = session == null ? null : (RegistroPendiente) session.getAttribute("registroPendiente");
        if (pendiente == null || !pendiente.isCorreoVerificado() || !Roles.POSTULANTE.equals(pendiente.getRol())) {
            response.sendRedirect(request.getContextPath() + "/registro");
            return;
        }

        String errorCerrado = mensajeRegistroCerrado(Roles.POSTULANTE);
        if (errorCerrado != null) {
            session.removeAttribute("registroPendiente");
            session.setAttribute("registroError", errorCerrado);
            response.sendRedirect(request.getContextPath() + "/registro");
            return;
        }

        String nombreArchivoFinal = null;
        try {
            if (!"si".equals(request.getParameter("consentimientoDatos"))) {
                throw new IllegalArgumentException(
                        "Debes autorizar el tratamiento de los datos del carnet para completar tu registro.");
            }
            String rui = ConadisValidator.rui(request.getParameter("rui"));
            nombreArchivoFinal = AlmacenCarnetConadis.guardar(request.getPart("carnetFoto"));

            Usuario postulante = crearObjetoUsuario(pendiente);
            UsuarioDAO usuarioDao = DAOFactory.usuario();
            int nuevoId = usuarioDao.registrarCuentaVerificada(
                    postulante, pendiente.getPasswordHash(), rui, nombreArchivoFinal);
            Usuario creado = usuarioDao.obtenerActivo(nuevoId);
            if (creado == null) {
                throw new IllegalArgumentException("La cuenta creada no está disponible.");
            }
            creado.setContrasena(null);

            session.invalidate();
            HttpSession sesionActiva = request.getSession(true);
            int minutosSesion = Math.max(5, Configuracion.getInt(Configuracion.SESION_MINUTOS_INACTIVIDAD, 30));
            sesionActiva.setMaxInactiveInterval(minutosSesion * 60);
            sesionActiva.setAttribute("usuario", creado);
            sesionActiva.setAttribute("conadisAviso",
                    "¡Cuenta creada y correo verificado! Recursos Humanos revisará manualmente tu carnet CONADIS.");
            response.sendRedirect(request.getContextPath() + "/verificacion-conadis?registro=completado");
        } catch (IllegalArgumentException ex) {
            AlmacenCarnetConadis.eliminarSiExiste(nombreArchivoFinal);
            request.setAttribute("error", ex.getMessage());
            doGet(request, response);
        } catch (SQLIntegrityConstraintViolationException ex) {
            AlmacenCarnetConadis.eliminarSiExiste(nombreArchivoFinal);
            session.removeAttribute("registroPendiente");
            request.setAttribute("error", "Ese correo ya tiene una cuenta. Ingresa o utiliza otro correo.");
            doGet(request, response);
        } catch (IOException ex) {
            AlmacenCarnetConadis.eliminarSiExiste(nombreArchivoFinal);
            log("No se pudo almacenar la imagen CONADIS", ex);
            request.setAttribute("error", "No se pudo procesar la fotografía. Intenta con otra imagen JPG o PNG.");
            doGet(request, response);
        } catch (SQLException ex) {
            AlmacenCarnetConadis.eliminarSiExiste(nombreArchivoFinal);
            log("Error al finalizar el registro con CONADIS", ex);
            request.setAttribute("error", "No se pudo crear la cuenta en este momento. Intenta nuevamente.");
            doGet(request, response);
        }
    }

    private void enviarCodigoRegistro(HttpSession session, String correo, String codigoOtp, int minutosOtp) {
        try {
            new CorreoOtpService().enviar(
                    correo,
                    codigoOtp,
                    CodigoOtpDAO.TIPO_VERIFICACION_CORREO,
                    minutosOtp);
            session.removeAttribute("registroError");
            session.setAttribute("registroAviso",
                    "Enviamos un código numérico de 6 dígitos a tu correo (expira en " + minutosOtp
                            + (minutosOtp == 1 ? " minuto)." : " minutos)."));
        } catch (IllegalStateException ex) {
            log("No se pudo entregar el código OTP durante el registro", ex);
            session.removeAttribute("registroAviso");
            session.setAttribute("registroError",
                    "No se pudo entregar el código al correo: " + ex.getMessage());
        }
    }

    /** Verifica si el registro público está habilitado en configuracion_sistema para el rol elegido. */
    public static String mensajeRegistroCerrado(String rol) {
        String contacto = Configuracion.getString(Configuracion.PORTAL_CORREO_CONTACTO, "soporte@incluyelab.pe");
        if (Roles.EMPRESA.equals(rol)
                && !Configuracion.getBoolean(Configuracion.REGISTRO_EMPRESAS_ABIERTO, true)) {
            return "El registro público de nuevas empresas está temporalmente cerrado. Para más información contáctanos en "
                    + contacto + ".";
        }
        if (Roles.POSTULANTE.equals(rol)
                && !Configuracion.getBoolean(Configuracion.REGISTRO_POSTULANTES_ABIERTO, true)) {
            return "El registro público de nuevos postulantes está temporalmente cerrado. Intenta nuevamente más adelante o escribe a "
                    + contacto + ".";
        }
        return null;
    }

    private Usuario crearObjetoUsuario(RegistroPendiente pendiente) {
        Usuario u = new Usuario();
        u.setNombre(pendiente.getNombre());
        u.setCorreo(pendiente.getCorreo());
        u.setRol(pendiente.getRol());
        return u;
    }

    private String extraerCodigoOtp(HttpServletRequest request) {
        String codigo = valor(request, "codigo");
        if (!codigo.isEmpty()) {
            return codigo;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= 6; i++) {
            sb.append(valor(request, "d" + i));
        }
        return sb.toString();
    }

    private boolean csrfValido(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object expected = session == null ? null : session.getAttribute("registroCsrf");
        return expected != null && expected.equals(request.getParameter("csrf"));
    }

    private void consumirFlash(HttpSession session, HttpServletRequest request, String sessionKey, String reqKey) {
        Object val = session.getAttribute(sessionKey);
        if (val != null) {
            if (request.getAttribute(reqKey) == null) {
                request.setAttribute(reqKey, val);
            }
            session.removeAttribute(sessionKey);
        }
    }

    private String valor(HttpServletRequest request, String name) {
        String value = request.getParameter(name);
        return value == null ? "" : value.trim();
    }
}
