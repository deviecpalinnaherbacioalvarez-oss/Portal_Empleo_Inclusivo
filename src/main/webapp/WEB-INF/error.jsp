<%@page contentType="text/html" pageEncoding="UTF-8" isErrorPage="true"%>
<%
    Object codigoAttr = request.getAttribute("javax.servlet.error.status_code");
    int codigo = codigoAttr instanceof Integer ? (Integer) codigoAttr : 500;
    Object uriError = request.getAttribute("javax.servlet.error.request_uri");
    boolean esFotoConadis = codigo == 404 && uriError instanceof String
            && ((String) uriError).endsWith("/conadis-foto");

    String tituloPagina;
    String encabezado;
    String detalle;
    if (codigo == 400) {
        tituloPagina = "Solicitud no válida";
        encabezado = "La solicitud no es válida";
        detalle = "Revisa los datos enviados o recarga el formulario e intenta nuevamente.";
    } else if (codigo == 403) {
        tituloPagina = "Acceso denegado";
        encabezado = "No tienes permiso para realizar esta acción";
        detalle = "Tu sesión venció, el formulario caducó o tu cuenta no cuenta con permisos para este recurso.";
    } else if (codigo == 404) {
        tituloPagina = "Página no disponible";
        encabezado = "No encontramos lo que buscas";
        detalle = esFotoConadis
                ? "La fotografía del carnet CONADIS solicitada no está disponible o aún no ha sido adjuntada."
                : "El recurso, empresa u oferta solicitada no existe o ya no está disponible.";
    } else {
        tituloPagina = "Servicio no disponible";
        encabezado = "No pudimos completar tu solicitud";
        detalle = "Ocurrió un problema temporal. Intenta nuevamente en unos minutos.";
    }
%>
<!DOCTYPE html><html lang="es"><head><title><%=tituloPagina%> | IncluyeLab</title><%@include file="jspf/head.jspf"%></head><body>
<main class="container dashboard" id="contenido">
<h1><%=encabezado%></h1>
<p class="muted"><%=detalle%></p>
<a class="btn primary" href="<%=request.getContextPath()%>/inicio">Volver al inicio</a>
</main>
</body></html>
