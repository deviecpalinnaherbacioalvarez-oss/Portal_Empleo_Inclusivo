<%@page contentType="text/html" pageEncoding="UTF-8"%>
<%@page import="com.incluyelab.model.Usuario"%>
<%@include file="jspf/helpers.jspf"%>
<%
    Usuario usuario = (Usuario) session.getAttribute("usuarioPendienteOtp");
    if (usuario == null) {
        usuario = (Usuario) session.getAttribute("usuario");
    }
    if (usuario == null) {
        response.sendRedirect(request.getContextPath() + "/login?sesion=requerida");
        return;
    }
    String correoEnmascarado = (String) request.getAttribute("correoEnmascarado");
    if (correoEnmascarado == null || correoEnmascarado.isEmpty()) {
        correoEnmascarado = "tu correo registrado";
    }
    String modoOtp = (String) request.getAttribute("modoOtp");
    boolean es2fa = "2FA".equals(modoOtp);
    Integer secRestantesAttr = (Integer) request.getAttribute("segundosRestantes");
    Integer secReenvioAttr = (Integer) request.getAttribute("segundosReenvio");
    int segundosRestantes = secRestantesAttr != null ? secRestantesAttr : 300;
    int segundosReenvio = secReenvioAttr != null ? secReenvioAttr : 0;
%>
<!DOCTYPE html>
<html lang="es">
<head>
    <title><%=es2fa ? "Verificación en dos pasos (2FA)" : "Verificación de Correo (OTP)"%> | IncluyeLab</title>
    <%@include file="jspf/head.jspf"%>
