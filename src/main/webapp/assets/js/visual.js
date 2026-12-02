/* ==========================================================================
   INCLUYELAB - SISTEMA DE ACCESIBILIDAD AUDITIVA Y NAVEGACIÓN POR TECLADO
   Navegación espacial 2D y secuencial por flechas (← ↑ ↓ →), doble Mayús,
   panel flotante de audífonos con 3 controles (⏸️ 🔇 🔊), lectura bloque a bloque en detalle,
   filtro de empresas por casillas, formulario vertical de soporte y síntesis en español.
   ========================================================================== */
(() => {
    'use strict';

    // 0. VERIFICACIÓN DE USUARIO AUTORIZADO (INVITADO o POSTULANTE ÚNICAMENTE)
    const roleIndicator = document.getElementById('incluyelab-user-role');
    const userRole = roleIndicator?.dataset.userRole || 'INVITADO';
    if (userRole !== 'INVITADO' && userRole !== 'POSTULANTE') {
        return; // No activar para empresas ni administradores
    }

    const all = (selector, root = document) => [...root.querySelectorAll(selector)];
    const visible = el => {
        if (!el || el.disabled) return false;
        if (el.offsetWidth === 0 && el.offsetHeight === 0) return false;
        const style = window.getComputedStyle(el);
        if (style.visibility === 'hidden' || style.display === 'none' || style.opacity === '0') return false;
        if (el.closest('[hidden], [inert], [aria-hidden="true"]')) return false;
        return true;
    };

    const isDialogOpen = () => {
        const d = document.getElementById('job-dialog');
        return !!(d && d.open);
    };

    // =========================================================================
    // MOTOR DE SÍNTESIS DE VOZ EN ESPAÑOL Y PERSISTENCIA DE ESTADO
    // =========================================================================
    const supported = 'speechSynthesis' in window && typeof window.SpeechSynthesisUtterance === 'function';
    const synth = supported ? window.speechSynthesis : null;
    let generation = 0;
    let reading = false;

    // Recuperar estado de silencio previo de localStorage
    let muted = localStorage.getItem('incluyelab.audio.muted') === 'true';
    let paused = false;
    let spanishVoice = null;
    let lastSpokenText = '';
    let lastSpokenElement = null;
    let isTypingMode = false;

    const updateVoice = () => {
        if (!synth) return;
        const voices = synth.getVoices();
        spanishVoice = voices.find(v => /^es[-_]PE$/i.test(v.lang))
            || voices.find(v => /^es(?:[-_]|$)/i.test(v.lang)) || null;
    };

    if (supported) {
        updateVoice();
        synth.addEventListener('voiceschanged', updateVoice);
    }

    function stop() {
        generation++;
        reading = false;
        paused = false;
        synth?.cancel();
        updateAudioButtonUI();
    }

    function speak(text, isLongContent = false) {
        if (!supported || muted || paused) return;
        if (!text) return;

        generation++;
        synth?.cancel();
        reading = true;
        lastSpokenText = text;

        const chunks = isLongContent ? (text.match(/.{1,220}(?:\s|$)|\S{1,220}/g) || [text]) : [text];
        const token = generation;
        updateAudioButtonUI();

        const next = index => {
            if (token !== generation) return;
            if (index >= chunks.length) {
                reading = false;
                updateAudioButtonUI();
                return;
            }
            const utterance = new SpeechSynthesisUtterance(chunks[index]);
            utterance.lang = 'es-PE';
            if (spanishVoice) utterance.voice = spanishVoice;
            utterance.rate = 1.0;
            utterance.onend = () => next(index + 1);
            utterance.onerror = () => {
                if (token !== generation) return;
                reading = false;
                updateAudioButtonUI();
            };
            try { synth.speak(utterance); }
            catch (_) { reading = false; updateAudioButtonUI(); }
        };
        synth?.resume();
        next(0);
    }

    function updateAudioButtonUI() {
        const dialogPause = document.querySelector('#job-dialog [data-read-pause]');
        const dialogStop = document.querySelector('#job-dialog [data-read-stop]');
        if (dialogPause) {
            dialogPause.disabled = !reading;
            dialogPause.textContent = paused ? 'Reanudar lectura' : 'Pausar lectura';
        }
        if (dialogStop) {
            dialogStop.disabled = !reading;
        }

        ['', 'dialog-'].forEach(prefix => {
            const pauseBtn = document.getElementById(prefix + 'audio-btn-pause');
            const muteBtn = document.getElementById(prefix + 'audio-btn-mute');
            const listenBtn = document.getElementById(prefix + 'audio-btn-listen');

            if (pauseBtn) {
                pauseBtn.setAttribute('aria-label', 'Pausar audio');
                pauseBtn.title = 'Pausar audio';
                pauseBtn.classList.toggle('is-active', paused);
            }
            if (muteBtn) {
                muteBtn.setAttribute('aria-pressed', String(muted));
                muteBtn.setAttribute('aria-label', 'Silenciar audio');
                muteBtn.title = 'Silenciar audio';
                muteBtn.classList.toggle('is-active', muted);
            }
            if (listenBtn) {
                listenBtn.setAttribute('aria-label', 'Escuchar audio');
                listenBtn.title = 'Escuchar audio';
                listenBtn.classList.toggle('is-active', reading && !paused);
            }
        });
    }

    // =========================================================================
    // NARRACIONES DINÁMICAS Y ORIENTACIONES POR SECCIÓN
    // =========================================================================
    function getCompanySpeech(card) {
        if (!card) return '';
        const name = (card.dataset.companyName || card.dataset.company || card.querySelector('h1')?.textContent || '').trim();
        let rawDesc = (card.dataset.companyDesc || card.querySelector('.business-copy p')?.textContent || '').trim();
        let rawSector = (card.dataset.companySector || card.querySelector('.eyebrow.teal')?.textContent || '').trim();
        let rawLoc = (card.dataset.companyLocation || '').trim();
        let rawInc = (card.dataset.companyInclusion || '').trim();

        const parts = [];
        if (name) {
            parts.push(`Conocer empresa. Estás viendo el perfil de ${name}.`);
        } else {
            parts.push('Conocer empresa.');
        }

        if (rawDesc && !rawDesc.toLowerCase().includes('aún no ha completado') && !rawDesc.toLowerCase().includes('aun no ha completado')) {
            parts.push(`Descripción: ${rawDesc}.`);
        }

        if (rawSector && !rawSector.toLowerCase().includes('por completar')) {
            parts.push(`Sector: ${rawSector}.`);
        }

        if (rawLoc) {
            parts.push(`Ubicación: ${rawLoc}.`);
        }

        if (rawInc && !rawInc.toLowerCase().includes('pendiente') && !rawInc.toLowerCase().includes('por completar')) {
            parts.push(`Accesibilidad e inclusión: ${rawInc}.`);
        }

        return parts.join(' ');
    }

    function getSectionNarration() {
        if (isDialogOpen()) {
            return readAllOfferDetailText();
        }

        const convPage = document.querySelector('.conversation-page');
        if (convPage && visible(convPage)) {
            const isContratado = convPage.dataset.contratado !== 'false';
            return isContratado
                ? "Conversar con la empresa. Aquí podrás comunicarte directamente con la empresa que te ha contratado para coordinar tu incorporación laboral. Puedes escribir un mensaje en el campo correspondiente y seleccionar Enviar para comunicarte con tu empleador. También puedes regresar a tus postulaciones utilizando el botón Volver a mis postulaciones."
                : "Conversar con la empresa. Aquí podrás comunicarte directamente con la empresa para coordinar sobre tu postulación. Puedes escribir un mensaje en el campo correspondiente y seleccionar Enviar para comunicarte con la empresa. También puedes regresar a tus postulaciones utilizando el botón Volver a mis postulaciones.";
        }

        const soporteTitle = document.getElementById('soporte-title');
        if (soporteTitle && visible(soporteTitle)) {
            return "Reportar incidencia. En esta sección puedes informar sobre algún problema que hayas encontrado en nuestra plataforma. Para hacerlo, escribe tu correo electrónico, selecciona la categoría del problema, indica el motivo y escribe una descripción de lo sucedido. Cuando hayas completado todos los datos, selecciona Enviar reporte a Soporte Técnico.";
        }

        const companyProfileCard = document.getElementById('company-profile-card');
        if (companyProfileCard && visible(companyProfileCard)) {
            return getCompanySpeech(companyProfileCard);
        }

        const panelPostulanteTitle = document.getElementById('panel-postulante-title');
        if (panelPostulanteTitle || document.querySelector('.dashboard-postulante') || window.location.pathname.includes('/postulante')) {
            return "Mi panel. Aquí encontrarás diferentes opciones para gestionar tu cuenta. Puedes ver y editar tu perfil, buscar oportunidades de empleo, consultar tu carnet CONADIS, revisar las notificaciones que recibes y ver tus postulaciones para conocer si han sido aprobadas, rechazadas o continúan pendientes.";
        }

        const loginTitle = document.getElementById('login-title');
        if (loginTitle && visible(loginTitle)) {
            const notice = document.getElementById('mensaje-verificacion-conadis');
            if (notice && visible(notice)) {
                return "Espere un momento, el carnet está siendo verificado.";
            }
            return "Iniciar sesión. Ingresa tu correo electrónico y contraseña para acceder a tu cuenta en IncluyeLab.";
        }

        const step3Reg = document.getElementById('step-3');
        if (step3Reg && visible(step3Reg)) {
            return "Crear tu cuenta, paso tres. Ingresa tu código RUI o número de carnet CONADIS, adjunta la fotografía o escaneo de tu carnet y autoriza el tratamiento de datos.";
        }
        const step2Reg = document.getElementById('step-2');
        if (step2Reg && visible(step2Reg)) {
            return "Crear tu cuenta, paso dos. Ingresa el código de verificación de seis dígitos enviado a tu correo electrónico.";
        }
        if (document.getElementById('registerForm')) {
            return "Crear tu cuenta, paso uno. Selecciona tu tipo de cuenta, escribe tu nombre completo, correo electrónico y contraseña.";
        }

        const panelEmpresas = document.getElementById('panel-empresas');
        if (panelEmpresas && visible(panelEmpresas) && !panelEmpresas.hidden) {
            return "Directorio corporativo. Aquí aparecen únicamente las empresas que tienen oportunidades laborales inclusivas registradas en IncluyeLab.";
        }

        const panelOrientacion = document.getElementById('panel-orientacion');
        if (panelOrientacion && visible(panelOrientacion) && !panelOrientacion.hidden) {
            return "Te acompañamos en cada etapa. Una búsqueda de empleo a tu propio ritmo, con tus necesidades de accesibilidad siempre presentes.";
        }

        const panelEmpleos = document.getElementById('panel-empleos');
        if (panelEmpleos) {
            return "Buscar empleo. Explora oportunidades laborales inclusivas, filtra por adaptaciones o empresas y utiliza las flechas del teclado para seleccionar las ofertas.";
        }

        if (window.location.pathname.includes('/perfil')) {
            return "Mi perfil. Aquí puedes revisar tus datos de cuenta y currículum.";
        }

        return "IncluyeLab. Talento sin barreras.";
    }

    function playSectionNarration() {
        muted = false;
        paused = false;
        localStorage.setItem('incluyelab.audio.muted', 'false');
        updateAudioButtonUI();
        const text = getSectionNarration();
        if (text) {
            speak(text, true);
        }
    }

    // =========================================================================
    // DETALLE DE LA OFERTA: BLOQUES DE LECTURA Y NAVEGACIÓN EN ORDEN ESTRICTO
    // =========================================================================
    const dialog = document.getElementById('job-dialog');

    function getDialogInfoBlocks() {
        if (!dialog) return [];
        const content = document.getElementById('dialog-content');
        if (!content) return [];
        const blocks = all('.detail-info-block', content).filter(visible);
        const applyBtn = content.querySelector('#btn-postular-detail, .detail-apply button, .detail-apply a');
        if (applyBtn && visible(applyBtn) && !blocks.includes(applyBtn)) {
            blocks.push(applyBtn);
        }
        return blocks;
    }

    function getDialogBlockSpeech(block) {
        if (!block) return '';

        // Bloque 1: Nombre del puesto y empresa
        if (block.matches('.detail-title-block') || block.dataset.blockType === 'title') {
            const title = block.querySelector('#detail-title, h2')?.textContent.trim() || '';
            const company = block.querySelector('.detail-company-sub, strong')?.textContent.trim() || '';
            if (title && company) return `Nombre del puesto: ${title}. Empresa: ${company}.`;
            return title ? `Nombre del puesto: ${title}.` : '';
        }

        // Bloque 2: Ubicación, modalidad y salario
        if (block.matches('.detail-meta-block') || block.dataset.blockType === 'meta') {
            const spans = all('.detail-meta span', block.closest('.detail-hero') || block).map(s => s.textContent.trim()).filter(Boolean);
            if (spans.length >= 3) {
                return `Ubicación: ${spans[0]}. Modalidad: ${spans[1]}. Salario: ${spans[2]}.`;
            }
            return spans.join('. ') + '.';
        }

        // Bloque 3: Adaptaciones disponibles
        if (block.matches('.detail-accessibility') || block.dataset.blockType === 'adaptations') {
            const p = block.querySelector('p')?.textContent.trim() || '';
            const sup = block.querySelector('.support-declarations')?.textContent.trim() || '';
            const parts = ['Adaptaciones disponibles: ' + p];
            if (sup) parts.push('Apoyos declarados: ' + sup);
            return parts.join('. ') + '.';
        }

        // Bloques 4..10: Secciones de detalle (Acerca del empleo, Funciones, Formación, etc.)
        if (block.matches('.job-detail-section') || block.dataset.blockType === 'section') {
            const heading = block.querySelector('h3')?.textContent.trim() || '';
            const paragraphs = all('p', block).map(p => p.textContent.trim()).filter(Boolean).join(' ');
            const items = all('li', block).map(li => li.textContent.trim()).filter(Boolean).join('. ');
            const body = [paragraphs, items].filter(Boolean).join('. ');
            return heading ? `${heading}. ${body}` : body;
        }

        // Bloque 11: Botón de postulación
        if (block.matches('#btn-postular-detail, .detail-apply button, .detail-apply a')) {
            return userRole === 'INVITADO'
                ? 'Ingresar y postular. Presiona Enter para continuar'
                : 'Postular en esta oferta. Presiona Enter para continuar';
        }

        return block.textContent.replace(/\s+/g, ' ').trim();
    }

    function readAllOfferDetailText() {
        const blocks = getDialogInfoBlocks();
        const parts = [];
        for (const block of blocks) {
            if (block.matches('#btn-postular-detail, .detail-apply button, .detail-apply a')) continue;
            const text = getDialogBlockSpeech(block);
            if (text) parts.push(text);
        }
        return parts.join(' ');
    }

    function focusAndAnnounceDialogBlock(block) {
        if (!block || !dialog) return;

        document.querySelectorAll('.keyboard-nav-focus').forEach(el => el.classList.remove('keyboard-nav-focus'));
        block.classList.add('keyboard-nav-focus');

        if (!block.hasAttribute('tabindex') && !['A', 'BUTTON', 'INPUT', 'SELECT', 'TEXTAREA'].includes(block.tagName)) {
            block.setAttribute('tabindex', '0');
        }

        block.focus({ preventScroll: true });

        // Desplazamiento automático suave dentro del contenedor del modal sin mover la página de fondo
        const dialogTop = dialog.getBoundingClientRect().top;
        const blockTop = block.getBoundingClientRect().top;
        const offset = blockTop - dialogTop - 90;
        dialog.scrollBy({ top: offset, behavior: 'smooth' });

        // Detener lectura previa y leer la sección seleccionada
        stop();
        const speech = getDialogBlockSpeech(block);
        if (speech) {
            speak(speech, true);
        }
    }

    // =========================================================================
    // ETIQUETAS AUDITIVAS EN ESPAÑOL PARA CADA CONTROL
    // =========================================================================
    function getAuditoryLabel(el) {
        if (!el) return '';

        // === CONTROLES DEL PANEL FLOTANTE DE AUDÍFONOS ===
        if (el.matches('[data-audio-action="pause"], #audio-btn-pause, #dialog-audio-btn-pause')) {
            return 'Pausar audio';
        }
        if (el.matches('[data-audio-action="mute"], #audio-btn-mute, #dialog-audio-btn-mute')) {
            return 'Silenciar audio';
        }
        if (el.matches('[data-audio-action="listen"], #audio-btn-listen, #dialog-audio-btn-listen')) {
            return 'Escuchar audio';
        }
        if (el.matches('.floating-audio-trigger, #floating-audio-trigger, #dialog-audio-trigger')) {
            return 'Panel de ayuda de audio';
        }

        // === FILTRO DE EMPRESAS POR CASILLAS (ENFOCAR: LEER ÚNICAMENTE EL NOMBRE) ===
        if (el.matches('input[name="empresa"]')) {
            return el.dataset.companyName || el.closest('label')?.textContent.trim() || 'Empresa';
        }

        // === REPORTAR UN PROBLEMA / SOPORTE (soporte.jsp - DISTRIBUCIÓN VERTICAL) ===
        if (el.id === 'soporte-title') return 'Reportar incidencia';
        if (el.id === 'correo' && document.getElementById('soporte-title')) {
            return 'Correo para identificar tu cuenta y recibir seguimiento';
        }
        if (el.matches('.categoria-option-label') || el.matches('input[name="categoria"]')) {
            return el.dataset.categoryName || el.closest('.categoria-option-label')?.dataset.categoryName || el.closest('label')?.textContent.trim() || 'Categoría';
        }
        if (el.id === 'categoria') {
            const opt = el.options ? el.options[el.selectedIndex]?.text : '';
            return opt ? `Categoría: ${opt}` : 'Categoría';
        }
        if (el.id === 'titulo') return 'Motivo';
        if (el.id === 'descripcion') return 'Descripción';
        if (el.id === 'btn-enviar-soporte' || (el.matches('button') && el.textContent.includes('Soporte Técnico'))) {
            return 'Enviar reporte a Soporte Técnico';
        }

        // === CONVERSAR CON LA EMPRESA (conversacion.jsp) ===
        if (el.id === 'btn-volver-postulaciones' || (el.matches('.conversation-heading a.btn') && el.textContent.includes('Volver'))) {
            return 'Volver a mis postulaciones';
        }
        if (el.matches('#conversacion-puesto-block, #conversacion-puesto-title') || el.closest('#conversacion-puesto-block')) {
            const block = el.matches('#conversacion-puesto-block') ? el : el.closest('#conversacion-puesto-block');
            const puesto = block?.dataset.puesto || block?.querySelector('h1')?.textContent.trim() || '';
            const empresa = block?.dataset.empresa || block?.querySelector('strong')?.textContent.trim() || '';
            if (puesto && empresa) return `${puesto}, en ${empresa}`;
            return puesto || 'Título del puesto laboral';
        }
        if (el.matches('#conversacion-intro-block') || el.closest('#conversacion-intro-block')) {
            return 'Canal de comunicación directa. Espacio privado habilitado para coordinar inducción, fecha de inicio, entrega de equipos y ajustes de accesibilidad para el puesto.';
        }
        if (el.id === 'mensaje') {
            return 'Escribe un mensaje de coordinación';
        }
        if (el.id === 'btn-enviar') {
            return 'Enviar mensaje';
        }

        // === MI PANEL (POSTULANTE) ===
        if (el.id === 'panel-postulante-title') return 'Mi panel';
        if (el.id === 'btn-mi-perfil-cv') return 'Mi perfil y currículum';
        if (el.id === 'btn-buscar-empleo-panel') return 'Buscar empleo';
        if (el.id === 'nav-mis-postulaciones') return 'Sección Mis postulaciones';
        if (el.id === 'nav-notificaciones') return 'Sección Notificaciones';
        if (el.id === 'btn-ver-carnet-conadis') return 'Ver carnet CONADIS';
        if (el.id === 'btn-marcar-notificaciones' || (el.matches('#notificaciones button') && el.textContent.includes('Marcar todas'))) {
            return 'Marcar todas las notificaciones como leídas';
        }
        if (el.matches('#postulaciones .application-row')) {
            const of = el.dataset.oferta || el.querySelector('h3')?.textContent.trim() || '';
            const em = el.dataset.empresa || el.querySelector('p')?.textContent.trim() || '';
            const es = el.dataset.estado || el.querySelector('.application-status span.badge')?.textContent.trim() || '';
            if (of && em) return `Postulación: ${of}, en ${em}. Estado: ${es}`;
            return of ? `Postulación: ${of}. Estado: ${es}` : 'Postulación enviada';
        }
        if (el.matches('#notificaciones .application-row')) {
            const tit = el.querySelector('h3')?.textContent.trim() || '';
            const msg = el.querySelector('p')?.textContent.trim() || '';
            return tit ? `Notificación: ${tit}. ${msg}` : 'Notificación';
        }
        if (el.closest('.candidate-inline-actions') && el.textContent.includes('Conversar')) {
            return 'Conversar con la empresa';
        }
        if (el.closest('.candidate-inline-actions') && (el.matches('.danger-action') || el.title.includes('Eliminar'))) {
            return 'Eliminar postulación';
        }

        // === PERFIL DE EMPRESA (empresa-publica.jsp) ===
        if (el.id === 'btn-back-empresas') return 'Volver al directorio';
        if (el.id === 'company-profile-card') {
            const comp = el.dataset.companyName || el.dataset.company || el.querySelector('h1')?.textContent.trim() || '';
            return comp ? `Empresa: ${comp}` : 'Tarjeta de información de la empresa';
        }
        if (el.id === 'btn-ver-ofertas-empresa') {
            return el.textContent.trim() || 'Ver ofertas';
        }
        if (el.id === 'btn-sitio-oficial') return 'Sitio oficial';
        if (el.id === 'company-offers') return el.textContent.trim() || 'Ofertas publicadas';

        // === BUSCADOR PRINCIPAL Y FILTROS ("Buscar empleo") ===
        if (el.id === 'q') return '¿Qué empleo buscas?';
        if (el.id === 'ubicacion') return '¿Dónde quieres trabajar?';
        if (el.matches('#job-search button[type="submit"]')) return 'Buscar empleo';

        if (el.matches('fieldset input[name="adaptacion"][value="movilidad"]')) {
            return el.checked
                ? 'Accesibilidad física o motora, casilla marcada'
                : 'Accesibilidad física o motora, casilla desmarcada';
        }
        if (el.matches('fieldset input[name="adaptacion"][value="visual"]')) {
            return el.checked
                ? 'Apoyo visual o lector de pantalla, casilla marcada'
                : 'Apoyo visual o lector de pantalla, casilla desmarcada';
        }
        if (el.matches('fieldset input[name="adaptacion"][value="auditiva"]')) {
            return el.checked
                ? 'Comunicación accesible o apoyo auditivo, casilla marcada'
                : 'Comunicación accesible o apoyo auditivo, casilla desmarcada';
        }
        if (el.id === 'clear-filters') return 'Limpiar filtros';

        // === INICIAR SESIÓN Y REGISTRO (login.jsp y registro.jsp) ===
        if (el.matches('#login-title')) return 'Iniciar sesión';
        if (el.matches('#register-title')) return 'Crear tu cuenta';
        if (el.matches('#mensaje-verificacion-conadis')) return 'Espere un momento, el carnet está siendo verificado.';

        if (el.id === 'contrasena') return 'Contraseña';
        if (el.id === 'confirmarContrasena') return 'Confirmar contraseña';

        if (el.id === 'correo') return 'Correo electrónico';
        // Registro: el nombre cambia según el tipo de cuenta y se lee la opción elegida.
        const rolEmpresa = document.getElementById('rol')?.value === 'EMPRESA';
        if (el.id === 'nombre') return rolEmpresa ? 'Razón social de la empresa' : 'Nombre completo';
        if (el.id === 'rol') {
            const opcion = el.options[el.selectedIndex]?.textContent.trim() || '';
            return 'Tipo de cuenta: ' + opcion;
        }
        if (el.id === 'ruc') return 'RUC de la empresa. 11 dígitos, empieza con 10 o 20';
        if (el.id === 'rui') return 'Código RUI o número de carnet CONADIS';
        if (el.id === 'dropArea') {
            const fileInput = document.getElementById('carnetFoto');
            if (fileInput && fileInput.files && fileInput.files[0]) {
                return 'Fotografía o escaneo de tu carnet. Archivo: ' + fileInput.files[0].name;
            }
            return 'Fotografía o escaneo de tu carnet';
        }
        if (el.id === 'consentimientoDatos' || el.name === 'consentimientoDatos') {
            return el.checked
                ? 'Casilla seleccionada: Autorizo el tratamiento de datos del carnet CONADIS'
                : 'Casilla: Autorizo el tratamiento de datos del carnet CONADIS';
        }
        if (el.id === 'btnNext' || (el.tagName === 'BUTTON' && el.textContent.includes('Continuar'))) {
            return 'Enviar código de verificación';
        }
        if (el.id === 'btn-verificar-registro') {
            return el.textContent.trim();
        }
        if (el.id === 'btnBack' || (el.tagName === 'BUTTON' && el.textContent.includes('Volver'))) {
            return 'Volver';
        }
        if (el.matches('button[type="submit"]') && el.textContent.includes('Completar')) {
            return 'Completar registro y crear cuenta';
        }
        if (el.matches('button[type="submit"]') && el.textContent.includes('Ingresar')) {
            return 'Ingresar';
        }
        if (el.closest('.auth-foot') && el.tagName === 'A') {
            return el.textContent.includes('Crea tu cuenta')
                ? '¿Primera vez aquí? Crea tu cuenta'
                : '¿Ya tienes una cuenta? Ingresa aquí';
        }

        // === SECCIÓN "TE ACOMPAÑAMOS" ===
        if (el.matches('#orientacion-title, .guidance-section .section-heading, #orientacion-heading')) {
            return 'Te acompañamos en cada etapa';
        }
        if (el.matches('.guidance-card')) {
            return el.dataset.cardTitle || el.querySelector('h3')?.textContent.trim() || 'Orientación y apoyo';
        }
        if (el.closest('.guidance-grid') && el.tagName === 'A') {
            return el.textContent.trim();
        }
        if (el.tagName === 'SUMMARY') {
            return el.textContent.trim();
        }

        // === SECCIÓN "EMPRESAS" ===
        if (el.matches('.company-tile')) {
            const company = el.dataset.company || el.querySelector('.company-main strong')?.textContent.trim() || '';
            return company ? `Empresa: ${company}` : 'Empresa';
        }
        if (el.matches('.company-main, .company-profile-link')) {
            const tile = el.closest('.company-tile');
            const company = tile?.dataset.company || tile?.querySelector('.company-main strong')?.textContent.trim() || '';
            return company ? `Conocer empresa: ${company}` : 'Conocer empresa';
        }
        if (el.matches('.company-official')) {
            const tile = el.closest('.company-tile');
            const company = tile?.dataset.company || tile?.querySelector('.company-main strong')?.textContent.trim() || '';
            return company ? `Ver ofertas: ${company}` : 'Ver ofertas';
        }
        if (el.closest('.companies-section') && el.textContent.includes('¿Buscas talento?')) {
            return '¿Buscas talento?';
        }

        // === SECCIÓN "BUSCAR EMPLEO" (OFERTAS) ===
        if (el.matches('.offer-card')) {
            const title = el.dataset.title || el.querySelector('.job-title, h3 a')?.textContent.trim() || '';
            const company = el.dataset.company || el.querySelector('.company-identity strong')?.textContent.trim() || '';
            if (title && company) return `Oferta laboral: ${title}, en ${company}`;
            if (title) return `Oferta laboral: ${title}`;
        }
        if (el.matches('[data-detail], .text-link[data-detail]')) {
            const card = el.closest('.offer-card');
            const title = card?.dataset.title || card?.querySelector('.job-title, h3 a')?.textContent.trim() || '';
            return title ? `Ver oferta: ${title}` : 'Ver oferta';
        }
        if (el.closest('.pagination-nav')) {
            const txt = el.textContent.trim().toLowerCase();
            if (txt.includes('siguiente')) return 'Página siguiente';
            if (txt.includes('anterior')) return 'Página anterior';
            return `Paginación: ${el.textContent.trim()}`;
        }

        // === CONTROLES DE DIÁLOGO ===
        if (el.matches('[data-read-page]')) return 'Escuchar oferta';
        if (el.matches('[data-read-pause]')) return (synth && synth.paused) ? 'Reanudar lectura' : 'Pausar lectura';
        if (el.matches('[data-read-stop]')) return 'Detener lectura';
        if (el.matches('[data-close-dialog]')) return 'Cerrar ventana';
        if (el.matches('#btn-postular-detail, .detail-apply-btn')) {
            return userRole === 'INVITADO'
                ? 'Ingresar y postular. Presiona Enter para continuar'
                : 'Postular en esta oferta. Presiona Enter para continuar';
        }

        // === PIE DE PÁGINA (FOOTER) ===
        if (el.closest('.site-footer')) {
            const txt = el.textContent.trim();
            if (txt.includes('Ayuda para postular')) return 'Ayuda para postular';
            if (txt.includes('Reportar incidencia')) return 'Reportar incidencia';
            return txt;
        }

        // === MENÚ SUPERIOR (5 BOTONES) ===
        if (el.matches('.topbar .nav a, .topbar a')) {
            return el.getAttribute('data-speech-label') || el.textContent.trim();
        }

        return el.getAttribute('aria-label') || el.textContent.trim() || el.title || '';
    }

    // =========================================================================
    // ENFOQUE Y RETROALIMENTACIÓN AUDITIVA (SEPARADA DE ACCIONES)
    // =========================================================================
    function focusAndAnnounce(element, customSpeech = null) {
        if (!element) return;

        document.querySelectorAll('.keyboard-nav-focus').forEach(node => node.classList.remove('keyboard-nav-focus'));
        element.classList.add('keyboard-nav-focus');

        if (!element.hasAttribute('tabindex') && !['A', 'BUTTON', 'INPUT', 'SELECT', 'TEXTAREA', 'SUMMARY'].includes(element.tagName)) {
            element.setAttribute('tabindex', '0');
        }

        element.focus({ preventScroll: true });

        if (!element.closest('#job-dialog')) {
            element.scrollIntoView({ behavior: 'smooth', block: 'nearest', inline: 'nearest' });
        }

        const speechToPlay = customSpeech || getAuditoryLabel(element);
        if (speechToPlay && (customSpeech || element !== lastSpokenElement || speechToPlay !== lastSpokenText)) {
            lastSpokenElement = element;
            speak(speechToPlay, !!customSpeech);
        }
    }

    // =========================================================================
    // GESTIÓN DEL PANEL FLOTANTE DE AUDÍFONOS
    // =========================================================================
    let previousFocusBeforePanel = null;

    function isPanelOpen() {
        const inDialog = isDialogOpen();
        const prefix = inDialog ? 'dialog-' : '';
        const panel = document.getElementById(prefix + (inDialog ? 'audio-panel' : 'floating-audio-panel'));
        return !!(panel && !panel.hidden && visible(panel));
    }

    function toggleAudioPanel(forceOpen) {
        const inDialog = isDialogOpen();
        const prefix = inDialog ? 'dialog-' : '';
        const trigger = document.getElementById(prefix + (inDialog ? 'audio-trigger' : 'floating-audio-trigger'));
        const panel = document.getElementById(prefix + (inDialog ? 'audio-panel' : 'floating-audio-panel'));
        if (!trigger || !panel) return;

        const currentlyOpen = !panel.hidden;
        const shouldOpen = typeof forceOpen === 'boolean' ? forceOpen : !currentlyOpen;

        if (shouldOpen) {
            const cur = document.activeElement;
            if (cur && cur !== document.body && !panel.contains(cur) && cur !== trigger) {
                previousFocusBeforePanel = cur;
            }

            panel.hidden = false;
            trigger.setAttribute('aria-expanded', 'true');

            setTimeout(() => {
                const firstControl = panel.querySelector('.audio-btn-action');
                if (firstControl) {
                    focusAndAnnounce(firstControl);
                }
            }, 50);
        } else {
            panel.hidden = true;
            trigger.setAttribute('aria-expanded', 'false');

            const prev = previousFocusBeforePanel;
            if (prev && document.body.contains(prev) && visible(prev)) {
                setTimeout(() => focusAndAnnounce(prev), 50);
            } else {
                setTimeout(() => focusAndAnnounce(trigger), 50);
            }
        }
    }

    // =========================================================================
    // CONTROLADOR DE ACCIONES DE AUDIO (EJECUTADO ÚNICAMENTE POR ENTER O CLIC)
    // =========================================================================
    function handleAudioAction(action) {
        if (action === 'pause') {
            if (reading && !paused) {
                synth?.pause();
                paused = true;
                updateAudioButtonUI();
            } else if (paused) {
                synth?.resume();
                paused = false;
                updateAudioButtonUI();
            } else {
                playSectionNarration();
            }
        } else if (action === 'mute') {
            muted = !muted;
            localStorage.setItem('incluyelab.audio.muted', String(muted));
            if (muted) {
                stop();
            } else {
                updateAudioButtonUI();
            }
        } else if (action === 'listen') {
            muted = false;
            localStorage.setItem('incluyelab.audio.muted', 'false');
            if (paused) {
                synth?.resume();
                paused = false;
                updateAudioButtonUI();
            } else {
                playSectionNarration();
            }
        }
    }

    // Clics directos
    document.addEventListener('click', event => {
        const trigger = event.target.closest('.floating-audio-trigger');
        if (trigger) {
            event.preventDefault();
            toggleAudioPanel();
            return;
        }

        const actionBtn = event.target.closest('.audio-btn-action');
        if (actionBtn) {
            event.preventDefault();
            handleAudioAction(actionBtn.dataset.audioAction);
            return;
        }

        const dialogAction = event.target.closest('#job-dialog [data-read-page], #job-dialog [data-read-pause], #job-dialog [data-read-stop]');
        if (dialogAction) {
            event.preventDefault();
            if (dialogAction.matches('[data-read-page]')) {
                muted = false;
                paused = false;
                const fullText = readAllOfferDetailText();
                stop();
                speak(fullText, true);
            } else if (dialogAction.matches('[data-read-pause]')) {
                if (paused) { synth?.resume(); paused = false; }
                else { synth?.pause(); paused = true; }
                updateAudioButtonUI();
            } else if (dialogAction.matches('[data-read-stop]')) {
                stop();
            }
            return;
        }

        const widget = event.target.closest('.floating-audio-widget');
        if (!widget) {
            const pagePanel = document.getElementById('floating-audio-panel');
            const dialogPanel = document.getElementById('dialog-audio-panel');
            if (pagePanel && !pagePanel.hidden) toggleAudioPanel(false);
            if (dialogPanel && !dialogPanel.hidden) toggleAudioPanel(false);
        }
    });

    // =========================================================================
    // APERTURA Y CIERRE DEL DETALLE DE LA OFERTA (MODAL)
    // =========================================================================
    let lastOpenDetailTrigger = null;

    document.addEventListener('click', event => {
        const trigger = event.target.closest('[data-detail], .offer-card');
        if (trigger && !trigger.closest('#job-dialog')) {
            const detailBtn = trigger.matches('[data-detail]') ? trigger : trigger.querySelector('[data-detail]');
            lastOpenDetailTrigger = detailBtn || trigger;
        }
    }, true);

    if (dialog) {
        const observer = new MutationObserver(() => {
            if (dialog.open) {
                setTimeout(() => {
                    // Al abrir el modal, enfocar el primer bloque de información (Puesto y empresa)
                    const blocks = getDialogInfoBlocks();
                    if (blocks.length) {
                        focusAndAnnounceDialogBlock(blocks[0]);
                    }
                }, 80);
            }
        });
        observer.observe(dialog, { attributes: true, attributeFilter: ['open'] });

        dialog.addEventListener('close', () => {
            stop();
            if (lastOpenDetailTrigger && document.body.contains(lastOpenDetailTrigger)) {
                setTimeout(() => {
                    focusAndAnnounce(lastOpenDetailTrigger);
                }, 60);
            }
        });
    }

    // =========================================================================
    // CANDIDATOS EXCLUSIVOS SEGÚN SECCIÓN ACTIVA
    // =========================================================================
    function getActiveCandidates() {
        // Caso 1: Panel flotante de audio abierto
        if (isPanelOpen()) {
            const inDialog = isDialogOpen();
            const panelId = inDialog ? 'dialog-audio-panel' : 'floating-audio-panel';
            const panel = document.getElementById(panelId);
            if (panel && !panel.hidden) {
                const buttons = all('.audio-btn-action', panel).filter(visible);
                if (buttons.length) return buttons;
            }
        }

        // Caso 2: Ventana de diálogo de oferta abierta (#job-dialog)
        if (isDialogOpen()) {
            return getDialogInfoBlocks();
        }

        // Caso 3: Sección Reportar un problema (soporte.jsp - DISTRIBUCIÓN VERTICAL)
        const soporteTitle = document.getElementById('soporte-title');
        if (soporteTitle && visible(soporteTitle)) {
            const soporteSelector = [
                '.topbar .nav a[data-keyboard-box]',
                '#soporte-title',
                '#correo',
                '.categoria-option-label',
                '#titulo',
                '#descripcion',
                '#btn-enviar-soporte',
                '.site-footer a[href*="orientacion"]',
                '.site-footer a[href*="soporte"]',
                '#floating-audio-trigger'
            ].join(', ');
            return all(soporteSelector).filter(visible);
        }

        // Caso 3b: Sección Conversar con la empresa (conversacion.jsp)
        const conversationPage = document.querySelector('.conversation-page, #form-conversacion');
        if (conversationPage && visible(conversationPage)) {
            const conversacionSelector = [
                '.topbar .nav a[data-keyboard-box]',
                '#btn-volver-postulaciones',
                '#conversacion-puesto-block',
                '#conversacion-intro-block',
                '#mensaje',
                '#btn-enviar',
                '.site-footer a[href*="orientacion"]',
                '.site-footer a[href*="soporte"]',
                '#floating-audio-trigger'
            ].join(', ');
            return all(conversacionSelector).filter(visible);
        }

        // Caso 4: Sección Perfil de empresa (empresa-publica.jsp)
        const companyProfileCard = document.getElementById('company-profile-card');
        if (companyProfileCard && visible(companyProfileCard)) {
            const empresaPublicaSelector = [
                '#btn-back-empresas',
                '#company-profile-card',
                '#btn-ver-ofertas-empresa',
                '#btn-sitio-oficial',
                '#company-offers',
                '.offer-grid .offer-card',
                '.offer-grid .offer-card [data-detail]',
                '.offer-grid .offer-card a.text-link',
                '.site-footer a[href*="orientacion"]',
                '.site-footer a[href*="soporte"]',
                '#floating-audio-trigger'
            ].join(', ');
            return all(empresaPublicaSelector).filter(visible);
        }

        // Caso 5: Sección "Mi panel" del postulante (postulante.jsp)
        const panelPostulanteTitle = document.getElementById('panel-postulante-title');
        if (panelPostulanteTitle && visible(panelPostulanteTitle)) {
            const postulanteSelector = [
                '.topbar .nav a[data-keyboard-box]',
                '#panel-postulante-title',
                '#btn-mi-perfil-cv',
                '#btn-buscar-empleo-panel',
                '#nav-mis-postulaciones',
                '#nav-notificaciones',
                '#btn-ver-carnet-conadis',
                '#btn-marcar-notificaciones',
                '#notificaciones .application-row',
                '#notificaciones .application-row button',
                '#postulaciones .application-row',
                '#postulaciones .candidate-inline-actions a',
                '#postulaciones .candidate-inline-actions button',
                '.site-footer a[href*="orientacion"]',
                '.site-footer a[href*="soporte"]',
                '#floating-audio-trigger'
            ].join(', ');
            return all(postulanteSelector).filter(visible);
        }

        // Caso 6: Página Iniciar sesión (login.jsp)
        const loginTitle = document.getElementById('login-title');
        if (loginTitle && visible(loginTitle)) {
            const loginSelector = [
                '#login-title',
                '#mensaje-verificacion-conadis',
                '#correo',
                '#contrasena',
                '.auth-form button[type="submit"]',
                '.auth-foot a',
                '.site-footer a[href*="orientacion"]',
                '.site-footer a[href*="soporte"]',
                '#floating-audio-trigger'
            ].join(', ');
            return all(loginSelector).filter(visible);
        }

        // Caso 7: Página Crear cuenta (registro.jsp - 3 pasos)
        const step3 = document.getElementById('step-3');
        if (step3 && visible(step3)) {
            const step3Selector = [
                '#register-title',
                '#rui',
                '#dropArea',
                '#consentimientoDatos',
                '#btnSubmit',
                '#step-3 button[type="submit"]',
                '.auth-foot a',
                '.site-footer a[href*="orientacion"]',
                '.site-footer a[href*="soporte"]',
                '#floating-audio-trigger'
            ].join(', ');
            return all(step3Selector).filter(visible);
        }

        const step2 = document.getElementById('step-2');
        if (step2 && visible(step2)) {
            const step2Selector = [
                '#register-title',
                '.otp-digit-input',
                '#btn-verificar-registro',
                '#btn-reenviar',
                '#step-2 button[type="submit"]',
                '.auth-foot a',
                '.site-footer a[href*="orientacion"]',
                '.site-footer a[href*="soporte"]',
                '#floating-audio-trigger'
            ].join(', ');
            return all(step2Selector).filter(visible);
        }

        const registerForm = document.getElementById('registerForm');
        if (registerForm) {
            const step1 = document.getElementById('step-1');
            if (step1 && visible(step1)) {
                const step1Selector = [
                    '#register-title',
                    '#rol',
                    '#nombre',
                    '#ruc',
                    '#correo',
                    '#contrasena',
                    '#confirmarContrasena',
                    '#btnNext',
                    '.auth-foot a',
                    '.site-footer a[href*="orientacion"]',
                    '.site-footer a[href*="soporte"]',
                    '#floating-audio-trigger'
                ].join(', ');
                return all(step1Selector).filter(visible);
            }
        }

        // Caso 8: Sección "Empresas" activa (#panel-empresas)
        const panelEmpresas = document.getElementById('panel-empresas');
        if (panelEmpresas && visible(panelEmpresas)) {
            const empresasSelector = [
                '.topbar .nav a[data-keyboard-box]',
                '#panel-empresas .section-heading a',
                '#panel-empresas .company-tile',
                '#panel-empresas .company-tile .company-main',
                '#panel-empresas .company-tile .company-official',
                '#panel-empresas .pagination-nav a',
                '.site-footer a[href*="orientacion"]',
                '.site-footer a[href*="soporte"]',
                '#floating-audio-trigger'
            ].join(', ');
            return all(empresasSelector).filter(visible);
        }

        // Caso 9: Sección "Te acompañamos" activa (#panel-orientacion)
        const panelOrientacion = document.getElementById('panel-orientacion');
        if (panelOrientacion && visible(panelOrientacion)) {
            const orientacionSelector = [
                '.topbar .nav a[data-keyboard-box]',
                '#panel-orientacion .section-heading',
                '#panel-orientacion .guidance-card',
                '#panel-orientacion .guidance-grid a',
                '#panel-orientacion .faq summary',
                '.site-footer a[href*="orientacion"]',
                '.site-footer a[href*="soporte"]',
                '#floating-audio-trigger'
            ].join(', ');
            return all(orientacionSelector).filter(visible);
        }

        // Caso 10: Sección "Buscar empleo" (con buscador, adaptaciones y lista de empresas por casillas)
        const buscarEmpleoSelector = [
            '.topbar .nav a[data-keyboard-box]',
            '#q',
            '#ubicacion',
            '#job-search button[type="submit"]',
            'fieldset input[name="adaptacion"][value="movilidad"]',
            'fieldset input[name="adaptacion"][value="visual"]',
            'fieldset input[name="adaptacion"][value="auditiva"]',
            '#company-checkbox-list input[name="empresa"]',
            '#clear-filters',
            '.offer-card',
            '.offer-card [data-detail]',
            '.pagination-nav a',
            '.site-footer a[href*="orientacion"]',
            '.site-footer a[href*="soporte"]',
            '#floating-audio-trigger'
        ].join(', ');
        return all(buscarEmpleoSelector).filter(visible);
    }

    // =========================================================================
    // NAVEGACIÓN ESPACIAL 2D CON RESPALDO DE FLUJO SECUENCIAL
    // =========================================================================
    function findNextCandidate(current, direction, candidates) {
        if (!candidates || candidates.length === 0) return null;

        if (!current || !candidates.includes(current)) {
            return (direction === 'Down' || direction === 'Right')
                ? candidates[0]
                : candidates[candidates.length - 1];
        }

        const currentIndex = candidates.indexOf(current);

        // Si es una lista estrictamente vertical (como el formulario de soporte o casillas de empresas), avanzar secuencialmente
        const soporteForm = document.getElementById('soporte-form');
        const isSoporteFormActive = soporteForm && soporteForm.contains(current);
        const isCompanyListActive = current.matches('#company-checkbox-list input[name="empresa"]');
        if (isSoporteFormActive || isCompanyListActive) {
            if (direction === 'Down' || direction === 'Right') {
                return candidates[(currentIndex + 1) % candidates.length];
            } else if (direction === 'Up' || direction === 'Left') {
                return candidates[(currentIndex - 1 + candidates.length) % candidates.length];
            }
        }

        // Búsqueda geométrica en la dirección solicitada
        const cRect = current.getBoundingClientRect();
        const cx = cRect.left + cRect.width / 2;
        const cy = cRect.top + cRect.height / 2;

        let bestElement = null;
        let minScore = Infinity;

        for (let i = 0; i < candidates.length; i++) {
            const cand = candidates[i];
            if (cand === current) continue;

            if (current.matches('[data-detail], .company-main, .company-official, .guidance-grid a, .candidate-inline-actions a, .candidate-inline-actions button')
                && cand.contains(current)) {
                continue;
            }

            const r = cand.getBoundingClientRect();
            const candX = r.left + r.width / 2;
            const candY = r.top + r.height / 2;

            let isEligible = false;
            let primaryDist = 0;
            let crossDist = 0;

            if (direction === 'Up') {
                if (candY < cy - 4 || r.bottom <= cRect.top + 2) {
                    isEligible = true;
                    primaryDist = Math.max(0, cRect.top - r.bottom) + Math.max(0, cy - candY) * 0.4;
                    const horizOverlap = Math.max(0, Math.min(cRect.right, r.right) - Math.max(cRect.left, r.left));
                    crossDist = horizOverlap > 0 ? 0 : ((r.right < cRect.left) ? (cRect.left - r.right) : (r.left - cRect.right));
                }
            } else if (direction === 'Down') {
                if (candY > cy + 4 || r.top >= cRect.bottom - 2) {
                    isEligible = true;
                    primaryDist = Math.max(0, r.top - cRect.bottom) + Math.max(0, candY - cy) * 0.4;
                    const horizOverlap = Math.max(0, Math.min(cRect.right, r.right) - Math.max(cRect.left, r.left));
                    crossDist = horizOverlap > 0 ? 0 : ((r.right < cRect.left) ? (cRect.left - r.right) : (r.left - cRect.right));
                }
            } else if (direction === 'Left') {
                if (candX < cx - 4 || r.right <= cRect.left + 2) {
                    isEligible = true;
                    primaryDist = Math.max(0, cRect.left - r.right) + Math.max(0, cx - candX) * 0.4;
                    const vertOverlap = Math.max(0, Math.min(cRect.bottom, r.bottom) - Math.max(cRect.top, r.top));
                    crossDist = vertOverlap > 0 ? 0 : ((r.bottom < cRect.top) ? (cRect.top - r.bottom) : (r.top - cRect.bottom));
                }
            } else if (direction === 'Right') {
                if (candX > cx + 4 || r.left >= cRect.right - 2) {
                    isEligible = true;
                    primaryDist = Math.max(0, r.left - cRect.right) + Math.max(0, candX - cx) * 0.4;
                    const vertOverlap = Math.max(0, Math.min(cRect.bottom, r.bottom) - Math.max(cRect.top, r.top));
                    crossDist = vertOverlap > 0 ? 0 : ((r.bottom < cRect.top) ? (cRect.top - r.bottom) : (r.top - cRect.bottom));
                }
            }

            if (isEligible) {
                const score = primaryDist + (crossDist * 2.2);
                if (score < minScore) {
                    minScore = score;
                    bestElement = cand;
                }
            }
        }

        if (bestElement) return bestElement;

        // Respaldo de flujo ordenado si no hay elemento estrictamente en ese cuadrante
        if (direction === 'Down' || direction === 'Right') {
            const nextIndex = (currentIndex + 1) % candidates.length;
            return candidates[nextIndex];
        } else if (direction === 'Up' || direction === 'Left') {
            const prevIndex = (currentIndex - 1 + candidates.length) % candidates.length;
            return candidates[prevIndex];
        }

        return null;
    }

    // =========================================================================
    // DETECTOR DE DOBLE MAYÚS (SHIFT) MEDIANTE KEYDOWN Y KEYUP
    // =========================================================================
    let shiftFirstReleaseTime = 0;
    let awaitingSecondShift = false;
    let shiftResetTimer = null;

    document.addEventListener('keydown', event => {
        if (event.key === 'Shift') {
            if (event.repeat) return;

            const now = Date.now();
            if (awaitingSecondShift && (now - shiftFirstReleaseTime <= 500)) {
                awaitingSecondShift = false;
                clearTimeout(shiftResetTimer);
                event.preventDefault();
                toggleAudioPanel();
                return;
            }
            return;
        }

        awaitingSecondShift = false;
        clearTimeout(shiftResetTimer);
    }, true);

    document.addEventListener('keyup', event => {
        if (event.key === 'Shift') {
            const now = Date.now();
            if (!awaitingSecondShift) {
                awaitingSecondShift = true;
                shiftFirstReleaseTime = now;
                clearTimeout(shiftResetTimer);
                shiftResetTimer = setTimeout(() => {
                    awaitingSecondShift = false;
                }, 500);
            }
        }
    }, true);

    // =========================================================================
    // CONTROLADOR GLOBAL DE TECLADO (FLECHAS, ENTER, RETROCESO, ESCAPE)
    // =========================================================================
    document.addEventListener('keydown', event => {
        // === CASO ESPECIAL: VENTANA "DETALLE DE LA OPORTUNIDAD" ABIERTA (#job-dialog) ===
        if (isDialogOpen()) {
            // Escape: cerrar ventana
            if (event.key === 'Escape') {
                event.preventDefault();
                dialog.close();
                return;
            }

            // Flechas Arriba y Abajo: navegar bloque a bloque y leer completamente
            if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
                event.preventDefault();
                const blocks = getDialogInfoBlocks();
                if (!blocks.length) return;

                const cur = document.activeElement;
                let curIndex = blocks.indexOf(cur);
                if (curIndex === -1) {
                    // Si el foco actual está dentro de un bloque o en un elemento hijo
                    curIndex = blocks.findIndex(b => b.contains(cur));
                }

                let nextIndex = 0;
                if (event.key === 'ArrowDown') {
                    if (curIndex === -1) {
                        nextIndex = 0;
                    } else if (curIndex < blocks.length - 1) {
                        nextIndex = curIndex + 1;
                    } else {
                        nextIndex = blocks.length - 1; // Permanece en el botón de postulación
                    }
                } else {
                    if (curIndex === -1) {
                        nextIndex = blocks.length - 1;
                    } else if (curIndex > 0) {
                        nextIndex = curIndex - 1;
                    } else {
                        nextIndex = 0;
                    }
                }

                focusAndAnnounceDialogBlock(blocks[nextIndex]);
                return;
            }

            // Flechas Izquierda y Derecha: navegar entre los controles interactivos de cabecera
            if (event.key === 'ArrowRight' || event.key === 'ArrowLeft') {
                event.preventDefault();
                const headerControls = all([
                    '#job-dialog [data-read-page]',
                    '#job-dialog [data-read-pause]',
                    '#job-dialog [data-read-stop]',
                    '#job-dialog [data-close-dialog]',
                    '#dialog-audio-trigger'
                ].join(', '), dialog).filter(visible);

                if (!headerControls.length) return;

                const cur = document.activeElement;
                let curIndex = headerControls.indexOf(cur);
                let nextIndex = 0;

                if (event.key === 'ArrowRight') {
                    nextIndex = (curIndex === -1) ? 0 : (curIndex + 1) % headerControls.length;
                } else {
                    nextIndex = (curIndex === -1) ? (headerControls.length - 1) : (curIndex - 1 + headerControls.length) % headerControls.length;
                }

                focusAndAnnounce(headerControls[nextIndex]);
                return;
            }

            // Enter dentro del modal: ejecutar acción real (postulación o controles)
            if (event.key === 'Enter') {
                const cur = document.activeElement;
                if (!cur) return;

                if (cur.matches('#btn-postular-detail, .detail-apply-btn, .detail-apply button')) {
                    // Si es el botón de postulación, no prevenir el submit nativo o ejecutar click real
                    return;
                }
                if (cur.matches('.detail-apply a')) {
                    event.preventDefault();
                    cur.click();
                    return;
                }
                if (cur.matches('#job-dialog [data-read-page]')) {
                    event.preventDefault();
                    muted = false;
                    paused = false;
                    const fullText = readAllOfferDetailText();
                    stop();
                    speak(fullText, true);
                    return;
                }
                if (cur.matches('#job-dialog [data-read-pause]')) {
                    event.preventDefault();
                    if (paused) { synth?.resume(); paused = false; }
                    else { synth?.pause(); paused = true; }
                    updateAudioButtonUI();
                    return;
                }
                if (cur.matches('#job-dialog [data-read-stop]')) {
                    event.preventDefault();
                    stop();
                    return;
                }
                if (cur.matches('#job-dialog [data-close-dialog]')) {
                    event.preventDefault();
                    dialog.close();
                    return;
                }
                if (cur.matches('#dialog-audio-trigger')) {
                    event.preventDefault();
                    toggleAudioPanel();
                    return;
                }
            }
        }

        // === CASO GENERAL (PÁGINAS NORMALES) ===

        // 1. Escape: salir del modo escritura o cerrar panel flotante
        if (event.key === 'Escape') {
            if (isPanelOpen()) {
                event.preventDefault();
                toggleAudioPanel(false);
                return;
            }
            if (isTypingMode) {
                event.preventDefault();
                isTypingMode = false;
                const cur = document.activeElement;
                if (cur && (cur.tagName === 'INPUT' || cur.tagName === 'TEXTAREA')) {
                    cur.blur();
                    focusAndAnnounce(cur);
                }
                return;
            }
            const cur = document.activeElement;
            if (cur && (cur.tagName === 'INPUT' || cur.tagName === 'TEXTAREA' || cur.tagName === 'SELECT')) {
                event.preventDefault();
                cur.blur();
                focusAndAnnounce(cur);
                return;
            }
            if (reading) stop();
            return;
        }

        // 2. Retroceso (Backspace): volver a página anterior, respetando campos de texto
        if (event.key === 'Backspace') {
            const target = event.target;
            const isEditing = isTypingMode || (target && (
                (target.tagName === 'INPUT' && ['text', 'search', 'email', 'password', 'tel', 'url', 'number'].includes(target.type)) ||
                target.tagName === 'TEXTAREA' ||
                target.isContentEditable
            ));

            if (!isEditing) {
                const step2 = document.getElementById('step-2');
                if (step2 && !step2.hidden && visible(step2) && typeof window.goToStep1 === 'function') {
                    event.preventDefault();
                    window.goToStep1();
                    return;
                }

                event.preventDefault();
                window.history.back();
                return;
            }
        }

        // 3. Enter: seleccionar o ejecutar
        if (event.key === 'Enter') {
            const cur = document.activeElement;
            if (!cur) return;

            // Botones del panel flotante de audífonos
            if (cur.matches('.audio-btn-action')) {
                event.preventDefault();
                handleAudioAction(cur.dataset.audioAction);
                return;
            }

            // Disparador del panel flotante
            if (cur.matches('.floating-audio-trigger')) {
                event.preventDefault();
                toggleAudioPanel();
                return;
            }

            // Opciones de categoría en Soporte Técnico (selección única con confirmación auditiva)
            if (cur.matches('.categoria-option-label') || cur.matches('input[name="categoria"]')) {
                event.preventDefault();
                const radio = cur.matches('input[type="radio"]') ? cur : cur.querySelector('input[type="radio"]');
                if (radio) {
                    radio.checked = true;
                    all('input[name="categoria"]').forEach(r => { if (r !== radio) r.checked = false; });
                    const catName = cur.dataset.categoryName || radio.closest('.categoria-option-label')?.dataset.categoryName || cur.closest('label')?.textContent.trim() || '';
                    speak(`${catName}, seleccionada`, false);
                    radio.dispatchEvent(new Event('change', { bubbles: true }));
                }
                return;
            }

            // Botón "Enviar" en Conversar con la empresa
            if (cur.id === 'btn-enviar') {
                event.preventDefault();
                const form = cur.form || document.getElementById('form-conversacion');
                const txt = document.getElementById('mensaje');
                if (txt && !txt.value.trim()) {
                    txt.reportValidity();
                    speak('Por favor, escribe un mensaje antes de enviar.', false);
                    return;
                }
                form?.submit();
                return;
            }

            // Botón "Volver a mis postulaciones" en Conversar con la empresa
            if (cur.id === 'btn-volver-postulaciones') {
                event.preventDefault();
                cur.click();
                return;
            }

            // Casilla de filtro de empresas: marcar/desmarcar con anuncio específico
            if (cur.matches('input[name="empresa"]')) {
                event.preventDefault();
                cur.checked = !cur.checked;
                const compName = cur.dataset.companyName || cur.closest('label')?.textContent.trim() || '';
                const announcement = cur.checked ? `${compName}, seleccionada` : `${compName}, desmarcada`;
                speak(announcement, false);
                cur.dispatchEvent(new Event('change', { bubbles: true }));
                return;
            }

            // Casillas de adaptaciones o consentimiento
            if (cur.matches('input[type="checkbox"]')) {
                event.preventDefault();
                cur.checked = !cur.checked;
                const label = getAuditoryLabel(cur);
                if (label) speak(label, false);
                cur.dispatchEvent(new Event('change', { bubbles: true }));
                return;
            }

            // Recuadro de carga de carnet CONADIS
            if (cur.matches('#dropArea')) {
                event.preventDefault();
                document.getElementById('carnetFoto')?.click();
                return;
            }

            // Selectores <select>
            if (cur.tagName === 'SELECT') {
                return;
            }

            // Campos de texto en formularios: Enter activa modo escritura
            if (cur.tagName === 'INPUT' || cur.tagName === 'TEXTAREA') {
                if (cur.type !== 'checkbox' && cur.type !== 'radio' && cur.type !== 'submit' && cur.type !== 'button') {
                    if (!isTypingMode) {
                        isTypingMode = true;
                        return;
                    }
                }
            }

            // Tarjetas completas de ofertas
            if (cur.matches('.offer-card')) {
                event.preventDefault();
                const detailBtn = cur.querySelector('[data-detail], .job-title');
                if (detailBtn) {
                    lastOpenDetailTrigger = detailBtn;
                    detailBtn.click();
                }
                return;
            }

            // Tarjetas de empresas
            if (cur.matches('.company-tile')) {
                event.preventDefault();
                const mainBtn = cur.querySelector('.company-main');
                mainBtn?.click();
                return;
            }

            // Tarjetas de orientación
            if (cur.matches('.guidance-card')) {
                event.preventDefault();
                const actionBtn = cur.querySelector('a');
                actionBtn?.click();
                return;
            }

            // Preguntas desplegables (FAQ)
            if (cur.tagName === 'SUMMARY') {
                event.preventDefault();
                const details = cur.closest('details');
                if (details) {
                    details.open = !details.open;
                    speak(details.open ? (cur.textContent.trim() + '. Desplegado') : (cur.textContent.trim() + '. Plegado'), false);
                }
                return;
            }

            if (cur.matches('[data-detail]')) {
                lastOpenDetailTrigger = cur;
            }
            return;
        }

        // 4. Flechas de dirección (← ↑ ↓ →)
        if (!['ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight'].includes(event.key)) return;
        if (event.altKey || event.ctrlKey || event.metaKey || event.shiftKey) return;

        // Mientras se escribe, las flechas funcionan normalmente para mover el cursor en el texto
        if (isTypingMode) {
            return;
        }

        const current = document.activeElement;
        const dir = event.key.replace('Arrow', '');

        const isTextInput = current && (
            (current.tagName === 'INPUT' && ['text', 'search', 'email', 'password', 'tel', 'url', 'number'].includes(current.type)) ||
            current.tagName === 'TEXTAREA'
        );
        if (isTextInput) {
            if (dir === 'Left' && (current.selectionStart !== 0 || current.selectionEnd !== 0)) return;
            if (dir === 'Right' && (current.selectionStart !== current.value.length || current.selectionEnd !== current.value.length)) return;
        }

        if (current && current.tagName === 'SELECT') {
            if (dir === 'Up' || dir === 'Down') return;
        }

        const candidates = getActiveCandidates();
        if (!candidates || candidates.length === 0) return;

        const nextEl = findNextCandidate(current, dir, candidates);
        if (nextEl) {
            event.preventDefault();
            focusAndAnnounce(nextEl);
        }
    });

    // =========================================================================
    // INICIALIZACIÓN DEL FOCO Y NARRACIONES AUTOMÁTICAS AL CARGAR LA PÁGINA
    // =========================================================================
    let pageInitialFocusDone = false;
    function checkInitialPageFocus() {
        if (pageInitialFocusDone) return;

        // 1. Aviso de verificación CONADIS en login
        const notice = document.getElementById('mensaje-verificacion-conadis');
        if (notice && visible(notice)) {
            pageInitialFocusDone = true;
            const msg = "Espere un momento, el carnet está siendo verificado.";
            setTimeout(() => {
                focusAndAnnounce(notice, msg);
            }, 350);
            return;
        }

        // 1b. Conversar con la empresa (conversacion.jsp) - lectura automática
        const convPage = document.querySelector('.conversation-page');
        if (convPage && visible(convPage)) {
            pageInitialFocusDone = true;
            const isContratado = convPage.dataset.contratado !== 'false';
            const msg = isContratado
                ? "Conversar con la empresa. Aquí podrás comunicarte directamente con la empresa que te ha contratado para coordinar tu incorporación laboral. Puedes escribir un mensaje en el campo correspondiente y seleccionar Enviar para comunicarte con tu empleador. También puedes regresar a tus postulaciones utilizando el botón Volver a mis postulaciones."
                : "Conversar con la empresa. Aquí podrás comunicarte directamente con la empresa para coordinar sobre tu postulación. Puedes escribir un mensaje en el campo correspondiente y seleccionar Enviar para comunicarte con la empresa. También puedes regresar a tus postulaciones utilizando el botón Volver a mis postulaciones.";
            setTimeout(() => {
                stop();
                const backBtn = document.getElementById('btn-volver-postulaciones') || convPage;
                focusAndAnnounce(backBtn, msg);
            }, 350);
            return;
        }

        // 2. Mi panel (Postulante) - lectura automática
        const panelPostulanteTitle = document.getElementById('panel-postulante-title');
        if (panelPostulanteTitle && visible(panelPostulanteTitle)) {
            pageInitialFocusDone = true;
            const msg = "Mi panel. Aquí encontrarás diferentes opciones para gestionar tu cuenta. Puedes ver y editar tu perfil, buscar oportunidades de empleo, consultar tu carnet CONADIS, revisar las notificaciones que recibes y ver tus postulaciones para conocer si han sido aprobadas, rechazadas o continúan pendientes.";
            setTimeout(() => {
                stop();
                focusAndAnnounce(panelPostulanteTitle, msg);
            }, 350);
            return;
        }

        // 3. Reportar incidencia (soporte.jsp) - lectura automática
        const soporteTitle = document.getElementById('soporte-title');
        if (soporteTitle && visible(soporteTitle)) {
            pageInitialFocusDone = true;
            const msg = "Reportar incidencia. En esta sección puedes informar sobre algún problema que hayas encontrado en nuestra plataforma. Para hacerlo, escribe tu correo electrónico, selecciona la categoría del problema, indica el motivo y escribe una descripción de lo sucedido. Cuando hayas completado todos los datos, selecciona Enviar reporte a Soporte Técnico.";
            setTimeout(() => {
                stop();
                focusAndAnnounce(soporteTitle, msg);
            }, 350);
            return;
        }

        // 4. Conocer empresa / Perfil de empresa (empresa-publica.jsp) - lectura automática
        const companyProfileCard = document.getElementById('company-profile-card');
        if (companyProfileCard && visible(companyProfileCard)) {
            pageInitialFocusDone = true;
            const msg = getCompanySpeech(companyProfileCard);
            setTimeout(() => {
                stop();
                focusAndAnnounce(companyProfileCard, msg);
            }, 350);
            return;
        }

        // 5. Título en Iniciar sesión
        const loginTitle = document.getElementById('login-title');
        if (loginTitle && visible(loginTitle)) {
            pageInitialFocusDone = true;
            setTimeout(() => {
                focusAndAnnounce(loginTitle);
            }, 350);
            return;
        }

        // 6. Título en Crear cuenta
        const registerTitle = document.getElementById('register-title');
        if (registerTitle && visible(registerTitle)) {
            pageInitialFocusDone = true;
            setTimeout(() => {
                focusAndAnnounce(registerTitle);
            }, 350);
            return;
        }

        // 7. En página principal: enfocar primer enlace del menú superior
        const firstNav = document.querySelector('.topbar .nav a[data-keyboard-box]');
        if (firstNav && visible(firstNav)) {
            pageInitialFocusDone = true;
            setTimeout(() => {
                focusAndAnnounce(firstNav);
            }, 350);
        }
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', checkInitialPageFocus);
    } else {
        checkInitialPageFocus();
    }

    // Manejo de activación del modo escritura por interacción de usuario
    document.addEventListener('input', () => { isTypingMode = true; });
    // Al cambiar el tipo de cuenta en el registro se anuncia la opción elegida.
    document.addEventListener('change', event => {
        if (event.target.id !== 'rol') return;
        const empresa = event.target.value === 'EMPRESA';
        speak(getAuditoryLabel(event.target) + (empresa
            ? '. Completa la razón social y el RUC.'
            : '. Después de verificar tu correo se pedirá el carnet CONADIS.'));
    });
    document.addEventListener('click', event => {
        const t = event.target;
        if (t && (t.tagName === 'INPUT' || t.tagName === 'TEXTAREA') && t.type !== 'checkbox' && t.type !== 'radio' && t.type !== 'button' && t.type !== 'submit') {
            isTypingMode = true;
        }
    });

    // =========================================================================
    // SINCRONIZACIÓN DE FOCO MANUAL O POR RATÓN (ANUNCIA ÚNICAMENTE EL ELEMENTO)
    // =========================================================================
    document.addEventListener('focusin', event => {
        const node = event.target;
        if (node.classList.contains('keyboard-nav-focus')) return;

        if (isDialogOpen()) {
            const blocks = getDialogInfoBlocks();
            if (blocks.includes(node)) {
                document.querySelectorAll('.keyboard-nav-focus').forEach(el => el.classList.remove('keyboard-nav-focus'));
                node.classList.add('keyboard-nav-focus');
                return;
            }
        }

        const candidates = getActiveCandidates();
        if (candidates.includes(node)) {
            document.querySelectorAll('.keyboard-nav-focus').forEach(el => el.classList.remove('keyboard-nav-focus'));
            node.classList.add('keyboard-nav-focus');
            const label = getAuditoryLabel(node);
            if (label && (node !== lastSpokenElement || label !== lastSpokenText)) {
                lastSpokenElement = node;
                speak(label, false);
            }
        }
    });

    document.addEventListener('focusout', event => {
        event.target.classList.remove('keyboard-nav-focus');
        if (event.target && (event.target.tagName === 'INPUT' || event.target.tagName === 'TEXTAREA')) {
            isTypingMode = false;
        }
    });

    document.addEventListener('close', event => { if (event.target.matches('dialog')) stop(); }, true);
    document.addEventListener('hidden.bs.modal', () => stop());
    window.addEventListener('pagehide', () => stop());
})();
