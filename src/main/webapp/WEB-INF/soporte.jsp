<%@page contentType="text/html" pageEncoding="UTF-8"%>
<%@include file="jspf/helpers.jspf"%>
<!DOCTYPE html>
<html lang="es">
<head>
    <title>Seguridad y reportes | IncluyeLab</title>
    <%@include file="jspf/head.jspf"%>
</head>
<body>
<%@include file="jspf/header.jspf"%>
<main class="container dashboard" id="contenido">
    <p class="eyebrow teal">SEGURIDAD Y REPORTES</p>
    <h1 id="soporte-title" tabindex="0">Reportar un problema</h1>
    <p>Informa una cuenta comprometida, un problema de acceso o una infracción a las normas de la comunidad.</p>
    <% if(request.getParameter("ok")!=null){ %><div class="alert alert-success" role="status">Reporte enviado y asignado automáticamente a Soporte Técnico.</div><% } %>
    <% if(request.getAttribute("error")!=null){ %><div class="alert alert-danger"><%=h(request.getAttribute("error"))%></div><% } %>
    <section class="section">
        <form method="post" class="soporte-form" id="soporte-form">
            <input type="hidden" name="csrf" value="<%=h(session.getAttribute("soporteCsrf"))%>">
            <div class="field">
                <label for="correo">Correo para identificar tu cuenta y recibir seguimiento</label>
                <input class="form-control" type="email" name="correo" id="correo" maxlength="150" autocomplete="email" value="<%=signedUser==null?"":h(signedUser.getCorreo())%>" required>
            </div>
            <div class="field categoria-field">
                <span class="field-label" id="label-categoria">Categoría</span>
                <div class="categoria-options-list" id="categoria-options-list" role="radiogroup" aria-labelledby="label-categoria">
                    <label class="categoria-option-label" tabindex="0" data-category-value="SEGURIDAD" data-category-name="Cuenta comprometida o actividad sospechosa">
                        <input type="radio" name="categoria" value="SEGURIDAD" checked>
                        <span>Cuenta comprometida o actividad sospechosa</span>
                    </label>
                    <label class="categoria-option-label" tabindex="0" data-category-value="ACCESO" data-category-name="Problemas de acceso o cuenta bloqueada">
                        <input type="radio" name="categoria" value="ACCESO">
                        <span>Problemas de acceso o cuenta bloqueada</span>
                    </label>
                    <label class="categoria-option-label" tabindex="0" data-category-value="INFRACCION" data-category-name="Perfil falso, spam, acoso o infracción">
                        <input type="radio" name="categoria" value="INFRACCION">
                        <span>Perfil falso, spam, acoso o infracción</span>
                    </label>
                    <label class="categoria-option-label" tabindex="0" data-category-value="TECNICO" data-category-name="Problema técnico">
                        <input type="radio" name="categoria" value="TECNICO">
                        <span>Problema técnico</span>
                    </label>
                    <label class="categoria-option-label" tabindex="0" data-category-value="OTRO" data-category-name="Otro">
                        <input type="radio" name="categoria" value="OTRO">
                        <span>Otro</span>
                    </label>
                </div>
            </div>
            <div class="field">
                <label for="titulo">Motivo</label>
                <input class="form-control" name="titulo" id="titulo" maxlength="150" required>
            </div>
            <div class="field">
                <label for="descripcion">Descripción</label>
                <textarea class="form-control" name="descripcion" id="descripcion" maxlength="4000" rows="6" required></textarea>
            </div>
            <div>
                <button class="btn primary" id="btn-enviar-soporte" type="submit">Enviar reporte a Soporte Técnico</button>
            </div>
        </form>
    </section>
</main>
<%@include file="jspf/footer.jspf"%>
</body>
</html>
