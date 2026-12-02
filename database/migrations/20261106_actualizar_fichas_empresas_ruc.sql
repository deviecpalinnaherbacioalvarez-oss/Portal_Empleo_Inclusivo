USE portal_empleo_inclusivo;

-- Desactivar temporalmente safe updates para permitir la actualizacion masiva
SET SQL_SAFE_UPDATES = 0;

-- 1. Microsoft Perú
UPDATE empresas 
SET ruc = '20254138577',
    razon_social = 'Microsoft Peru',
    sector = 'Tecnologia',
    anio_inicio = 1994,
    presentacion = 'Líder global en soluciones de tecnología, software, computación en la nube e inteligencia artificial. En el Perú, impulsamos la transformación digital con un firme compromiso hacia la accesibilidad e inclusión laboral de personas con discapacidad, adaptando puestos y promoviendo el talento diverso.',
    logros = 'Certificación como empresa con entornos de trabajo accesibles, uso de tecnologías inclusivas nativas (lectores de pantalla, subtítulos automáticos) y programas activos de mentoría para practicantes y profesionales con discapacidad.',
    sitio_oficial = 'https://www.microsoft.com/es-pe/',
    pais = 'Peru',
    estado_revision = 'aprobada'
WHERE id_empresa = 1;

-- 2. BCP
UPDATE empresas 
SET ruc = '20100047218',
    razon_social = 'BCP',
    sector = 'Banca y finanzas',
    anio_inicio = 1889,
    presentacion = 'La institución financiera líder del Perú con más de 135 años acompañando el desarrollo de millones de personas y empresas. Promovemos una cultura de equidad, donde la diversidad enriquece nuestra propuesta de valor hacia los clientes y colaboradores.',
    logros = 'Programa corporativo "BCP para Todos", adaptación ergonómica y tecnológica en agencias y sedes centrales, y reconocimiento ministerial por buenas prácticas de inserción de trabajadores con habilidades diferentes.',
    sitio_oficial = 'https://www.viabcp.com/',
    pais = 'Peru',
    estado_revision = 'aprobada'
WHERE id_empresa = 2;

-- 3. Interbank
UPDATE empresas 
SET ruc = '20100053455',
    razon_social = 'Interbank',
    sector = 'Banca y finanzas',
    anio_inicio = 1897,
    presentacion = 'Banco líder comprometido en hacer que los peruanos alcancen sus sueños hoy. Impulsamos un entorno laboral ágil, respetuoso e inclusivo, donde cada colaborador cuenta con las herramientas necesarias para potenciar su talento al máximo.',
    logros = 'Distintivo de Empresa Socialmente Responsable (ESR), canales de capacitación 100% accesibles y red de apoyo interno para personas con discapacidad auditiva y motora.',
    sitio_oficial = 'https://interbank.pe/',
    pais = 'Peru',
    estado_revision = 'aprobada'
WHERE id_empresa = 3;

-- 4. Alicorp
UPDATE empresas 
SET ruc = '20100055237',
    razon_social = 'Alicorp',
    sector = 'Consumo masivo',
    anio_inicio = 1956,
    presentacion = 'Compañía peruana líder en consumo masivo con operaciones en varios países de la región. Desarrollamos productos en alimentos, cuidado del hogar y nutrición animal bajo los más altos estándares de sostenibilidad e inclusión social.',
    logros = 'Políticas corporativas de igualdad de oportunidades, adecuación de infraestructura y accesibilidad física en plantas y centros logísticos, y programa integral de selección sin sesgos.',
    sitio_oficial = 'https://www.alicorp.com.pe/',
    pais = 'Peru',
    estado_revision = 'aprobada'
WHERE id_empresa = 4;

-- 5. Rímac Seguros
UPDATE empresas 
SET ruc = '20100041953',
    razon_social = 'Rimac Seguros',
    sector = 'Seguros y salud',
    anio_inicio = 1896,
    presentacion = 'La compañía de seguros más sólida y tradicional del país. Protegemos el bienestar, la salud y el futuro de las familias peruanas con un enfoque humano y una gestión centrada en la accesibilidad de servicios y oportunidades laborales.',
    logros = 'Reconocimiento como Empleador Inclusivo, cobertura de salud inclusiva para colaboradores y protocolos de accesibilidad para personas con discapacidad visual y motora.',
    sitio_oficial = 'https://www.rimac.com/',
    pais = 'Peru',
    estado_revision = 'aprobada'
WHERE id_empresa = 5;

-- 6. Entel Perú
UPDATE empresas 
SET ruc = '20543254798',
    razon_social = 'Entel Peru',
    sector = 'Telecomunicaciones',
    anio_inicio = 2014,
    presentacion = 'Operador de telecomunicaciones enfocado en conectar mejor a las personas y empresas. Impulsamos una transformación digital accesible que derriba barreras de comunicación para comunidades diversas en todo el territorio nacional.',
    logros = 'Plataformas de atención con intérpretes de lengua de señas, infraestructura digital inclusiva y equipo interdisciplinario con colaboradores con discapacidad sensorial.',
    sitio_oficial = 'https://www.entel.pe/',
    pais = 'Peru',
    estado_revision = 'aprobada'
WHERE id_empresa = 6;

-- 7. Sodimac Perú
UPDATE empresas 
SET ruc = '20389230724',
    razon_social = 'Sodimac Peru',
    sector = 'Retail y hogar',
    anio_inicio = 2004,
    presentacion = 'Cadena líder en retail y mejoramiento del hogar y construcción. Creemos en el trabajo en equipo inclusivo y en ofrecer oportunidades de empleo digno y seguro en todas nuestras tiendas y centros de distribución.',
    logros = 'Premio del Ministerio de Trabajo por inserción laboral de personas con discapacidad, tiendas con señalética accesible y puestos de atención con mobiliario ergonómico regulable.',
    sitio_oficial = 'https://www.sodimac.com.pe/',
    pais = 'Peru',
    estado_revision = 'aprobada'
WHERE id_empresa = 7;

-- 8. Inkafarma
UPDATE empresas 
SET ruc = '20100028698',
    razon_social = 'Inkafarma',
    sector = 'Salud y farmacia',
    anio_inicio = 1997,
    presentacion = 'La cadena de farmacias más grande y cercana del Perú, parte de InRetail. Comprometidos con llevar salud y bienestar con equidad y precios accesibles a todas las regiones del país.',
    logros = 'Incorporación de personal con discapacidad en áreas de almacén, logística y farmacia, y programa continuo de sensibilización y clima laboral inclusivo.',
    sitio_oficial = 'https://inkafarma.pe/',
    pais = 'Peru',
    estado_revision = 'aprobada'
WHERE id_empresa = 8;

-- 9. Yape
UPDATE empresas 
SET ruc = '20538888029',
    razon_social = 'Yape',
    sector = 'Fintech y tecnologia',
    anio_inicio = 2016,
    presentacion = 'La principal billetera digital y superapp del Perú con más de 15 millones de usuarios. Revolucionamos la inclusión financiera con soluciones ágiles, accesibles e innovadoras creadas por un equipo diverso y multidisciplinario.',
    logros = 'Diseño universal y soporte para lectores de pantalla en la app, cultura de trabajo flexible y remoto, y destacado en rankings de empresas tecnológicas innovadoras e inclusivas.',
    sitio_oficial = 'https://www.yape.com.pe/',
    pais = 'Peru',
    estado_revision = 'aprobada'
WHERE id_empresa = 9;

-- Reactivar safe updates
SET SQL_SAFE_UPDATES = 1;
