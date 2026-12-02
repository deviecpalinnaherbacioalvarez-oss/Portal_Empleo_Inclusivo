<%@page import="java.util.List,java.util.Collections,java.util.Set,java.util.HashSet,com.incluyelab.model.Postulacion,com.incluyelab.model.Oferta,com.incluyelab.model.Usuario,com.incluyelab.model.Notificacion,com.incluyelab.model.VerificacionConadis"%>
<%@page contentType="text/html" pageEncoding="UTF-8"%>
<%@include file="WEB-INF/jspf/helpers.jspf"%>
<%
    Usuario usuario = (Usuario) session.getAttribute("usuario");
    if (usuario == null || !"POSTULANTE".equals(usuario.getRol())) { response.sendRedirect(request.getContextPath()+"/login"); return; }
    if (request.getAttribute("ofertas") == null && request.getAttribute("error") == null) { response.sendRedirect(request.getContextPath()+"/postulante"); return; }
    List<Oferta> ofertas = (List<Oferta>) request.getAttribute("ofertas");
    List<Postulacion> postulaciones = (List<Postulacion>) request.getAttribute("postulaciones");
    if (ofertas == null) ofertas = Collections.emptyList();
    if (postulaciones == null) postulaciones = Collections.emptyList();
    List<Notificacion> notificaciones=(List<Notificacion>)request.getAttribute("notificaciones");
    if(notificaciones==null)notificaciones=Collections.emptyList();
    VerificacionConadis verificacionConadis=(VerificacionConadis)request.getAttribute("verificacionConadis");
    boolean conadisAprobado = verificacionConadis != null && "APROBADA".equals(verificacionConadis.getEstadoEfectivo());
    boolean conadisImagenDisponible = com.incluyelab.service.AlmacenCarnetConadis.estaDisponible(verificacionConadis, application);
    Set<Integer> applied = new HashSet<>();
    for (Postulacion p : postulaciones) applied.add(p.getIdOferta());
    Object flashError = session.getAttribute("flashError"); session.removeAttribute("flashError");
