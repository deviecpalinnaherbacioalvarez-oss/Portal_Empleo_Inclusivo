package com.incluyelab.servlet;

import com.incluyelab.dao.CodigoOtpDAO;
import com.incluyelab.dao.DAOFactory;
import com.incluyelab.dao.UsuarioDAO.ResultadoLogin;
import com.incluyelab.model.Usuario;
import com.incluyelab.security.RateLimiter;
import com.incluyelab.service.Configuracion;
import com.incluyelab.service.CorreoOtpService;
import java.io.IOException;
import java.util.UUID;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet(name = "LoginServlet", urlPatterns = {"/login"})
public class LoginServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        asegurarLoginCsrf(request);
        request.getRequestDispatcher("/login.jsp").forward(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        HttpSession sesionActual = request.getSession(false);
        Object csrfEsperado = sesionActual == null ? null : sesionActual.getAttribute("loginCsrf");
        if (csrfEsperado == null || !csrfEsperado.equals(request.getParameter("csrf"))) {
            asegurarLoginCsrf(request);
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            request.setAttribute("error", "El formulario de inicio de sesión venció. Intenta ingresar nuevamente.");
            request.getRequestDispatcher("/login.jsp").forward(request, response);
            return;
        }
        String correo = request.getParameter("correo");
        String contrasena = request.getParameter("contrasena");
        String ipCliente = RateLimiter.extraerIp(request);

        long esperaPrevia = RateLimiter.segundosEsperaLogin(ipCliente, correo);
        if (esperaPrevia > 0) {
            asegurarLoginCsrf(request);
            response.setStatus(429);
            request.setAttribute("error", "Demasiados intentos fallidos. Espera "
                    + RateLimiter.formatearEspera(esperaPrevia) + " antes de volver a intentar.");
            request.getRequestDispatcher("/login.jsp").forward(request, response);
            return;
        }

        try {
            ResultadoLogin resultado = DAOFactory.usuario().autenticar(correo, contrasena);
            if (resultado.getEstado() == ResultadoLogin.Estado.TEMPORAL_EXPIRADA) {
                request.setAttribute("error",
                        "La contraseña temporal venció. Envía un nuevo reporte a Soporte Técnico para recuperar el acceso.");
                request.getRequestDispatcher("/login.jsp").forward(request, response);
                return;
            }
            if (resultado.getEstado() != ResultadoLogin.Estado.EXITO) {
                // Respuesta uniforme sin revelar si el correo existe ni el contador exacto de la BD.
                long espera = RateLimiter.registrarFalloLogin(ipCliente, correo);
                if (resultado.getEstado() == ResultadoLogin.Estado.BLOQUEADO) {
                    espera = Math.max(espera, resultado.getSegundosBloqueo());
                }
                if (espera > 0) {
                    response.setStatus(429);
                    request.setAttribute("error", "Demasiados intentos fallidos. Espera "
                            + RateLimiter.formatearEspera(espera) + " antes de volver a intentar.");
                } else {
                    request.setAttribute("error", "Correo o contraseña incorrectos.");
                }
                request.getRequestDispatcher("/login.jsp").forward(request, response);
                return;
            }
            RateLimiter.limpiarLogin(ipCliente, correo);

            Usuario usuario = resultado.getUsuario();
            usuario.setContrasena(null);
            if ("POSTULANTE".equals(usuario.getRol())) {
                usuario.setConadisEstado(DAOFactory.verificacionConadis().estado(usuario.getIdUsuario()));
            }

            HttpSession anterior = request.getSession(false);
            if (anterior != null) {
                anterior.invalidate();
            }
            HttpSession session = request.getSession(true);
            String oferta = request.getParameter("oferta");

            boolean requiereVerificacionCorreo = !usuario.isCorreoVerificado();
            boolean requiere2fa = CorreoOtpService.requiereDobleFactorLogin(usuario.getCorreo());

            if (requiereVerificacionCorreo || requiere2fa) {
                String tipoOtp = requiereVerificacionCorreo
                        ? CodigoOtpDAO.TIPO_VERIFICACION_CORREO
                        : CodigoOtpDAO.TIPO_ACCESO_2FA;

                // Se guarda en usuarioPendienteOtp sin conceder sesión definitiva hasta validar los 6 dígitos.
                session.setMaxInactiveInterval(10 * 60);
                session.setAttribute("usuarioPendienteOtp", usuario);
                session.setAttribute("tipoOtpPendiente", tipoOtp);
                session.setAttribute("otpCsrf", UUID.randomUUID().toString());
                if ("POSTULANTE".equals(usuario.getRol()) && oferta != null && oferta.matches("[0-9]{1,9}")) {
                    session.setAttribute("ofertaPendienteOtp", oferta);
                }

                int minutosOtp = Math.max(1, Configuracion.getInt(
                        Configuracion.OTP_MINUTOS_VIGENCIA, CodigoOtpDAO.MINUTOS_EXPIRACION));
                String codigoOtp = DAOFactory.codigoOtp().generarOtp(
                        usuario.getIdUsuario(), usuario.getCorreo(), tipoOtp, minutosOtp);
                try {
                    new CorreoOtpService().enviar(
                            usuario.getCorreo(), codigoOtp, tipoOtp, minutosOtp);
                    session.setAttribute("otpAviso",
                            "Enviamos un código de 6 dígitos a tu correo (expira en " + minutosOtp
                                    + (minutosOtp == 1 ? " minuto)." : " minutos)."));
                } catch (IllegalStateException correoEx) {
                    log("No se pudo entregar el código OTP al iniciar sesión", correoEx);
                    session.setAttribute("otpError",
                            "No pudimos enviar el código al correo electrónico. " + correoEx.getMessage());
                }

                response.sendRedirect(request.getContextPath() + "/verificar-correo?modo="
                        + (requiereVerificacionCorreo ? "verificacion" : "2fa"));
                return;
            }

            // Cuentas demo académicas ya verificadas conservan acceso directo sin correo externo.
            session.setAttribute("usuario", usuario);
            int minutosSesion = Math.max(5, Configuracion.getInt(Configuracion.SESION_MINUTOS_INACTIVIDAD, 30));
            session.setMaxInactiveInterval(minutosSesion * 60);

            if (usuario.isRequiereCambioClave()) {
                response.sendRedirect("perfil?cambio=obligatorio");
                return;
            }
            if (usuario.isRequiereVerificacionConadis()) {
                response.sendRedirect("verificacion-conadis");
                return;
            }
            if ("POSTULANTE".equals(usuario.getRol()) && oferta != null && oferta.matches("[0-9]{1,9}")) {
                response.sendRedirect("inicio?oferta=" + oferta + "#ofertas");
                return;
            }
            switch (usuario.getRol()) {
                case "ADMIN":
                    response.sendRedirect("admin");
                    break;
                case "EMPRESA":
                    response.sendRedirect("empresa");
                    break;
                case "RECURSOS_HUMANOS":
                    response.sendRedirect("recursos-humanos");
                    break;
                case "SOPORTE_TECNICO":
                    response.sendRedirect("soporte-tecnico");
                    break;
                default:
                    response.sendRedirect("postulante");
                    break;
            }
        } catch (Exception ex) {
            log("No se pudo iniciar sesion", ex);
            asegurarLoginCsrf(request);
            request.setAttribute("error", "No se pudo iniciar sesion. Intenta nuevamente en unos minutos.");
            request.getRequestDispatcher("/login.jsp").forward(request, response);
        }
    }

    private void asegurarLoginCsrf(HttpServletRequest request) {
        HttpSession session = request.getSession(true);
        if (session.getAttribute("loginCsrf") == null) {
            session.setAttribute("loginCsrf", UUID.randomUUID().toString());
        }
    }
}
