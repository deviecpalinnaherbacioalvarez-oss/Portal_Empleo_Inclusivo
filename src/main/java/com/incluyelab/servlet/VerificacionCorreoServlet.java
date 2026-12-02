package com.incluyelab.servlet;

import com.incluyelab.dao.CodigoOtpDAO;
import com.incluyelab.dao.CodigoOtpDAO.ResultadoOtp;
import com.incluyelab.dao.DAOFactory;
import com.incluyelab.filter.SesionFilter;
import com.incluyelab.model.Usuario;
import com.incluyelab.service.Configuracion;
import com.incluyelab.service.CorreoOtpService;
import java.io.IOException;
import java.sql.SQLException;
import java.util.UUID;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet(name = "VerificacionCorreoServlet", urlPatterns = {"/verificar-correo", "/verificar-2fa"})
public class VerificacionCorreoServlet extends HttpServlet {
    private final CodigoOtpDAO otpDao = DAOFactory.codigoOtp();
    private final CorreoOtpService correoService = new CorreoOtpService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        HttpSession session = req.getSession(false);
        Usuario pendiente = obtenerUsuarioObjetivo(session);
        if (pendiente == null) {
            Usuario autenticado = session != null ? (Usuario) session.getAttribute("usuario") : null;
            if (autenticado != null && autenticado.isCorreoVerificado()) {
                res.sendRedirect(req.getContextPath() + SesionFilter.panel(autenticado));
                return;
            }
            res.sendRedirect(req.getContextPath() + "/login?sesion=requerida");
            return;
        }

        String tipoOtp = resolverTipoOtp(session, pendiente);
        if (session.getAttribute("otpCsrf") == null) {
            session.setAttribute("otpCsrf", UUID.randomUUID().toString());
        }

        boolean desdeErrorPost = req.getAttribute("error") != null;
        try {
            if (!desdeErrorPost && !otpDao.existeOtpPendiente(pendiente.getIdUsuario(), tipoOtp)) {
                generarYEnviar(pendiente, tipoOtp);
            }

            int segundosRestantes = otpDao.segundosRestantesExpiracion(pendiente.getIdUsuario(), tipoOtp);
            int segundosReenvio = otpDao.segundosParaReenvio(pendiente.getIdUsuario(), tipoOtp);

            req.setAttribute("correoEnmascarado", CorreoOtpService.enmascararCorreo(pendiente.getCorreo()));
            req.setAttribute("modoOtp", CodigoOtpDAO.TIPO_ACCESO_2FA.equals(tipoOtp) ? "2FA" : "REGISTRO");
            req.setAttribute("segundosRestantes", segundosRestantes);
            req.setAttribute("segundosReenvio", segundosReenvio);

            consumirFlash(session, req, "otpAviso", "aviso");
            consumirFlash(session, req, "otpError", "error");

            req.getRequestDispatcher("/WEB-INF/verificar-correo.jsp").forward(req, res);
        } catch (SQLException | IllegalStateException ex) {
            log("Error al consultar código OTP", ex);
            req.setAttribute("error",
                    "No se pudo entregar el código al correo registrado. Revisa la configuración del correo e intenta reenviarlo.");
            req.setAttribute("correoEnmascarado", CorreoOtpService.enmascararCorreo(pendiente.getCorreo()));
            req.setAttribute("modoOtp", CodigoOtpDAO.TIPO_ACCESO_2FA.equals(tipoOtp) ? "2FA" : "REGISTRO");
            req.setAttribute("segundosRestantes", 0);
            req.setAttribute("segundosReenvio", 0);
            req.getRequestDispatcher("/WEB-INF/verificar-correo.jsp").forward(req, res);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        HttpSession session = req.getSession(false);
        Usuario pendiente = obtenerUsuarioObjetivo(session);
        if (pendiente == null) {
            res.sendRedirect(req.getContextPath() + "/login?sesion=requerida");
            return;
        }

        Object csrf = session.getAttribute("otpCsrf");
        if (csrf == null || !csrf.equals(req.getParameter("csrf"))) {
            res.sendError(403, "Formulario vencido. Recarga la página e intenta nuevamente.");
            return;
        }

        String tipoOtp = resolverTipoOtp(session, pendiente);
        String accion = req.getParameter("accion");

        if ("reenviar".equalsIgnoreCase(accion)) {
            try {
                int espera = otpDao.segundosParaReenvio(pendiente.getIdUsuario(), tipoOtp);
                if (espera > 0) {
                    session.setAttribute("otpError",
                            "Por seguridad, espera " + espera + " segundos antes de solicitar un nuevo código.");
                    res.sendRedirect(req.getContextPath() + "/verificar-correo");
                    return;
                }
                generarYEnviar(pendiente, tipoOtp);
                int minutosOtp = Math.max(1, Configuracion.getInt(
                        Configuracion.OTP_MINUTOS_VIGENCIA, CodigoOtpDAO.MINUTOS_EXPIRACION));
                session.setAttribute("otpAviso",
                        "Enviamos un nuevo código de 6 dígitos a tu correo (expira en " + minutosOtp
                                + (minutosOtp == 1 ? " minuto)." : " minutos)."));
                res.sendRedirect(req.getContextPath() + "/verificar-correo?reenviado=ok");
            } catch (SQLException | IllegalStateException ex) {
                log("Error al reenviar código OTP", ex);
                req.setAttribute("error", "No se pudo entregar el nuevo código: " + ex.getMessage());
                doGet(req, res);
            }
            return;
        }

        String codigo = req.getParameter("codigo");
        if (codigo == null || codigo.trim().isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (int i = 1; i <= 6; i++) {
                String d = req.getParameter("d" + i);
                if (d != null) {
                    sb.append(d.trim());
                }
            }
            codigo = sb.toString();
        }

        try {
            ResultadoOtp resultado = otpDao.verificarOtp(pendiente.getIdUsuario(), codigo, tipoOtp);
            if (!resultado.isExito()) {
                req.setAttribute("error", resultado.getMensaje());
                res.setStatus(400);
                doGet(req, res);
                return;
            }

            if (CodigoOtpDAO.TIPO_VERIFICACION_CORREO.equals(tipoOtp)) {
                pendiente.setCorreoVerificado(true);
            }

            String ofertaPendiente = (String) session.getAttribute("ofertaPendienteOtp");
            session.invalidate();

            HttpSession sesionActiva = req.getSession(true);
            sesionActiva.setAttribute("usuario", pendiente);
            int minutosSesion = Math.max(5, Configuracion.getInt(Configuracion.SESION_MINUTOS_INACTIVIDAD, 30));
            sesionActiva.setMaxInactiveInterval(minutosSesion * 60);

            if (pendiente.isRequiereCambioClave()) {
                res.sendRedirect(req.getContextPath() + "/perfil?cambio=obligatorio");
                return;
            }
            if (pendiente.isRequiereVerificacionConadis()) {
                res.sendRedirect(req.getContextPath() + "/verificacion-conadis?correo=verificado");
                return;
            }
            if ("POSTULANTE".equals(pendiente.getRol())
                    && ofertaPendiente != null
                    && ofertaPendiente.matches("[0-9]{1,9}")) {
                res.sendRedirect(req.getContextPath() + "/inicio?oferta=" + ofertaPendiente + "#ofertas");
                return;
            }
            String sufijo = CodigoOtpDAO.TIPO_ACCESO_2FA.equals(tipoOtp) ? "?auth=2fa" : "?correo=verificado";
            res.sendRedirect(req.getContextPath() + SesionFilter.panel(pendiente) + sufijo);
        } catch (SQLException ex) {
            log("Error al validar código OTP", ex);
            req.setAttribute("error", "Error interno al verificar el código. Intenta nuevamente.");
            res.setStatus(503);
            doGet(req, res);
        }
    }