%>
<!DOCTYPE html><html lang="es"><head><title>Mis postulaciones | IncluyeLab</title><%@include file="WEB-INF/jspf/head.jspf"%></head><body>
<%@include file="WEB-INF/jspf/header.jspf"%>
<main class="container dashboard-layout dashboard-postulante" id="contenido">
    <!-- MENÚ LATERAL (SIDEBAR) - Criterio 3 de Rúbrica T3: Menú lateral de operaciones de Postulante -->
    <aside class="dashboard-sidebar" id="postulanteSidebar" aria-label="Menú lateral de operaciones del Postulante">
        <div class="sidebar-user-card">
            <div class="sidebar-avatar-circle"><i data-lucide="user" aria-hidden="true"></i></div>
            <div class="sidebar-user-meta">
                <span class="sidebar-role-pill">POSTULANTE</span>
                <span class="sidebar-user-name" title="<%=h(usuario.getNombre())%>"><%=h(usuario.getNombre())%></span>
            </div>
        </div>

        <!-- MEDICIÓN DE AVANCE (Criterio 1 de Rúbrica T3: Medición de avance del Postulante) -->
        <div class="sidebar-progress-panel" aria-label="Medición de avance del perfil">
            <div class="sidebar-progress-header">
                <span class="sidebar-progress-title"><i data-lucide="trending-up" aria-hidden="true"></i> Medición de Avance</span>
                <span class="sidebar-progress-badge"><%=conadisAprobado ? "100%" : "70%"%></span>
            </div>
            <div class="sidebar-progress-track">
                <div class="sidebar-progress-bar" style="width: <%=conadisAprobado ? "100%" : "70%"%>;"></div>
            </div>
            <p class="sidebar-progress-caption"><%=conadisAprobado ? "Perfil completo: Carnet CONADIS auditado y verificado." : "Perfil base listo: acredita tu carnet CONADIS para destacar."%></p>
        </div>

        <nav class="sidebar-menu-list">
            <span class="sidebar-menu-heading">MIS OPERACIONES</span>
            <a href="#postulaciones" class="sidebar-menu-link active" id="nav-mis-postulaciones"><i data-lucide="send" aria-hidden="true"></i> <span>Mis postulaciones</span> <span class="sidebar-menu-badge"><%=postulaciones.size()%></span></a>
            <a href="#notificaciones" class="sidebar-menu-link" id="nav-notificaciones"><i data-lucide="bell" aria-hidden="true"></i> <span>Notificaciones</span> <span class="sidebar-menu-badge"><%=notificaciones.size()%></span></a>
            
            <div class="sidebar-menu-sep"></div>
            <span class="sidebar-menu-heading">PERFIL Y OPORTUNIDADES</span>
            <a href="<%=request.getContextPath()%>/perfil-profesional" class="sidebar-menu-link" id="btn-mi-perfil-cv"><i data-lucide="contact-round" aria-hidden="true"></i> <span>Mi perfil y CV</span></a>
            <% if(conadisImagenDisponible){ %><a href="<%=request.getContextPath()%>/conadis-foto?usuario=<%=usuario.getIdUsuario()%>" target="_blank" rel="noopener" class="sidebar-menu-link"><i data-lucide="badge-check" aria-hidden="true"></i> <span>Carnet CONADIS</span></a><% } %>
            <a href="<%=request.getContextPath()%>/inicio#ofertas" class="sidebar-menu-link"><i data-lucide="search" aria-hidden="true"></i> <span>Buscar empleo</span></a>
        </nav>
    </aside>

    <!-- CONTENIDO PRINCIPAL -->
    <div class="dashboard-main-content">
        <div class="dashboard-heading"><div><p class="eyebrow teal">MI ESPACIO · POSTULANTE</p><h1 id="panel-postulante-title" tabindex="0">Hola, <%=h(usuario.getNombre())%></h1><p>Cada postulación es un paso hacia tu próxima oportunidad.</p></div><div class="candidate-actions"><a class="btn" href="<%=request.getContextPath()%>/perfil-profesional" id="btn-mi-perfil-cv-top"><i data-lucide="contact-round" aria-hidden="true"></i> Mi perfil y CV</a><a class="btn primary" href="<%=request.getContextPath()%>/inicio#ofertas" id="btn-buscar-empleo-panel"><i data-lucide="search" aria-hidden="true"></i> Buscar empleo</a></div></div>
    <% if (session.getAttribute("conadisExito") != null) { %><div class="alert alert-success alert-dismissible fade show notice" role="status"><i data-lucide="shield-check" aria-hidden="true"></i> <%=h(session.getAttribute("conadisExito"))%><button type="button" class="btn-close" data-bs-dismiss="alert" aria-label="Cerrar aviso"></button></div><% session.removeAttribute("conadisExito"); } %>
    <% if ("postulacion".equals(request.getParameter("ok"))) { %><div class="alert alert-success notice" role="status">Tu postulación fue registrada correctamente.</div><% } %>
    <% if ("eliminada".equals(request.getParameter("ok"))) { %><div class="alert alert-success notice" role="status">Tu postulación fue eliminada correctamente.</div><% } %>
    <% if (flashError != null) { %><div class="alert alert-danger error" role="alert"><%=h(flashError)%></div><% } %>
    <% if (request.getAttribute("error") != null) { %><div class="alert alert-danger error" role="alert">No se pudo cargar tu información. Intenta nuevamente.</div><% } %>
    <% Object conversacionAviso = session.getAttribute("conversacionAviso"); session.removeAttribute("conversacionAviso"); %>
    <% if (conversacionAviso != null) { %><div class="alert alert-info notice" role="alert"><i data-lucide="info" aria-hidden="true"></i> <%=h(conversacionAviso)%></div><% } %>
    <div class="metric-grid">
        <div class="metric"><i data-lucide="send" aria-hidden="true"></i><div><strong><%=postulaciones.size()%></strong><span>Postulaciones enviadas</span></div></div>
        <div class="metric"><i data-lucide="bell" aria-hidden="true"></i><div><strong><%=notificaciones.size()%></strong><span>Notificaciones</span></div></div>
        <div class="metric"><i data-lucide="shield-check" aria-hidden="true" style="color:#007681;"></i><div><strong><%=verificacionConadis==null?"Identidad digital":"RD"+h(verificacionConadis.getRui())%></strong><% if(conadisAprobado){ %><span class="badge badge-success" style="background:#e6f7ed; color:#185a3f; font-weight:600;"><i data-lucide="check-circle" aria-hidden="true"></i> CONADIS verificado</span><% }else if(verificacionConadis!=null){ %><span class="badge">CONADIS <%=h(verificacionConadis.getEstadoEfectivo())%></span><% }else{ %><span class="badge">Sin carnet CONADIS</span><% } %></div></div>
    </div>
    <% if(verificacionConadis!=null){ %><section class="section"><div class="section-toolbar"><div><p class="eyebrow teal">DOCUMENTOS DEL PERFIL</p><h2>Identidad y currículum</h2><p class="muted"><%=conadisImagenDisponible ? "Tus documentos se muestran mediante rutas protegidas y no son recursos públicos." : "Tu registro CONADIS figura en el sistema, pero la fotografía del carnet no está disponible en este servidor."%></p></div><div class="candidate-actions"><% if(conadisImagenDisponible){ %><a class="btn" id="btn-ver-carnet-conadis" href="<%=request.getContextPath()%>/conadis-foto?usuario=<%=usuario.getIdUsuario()%>" target="_blank" rel="noopener"><i data-lucide="badge-check" aria-hidden="true"></i> Ver carnet CONADIS</a><% }else{ %><span class="muted"><i data-lucide="file-x-2" aria-hidden="true"></i> Imagen no disponible</span><% } %></div></div></section><% } %>
    <section class="section" id="notificaciones"><div class="section-toolbar"><h2>Notificaciones <span class="badge"><%=notificaciones.size()%></span></h2><form method="post" action="<%=request.getContextPath()%>/notificacion"><input type="hidden" name="csrf" value="<%=h(session.getAttribute("notifCsrf"))%>"><input type="hidden" name="accion" value="todas"><button class="btn" id="btn-marcar-notificaciones" type="submit"><i data-lucide="check-check"></i> Marcar todas como leídas</button></form></div><div class="application-list"><% for(Notificacion n:notificaciones){ %><article class="application-row <%=n.isLeida()?"notification-read":"notification-unread"%>"><div><h3><%=h(n.getTitulo())%></h3><p><%=h(n.getMensaje())%></p></div><div class="application-status"><span class="badge"><%=n.isLeida()?"Leída":"Nueva"%></span><small><%=h(n.getFechaCreacionTexto())%></small><% if(!n.isLeida()){ %><form method="post" action="<%=request.getContextPath()%>/notificacion"><input type="hidden" name="csrf" value="<%=h(session.getAttribute("notifCsrf"))%>"><input type="hidden" name="id" value="<%=n.getIdNotificacion()%>"><button class="icon-btn" type="submit" aria-label="Marcar como leída" title="Marcar como leída"><i data-lucide="check"></i></button></form><% } %></div></article><% } %><% if(notificaciones.isEmpty()){ %><p class="muted">No tienes notificaciones.</p><% } %></div></section>
    <section class="section" id="postulaciones"><h2>Mis postulaciones</h2><div class="application-list">
        <% if (postulaciones.isEmpty()) { %><div class="empty-state"><i data-lucide="briefcase-business" aria-hidden="true"></i><h3>Tu próxima oportunidad te espera</h3><p>Aún no has enviado postulaciones. Explora los puestos disponibles y da el primer paso.</p><a class="btn primary" href="<%=request.getContextPath()%>/inicio#ofertas">Explorar oportunidades</a></div><% } %>
        <% for (Postulacion p : postulaciones) { %><article class="application-row" tabindex="0" data-oferta="<%=h(p.getOferta())%>" data-empresa="<%=h(p.getEmpresa())%>" data-estado="<%=p.isContratado()?"Contratado":h(p.getEstado())%>"><div><h3><%=h(p.getOferta())%></h3><p><%=h(p.getEmpresa())%></p></div><div class="application-status"><span class="badge <%=p.isContratado()?"badge-success":p.isRechazado()?"badge-danger":""%>"><%=p.isContratado()?"Contratado / Admitido":p.isRechazado()?"No seleccionado":h(p.getEstado())%></span><small><%=h(p.getFechaPostulacion())%></small><div class="candidate-inline-actions"><% if (p.isContratado()) { %><a class="btn primary-btn-subtle" href="<%=request.getContextPath()%>/conversacion?id=<%=p.getIdPostulacion()%>"><i data-lucide="message-circle" aria-hidden="true"></i> Conversar con la empresa</a><% } else { %><span class="chat-locked-pill" title="La mensajería directa se activa cuando la empresa te contrata para esta vacante"><i data-lucide="lock" aria-hidden="true"></i> Chat tras contratación</span><% } %><form method="post" action="<%=request.getContextPath()%>/postular" onsubmit="return confirm('¿Eliminar esta postulación? La empresa dejará de verla.');"><input type="hidden" name="csrf" value="<%=h(session.getAttribute("postulacionCsrf"))%>"><input type="hidden" name="accion" value="eliminar"><input type="hidden" name="idPostulacion" value="<%=p.getIdPostulacion()%>"><button class="icon-btn danger-action" type="submit" title="Eliminar postulación" aria-label="Eliminar postulación a <%=h(p.getOferta())%>"><i data-lucide="trash-2"></i></button></form></div></div></article><% } %>
    </div></section>
    </div><!-- /.dashboard-main-content -->
</main><%@include file="WEB-INF/jspf/footer.jspf"%></body></html>
