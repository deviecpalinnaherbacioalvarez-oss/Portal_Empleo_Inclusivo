<%@page contentType="text/html" pageEncoding="UTF-8"%>
<%@page import="com.incluyelab.model.RegistroPendiente"%>
<%@include file="WEB-INF/jspf/helpers.jspf"%>
<%
    String pasoActual = (String) request.getAttribute("pasoActual");
    if (pasoActual == null) pasoActual = "DATOS";
    RegistroPendiente registroPendiente = (RegistroPendiente) request.getAttribute("registroPendiente");
    String correoEnmascarado = (String) request.getAttribute("correoEnmascarado");
    if (correoEnmascarado == null || correoEnmascarado.isEmpty()) correoEnmascarado = "tu correo electrónico";
    Integer secRestantesAttr = (Integer) request.getAttribute("segundosRestantes");
    Integer secReenvioAttr = (Integer) request.getAttribute("segundosReenvio");
    int segundosRestantes = secRestantesAttr != null ? secRestantesAttr : 300;
    int segundosReenvio = secReenvioAttr != null ? secReenvioAttr : 0;
    String rolSeleccionado = registroPendiente != null ? registroPendiente.getRol() : request.getParameter("rol");
    boolean esEmpresa = "EMPRESA".equals(rolSeleccionado);
    boolean enDatos = "DATOS".equals(pasoActual);
    boolean enOtp = "OTP".equals(pasoActual);
    boolean enConadis = "CONADIS".equals(pasoActual);
    boolean regEmpresasAbierto = !Boolean.FALSE.equals(request.getAttribute("registroEmpresasAbierto"));
    boolean regPostulantesAbierto = !Boolean.FALSE.equals(request.getAttribute("registroPostulantesAbierto"));
%>
<!DOCTYPE html>
<html lang="es">
<head>
    <title>Crear cuenta | IncluyeLab</title>
    <%@include file="WEB-INF/jspf/head.jspf"%>
</head>
<body>
<%@include file="WEB-INF/jspf/header.jspf"%>