    private Usuario obtenerUsuarioObjetivo(HttpSession session) {
        if (session == null) {
            return null;
        }
        Object pendiente = session.getAttribute("usuarioPendienteOtp");
        if (pendiente instanceof Usuario) {
            return (Usuario) pendiente;
        }
        Object actual = session.getAttribute("usuario");
        if (actual instanceof Usuario && !((Usuario) actual).isCorreoVerificado()) {
            return (Usuario) actual;
        }
        return null;
    }

    private String resolverTipoOtp(HttpSession session, Usuario usuario) {
        Object tipo = session.getAttribute("tipoOtpPendiente");
        if (tipo instanceof String && !((String) tipo).isEmpty()) {
            return (String) tipo;
        }
        return usuario.isCorreoVerificado()
                ? CodigoOtpDAO.TIPO_ACCESO_2FA
                : CodigoOtpDAO.TIPO_VERIFICACION_CORREO;
    }

    private void generarYEnviar(Usuario usuario, String tipoOtp) throws SQLException {
        int minutosOtp = Math.max(1, Configuracion.getInt(
                Configuracion.OTP_MINUTOS_VIGENCIA, CodigoOtpDAO.MINUTOS_EXPIRACION));
        String codigo = otpDao.generarOtp(usuario.getIdUsuario(), usuario.getCorreo(), tipoOtp, minutosOtp);
        correoService.enviar(usuario.getCorreo(), codigo, tipoOtp, minutosOtp);
    }

    private void consumirFlash(HttpSession session, HttpServletRequest req, String sessionKey, String reqKey) {
        Object val = session.getAttribute(sessionKey);
        if (val != null) {
            if (req.getAttribute(reqKey) == null) {
                req.setAttribute(reqKey, val);
            }
            session.removeAttribute(sessionKey);
        }
    }
}
