<%@page import="java.util.List,java.util.Collections,com.incluyelab.model.MensajePostulacion,com.incluyelab.model.Postulacion,com.incluyelab.model.Usuario"%>
<%@page contentType="text/html" pageEncoding="UTF-8"%>
<%@include file="jspf/helpers.jspf"%>
<%
    Usuario usuario=(Usuario)session.getAttribute("usuario");
    Postulacion postulacion=(Postulacion)request.getAttribute("postulacion");
    List<MensajePostulacion> mensajes=(List<MensajePostulacion>)request.getAttribute("mensajes");
    if(usuario==null||postulacion==null){response.sendRedirect(request.getContextPath()+"/login");return;}
    if(!postulacion.isContratado()){
        session.setAttribute("conversacionAviso","La conversación solo está habilitada para postulantes contratados por la empresa.");
        response.sendRedirect(request.getContextPath()+("EMPRESA".equals(usuario.getRol())?"/empresa#candidatos":"/postulante#postulaciones"));
        return;
    }
    if(mensajes==null)mensajes=Collections.emptyList();
    boolean empresa="EMPRESA".equals(usuario.getRol());
    Object error=session.getAttribute("conversacionError");session.removeAttribute("conversacionError");
%>
<!DOCTYPE html><html lang="es"><head><title>Coordinación de contratación | IncluyeLab</title><%@include file="jspf/head.jspf"%></head><body>
<%@include file="jspf/header.jspf"%>
<main class="container conversation-page" id="contenido" data-contratado="<%=postulacion.isContratado()%>" data-puesto="<%=h(postulacion.getOferta())%>" data-empresa="<%=h(postulacion.getEmpresa())%>">
    <div class="conversation-heading">
        <a class="btn" id="btn-volver-postulaciones" href="<%=request.getContextPath()%>/<%=empresa?"empresa#candidatos":"postulante#postulaciones"%>" data-speech-label="Volver a mis postulaciones"><i data-lucide="arrow-left" aria-hidden="true"></i> Volver a <%=empresa?"candidatos":"mis postulaciones"%></a>
        <div class="conversation-title-block" id="conversacion-puesto-block" tabindex="0" data-puesto="<%=h(postulacion.getOferta())%>" data-empresa="<%=h(postulacion.getEmpresa())%>">
            <p class="eyebrow teal">COORDINACIÓN LABORAL Y CONTRATACIÓN</p>
            <h1 id="conversacion-puesto-title"><%=h(postulacion.getOferta())%></h1>
            <p><strong><%=h(postulacion.getEmpresa())%></strong> · <%=h(postulacion.getPostulante())%></p>
        </div>
        <span class="contract-badge"><i data-lucide="check-circle-2" aria-hidden="true"></i> Postulante Contratado</span>
    </div>

    <section class="conversation-shell" aria-labelledby="titulo-conversacion">
        <div class="conversation-intro" id="conversacion-intro-block" tabindex="0">
            <div>
                <h2 id="titulo-conversacion">Canal de comunicación directa</h2>
                <p id="desc-canal-comunicacion">Espacio privado habilitado para coordinar inducción, fecha de inicio, entrega de equipos y ajustes de accesibilidad para el puesto.</p>
            </div>
            <i data-lucide="messages-square" aria-hidden="true"></i>
        </div>

        <% if(error!=null){ %><div class="alert alert-danger" role="alert"><%=h(error)%></div><% } %>

        <div class="message-thread" id="chat-thread" aria-live="polite" aria-label="Historial de mensajes">
            <% if(mensajes.isEmpty()){ %>
            <div class="conversation-empty">
                <i data-lucide="party-popper" aria-hidden="true"></i>
                <h3>¡Felicitaciones por la contratación!</h3>
                <p>Este canal está abierto para que <%=empresa?"coordines con tu nuevo/a colaborador/a":"coordines con tu empleador"%> los detalles previos a tu incorporación laboral.</p>
            </div>
            <% } %>

            <% for(MensajePostulacion m:mensajes){
                boolean propio=m.getIdRemitente()==usuario.getIdUsuario();
                boolean esEmpresaRemitente="EMPRESA".equalsIgnoreCase(m.getRolRemitente());
            %>
            <article class="message-bubble <%=propio?"message-own":"message-other"%>">
                <div class="message-meta">
                    <span class="message-sender-info">
                        <i data-lucide="<%=esEmpresaRemitente?"building-2":"user"%>" class="message-avatar-icon" aria-hidden="true"></i>
                        <strong><%=propio?"Tú":h(m.getNombreRemitente())%></strong>
                        <span class="message-role-tag <%=esEmpresaRemitente?"role-empresa":"role-postulante"%>"><%=esEmpresaRemitente?"Empresa":"Colaborador Contratado"%></span>
                    </span>
                    <span class="message-time-meta">
                        <span><%=h(m.getFechaCreacionTexto())%></span>
                        <% if(propio){ %>
                            <span class="message-read-status" title="<%=m.isLeido()?"Leído":"Enviado"%>">
                                <i data-lucide="<%=m.isLeido()?"check-check":"check"%>" aria-hidden="true"></i>
                            </span>
                        <% } %>
                    </span>
                </div>
                <p><%=h(m.getMensaje())%></p>
            </article>
            <% } %>
            <span id="ultimo-mensaje" aria-hidden="true"></span>
        </div>

        <form class="message-composer" method="post" action="<%=request.getContextPath()%>/conversacion" id="form-conversacion">
            <input type="hidden" name="csrf" value="<%=h(session.getAttribute("conversacionCsrf"))%>">
            <input type="hidden" name="id" value="<%=postulacion.getIdPostulacion()%>">

            <div class="quick-prompts-wrapper">
                <span class="quick-prompts-label"><i data-lucide="sparkles" aria-hidden="true"></i> Respuestas sugeridas:</span>
                <div class="quick-prompts">
                    <% if(empresa){ %>
                        <button type="button" class="quick-prompt-btn" data-text="¡Hola! Te damos la bienvenida a nuestro equipo. ¿Cuándo tendrías disponibilidad para la firma de contrato e inicio de inducción?">👋 Bienvenida e inducción</button>
                        <button type="button" class="quick-prompt-btn" data-text="Por favor confírmanos las adaptaciones o requerimientos de accesibilidad que necesites habilitar para tu puesto de trabajo.">♿ Ajustes de accesibilidad</button>
                        <button type="button" class="quick-prompt-btn" data-text="Te adjuntaremos la lista de documentos para la planilla. ¿Tienes alguna consulta sobre la documentación requerida?">📄 Documentación y planilla</button>
                    <% } else { %>
                        <button type="button" class="quick-prompt-btn" data-text="¡Muchas gracias por la oportunidad! Me alegra mucho formar parte del equipo. Quedo atento/a a las indicaciones para iniciar.">👋 Agradecimiento y disponibilidad</button>
                        <button type="button" class="quick-prompt-btn" data-text="Quisiera coordinar las siguientes adaptaciones en mi puesto de trabajo para asegurar un desempeño óptimo: ">♿ Requerimientos de accesibilidad</button>
                        <button type="button" class="quick-prompt-btn" data-text="Tengo lista la documentación solicitada para la firma de contrato. ¿A qué medio o fecha debo presentarla?">📄 Documentos listos</button>
                    <% } %>
                </div>
            </div>

            <label for="mensaje" id="label-mensaje">Escribe un mensaje de coordinación</label>
            <div class="message-compose-row">
                <textarea class="form-control" id="mensaje" name="mensaje" maxlength="2000" rows="3" placeholder="Escribe aquí los detalles de la coordinación laboral o accesibilidad..." data-speech-label="Escribe un mensaje de coordinación" required></textarea>
                <button class="btn primary" type="submit" id="btn-enviar" data-speech-label="Enviar mensaje"><i data-lucide="send" aria-hidden="true"></i> Enviar</button>
            </div>
            <div class="composer-footer">
                <small class="muted"><i data-lucide="info" aria-hidden="true"></i> Presiona <kbd>Ctrl</kbd> + <kbd>Enter</kbd> para enviar rápidamente.</small>
                <span class="char-counter" id="char-counter">0 / 2000</span>
            </div>
        </form>
    </section>
</main>
<%@include file="jspf/footer.jspf"%>
<script>
(function(){
    var txt = document.getElementById('mensaje');
    var counter = document.getElementById('char-counter');
    var form = document.getElementById('form-conversacion');
    if(txt && counter){
        function updateCount(){
            counter.textContent = txt.value.length + ' / 2000';
        }
        txt.addEventListener('input', updateCount);
        updateCount();

        txt.addEventListener('keydown', function(e){
            if((e.ctrlKey || e.metaKey) && e.key === 'Enter'){
                e.preventDefault();
                if(txt.value.trim().length > 0){
                    form.submit();
                }
            }
        });
    }

    var prompts = document.querySelectorAll('.quick-prompt-btn');
    prompts.forEach(function(btn){
        btn.addEventListener('click', function(){
            var text = this.getAttribute('data-text');
            if(txt){
                if(txt.value.trim() === ''){
                    txt.value = text;
                } else {
                    txt.value += ' ' + text;
                }
                txt.focus();
                txt.dispatchEvent(new Event('input'));
            }
        });
    });

    // Auto-scroll al final del chat
    var thread = document.getElementById('chat-thread');
    if(thread){
        thread.scrollTop = thread.scrollHeight;
    }
})();
</script>
</body></html>