<main class="container auth-layout register-layout" id="contenido">
    <section class="auth-form" aria-labelledby="register-title">
        <h2 id="register-title" tabindex="0" style="margin-bottom:6px;">Crear tu cuenta</h2>
        <p class="muted font-sm" style="margin-bottom:18px;">
            <% if (enOtp) { %>
                Paso 2: confirma el código numérico de 6 dígitos enviado a tu correo antes de continuar.
            <% } else if (enConadis) { %>
                Paso 3: acredita tu carnet CONADIS para crear automáticamente tu cuenta.
            <% } else { %>
                Completa tus datos de acceso, verifica tu correo con un código de 6 dígitos y finaliza tu registro.
            <% } %>
        </p>

        <!-- Indicador de Pasos Visual (3 pasos para Postulante, 2 pasos para Empresa) -->
        <div class="reg-stepper" id="reg-stepper" aria-label="Progreso de registro">
            <div class="step-item <%=enDatos ? "active" : "completed"%>" id="indicator-step-1" <%=enDatos ? "aria-current=\"step\"" : ""%>>
                <span class="step-circle"><%=enDatos ? "1" : "✓"%></span>
                <span class="step-label">Datos de Acceso</span>
            </div>
            <div class="step-item <%=enOtp ? "active" : (enConadis ? "completed" : "")%>" id="indicator-step-2" <%=enOtp ? "aria-current=\"step\"" : ""%>>
                <span class="step-circle"><%=enConadis ? "✓" : "2"%></span>
                <span class="step-label">Verificar Correo</span>
            </div>
            <div class="step-item <%=enConadis ? "active" : ""%>" id="indicator-step-3" <%=esEmpresa ? "style=\"display:none;\"" : ""%> <%=enConadis ? "aria-current=\"step\"" : ""%>>
                <span class="step-circle">3</span>
                <span class="step-label">Carnet CONADIS</span>
            </div>
        </div>

        <% if (request.getParameter("reenviado") != null) { %>
            <div class="alert alert-success alert-dismissible fade show" role="status">
                Se ha enviado un nuevo código de 6 dígitos a tu correo (vigencia 5 minutos).
            </div>
        <% } %>
        <% if (request.getAttribute("aviso") != null && request.getParameter("reenviado") == null) { %>
            <div class="alert alert-success notice" role="status"><%=h(request.getAttribute("aviso"))%></div>
        <% } %>
        <% if (request.getAttribute("error") != null) { %>
            <div class="alert alert-danger error" role="alert"><%=h(request.getAttribute("error"))%></div>
        <% } %>
        <% if (enDatos && (!regEmpresasAbierto || !regPostulantesAbierto)) { %>
            <div class="alert alert-warning" role="status">
                <% if (!regEmpresasAbierto && !regPostulantesAbierto) { %>
                    El registro público de nuevas cuentas está temporalmente cerrado por el administrador.
                <% } else if (!regEmpresasAbierto) { %>
                    Aviso: el registro de nuevas empresas está temporalmente cerrado. El registro de postulantes sigue habilitado.
                <% } else { %>
                    Aviso: el registro de nuevos postulantes está temporalmente cerrado. El registro de empresas sigue habilitado.
                <% } %>
            </div>
        <% } %>

        <% if (enDatos) { %>
        <!-- ===================== PASO 1: DATOS DE ACCESO ===================== -->
        <form method="post" action="<%=request.getContextPath()%>/registro" id="registerForm">
            <input type="hidden" name="csrf" value="<%=h(session.getAttribute("registroCsrf"))%>">
            <input type="hidden" name="accion" value="iniciar">
            <input type="hidden" name="oferta" value="<%=h(request.getParameter("oferta"))%>">

            <div id="step-1" class="step-panel" aria-labelledby="indicator-step-1">
                <div class="field">
                    <label for="rol">Tipo de cuenta</label>
                    <select class="form-select" id="rol" name="rol" required onchange="handleRolChange(this.value, true)">
                        <option value="POSTULANTE" <%="POSTULANTE".equals(rolSeleccionado) || !esEmpresa ? "selected" : ""%>>Postulante: busco empleo inclusivo</option>
                        <option value="EMPRESA" <%=esEmpresa ? "selected" : ""%>>Empresa: busco talento</option>
                    </select>
                    <p class="visually-hidden" id="rol-status" role="status" aria-live="polite"></p>
                </div>
                <div class="field">
                    <label id="nombre-label" for="nombre">Nombre completo</label>
                    <input class="form-control" id="nombre" name="nombre" autocomplete="name" maxlength="120" value="<%=h(request.getParameter("nombre"))%>" required placeholder="Ej. Alonso Gabriel Pazos">
                </div>
                <div class="field" id="ruc-field" hidden>
                    <label for="ruc">RUC de la empresa</label>
                    <input class="form-control" id="ruc" name="ruc" inputmode="numeric" maxlength="11" pattern="(10|20)[0-9]{9}" autocomplete="off" aria-describedby="ruc-ayuda" value="<%=h(request.getParameter("ruc"))%>" placeholder="Ej. 20123456789" disabled>
                    <small class="muted" id="ruc-ayuda">11 dígitos, empieza con 10 o 20. Proyecto académico: no se consulta el padrón de SUNAT.</small>
                </div>

                <div class="field register-email">
                    <label for="correo">Correo electrónico</label>
                    <input class="form-control" id="correo" name="correo" type="email" autocomplete="email" maxlength="150" value="<%=h(request.getParameter("correo"))%>" required placeholder="tu@correo.com">
                    <small class="muted">Te enviaremos un código de 6 dígitos antes de crear la cuenta.</small>
                </div>

                <div class="field">
                    <label for="contrasena">Contraseña</label>
                    <div class="password-input">
                        <input class="form-control" id="contrasena" name="contrasena" type="password" minlength="8" maxlength="100" autocomplete="new-password" aria-describedby="password-rules-register" required placeholder="Mínimo 8 caracteres">
                        <button class="icon-btn" type="button" data-toggle-password="contrasena" aria-label="Mostrar contraseña" title="Mostrar contraseña" aria-pressed="false">
                            <i data-lucide="eye" aria-hidden="true"></i>
                        </button>
                    </div>
                </div>

                <div class="field">
                    <label for="confirmarContrasena">Confirmar contraseña</label>
                    <div class="password-input">
                        <input class="form-control" id="confirmarContrasena" name="confirmarContrasena" type="password" maxlength="100" autocomplete="new-password" aria-describedby="confirmacion-ayuda" required>
                        <button class="icon-btn" type="button" data-toggle-password="confirmarContrasena" aria-label="Mostrar contraseña" title="Mostrar contraseña" aria-pressed="false"><i data-lucide="eye-off" aria-hidden="true"></i></button>
                    </div>
                    <small id="confirmacion-ayuda" role="status" aria-live="polite">Escribe la misma contraseña.</small>
                </div>

                <div class="register-password-help">
                    <ul class="password-rules compact" id="password-rules-register" data-password-rules="contrasena" aria-label="Requisitos de contraseña">
                        <li data-rule="length">Mínimo 8 caracteres</li>
                        <li data-rule="upper">Al menos una mayúscula (A-Z)</li>
                        <li data-rule="lower">Al menos una minúscula (a-z)</li>
                        <li data-rule="digit">Al menos un número (0-9)</li>
                        <li data-rule="special">Un símbolo especial (!, @, #, etc.)</li>
                        <li data-rule="spaces">Sin espacios</li>
                    </ul>
                </div>

                <div class="step-actions">
                    <button class="btn magenta" type="submit" id="btnNext">
                        Enviar código de verificación <i data-lucide="arrow-right" aria-hidden="true"></i>
                    </button>
                </div>
            </div>
        </form>

        <script>
            function actualizarConfirmacion() {
                var clave = document.getElementById('contrasena');
                var confirmar = document.getElementById('confirmarContrasena');
                if (!clave || !confirmar) return;
                var distintas = confirmar.value.length > 0 && confirmar.value !== clave.value;
                confirmar.setCustomValidity(distintas ? 'Las contraseñas no coinciden.' : '');
                document.getElementById('confirmacion-ayuda').textContent = confirmar.value.length === 0
                    ? 'Escribe la misma contraseña.'
                    : distintas ? 'Las contraseñas no coinciden.' : 'Las contraseñas coinciden.';
            }
            function handleRolChange(rol, anunciar) {
                var empresa = rol === 'EMPRESA';
                var step3 = document.getElementById('indicator-step-3');
                if (step3) {
                    step3.style.display = rol === 'POSTULANTE' ? 'flex' : 'none';
                }
                // Una empresa se identifica por razón social y RUC; app.js actualiza la etiqueta del nombre.
                var nombre = document.getElementById('nombre');
                var ruc = document.getElementById('ruc');
                nombre.placeholder = empresa ? 'Ej. Inversiones Andinas S.A.C.' : 'Ej. Alonso Gabriel Pazos';
                nombre.autocomplete = empresa ? 'organization' : 'name';
                document.getElementById('ruc-field').hidden = !empresa;
                ruc.disabled = !empresa;
                ruc.required = empresa;
                if (anunciar) {
                    document.getElementById('rol-status').textContent = empresa
                        ? 'Cuenta de empresa seleccionada. Completa la razón social y el RUC.'
                        : 'Cuenta de postulante seleccionada. Después de verificar tu correo se pedirá el carnet CONADIS.';
                }
            }
            document.addEventListener('DOMContentLoaded', function() {
                handleRolChange(document.getElementById('rol').value);
                ['contrasena', 'confirmarContrasena'].forEach(function(id) {
                    var el = document.getElementById(id);
                    if (el) {
                        el.addEventListener('input', actualizarConfirmacion);
                        el.addEventListener('change', actualizarConfirmacion);
                    }
                });
                actualizarConfirmacion();
                document.getElementById('registerForm').addEventListener('submit', function(event) {
                    actualizarConfirmacion();
                    if (!document.getElementById('confirmarContrasena').reportValidity()) event.preventDefault();
                });
            });
        </script>

        <% } else if (enOtp) { %>
        <!-- ===================== PASO 2: VERIFICACIÓN DE CORREO OTP ===================== -->
        <div id="step-2" class="step-panel text-center" aria-labelledby="indicator-step-2">
            <p class="muted font-sm" style="max-width:460px;margin:0 auto 12px;">
                Enviamos un código numérico de 6 dígitos a <strong><%=h(correoEnmascarado)%></strong>.
                <%=esEmpresa ? "Al confirmarlo, tu cuenta empresarial se creará automáticamente." : "Al confirmarlo, pasarás a acreditar tu carnet CONADIS."%>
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

            <form method="post" action="<%=request.getContextPath()%>/registro" id="otp-form" class="mt-3">
                <input type="hidden" name="csrf" value="<%=h(session.getAttribute("registroCsrf"))%>">
                <input type="hidden" name="accion" value="verificar_otp">
                <input type="hidden" name="codigo" id="codigo-completo" value="">

                <label class="form-label font-sm text-muted d-block text-center" for="otp-1">
                    Ingresa los 6 dígitos recibidos en tu correo:
                </label>

                <div class="otp-boxes-container register-otp-boxes" id="otp-inputs">
                    <input type="text" class="otp-digit-input" id="otp-1" name="d1" maxlength="1" pattern="[0-9]" inputmode="numeric" autocomplete="one-time-code" aria-label="Dígito 1" autofocus required>
                    <input type="text" class="otp-digit-input" id="otp-2" name="d2" maxlength="1" pattern="[0-9]" inputmode="numeric" aria-label="Dígito 2" required>
                    <input type="text" class="otp-digit-input" id="otp-3" name="d3" maxlength="1" pattern="[0-9]" inputmode="numeric" aria-label="Dígito 3" required>
                    <input type="text" class="otp-digit-input" id="otp-4" name="d4" maxlength="1" pattern="[0-9]" inputmode="numeric" aria-label="Dígito 4" required>
                    <input type="text" class="otp-digit-input" id="otp-5" name="d5" maxlength="1" pattern="[0-9]" inputmode="numeric" aria-label="Dígito 5" required>
                    <input type="text" class="otp-digit-input" id="otp-6" name="d6" maxlength="1" pattern="[0-9]" inputmode="numeric" aria-label="Dígito 6" required>
                </div>

                <button type="submit" class="btn magenta" id="btn-verificar-registro" style="max-width:420px;margin:0 auto;">
                    <i data-lucide="check" aria-hidden="true"></i>
                    <%=esEmpresa ? "Verificar y Crear Cuenta" : "Verificar y Continuar al CONADIS"%>
                </button>
            </form>

            <div class="d-flex justify-content-between align-items-center mt-4 pt-3 border-top flex-wrap gap-2">
                <form method="post" action="<%=request.getContextPath()%>/registro" class="d-inline" id="resend-form">
                    <input type="hidden" name="csrf" value="<%=h(session.getAttribute("registroCsrf"))%>">
                    <input type="hidden" name="accion" value="reenviar_otp">
                    <button type="submit" class="btn btn-link p-0 font-sm" id="btn-reenviar" data-cooldown="<%=segundosReenvio%>" style="text-decoration:underline;">
                        <i data-lucide="refresh-cw" style="width:14px;height:14px;display:inline;" aria-hidden="true"></i>
                        <span id="btn-reenviar-texto">Reenviar código OTP</span>
                    </button>
                </form>

                <form method="post" action="<%=request.getContextPath()%>/registro" class="d-inline">
                    <input type="hidden" name="csrf" value="<%=h(session.getAttribute("registroCsrf"))%>">
                    <input type="hidden" name="accion" value="reiniciar">
                    <button type="submit" class="btn btn-link p-0 font-sm text-muted" style="text-decoration:underline;">
                        Cambiar correo o datos
                    </button>
                </form>
            </div>
        </div>
        <%@include file="WEB-INF/jspf/otp-script.jspf"%>

        <% } else { %>
        <!-- ===================== PASO 3: CARNET CONADIS Y ALTA AUTOMÁTICA ===================== -->
        <div id="step-3" class="step-panel" aria-labelledby="indicator-step-3">
            <div class="reg-card-hero">
                <i data-lucide="badge-check" aria-hidden="true"></i>
                <p><strong>Correo confirmado:</strong> <%=h(correoEnmascarado)%>. Registra ahora tu RUI y fotografía del carnet CONADIS para crear tu cuenta automáticamente.</p>
            </div>

            <form method="post" action="<%=request.getContextPath()%>/registro" enctype="multipart/form-data" id="conadisRegisterForm">
                <input type="hidden" name="csrf" value="<%=h(session.getAttribute("registroCsrf"))%>">
                <input type="hidden" name="accion" value="completar_conadis">

                <div class="field">
                    <label for="rui">Código RUI o número de carnet CONADIS *</label>
                    <input class="form-control" id="rui" name="rui" maxlength="20" autocomplete="off" value="<%=h(request.getParameter("rui"))%>" placeholder="Ej. RD406923" required autofocus>
                    <small class="muted">Se normalizarán espacios, guiones y el prefijo RD antes de guardar.</small>
                </div>

                <div class="field">
                    <label for="carnetFoto">Fotografía o escaneo de tu carnet *</label>
                    <div class="file-drop-area" id="dropArea" tabindex="0" role="button" aria-label="Fotografía o escaneo de tu carnet">
                        <input type="file" id="carnetFoto" name="carnetFoto" accept="image/jpeg,image/png,.jpg,.jpeg,.png" onchange="previewFile(this)" required>
                        <div class="file-drop-content">
                            <i data-lucide="upload-cloud" aria-hidden="true"></i>
                            <span id="fileNameLabel">Arrastra tu carnet aquí o haz clic para subir</span>
                            <small class="muted">Formatos JPG, JPEG o PNG (hasta 5 MB). Asegura buena iluminación.</small>
                        </div>
                    </div>
                </div>

                <p class="muted" id="aviso-revision-rrhh">Tu cuenta se creará automáticamente al enviar y Recursos Humanos revisará tu carnet.</p>
                <label class="check consent-check"><input type="checkbox" name="consentimientoDatos" id="consentimientoDatos" value="si" required> Autorizo el tratamiento del RUI, DNI y fotografía del carnet exclusivamente para verificar mi acceso al portal, conforme a la Ley 29733. Puedo consultar el estado y solicitar soporte sobre estos datos.</label>

                <div class="step-actions">
                    <button class="btn magenta" type="submit" id="btnSubmit">
                        Completar Registro y Crear Cuenta <i data-lucide="check" aria-hidden="true"></i>
                    </button>
                </div>
            </form>

            <form method="post" action="<%=request.getContextPath()%>/registro" class="mt-3 text-end">
                <input type="hidden" name="csrf" value="<%=h(session.getAttribute("registroCsrf"))%>">
                <input type="hidden" name="accion" value="reiniciar">
                <button type="submit" class="btn btn-link p-0 font-sm text-muted" style="text-decoration:underline;">
                    Cancelar y empezar de nuevo
                </button>
            </form>
        </div>

        <script>
            function previewFile(input) {
                if (input.files && input.files[0]) {
                    var name = input.files[0].name;
                    var sizeKb = Math.round(input.files[0].size / 1024);
                    document.getElementById('fileNameLabel').textContent = '✓ Archivo: ' + name + ' (' + sizeKb + ' KB)';
                    document.getElementById('dropArea').style.borderColor = 'var(--teal)';
                    document.getElementById('dropArea').style.background = 'var(--teal-soft)';
                }
            }
            document.addEventListener('DOMContentLoaded', function() {
                var dropArea = document.getElementById('dropArea');
                var carnetInput = document.getElementById('carnetFoto');
                if (dropArea && carnetInput) {
                    dropArea.addEventListener('click', function() { carnetInput.click(); });
                    dropArea.addEventListener('keydown', function(e) {
                        if (e.key === 'Enter' || e.key === ' ') {
                            e.preventDefault();
                            carnetInput.click();
                        }
                    });
                }
            });
        </script>
        <% } %>

        <p class="auth-foot">¿Ya tienes una cuenta? <a href="<%=request.getContextPath()%>/login">Ingresa aquí</a></p>
    </section>
</main>

<%@include file="WEB-INF/jspf/footer.jspf"%>
</body>
</html>