</head>
<body>
<%@include file="jspf/header.jspf"%>
<main class="container dashboard" id="contenido">
    <div class="otp-card-wrap">
        <div class="profile-section text-center p-4">
            <div style="display:inline-grid;place-items:center;width:64px;height:64px;border-radius:50%;background:var(--teal-soft);color:var(--teal);margin-bottom:16px;">
                <i data-lucide="shield-check" style="width:34px;height:34px;"></i>
            </div>

            <p class="eyebrow teal mb-1">
                <%=es2fa ? "AUTENTICACIÓN EN DOS PASOS · 2FA" : "VERIFICACIÓN DE CORREO · REGISTRO"%>
            </p>
            <h1 style="font-size:1.75rem;margin-bottom:8px;">
                <%=es2fa ? "Confirma tu identidad" : "Confirma tu correo electrónico"%>
            </h1>
            <p class="muted font-sm" style="max-width:440px;margin:0 auto 14px;">
                <%=es2fa
                        ? "Hemos enviado un código numérico de acceso de 6 dígitos a "
                        : "Hemos emitido un código de verificación de 6 dígitos a "%>
                <strong><%=h(correoEnmascarado)%></strong>.
                <%=es2fa
                        ? "Ingrésalo para completar tu inicio de sesión."
                        : "Ingrésalo para verificar tu correo y continuar."%>
            </p>

            <div class="otp-timer <%=segundosRestantes <= 0 ? "is-expired" : ""%>" id="otp-timer-box" role="status" aria-live="polite">
                <i data-lucide="clock" style="width:16px;height:16px;" aria-hidden="true"></i>
                <span id="otp-timer-label">
                    <%=segundosRestantes > 0
                            ? "Código válido por "
                            : "Código expirado o no disponible. Solicita un reenvío."%>
                </span>
                <strong id="otp-countdown" data-seconds="<%=segundosRestantes%>">
                    <%=segundosRestantes > 0 ? String.format("%02d:%02d", segundosRestantes / 60, segundosRestantes % 60) : ""%>
                </strong>
            </div>

            <% if (request.getParameter("registro") != null) { %>
                <div class="alert alert-success alert-dismissible fade show mt-3" role="status">
                    <i data-lucide="check-circle" style="width:18px;height:18px;display:inline;" aria-hidden="true"></i>
                    ¡Tu cuenta ha sido creada! Verifica tu correo para continuar.
                </div>
            <% } %>
            <% if (request.getParameter("reenviado") != null) { %>
                <div class="alert alert-success alert-dismissible fade show mt-3" role="status">
                    <i data-lucide="send" style="width:18px;height:18px;display:inline;" aria-hidden="true"></i>
                    Se ha generado y enviado un nuevo código OTP de 6 dígitos (vigencia 5 minutos).
                </div>
            <% } %>
            <% if (request.getAttribute("aviso") != null && request.getParameter("reenviado") == null) { %>
                <div class="alert alert-success mt-3" role="status"><%=h(request.getAttribute("aviso"))%></div>
            <% } %>
            <% if (request.getAttribute("error") != null) { %>
                <div class="alert alert-danger mt-3" role="alert">
                    <i data-lucide="alert-triangle" style="width:18px;height:18px;display:inline;" aria-hidden="true"></i>
                    <%=h(request.getAttribute("error"))%>
                </div>
            <% } %>

            <!-- Formulario de Entrada de 6 Dígitos OTP -->
            <form method="post" action="<%=request.getContextPath()%>/verificar-correo" id="otp-form" class="mt-3">
                <input type="hidden" name="csrf" value="<%=h(session.getAttribute("otpCsrf"))%>">
                <input type="hidden" name="accion" value="verificar">
                <input type="hidden" name="codigo" id="codigo-completo" value="">

                <label class="form-label font-sm text-muted d-block text-center" for="otp-1">
                    Ingresa los 6 dígitos del código:
                </label>

                <div class="otp-boxes-container" id="otp-inputs">
                    <input type="text" class="otp-digit-input" id="otp-1" name="d1" maxlength="1" pattern="[0-9]" inputmode="numeric" autocomplete="one-time-code" aria-label="Dígito 1" autofocus required>
                    <input type="text" class="otp-digit-input" id="otp-2" name="d2" maxlength="1" pattern="[0-9]" inputmode="numeric" aria-label="Dígito 2" required>
                    <input type="text" class="otp-digit-input" id="otp-3" name="d3" maxlength="1" pattern="[0-9]" inputmode="numeric" aria-label="Dígito 3" required>
                    <input type="text" class="otp-digit-input" id="otp-4" name="d4" maxlength="1" pattern="[0-9]" inputmode="numeric" aria-label="Dígito 4" required>
                    <input type="text" class="otp-digit-input" id="otp-5" name="d5" maxlength="1" pattern="[0-9]" inputmode="numeric" aria-label="Dígito 5" required>
                    <input type="text" class="otp-digit-input" id="otp-6" name="d6" maxlength="1" pattern="[0-9]" inputmode="numeric" aria-label="Dígito 6" required>
                </div>

                <button type="submit" class="btn primary w-100 py-2" id="btn-verificar" style="font-size:1rem;">
                    <i data-lucide="check" aria-hidden="true"></i> <%=es2fa ? "Verificar e Iniciar Sesión" : "Verificar y Continuar"%>
                </button>
            </form>

            <!-- Reenvío de Código y Cancelación / Cierre de Sesión -->
            <div class="d-flex justify-content-between align-items-center mt-3 pt-2 border-top">
                <form method="post" action="<%=request.getContextPath()%>/verificar-correo" class="d-inline" id="resend-form">
                    <input type="hidden" name="csrf" value="<%=h(session.getAttribute("otpCsrf"))%>">
                    <input type="hidden" name="accion" value="reenviar">
                    <button type="submit" class="btn btn-link p-0 font-sm" id="btn-reenviar" data-cooldown="<%=segundosReenvio%>" style="text-decoration:underline;">
                        <i data-lucide="refresh-cw" style="width:14px;height:14px;display:inline;" aria-hidden="true"></i>
                        <span id="btn-reenviar-texto">Reenviar código OTP</span>
                    </button>
                </form>

                <a href="<%=request.getContextPath()%>/logout?destino=login" class="text-muted font-sm" title="Cancelar y volver al inicio de sesión">
                    <%=es2fa ? "Volver al ingreso" : "Cerrar sesión"%>
                </a>
            </div>
        </div>
    </div>
</main>

<%@include file="jspf/otp-script.jspf"%>
<%@include file="jspf/footer.jspf"%>
</body>
</html>
