SET SQL_SAFE_UPDATES = 0;
CREATE DATABASE IF NOT EXISTS portal_empleo_inclusivo CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE portal_empleo_inclusivo;

CREATE TABLE IF NOT EXISTS usuarios (
    id_usuario INT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(170) NOT NULL,
    correo VARCHAR(150) NOT NULL UNIQUE,
    contrasena VARCHAR(100) NOT NULL,
    rol ENUM('ADMIN', 'POSTULANTE', 'EMPRESA', 'RECURSOS_HUMANOS', 'SOPORTE_TECNICO') NOT NULL,
    estado ENUM('activo', 'inactivo') NOT NULL DEFAULT 'activo',
    correo_verificado TINYINT(1) NOT NULL DEFAULT 1,
    intentos_fallidos TINYINT UNSIGNED NOT NULL DEFAULT 0,
    bloqueado_hasta DATETIME NULL,
    requiere_cambio_clave TINYINT(1) NOT NULL DEFAULT 0,
    clave_temporal_expira DATETIME NULL,
    motivo_bloqueo VARCHAR(500) NOT NULL DEFAULT '',
    fecha_registro DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

SET @sql=IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='usuarios' AND column_name='correo_verificado')=0, 'ALTER TABLE usuarios ADD COLUMN correo_verificado TINYINT(1) NOT NULL DEFAULT 1', 'SELECT 1');
PREPARE seguridad_stmt FROM @sql; EXECUTE seguridad_stmt; DEALLOCATE PREPARE seguridad_stmt;
SET @sql=IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='usuarios' AND column_name='intentos_fallidos')=0, 'ALTER TABLE usuarios ADD COLUMN intentos_fallidos TINYINT UNSIGNED NOT NULL DEFAULT 0', 'SELECT 1');
PREPARE seguridad_stmt FROM @sql; EXECUTE seguridad_stmt; DEALLOCATE PREPARE seguridad_stmt;
SET @sql=IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='usuarios' AND column_name='bloqueado_hasta')=0, 'ALTER TABLE usuarios ADD COLUMN bloqueado_hasta DATETIME NULL', 'SELECT 1');
PREPARE seguridad_stmt FROM @sql; EXECUTE seguridad_stmt; DEALLOCATE PREPARE seguridad_stmt;

CREATE TABLE IF NOT EXISTS empresas (
    id_empresa INT AUTO_INCREMENT PRIMARY KEY,
    id_usuario INT NOT NULL,
    razon_social VARCHAR(150) NOT NULL,
    ruc VARCHAR(11) NOT NULL,
    sector VARCHAR(100) NOT NULL,
    logo_url VARCHAR(255),
    sitio_oficial VARCHAR(500),
    pais VARCHAR(80) NOT NULL DEFAULT 'Peru',
    sello_inclusivo ENUM('Certificado', 'En revision', 'Pendiente') NOT NULL DEFAULT 'Pendiente',
    estado_revision ENUM('pendiente', 'aprobada', 'rechazada') NOT NULL DEFAULT 'pendiente',
    presentacion TEXT NULL,
    anio_inicio INT NULL,
    logros TEXT NULL,
    motivo_revision VARCHAR(1000) NOT NULL DEFAULT '',
    version_revision INT NOT NULL DEFAULT 0,
    fecha_revision DATETIME NULL,
    revisor_id INT NULL,
    FOREIGN KEY (id_usuario) REFERENCES usuarios(id_usuario)
);

SET @logo_col_exists := (
    SELECT COUNT(*)
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'empresas'
      AND column_name = 'logo_url'
);
SET @logo_col_sql := IF(@logo_col_exists = 0, 'ALTER TABLE empresas ADD COLUMN logo_url VARCHAR(255)', 'SELECT 1');
PREPARE logo_col_stmt FROM @logo_col_sql;
EXECUTE logo_col_stmt;
DEALLOCATE PREPARE logo_col_stmt;

CREATE TABLE IF NOT EXISTS perfiles_postulantes (
    id_perfil INT AUTO_INCREMENT PRIMARY KEY,
    id_usuario INT NOT NULL,
    dni VARCHAR(8),
    telefono VARCHAR(20),
    habilidades VARCHAR(255),
    tipo_discapacidad VARCHAR(120),
    id_discapacidad TINYINT UNSIGNED NULL,
    adaptacion_requerida VARCHAR(255),
    experiencia TEXT,
    FOREIGN KEY (id_usuario) REFERENCES usuarios(id_usuario)
);

CREATE TABLE IF NOT EXISTS ofertas (
    id_oferta INT AUTO_INCREMENT PRIMARY KEY,
    id_empresa INT NOT NULL,
    titulo VARCHAR(150) NOT NULL,
    modalidad VARCHAR(80) NOT NULL,
    ubicacion VARCHAR(120) NOT NULL,
    adaptaciones VARCHAR(255) NOT NULL,
    descripcion TEXT NOT NULL,
    salario DECIMAL(10,2) NOT NULL DEFAULT 0,
    estado ENUM('activa', 'cerrada') NOT NULL DEFAULT 'activa',
    fecha_publicacion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (id_empresa) REFERENCES empresas(id_empresa)
);

CREATE TABLE IF NOT EXISTS postulaciones (
    id_postulacion INT AUTO_INCREMENT PRIMARY KEY,
    id_usuario INT NOT NULL,
    id_oferta INT NOT NULL,
    estado ENUM('pendiente', 'en revision', 'aceptado', 'contratado', 'rechazado') NOT NULL DEFAULT 'pendiente',
    fecha_postulacion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_postulacion_usuario_oferta (id_usuario, id_oferta),
    FOREIGN KEY (id_usuario) REFERENCES usuarios(id_usuario),
    FOREIGN KEY (id_oferta) REFERENCES ofertas(id_oferta)
);

CREATE TABLE IF NOT EXISTS mensajes_postulacion (
    id_mensaje BIGINT AUTO_INCREMENT PRIMARY KEY,
    id_postulacion INT NOT NULL,
    id_remitente INT NOT NULL,
    mensaje VARCHAR(2000) NOT NULL,
    leido TINYINT(1) NOT NULL DEFAULT 0,
    fecha_creacion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_mensaje_postulacion FOREIGN KEY(id_postulacion) REFERENCES postulaciones(id_postulacion) ON DELETE CASCADE,
    CONSTRAINT fk_mensaje_remitente FOREIGN KEY(id_remitente) REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    INDEX idx_mensaje_hilo(id_postulacion,id_mensaje),
    INDEX idx_mensaje_no_leido(id_postulacion,leido,id_remitente)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT IGNORE INTO usuarios(id_usuario, nombre, correo, contrasena, rol) VALUES
(1, 'Administrador Principal', 'admin@incluyelab.pe', 'pbkdf2$600000$IwZBErhX0kAKCy7LdkBV2A==$HCvHUmFfqBBRjbAiLtvExVNXbF5ocyVs1bXb2qU3FII=', 'ADMIN'),
(2, 'Microsoft (cuenta demo)', 'empresa@incluyelab.pe', 'pbkdf2$600000$Tspz0sAvmTpVb42Nw1G/3A==$3UYhUqsqgEcMjzgzuFQ3kmWwWtoxMGPjl3DWFXLaLQ0=', 'EMPRESA'),
(3, 'Sofia Ramirez', 'sofia@correo.com', 'pbkdf2$600000$LF7QAuI/G8bzb/wzRwp5GQ==$8r8TXXMdU5RhQnIb8pv0vQcSh5D1jiyU6Jq67/imdpY=', 'POSTULANTE'),
(4, 'Luis Torres', 'luis@correo.com', 'pbkdf2$600000$tvVso/TgcAPdQSrzgIP+IA==$lLAJTbZ1rPg9wwJQIyVUYk3opNdaltMKIhAzC6hHov4=', 'POSTULANTE'),
(5, 'Banco de Credito del Peru', 'talento@bcp.com.pe', 'pbkdf2$600000$iykm0SperUnojw0Bb41s5Q==$mwj7n0KdxT1VD4eKbI1BXdytfawUzkm+9s3qwU7pQ88=', 'EMPRESA'),
(6, 'Interbank', 'empleos@interbank.pe', 'pbkdf2$600000$koqscHv6dRkb6kv62WHimw==$g0KdR3S81Sp/Qa33A4aWZPXxfhK4RF+r1kQoUb2CVfk=', 'EMPRESA'),
(7, 'Alicorp', 'personas@alicorp.com.pe', 'pbkdf2$600000$fr0IERvBvAMF9oBPhROCGA==$bnmWDzu3CU3Bst4EAlGD4lOzPSrvThDms0Bed+Dal8o=', 'EMPRESA'),
(8, 'Rimac Seguros', 'inclusion@rimac.com', 'pbkdf2$600000$LL4u/ASmDThktht39xC/Kw==$li+li+bv1qcwG/s36T2Wd4vlRwI6HGdh8jWM3/AVzP8=', 'EMPRESA'),
(9, 'Entel Peru', 'talento@entel.pe', 'pbkdf2$600000$+3tNEFXqHyNunQkZbgph1w==$IaOkajBx2fAmxEwr7kFSl+oaYc+N3K+ihjgkwrVM6uQ=', 'EMPRESA'),
(10, 'Sodimac Peru', 'empleos@sodimac.com.pe', 'pbkdf2$600000$YY2n8EuhFGYZfblEdpMkQQ==$ogN5r4X68sZzNWOPD6vGpsn6vYrfQHC5kCfnwTUQYSk=', 'EMPRESA'),
(11, 'Inkafarma', 'trabaja@inkafarma.pe', 'pbkdf2$600000$8B7IQyEyTDLmKiNv0ev1hA==$BYR7sTmY7OXcRs/Lx1YofFYELHMKvsrW9zgOCT3MsEU=', 'EMPRESA'),
(12, 'Yape', 'talento@yape.com.pe', 'pbkdf2$600000$549MUl5NyviNeX+do7ZkGw==$ZWkEFP9XumOumH6sBfkGAtM7glaGq//eD+YcBobgEhs=', 'EMPRESA');

INSERT IGNORE INTO empresas(id_empresa, id_usuario, razon_social, ruc, sector, logo_url, sello_inclusivo) VALUES
(1, 2, 'Microsoft Peru', '20254138577', 'Tecnologia', 'assets/logos/microsoft.png', 'Pendiente'),
(2, 5, 'BCP', '20100047218', 'Banca', 'https://logo.clearbit.com/bcp.com.pe', 'Certificado'),
(3, 6, 'Interbank', '20100053455', 'Banca', 'https://logo.clearbit.com/interbank.pe', 'Certificado'),
(4, 7, 'Alicorp', '20100055237', 'Consumo masivo', 'https://logo.clearbit.com/alicorp.com.pe', 'En revision'),
(5, 8, 'Rimac Seguros', '20100041953', 'Seguros', 'https://logo.clearbit.com/rimac.com', 'Certificado'),
(6, 9, 'Entel Peru', '20543254798', 'Telecomunicaciones', 'https://logo.clearbit.com/entel.pe', 'En revision'),
(7, 10, 'Sodimac Peru', '20389230724', 'Retail', 'https://logo.clearbit.com/sodimac.com.pe', 'Certificado'),
(8, 11, 'Inkafarma', '20100028698', 'Salud y retail', 'https://logo.clearbit.com/inkafarma.pe', 'Certificado'),
(9, 12, 'Yape', '20538888029', 'Fintech', 'https://logo.clearbit.com/yape.com.pe', 'Certificado');

UPDATE empresas SET logo_url='https://logo.clearbit.com/bcp.com.pe' WHERE razon_social='BCP' AND (logo_url IS NULL OR logo_url='');
UPDATE empresas SET logo_url='https://logo.clearbit.com/interbank.pe' WHERE razon_social='Interbank' AND (logo_url IS NULL OR logo_url='');
UPDATE empresas SET logo_url='https://logo.clearbit.com/alicorp.com.pe' WHERE razon_social='Alicorp' AND (logo_url IS NULL OR logo_url='');
UPDATE empresas SET logo_url='https://logo.clearbit.com/rimac.com' WHERE razon_social='Rimac Seguros' AND (logo_url IS NULL OR logo_url='');
UPDATE empresas SET logo_url=CASE razon_social WHEN 'Microsoft Peru' THEN 'assets/logos/microsoft.png' WHEN 'BCP' THEN 'assets/logos/bcp.svg' WHEN 'Interbank' THEN 'assets/logos/interbank.svg' WHEN 'Alicorp' THEN 'assets/logos/alicorp.png' WHEN 'Rimac Seguros' THEN 'assets/logos/rimac.png' WHEN 'Entel Peru' THEN 'assets/logos/entel.webp' WHEN 'Sodimac Peru' THEN 'assets/logos/sodimac.png' WHEN 'Inkafarma' THEN 'assets/logos/inkafarma.png' WHEN 'Yape' THEN 'assets/logos/yape.png' ELSE logo_url END, sitio_oficial=CASE razon_social WHEN 'Microsoft Peru' THEN 'https://www.microsoft.com/es-pe/' WHEN 'BCP' THEN 'https://www.viabcp.com/' WHEN 'Interbank' THEN 'https://interbank.pe/' WHEN 'Alicorp' THEN 'https://www.alicorp.com.pe/' WHEN 'Rimac Seguros' THEN 'https://www.rimac.com/' WHEN 'Entel Peru' THEN 'https://www.entel.pe/' WHEN 'Sodimac Peru' THEN 'https://www.sodimac.com.pe/' WHEN 'Inkafarma' THEN 'https://inkafarma.pe/' WHEN 'Yape' THEN 'https://www.yape.com.pe/' ELSE sitio_oficial END, pais=CASE WHEN razon_social='Microsoft Peru' THEN 'Peru' ELSE pais END WHERE razon_social IN ('Microsoft Peru','BCP','Interbank','Alicorp','Rimac Seguros','Entel Peru','Sodimac Peru','Inkafarma','Yape');

UPDATE empresas SET anio_inicio=CASE razon_social WHEN 'Microsoft Peru' THEN 1994 WHEN 'BCP' THEN 1889 WHEN 'Interbank' THEN 1897 WHEN 'Alicorp' THEN 1956 WHEN 'Rimac Seguros' THEN 1896 WHEN 'Entel Peru' THEN 2014 WHEN 'Sodimac Peru' THEN 2004 WHEN 'Inkafarma' THEN 1997 WHEN 'Yape' THEN 2016 ELSE anio_inicio END,
presentacion=CASE razon_social
WHEN 'Microsoft Peru' THEN 'Líder global en soluciones de tecnología, software, computación en la nube e inteligencia artificial. En el Perú, impulsamos la transformación digital con un firme compromiso hacia la accesibilidad e inclusión laboral de personas con discapacidad, adaptando puestos y promoviendo el talento diverso.'
WHEN 'BCP' THEN 'La institución financiera líder del Perú con más de 135 años acompañando el desarrollo de millones de personas y empresas. Promovemos una cultura de equidad, donde la diversidad enriquece nuestra propuesta de valor hacia los clientes y colaboradores.'
WHEN 'Interbank' THEN 'Banco líder comprometido en hacer que los peruanos alcancen sus sueños hoy. Impulsamos un entorno laboral ágil, respetuoso e inclusivo, donde cada colaborador cuenta con las herramientas necesarias para potenciar su talento al máximo.'
WHEN 'Alicorp' THEN 'Compañía peruana líder en consumo masivo con operaciones en varios países de la región. Desarrollamos productos en alimentos, cuidado del hogar y nutrición animal bajo los más altos estándares de sostenibilidad e inclusión social.'
WHEN 'Rimac Seguros' THEN 'La compañía de seguros más sólida y tradicional del país. Protegemos el bienestar, la salud y el futuro de las familias peruanas con un enfoque humano y una gestión centrada en la accesibilidad de servicios y oportunidades laborales.'
WHEN 'Entel Peru' THEN 'Operador de telecomunicaciones enfocado en conectar mejor a las personas y empresas. Impulsamos una transformación digital accesible que derriba barreras de comunicación para comunidades diversas en todo el territorio nacional.'
WHEN 'Sodimac Peru' THEN 'Cadena líder en retail y mejoramiento del hogar y construcción. Creemos en el trabajo en equipo inclusivo y en ofrecer oportunidades de empleo digno y seguro en todas nuestras tiendas y centros de distribución.'
WHEN 'Inkafarma' THEN 'La cadena de farmacias más grande y cercana del Perú, parte de InRetail. Comprometidos con llevar salud y bienestar con equidad y precios accesibles a todas las regiones del país.'
WHEN 'Yape' THEN 'La principal billetera digital y superapp del Perú con más de 15 millones de usuarios. Revolucionamos la inclusión financiera con soluciones ágiles, accesibles e innovadoras creadas por un equipo diverso y multidisciplinario.'
ELSE presentacion END,
logros=CASE razon_social
WHEN 'Microsoft Peru' THEN 'Certificación como empresa con entornos de trabajo accesibles, uso de tecnologías inclusivas nativas (lectores de pantalla, subtítulos automáticos) y programas activos de mentoría para practicantes y profesionales con discapacidad.'
WHEN 'BCP' THEN 'Programa corporativo "BCP para Todos", adaptación ergonómica y tecnológica en agencias y sedes centrales, y reconocimiento ministerial por buenas prácticas de inserción de trabajadores con habilidades diferentes.'
WHEN 'Interbank' THEN 'Distintivo de Empresa Socialmente Responsable (ESR), canales de capacitación 100% accesibles y red de apoyo interno para personas con discapacidad auditiva y motora.'
WHEN 'Alicorp' THEN 'Políticas corporativas de igualdad de oportunidades, adecuación de infraestructura y accesibilidad física en plantas y centros logísticos, y programa integral de selección sin sesgos.'
WHEN 'Rimac Seguros' THEN 'Reconocimiento como Empleador Inclusivo, cobertura de salud inclusiva para colaboradores y protocolos de accesibilidad para personas con discapacidad visual y motora.'
WHEN 'Entel Peru' THEN 'Plataformas de atención con intérpretes de lengua de señas, infraestructura digital inclusiva y equipo interdisciplinario con colaboradores con discapacidad sensorial.'
WHEN 'Sodimac Peru' THEN 'Premio del Ministerio de Trabajo por inserción laboral de personas con discapacidad, tiendas con señalética accesible y puestos de atención con mobiliario ergonómico regulable.'
WHEN 'Inkafarma' THEN 'Incorporación de personal con discapacidad en áreas de almacén, logística y farmacia, y programa continuo de sensibilización y clima laboral inclusivo.'
WHEN 'Yape' THEN 'Diseño universal y soporte para lectores de pantalla en la app, cultura de trabajo flexible y remoto, y destacado en rankings de empresas tecnológicas innovadoras e inclusivas.'
ELSE logros END,
estado_revision='aprobada'
WHERE razon_social IN ('Microsoft Peru','BCP','Interbank','Alicorp','Rimac Seguros','Entel Peru','Sodimac Peru','Inkafarma','Yape');

INSERT IGNORE INTO perfiles_postulantes(id_perfil, id_usuario, dni, telefono, habilidades, tipo_discapacidad, adaptacion_requerida, experiencia) VALUES
(1, 3, '70568033', '999111222', 'Atencion al cliente, Excel, soporte remoto', '', 'Acceso con rampa y horario flexible', 'Experiencia en soporte administrativo.'),
(2, 4, '45687643', '988777666', 'Diseno grafico, redes sociales, redaccion', '', 'Compatibilidad con lector de pantalla', 'Practicas en comunicacion digital.');

INSERT IGNORE INTO ofertas(id_oferta, id_empresa, titulo, modalidad, ubicacion, adaptaciones, descripcion, salario) VALUES
(1, 1, 'Asistente de soporte remoto', 'Remoto', 'Lima', 'Horario flexible, lector de pantalla, reuniones grabadas', '## Acerca del empleo\nMicrosoft busca una persona orientada al servicio para brindar soporte remoto accesible.\n## Funciones principales\n- Atender solicitudes mediante la mesa de ayuda.\n- Diagnosticar problemas de Windows, Microsoft 365 y conectividad.\n- Documentar soluciones y escalar incidentes complejos.\n## Formación\nEstudios técnicos o universitarios en Sistemas, Informática o Redes.\n## Experiencia\nSeis meses en soporte técnico o atención de incidencias.\n## Conocimientos técnicos\n- Windows 10 y 11, Microsoft 365 y configuración de periféricos.\n- Redes, acceso remoto y seguridad digital básica.\n## Condiciones laborales\n- Modalidad remota desde Lima.\n- Jornada de lunes a viernes con horario flexible.', 1800.00),
(2, 1, 'Auxiliar administrativo inclusivo', 'Presencial accesible', 'San Juan de Lurigancho', 'Rampa, ascensor, escritorio ergonomico', '## Acerca del empleo\nApoyo administrativo para organizar documentación y solicitudes internas.\n## Funciones principales\n- Registrar, digitalizar y archivar documentos.\n- Actualizar bases de datos y reportes sencillos.\n- Coordinar reuniones y consultas internas.\n## Formación\nEstudios en Administración, Contabilidad o Gestión Documental.\n## Experiencia\nSeis meses en labores administrativas o archivo.\n## Conocimientos técnicos\n- Word, Excel y correo electrónico.\n- Organización de archivos físicos y digitales.\n## Condiciones laborales\n- Presencial en San Juan de Lurigancho.\n- Rampa, ascensor y escritorio ergonómico.', 1500.00),
(3, 1, 'Analista junior de datos', 'Hibrido', 'Lima Centro', 'Capacitacion inicial, mentor asignado, herramientas accesibles', '## Acerca del empleo\nTransformar información operativa en reportes útiles para la toma de decisiones.\n## Funciones principales\n- Limpiar y validar bases de datos.\n- Elaborar reportes, tableros e indicadores.\n- Documentar fuentes y reglas del análisis.\n## Formación\nSistemas, Estadística, Ingeniería Industrial, Economía o afines.\n## Experiencia\nUn año en análisis de datos o reportería.\n## Conocimientos técnicos\n- Excel, SQL y Power BI.\n- Calidad y protección de datos.\n## Condiciones laborales\n- Modalidad híbrida en Lima Centro.\n- Mentor y herramientas accesibles.', 2200.00),
(4, 2, 'Asistente de experiencia al cliente inclusivo', 'Hibrido', 'Lima, Peru', 'Lector de pantalla, horario flexible, reuniones con subtitulos', '## Acerca del empleo\nBCP busca acompañar a clientes por canales digitales accesibles.\n## Funciones principales\n- Atender consultas por chat, correo y teléfono.\n- Orientar sobre productos y operaciones seguras.\n- Registrar y seguir solicitudes hasta su solución.\n## Formación\nAdministración, Comunicaciones, Marketing, Banca o afines.\n## Experiencia\nUn año en atención al cliente o canales digitales.\n## Conocimientos técnicos\n- CRM, Microsoft Office y protección de datos.\n## Condiciones laborales\n- Modalidad híbrida en Lima.\n- Lector de pantalla, subtítulos y flexibilidad coordinada.', 2400.00),
(5, 3, 'Practicante de tecnologia accesible', 'Hibrido', 'San Isidro, Lima', 'Mentor asignado, laptop adaptada, espacios sin barreras', '## Acerca del empleo\nPráctica para participar en tecnología y accesibilidad digital.\n## Funciones principales\n- Ejecutar pruebas funcionales y de accesibilidad.\n- Registrar incidencias con pasos y evidencias.\n- Apoyar en documentación y seguimiento de mejoras.\n## Formación\nEstudiante desde sexto ciclo de Sistemas, Software o Informática.\n## Experiencia\nNo se requiere experiencia; se valoran proyectos académicos.\n## Conocimientos técnicos\n- HTML, CSS, JavaScript y pruebas de software.\n- Accesibilidad WCAG y Git básico.\n## Condiciones laborales\n- Práctica híbrida en San Isidro.\n- Laptop adaptada y mentor asignado.', 1800.00),
(6, 4, 'Analista de datos junior', 'Remoto', 'Peru', 'Trabajo remoto, comunicacion escrita, pausas sensoriales', '## Acerca del empleo\nAlicorp busca analizar información comercial y operativa.\n## Funciones principales\n- Consolidar información de ventas.\n- Elaborar tableros y reportes automáticos.\n- Verificar datos y comunicar hallazgos.\n## Formación\nEstadística, Sistemas, Ingeniería Industrial, Economía o afines.\n## Experiencia\nUn año en análisis o inteligencia de negocios.\n## Conocimientos técnicos\n- SQL, Excel avanzado y Power BI.\n- Deseable Python.\n## Condiciones laborales\n- Trabajo remoto desde Perú.\n- Pausas coordinadas y comunicación escrita.', 2600.00),
(7, 5, 'Ejecutivo de soporte administrativo', 'Presencial accesible', 'Miraflores, Lima', 'Ascensor, rutas accesibles, interprete LS previa coordinacion', '## Acerca del empleo\nRímac requiere soporte para expedientes y solicitudes internas.\n## Funciones principales\n- Revisar, registrar y archivar documentación.\n- Actualizar estados de solicitudes.\n- Coordinar atenciones y reportes de seguimiento.\n## Formación\nAdministración, Seguros, Contabilidad o afines.\n## Experiencia\nUn año en gestión documental u operaciones.\n## Conocimientos técnicos\n- Excel, Microsoft 365 y sistemas de gestión.\n## Condiciones laborales\n- Presencial en Miraflores, de lunes a viernes.\n- Ascensor, rutas accesibles e intérprete de LSP coordinado.', 2300.00),
(8, 6, 'Asesor de atencion digital', 'Remoto', 'Lima y provincias', 'Software lector, capacitacion inclusiva, horario flexible', '## Acerca del empleo\nEntel busca resolver consultas mediante canales digitales accesibles.\n## Funciones principales\n- Atender por chat, correo y redes sociales.\n- Resolver consultas de servicios y facturación.\n- Registrar y escalar incidencias técnicas.\n## Formación\nComunicaciones, Administración, Sistemas o afines.\n## Experiencia\nSeis meses en atención, soporte o contact center.\n## Conocimientos técnicos\n- CRM, ofimática y comunicación digital.\n- Telefonía móvil e internet básico.\n## Condiciones laborales\n- Remoto para Lima y provincias.\n- Horarios rotativos, pausas activas y software lector.', 1900.00),
(9, 7, 'Auxiliar de tienda con accesibilidad', 'Presencial accesible', 'Ate, Lima', 'Rampas, senalizacion clara, acompanamiento inicial', '## Acerca del empleo\nSodimac incorpora apoyo para la operación de tienda y orientación al cliente.\n## Funciones principales\n- Reponer y ordenar mercadería liviana.\n- Verificar precios y disponibilidad.\n- Orientar a clientes y mantener rutas seguras.\n## Formación\nSecundaria completa; se valoran estudios técnicos.\n## Experiencia\nNo indispensable; se valora tienda, almacén o atención.\n## Conocimientos técnicos\n- Atención al cliente e inventario básico.\n## Condiciones laborales\n- Presencial en Ate con turnos rotativos.\n- Rampas, señalización y acompañamiento inicial.', 1600.00),
(10, 8, 'Asistente de operaciones farmaceuticas', 'Hibrido', 'Lima Norte', 'Entorno guiado, capacitacion por pasos, comunicacion visual', '## Acerca del empleo\nInkafarma busca apoyo para información operativa de establecimientos.\n## Funciones principales\n- Actualizar controles de inventario y operación.\n- Registrar incidencias y dar seguimiento.\n- Preparar reportes y validar documentos.\n## Formación\nAdministración, Farmacia, Ingeniería Industrial o afines.\n## Experiencia\nSeis meses en operaciones, inventarios o soporte.\n## Conocimientos técnicos\n- Excel y sistemas de registro.\n- Inventario, trazabilidad y organización documental.\n## Condiciones laborales\n- Modalidad híbrida en Lima Norte.\n- Capacitación paso a paso y comunicación visual.', 1700.00),
(11, 9, 'Analista junior de producto digital', 'Hibrido', 'La Molina, Lima', 'Subtitulos, lector de pantalla, reuniones grabadas', '## Acerca del empleo\nYape busca apoyar la evolución de productos digitales y la experiencia de usuario.\n## Funciones principales\n- Seguir el backlog y entregables del producto.\n- Analizar indicadores y preparar reportes.\n- Ejecutar pruebas y documentar resultados.\n## Formación\nSistemas, Ingeniería Industrial, Administración, Diseño o afines.\n## Experiencia\nUn año en producto digital, proyectos o experiencia de usuario.\n## Conocimientos técnicos\n- Metodologías ágiles, Jira y SQL básico.\n- Analítica digital y pruebas funcionales.\n## Condiciones laborales\n- Modalidad híbrida en La Molina.\n- Subtítulos, grabaciones y lector de pantalla.', 2800.00);

INSERT IGNORE INTO postulaciones(id_postulacion, id_usuario, id_oferta, estado) VALUES
(1, 3, 1, 'pendiente'),
(2, 4, 3, 'en revision');

-- Non-destructive migration: explicit support declarations for phase 1.
USE portal_empleo_inclusivo;
SET @existe_apoyos = (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema=DATABASE() AND table_name='ofertas' AND column_name='apoyos');
SET @sql_apoyos = IF(@existe_apoyos=0,
    'ALTER TABLE ofertas ADD COLUMN apoyos VARCHAR(512) NOT NULL DEFAULT ''''',
    'SELECT 1');
PREPARE stmt_apoyos FROM @sql_apoyos;
EXECUTE stmt_apoyos;
DEALLOCATE PREPARE stmt_apoyos;

-- Only annotate the original demonstration text, not arbitrary offers.
-- Exact matches avoid inventing support for user-authored or edited content.
UPDATE ofertas SET apoyos=CASE adaptaciones
    WHEN 'Horario flexible, lector de pantalla, reuniones grabadas' THEN 'lector,flexible'
    WHEN 'Rampa, ascensor, escritorio ergonomico' THEN 'rampas,ascensores'
    WHEN 'Lector de pantalla, horario flexible, reuniones con subtitulos' THEN 'lector,subtitulos,flexible'
    WHEN 'Trabajo remoto, comunicacion escrita, pausas sensoriales' THEN 'escrita'
    WHEN 'Ascensor, rutas accesibles, interprete LS previa coordinacion' THEN 'ascensores'
    WHEN 'Software lector, capacitacion inclusiva, horario flexible' THEN 'lector,flexible'
    WHEN 'Rampas, senalizacion clara, acompanamiento inicial' THEN 'rampas'
    WHEN 'Subtitulos, lector de pantalla, reuniones grabadas' THEN 'lector,subtitulos'
    ELSE apoyos END
WHERE apoyos='' AND @existe_apoyos=0;

-- Non-destructive and repeatable. Existing demo records retain visibility.
USE portal_empleo_inclusivo;
SET @missing=(SELECT COUNT(*)=0 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='empresas' AND column_name='estado_revision');
SET @ddl=IF(@missing, 'ALTER TABLE empresas ADD COLUMN estado_revision ENUM(''pendiente'',''aprobada'',''rechazada'') NOT NULL DEFAULT ''pendiente''', 'SELECT 1');
PREPARE migration FROM @ddl;
EXECUTE migration;
DEALLOCATE PREPARE migration;

-- Perfil profesional y seguimiento de postulaciones (2026-10-18).
SET @sql = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='perfiles_postulantes' AND column_name='titular')=0,
 'ALTER TABLE perfiles_postulantes ADD COLUMN titular VARCHAR(160) NOT NULL DEFAULT '''', ADD COLUMN ubicacion VARCHAR(120) NOT NULL DEFAULT '''', ADD COLUMN acerca_de TEXT NULL, ADD COLUMN foto_url VARCHAR(255) NOT NULL DEFAULT '''', ADD COLUMN cv_nombre VARCHAR(255) NOT NULL DEFAULT '''', ADD COLUMN cv_archivo VARCHAR(255) NOT NULL DEFAULT '''', ADD COLUMN cv_actualizado DATETIME NULL', 'SELECT 1');
PREPARE perfil_stmt FROM @sql; EXECUTE perfil_stmt; DEALLOCATE PREPARE perfil_stmt;
SET @sql = IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='perfiles_postulantes' AND index_name='uq_perfil_usuario')=0, 'ALTER TABLE perfiles_postulantes ADD UNIQUE KEY uq_perfil_usuario(id_usuario)', 'SELECT 1');
PREPARE perfil_stmt FROM @sql; EXECUTE perfil_stmt; DEALLOCATE PREPARE perfil_stmt;
CREATE TABLE IF NOT EXISTS experiencias_postulante (id_experiencia INT AUTO_INCREMENT PRIMARY KEY,id_usuario INT NOT NULL,cargo VARCHAR(150) NOT NULL,organizacion VARCHAR(150) NOT NULL,fecha_inicio VARCHAR(30) NOT NULL,fecha_fin VARCHAR(30) NOT NULL,descripcion VARCHAR(2000) NOT NULL DEFAULT '',FOREIGN KEY(id_usuario) REFERENCES usuarios(id_usuario) ON DELETE CASCADE);
CREATE TABLE IF NOT EXISTS educacion_postulante (id_educacion INT AUTO_INCREMENT PRIMARY KEY,id_usuario INT NOT NULL,institucion VARCHAR(180) NOT NULL,carrera VARCHAR(180) NOT NULL,fecha_inicio VARCHAR(30) NOT NULL,fecha_fin VARCHAR(30) NOT NULL,descripcion VARCHAR(2000) NOT NULL DEFAULT '',FOREIGN KEY(id_usuario) REFERENCES usuarios(id_usuario) ON DELETE CASCADE);
CREATE TABLE IF NOT EXISTS certificaciones_postulante (id_certificacion INT AUTO_INCREMENT PRIMARY KEY,id_usuario INT NOT NULL,nombre VARCHAR(200) NOT NULL,emisor VARCHAR(150) NOT NULL,fecha_emision VARCHAR(30) NOT NULL,credencial_url VARCHAR(500) NOT NULL DEFAULT '',FOREIGN KEY(id_usuario) REFERENCES usuarios(id_usuario) ON DELETE CASCADE);
SET @sofia=(SELECT id_usuario FROM usuarios WHERE correo='sofia@correo.com' AND rol='POSTULANTE' LIMIT 1);
INSERT INTO perfiles_postulantes(id_usuario,telefono,habilidades,adaptacion_requerida,titular,ubicacion,acerca_de,foto_url) SELECT @sofia,'999111222','Java, MySQL, HTML, CSS, Bootstrap, soporte TI, trabajo en equipo','Indicaciones escritas, herramientas compatibles con lector de pantalla y modalidad híbrida','Estudiante de Ingeniería de Sistemas | Java, MySQL y soporte TI','San Juan de Lurigancho, Lima','Perfil de demostración. Estudiante de Ingeniería de Sistemas interesada en desarrollo web, bases de datos y soporte tecnológico. Me motiva crear soluciones digitales accesibles, documentar procesos con claridad y colaborar en equipos diversos. Busco una oportunidad preprofesional para seguir aprendiendo y aportar con responsabilidad.','asset:perfil-sofia-demo.png' WHERE @sofia IS NOT NULL ON DUPLICATE KEY UPDATE telefono=VALUES(telefono),habilidades=VALUES(habilidades),adaptacion_requerida=VALUES(adaptacion_requerida),titular=VALUES(titular),ubicacion=VALUES(ubicacion),acerca_de=VALUES(acerca_de),foto_url=VALUES(foto_url);
INSERT INTO experiencias_postulante(id_usuario,cargo,organizacion,fecha_inicio,fecha_fin,descripcion) SELECT @sofia,'Practicante de soporte y desarrollo web','Proyecto académico IncluyeLab','Abr. 2025','Dic. 2025','Experiencia ficticia de demostración: apoyo en pruebas funcionales, documentación de incidencias y construcción de interfaces accesibles con Java, JSP, Bootstrap y MySQL.' WHERE @sofia IS NOT NULL AND NOT EXISTS(SELECT 1 FROM experiencias_postulante WHERE id_usuario=@sofia AND organizacion='Proyecto académico IncluyeLab');
INSERT INTO educacion_postulante(id_usuario,institucion,carrera,fecha_inicio,fecha_fin,descripcion) SELECT @sofia,'Universidad Privada del Norte','Ingeniería de Sistemas Computacionales','Mar. 2023','Actualidad','Formación ficticia de demostración enfocada en programación, bases de datos, análisis de sistemas y desarrollo de aplicaciones web.' WHERE @sofia IS NOT NULL AND NOT EXISTS(SELECT 1 FROM educacion_postulante WHERE id_usuario=@sofia AND institucion='Universidad Privada del Norte');
INSERT INTO certificaciones_postulante(id_usuario,nombre,emisor,fecha_emision,credencial_url) SELECT @sofia,'Fundamentos de bases de datos','Programa académico de demostración','Ago. 2026','' WHERE @sofia IS NOT NULL AND NOT EXISTS(SELECT 1 FROM certificaciones_postulante WHERE id_usuario=@sofia AND nombre='Fundamentos de bases de datos');
INSERT INTO certificaciones_postulante(id_usuario,nombre,emisor,fecha_emision,credencial_url) SELECT @sofia,'Introducción a la accesibilidad web','IncluyeLab - contenido demostrativo','Sep. 2026','' WHERE @sofia IS NOT NULL AND NOT EXISTS(SELECT 1 FROM certificaciones_postulante WHERE id_usuario=@sofia AND nombre='Introducción a la accesibilidad web');
UPDATE empresas SET estado_revision='aprobada' WHERE @missing=1;
SET @missing=(SELECT COUNT(*)=0 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='empresas' AND column_name='presentacion');
SET @ddl=IF(@missing, 'ALTER TABLE empresas ADD COLUMN presentacion TEXT NULL', 'SELECT 1');
PREPARE migration FROM @ddl;
EXECUTE migration;
DEALLOCATE PREPARE migration;
SET @missing=(SELECT COUNT(*)=0 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='empresas' AND column_name='anio_inicio');
SET @ddl=IF(@missing, 'ALTER TABLE empresas ADD COLUMN anio_inicio INT NULL', 'SELECT 1');
PREPARE migration FROM @ddl;
EXECUTE migration;
DEALLOCATE PREPARE migration;
SET @missing=(SELECT COUNT(*)=0 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='empresas' AND column_name='logros');
SET @ddl=IF(@missing, 'ALTER TABLE empresas ADD COLUMN logros TEXT NULL', 'SELECT 1');
PREPARE migration FROM @ddl;
EXECUTE migration;
DEALLOCATE PREPARE migration;
SET @missing=(SELECT COUNT(*)=0 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='empresas' AND column_name='motivo_revision');
SET @ddl=IF(@missing, 'ALTER TABLE empresas ADD COLUMN motivo_revision VARCHAR(1000) NOT NULL DEFAULT ''''', 'SELECT 1');
PREPARE migration FROM @ddl;
EXECUTE migration;
DEALLOCATE PREPARE migration;
SET @missing=(SELECT COUNT(*)=0 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='empresas' AND column_name='version_revision');
SET @ddl=IF(@missing, 'ALTER TABLE empresas ADD COLUMN version_revision INT NOT NULL DEFAULT 0', 'SELECT 1');
PREPARE migration FROM @ddl;
EXECUTE migration;
DEALLOCATE PREPARE migration;
SET @missing=(SELECT COUNT(*)=0 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='empresas' AND column_name='fecha_revision');
SET @ddl=IF(@missing, 'ALTER TABLE empresas ADD COLUMN fecha_revision DATETIME NULL', 'SELECT 1');
PREPARE migration FROM @ddl;
EXECUTE migration;
DEALLOCATE PREPARE migration;
SET @missing=(SELECT COUNT(*)=0 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='empresas' AND column_name='revisor_id');
SET @ddl=IF(@missing, 'ALTER TABLE empresas ADD COLUMN revisor_id INT NULL', 'SELECT 1');
PREPARE migration FROM @ddl;
EXECUTE migration;
DEALLOCATE PREPARE migration;

-- CRUD 4 y 5: Recursos Humanos y Soporte Tecnico (2026-10-21).
USE portal_empleo_inclusivo;

ALTER TABLE usuarios
    MODIFY rol ENUM('ADMIN','POSTULANTE','EMPRESA','RECURSOS_HUMANOS','SOPORTE_TECNICO') NOT NULL;

CREATE TABLE IF NOT EXISTS evaluaciones_rrhh (
    id_evaluacion INT AUTO_INCREMENT PRIMARY KEY,
    id_postulacion INT NOT NULL,
    id_evaluador INT NOT NULL,
    observaciones VARCHAR(4000) NOT NULL,
    resultado ENUM('APROBADO','NO_APROBADO') NOT NULL,
    estado ENUM('BORRADOR','PUBLICADO') NOT NULL DEFAULT 'BORRADOR',
    fecha_creacion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_actualizacion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uq_evaluacion_rrhh (id_postulacion,id_evaluador),
    CONSTRAINT fk_evaluacion_postulacion FOREIGN KEY (id_postulacion)
        REFERENCES postulaciones(id_postulacion) ON DELETE CASCADE,
    CONSTRAINT fk_evaluacion_evaluador FOREIGN KEY (id_evaluador)
        REFERENCES usuarios(id_usuario)
);

CREATE TABLE IF NOT EXISTS incidencias_soporte (
    id_incidencia INT AUTO_INCREMENT PRIMARY KEY,
    id_creador INT NULL,
    id_responsable INT NOT NULL,
    correo VARCHAR(150) NOT NULL,
    titulo VARCHAR(150) NOT NULL,
    descripcion VARCHAR(4000) NOT NULL,
    origen ENUM('EXTERNA','INTERNA') NOT NULL DEFAULT 'EXTERNA',
    prioridad ENUM('BAJA','MEDIA','ALTA','URGENTE') NOT NULL DEFAULT 'MEDIA',
    decision ENUM('PENDIENTE','ACEPTADA','RECHAZADA') NOT NULL DEFAULT 'PENDIENTE',
    estado ENUM('PENDIENTE','EN_PROCESO','RESUELTA') NOT NULL DEFAULT 'PENDIENTE',
    solucion VARCHAR(4000) NOT NULL DEFAULT '',
    numero_ticket VARCHAR(30) NULL,
    identidad_verificada TINYINT(1) NOT NULL DEFAULT 0,
    metodo_verificacion VARCHAR(80) NOT NULL DEFAULT '',
    motivo_accion VARCHAR(1000) NOT NULL DEFAULT '',
    fecha_verificacion DATETIME NULL,
    fecha_creacion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_actualizacion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_incidencia_creador FOREIGN KEY (id_creador)
        REFERENCES usuarios(id_usuario) ON DELETE SET NULL,
    CONSTRAINT fk_incidencia_responsable FOREIGN KEY (id_responsable)
        REFERENCES usuarios(id_usuario)
);

CREATE TABLE IF NOT EXISTS notificaciones (
    id_notificacion INT AUTO_INCREMENT PRIMARY KEY,
    id_usuario INT NOT NULL,
    tipo ENUM('POSTULACION_ELIMINADA','OFERTA_ELIMINADA','REPORTE_SOPORTE','CONADIS_ESTADO','CUENTA_DESBLOQUEADA','CLAVE_TEMPORAL','CLAVE_CAMBIADA','ACTIVIDAD_SOSPECHOSA','MENSAJE_SOPORTE','NUEVO_MENSAJE') NOT NULL,
    titulo VARCHAR(150) NOT NULL,
    mensaje VARCHAR(1000) NOT NULL,
    leida TINYINT(1) NOT NULL DEFAULT 0,
    fecha_creacion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notificacion_usuario FOREIGN KEY(id_usuario)
        REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    INDEX idx_notificacion_usuario_fecha(id_usuario,fecha_creacion)
);

INSERT INTO usuarios(nombre,correo,contrasena,rol,estado)
VALUES ('Daniel Angel Advincula Miraval','daniel.advincula@incluyelab.com',
'pbkdf2$600000$M27ETomKEgpzEHzCwgWBIA==$6cu5f2NyPXGXO8dNvglqONdEEhgjzjPpobS3y8if0f4=',
'SOPORTE_TECNICO','activo')
ON DUPLICATE KEY UPDATE nombre=VALUES(nombre),rol=VALUES(rol),estado='activo';

-- Ampliacion de Recursos Humanos, recuperacion de cuentas y seguridad (idempotente).
ALTER TABLE evaluaciones_rrhh
    MODIFY resultado ENUM('PENDIENTE','APROBADO','NO_APROBADO') NOT NULL DEFAULT 'PENDIENTE';

SET @ddl=IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='evaluaciones_rrhh' AND column_name='puntaje_cv')=0,
    'ALTER TABLE evaluaciones_rrhh ADD COLUMN puntaje_cv TINYINT UNSIGNED NOT NULL DEFAULT 0', 'SELECT 1');
PREPARE rrhh_stmt FROM @ddl; EXECUTE rrhh_stmt; DEALLOCATE PREPARE rrhh_stmt;
SET @ddl=IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='evaluaciones_rrhh' AND column_name='puntaje_entrevista')=0,
    'ALTER TABLE evaluaciones_rrhh ADD COLUMN puntaje_entrevista TINYINT UNSIGNED NOT NULL DEFAULT 0', 'SELECT 1');
PREPARE rrhh_stmt FROM @ddl; EXECUTE rrhh_stmt; DEALLOCATE PREPARE rrhh_stmt;
SET @ddl=IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='evaluaciones_rrhh' AND column_name='puntaje_desempeno')=0,
    'ALTER TABLE evaluaciones_rrhh ADD COLUMN puntaje_desempeno TINYINT UNSIGNED NOT NULL DEFAULT 0', 'SELECT 1');
PREPARE rrhh_stmt FROM @ddl; EXECUTE rrhh_stmt; DEALLOCATE PREPARE rrhh_stmt;
SET @ddl=IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='evaluaciones_rrhh' AND column_name='porcentaje_compatibilidad')=0,
    'ALTER TABLE evaluaciones_rrhh ADD COLUMN porcentaje_compatibilidad TINYINT UNSIGNED NOT NULL DEFAULT 0', 'SELECT 1');
PREPARE rrhh_stmt FROM @ddl; EXECUTE rrhh_stmt; DEALLOCATE PREPARE rrhh_stmt;
SET @ddl=IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='evaluaciones_rrhh' AND column_name='etapa')=0,
    'ALTER TABLE evaluaciones_rrhh ADD COLUMN etapa ENUM(''REVISION_CV'',''ENTREVISTA'',''DESEMPENO'',''FINAL'') NOT NULL DEFAULT ''REVISION_CV''', 'SELECT 1');
PREPARE rrhh_stmt FROM @ddl; EXECUTE rrhh_stmt; DEALLOCATE PREPARE rrhh_stmt;
SET @ddl=IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='evaluaciones_rrhh' AND column_name='retroalimentacion')=0,
    'ALTER TABLE evaluaciones_rrhh ADD COLUMN retroalimentacion VARCHAR(4000) NOT NULL DEFAULT ''''', 'SELECT 1');
PREPARE rrhh_stmt FROM @ddl; EXECUTE rrhh_stmt; DEALLOCATE PREPARE rrhh_stmt;

SET @ddl=IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='usuarios' AND column_name='requiere_cambio_clave')=0,
    'ALTER TABLE usuarios ADD COLUMN requiere_cambio_clave TINYINT(1) NOT NULL DEFAULT 0', 'SELECT 1');
PREPARE rrhh_stmt FROM @ddl; EXECUTE rrhh_stmt; DEALLOCATE PREPARE rrhh_stmt;

SET @ddl=IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='incidencias_soporte' AND column_name='id_usuario_afectado')=0,
    'ALTER TABLE incidencias_soporte ADD COLUMN id_usuario_afectado INT NULL AFTER id_responsable', 'SELECT 1');
PREPARE rrhh_stmt FROM @ddl; EXECUTE rrhh_stmt; DEALLOCATE PREPARE rrhh_stmt;
SET @ddl=IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='incidencias_soporte' AND column_name='categoria')=0,
    'ALTER TABLE incidencias_soporte ADD COLUMN categoria ENUM(''SEGURIDAD'',''ACCESO'',''INFRACCION'',''TECNICO'',''OTRO'') NOT NULL DEFAULT ''TECNICO'' AFTER origen', 'SELECT 1');
PREPARE rrhh_stmt FROM @ddl; EXECUTE rrhh_stmt; DEALLOCATE PREPARE rrhh_stmt;
SET @ddl=IF((SELECT COUNT(*) FROM information_schema.table_constraints WHERE constraint_schema=DATABASE() AND table_name='incidencias_soporte' AND constraint_name='fk_incidencia_usuario_afectado')=0,
    'ALTER TABLE incidencias_soporte ADD CONSTRAINT fk_incidencia_usuario_afectado FOREIGN KEY(id_usuario_afectado) REFERENCES usuarios(id_usuario) ON DELETE SET NULL', 'SELECT 1');
PREPARE rrhh_stmt FROM @ddl; EXECUTE rrhh_stmt; DEALLOCATE PREPARE rrhh_stmt;

INSERT INTO usuarios(nombre,correo,contrasena,rol,estado)
VALUES ('Marco Polo Salcedo Castillo','marco.salcedo@incluyelab.com',
'pbkdf2$600000$YEughiPdU0O7j8BhfRexiA==$dFI0SjRyPsRtdHoHhA9cphzKqM9GJGySANkRaFYcI7U=',
'RECURSOS_HUMANOS','activo')
ON DUPLICATE KEY UPDATE nombre=VALUES(nombre),rol=VALUES(rol),estado='activo';


-- Flujo de Verificacion de Identidad Digital: carnet CONADIS (2026-10-23).
-- No destructiva y repetible. Solo aplica a cuentas con rol POSTULANTE.
USE portal_empleo_inclusivo;

-- La revision es manual por RRHH. No se simula un padron ni una consulta oficial.
CREATE TABLE IF NOT EXISTS verificaciones_conadis (
    id_verificacion INT AUTO_INCREMENT PRIMARY KEY,
    id_usuario INT NOT NULL,
    rui VARCHAR(20) NOT NULL,
    dni CHAR(8) NULL,
    apellidos VARCHAR(80) NULL,
    nombres VARCHAR(80) NULL,
    fecha_caducidad DATE NULL,
    id_discapacidad TINYINT UNSIGNED NULL,
    carnet_archivo VARCHAR(255) NOT NULL DEFAULT '',
    estado ENUM('PENDIENTE','APROBADA','RECHAZADA','VENCIDA') NOT NULL DEFAULT 'PENDIENTE',
    metodo ENUM('MANUAL') NULL,
    observacion_sistema VARCHAR(1000) NOT NULL DEFAULT '',
    motivo VARCHAR(1000) NOT NULL DEFAULT '',
    id_revisor INT NULL,
    revision_rrhh BOOLEAN NOT NULL DEFAULT TRUE,
    envios SMALLINT UNSIGNED NOT NULL DEFAULT 1,
    fecha_envio DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_revision DATETIME NULL,
    consentimiento_datos_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_verificacion_usuario(id_usuario),
    INDEX idx_verificacion_estado(estado,fecha_envio),
    UNIQUE KEY uq_verificacion_rui(rui),
    INDEX idx_verificacion_dni(dni),
    CONSTRAINT fk_verificacion_usuario FOREIGN KEY(id_usuario)
        REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    CONSTRAINT fk_verificacion_revisor FOREIGN KEY(id_revisor)
        REFERENCES usuarios(id_usuario) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS historial_verificaciones_conadis (
    id_historial BIGINT AUTO_INCREMENT PRIMARY KEY,
    id_verificacion INT NOT NULL,
    id_usuario INT NOT NULL,
    rui VARCHAR(20) NOT NULL,
    carnet_archivo VARCHAR(255) NOT NULL,
    estado ENUM('PENDIENTE','APROBADA','RECHAZADA','VENCIDA') NOT NULL,
    motivo VARCHAR(1000) NOT NULL DEFAULT '',
    id_revisor INT NULL,
    accion VARCHAR(40) NOT NULL,
    fecha_evento DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_historial_verificacion_fecha(id_verificacion,fecha_evento),
    CONSTRAINT fk_historial_verificacion FOREIGN KEY(id_verificacion) REFERENCES verificaciones_conadis(id_verificacion) ON DELETE RESTRICT,
    CONSTRAINT fk_historial_usuario FOREIGN KEY(id_usuario) REFERENCES usuarios(id_usuario) ON DELETE RESTRICT,
    CONSTRAINT fk_historial_revisor FOREIGN KEY(id_revisor) REFERENCES usuarios(id_usuario) ON DELETE SET NULL
);

-- Tabla para Códigos OTP de Verificación de Correo y 2FA
CREATE TABLE IF NOT EXISTS codigos_otp (
    id_otp INT AUTO_INCREMENT PRIMARY KEY,
    id_usuario INT NOT NULL,
    correo VARCHAR(150) NOT NULL,
    codigo VARCHAR(255) NOT NULL,
    tipo ENUM('VERIFICACION_CORREO', 'RECUPERACION_CLAVE', 'ACCESO_2FA') NOT NULL DEFAULT 'VERIFICACION_CORREO',
    intentos TINYINT NOT NULL DEFAULT 0,
    estado ENUM('PENDIENTE', 'VERIFICADO', 'EXPIRADO', 'BLOQUEADO') NOT NULL DEFAULT 'PENDIENTE',
    fecha_creacion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_expiracion DATETIME NOT NULL,
    CONSTRAINT fk_otp_usuario FOREIGN KEY (id_usuario) 
        REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    INDEX idx_otp_usuario_tipo (id_usuario, tipo, estado),
    INDEX idx_otp_correo (correo, estado)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- Migración 20261027: catálogo de discapacidades y necesidades
-- Catálogo de las 13 discapacidades o necesidades de IncluyeLab.
-- Conserva usuarios, perfiles, ofertas y postulaciones.
SET NAMES utf8mb4;
USE portal_empleo_inclusivo;

CREATE TABLE IF NOT EXISTS discapacidades (
    id_discapacidad TINYINT UNSIGNED NOT NULL,
    codigo VARCHAR(40) NOT NULL,
    nombre VARCHAR(180) NOT NULL,
    PRIMARY KEY (id_discapacidad),
    UNIQUE KEY uk_discapacidades_codigo (codigo),
    UNIQUE KEY uk_discapacidades_nombre (nombre)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT IGNORE INTO discapacidades (id_discapacidad, codigo, nombre)
VALUES
    (1, 'visual', 'Visual (ceguera o baja visión)'),
    (2, 'fisica_motora', 'Física o motora'),
    (3, 'auditiva', 'Auditiva (sordera o hipoacusia)'),
    (4, 'intelectual', 'Intelectual'),
    (5, 'habla', 'Dificultades del habla (afasia, disartria, etc.)'),
    (6, 'autismo_sensorial', 'Autismo con necesidades sensoriales'),
    (7, 'dislexia', 'Dislexia y dificultades de lectura'),
    (8, 'movilidad_manual', 'Movilidad manual muy limitada'),
    (9, 'sordoceguera', 'Sordoceguera'),
    (10, 'psicosocial', 'Psicosocial'),
    (11, 'tdah', 'TDAH con necesidades de apoyo'),
    (12, 'cronicas_fatiga', 'Discapacidades asociadas a condiciones crónicas o fatiga'),
    (13, 'fotosensibilidad', 'Fotosensibilidad o sensibilidad a estímulos visuales');

-- Parte 5: seguridad y auditoria de Soporte Tecnico.
UPDATE incidencias_soporte SET numero_ticket=CONCAT('INC-',LPAD(id_incidencia,8,'0')) WHERE numero_ticket IS NULL OR numero_ticket='';
ALTER TABLE incidencias_soporte MODIFY numero_ticket VARCHAR(30) NOT NULL;
SET @ddl=IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='incidencias_soporte' AND index_name='uq_incidencia_ticket')=0,
    'ALTER TABLE incidencias_soporte ADD UNIQUE KEY uq_incidencia_ticket(numero_ticket)', 'SELECT 1');
PREPARE soporte_stmt FROM @ddl; EXECUTE soporte_stmt; DEALLOCATE PREPARE soporte_stmt;
CREATE TABLE IF NOT EXISTS auditoria_soporte (
    id_auditoria BIGINT AUTO_INCREMENT PRIMARY KEY,
    id_incidencia INT NOT NULL,
    id_usuario_afectado INT NOT NULL,
    id_responsable INT NOT NULL,
    accion ENUM('IDENTIDAD_VERIFICADA','IDENTIDAD_RECHAZADA','CUENTA_DESBLOQUEADA','CLAVE_TEMPORAL_GENERADA','NOTIFICACION_ENVIADA') NOT NULL,
    motivo VARCHAR(1000) NOT NULL,
    resultado ENUM('EXITO','RECHAZADO','ERROR') NOT NULL,
    metodo_verificacion VARCHAR(80) NOT NULL DEFAULT '',
    fecha_accion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_auditoria_soporte_incidencia FOREIGN KEY(id_incidencia) REFERENCES incidencias_soporte(id_incidencia),
    CONSTRAINT fk_auditoria_soporte_afectado FOREIGN KEY(id_usuario_afectado) REFERENCES usuarios(id_usuario),
    CONSTRAINT fk_auditoria_soporte_responsable FOREIGN KEY(id_responsable) REFERENCES usuarios(id_usuario),
    INDEX idx_auditoria_soporte_responsable_fecha(id_responsable,fecha_accion),
    INDEX idx_auditoria_soporte_afectado_fecha(id_usuario_afectado,fecha_accion)
);

-- Finalizacion de la instalacion consolidada (2026-10-31).
-- Esta seccion alinea el instalador nuevo con las Partes 3, 5 y 6.
SET @ddl=IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='ofertas' AND index_name='idx_ofertas_publicas')=0,
 'CREATE INDEX idx_ofertas_publicas ON ofertas(estado,fecha_publicacion,id_empresa)', 'SELECT 1');
PREPARE final_stmt FROM @ddl; EXECUTE final_stmt; DEALLOCATE PREPARE final_stmt;

SET @ddl=IF((SELECT COUNT(*) FROM information_schema.table_constraints WHERE constraint_schema=DATABASE() AND table_name='perfiles_postulantes' AND constraint_name='fk_perfil_discapacidad')=0,
 'ALTER TABLE perfiles_postulantes ADD CONSTRAINT fk_perfil_discapacidad FOREIGN KEY(id_discapacidad) REFERENCES discapacidades(id_discapacidad)', 'SELECT 1');
PREPARE final_stmt FROM @ddl; EXECUTE final_stmt; DEALLOCATE PREPARE final_stmt;
SET @ddl=IF((SELECT COUNT(*) FROM information_schema.table_constraints WHERE constraint_schema=DATABASE() AND table_name='verificaciones_conadis' AND constraint_name='fk_verificacion_discapacidad')=0,
 'ALTER TABLE verificaciones_conadis ADD CONSTRAINT fk_verificacion_discapacidad FOREIGN KEY(id_discapacidad) REFERENCES discapacidades(id_discapacidad)', 'SELECT 1');
PREPARE final_stmt FROM @ddl; EXECUTE final_stmt; DEALLOCATE PREPARE final_stmt;

SET @dups_postulaciones=(SELECT COUNT(*) FROM (SELECT id_usuario,id_oferta FROM postulaciones GROUP BY id_usuario,id_oferta HAVING COUNT(*)>1) d);
SET @ddl=IF((SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='postulaciones' AND index_name='uq_postulacion_usuario_oferta')=0 AND @dups_postulaciones=0,
 'ALTER TABLE postulaciones ADD UNIQUE KEY uq_postulacion_usuario_oferta(id_usuario,id_oferta)', 'SELECT 1');
PREPARE final_stmt FROM @ddl; EXECUTE final_stmt; DEALLOCATE PREPARE final_stmt;

ALTER TABLE notificaciones MODIFY tipo ENUM(
 'POSTULACION_ELIMINADA','OFERTA_ELIMINADA','REPORTE_SOPORTE','CONADIS_ESTADO',
 'CUENTA_DESBLOQUEADA','CLAVE_TEMPORAL','CLAVE_CAMBIADA','ACTIVIDAD_SOSPECHOSA','MENSAJE_SOPORTE','NUEVO_MENSAJE'
) NOT NULL;

DROP TRIGGER IF EXISTS bi_conadis_obligatoria;
DROP TRIGGER IF EXISTS bu_conadis_obligatoria;
DROP TRIGGER IF EXISTS bd_conadis_auditada;
DELIMITER $$
CREATE TRIGGER bi_conadis_obligatoria BEFORE INSERT ON verificaciones_conadis FOR EACH ROW
BEGIN
    IF NEW.estado<>'PENDIENTE' OR NEW.id_revisor IS NOT NULL
       OR NEW.rui IS NULL OR TRIM(NEW.rui)=''
       OR NEW.carnet_archivo IS NULL OR TRIM(NEW.carnet_archivo)=''
       OR NEW.consentimiento_datos_at IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='La solicitud inicial requiere consentimiento, RUI, fotografia y estado PENDIENTE.';
    END IF;
END$$
CREATE TRIGGER bu_conadis_obligatoria BEFORE UPDATE ON verificaciones_conadis FOR EACH ROW
BEGIN
    IF NEW.id_usuario<>OLD.id_usuario OR NEW.id_verificacion<>OLD.id_verificacion THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='No se puede cambiar el titular de la solicitud.';
    END IF;
    IF NEW.estado NOT IN ('PENDIENTE','APROBADA','RECHAZADA','VENCIDA')
       OR NEW.rui IS NULL OR TRIM(NEW.rui)=''
       OR NEW.carnet_archivo IS NULL OR TRIM(NEW.carnet_archivo)='' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='La verificacion requiere estado, RUI y fotografia validos.';
    END IF;
    IF NEW.estado IN ('APROBADA','RECHAZADA','VENCIDA')
       AND (NEW.id_revisor IS NULL OR NOT EXISTS(
           SELECT 1 FROM usuarios u WHERE u.id_usuario=NEW.id_revisor
             AND u.rol='RECURSOS_HUMANOS' AND u.estado='activo')) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='La resolucion requiere un revisor de Recursos Humanos activo.';
    END IF;
    IF NEW.estado='APROBADA' AND (NEW.metodo IS NULL OR NEW.metodo<>'MANUAL'
       OR NEW.dni IS NULL OR NEW.nombres IS NULL OR NEW.apellidos IS NULL
       OR NEW.fecha_caducidad IS NULL OR NEW.fecha_caducidad<CURDATE()
       OR NEW.consentimiento_datos_at IS NULL OR NEW.fecha_revision IS NULL) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='La aprobacion manual requiere datos completos y vigentes.';
    END IF;
END$$
CREATE TRIGGER bd_conadis_auditada BEFORE DELETE ON verificaciones_conadis FOR EACH ROW
BEGIN
    IF OLD.id_revisor IS NOT NULL
       OR OLD.estado<>'PENDIENTE'
       OR EXISTS(
           SELECT 1
           FROM historial_verificaciones_conadis h
           WHERE h.id_verificacion=OLD.id_verificacion
             AND h.id_revisor IS NOT NULL
       ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Las solicitudes CONADIS auditadas no se eliminan.';
    END IF;
END$$
DELIMITER ;

CREATE TABLE IF NOT EXISTS esquema_version (
    version VARCHAR(20) PRIMARY KEY,
    fecha_aplicacion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);
INSERT IGNORE INTO esquema_version(version) VALUES ('2026.10.31');

-- Perfiles demostrativos CONADIS y CV protegidos (2026-11-03).
SET @sofia=(SELECT id_usuario FROM usuarios WHERE correo='sofia@correo.com' AND rol='POSTULANTE' LIMIT 1);
SET @luis=(SELECT id_usuario FROM usuarios WHERE correo='luis@correo.com' AND rol='POSTULANTE' LIMIT 1);
SET @rrhh=(SELECT id_usuario FROM usuarios WHERE rol='RECURSOS_HUMANOS' AND estado='activo' ORDER BY id_usuario LIMIT 1);

INSERT INTO verificaciones_conadis(id_usuario,rui,carnet_archivo,estado,observacion_sistema,revision_rrhh,fecha_envio,consentimiento_datos_at)
SELECT @sofia,'406923','demo:conadis-sofia-ramirez.png','PENDIENTE','Solicitud demostrativa pendiente de revision manual.',1,NOW(),NOW()
WHERE @sofia IS NOT NULL AND NOT EXISTS(SELECT 1 FROM verificaciones_conadis WHERE id_usuario=@sofia);
INSERT INTO verificaciones_conadis(id_usuario,rui,carnet_archivo,estado,observacion_sistema,revision_rrhh,fecha_envio,consentimiento_datos_at)
SELECT @luis,'406924','demo:conadis-luis-torres.png','PENDIENTE','Solicitud demostrativa pendiente de revision manual.',1,NOW(),NOW()
WHERE @luis IS NOT NULL AND NOT EXISTS(SELECT 1 FROM verificaciones_conadis WHERE id_usuario=@luis);

UPDATE verificaciones_conadis SET rui='406923',dni='70568033',apellidos='RAMIREZ QUISPE',nombres='SOFIA VALERIA',
 carnet_archivo='demo:conadis-sofia-ramirez.png',fecha_caducidad='2030-12-31',estado='APROBADA',metodo='MANUAL',
 motivo='Registro demostrativo revisado por Recursos Humanos.',id_revisor=@rrhh,fecha_revision=NOW(),revision_rrhh=1,
 observacion_sistema='Revision manual de datos demostrativos; no equivale a una consulta oficial en linea.',consentimiento_datos_at=COALESCE(consentimiento_datos_at,NOW())
WHERE id_usuario=@sofia AND @rrhh IS NOT NULL;
UPDATE verificaciones_conadis SET rui='406924',dni='45687643',apellidos='TORRES MEDINA',nombres='LUIS ALBERTO',
 carnet_archivo='demo:conadis-luis-torres.png',fecha_caducidad='2030-12-31',estado='APROBADA',metodo='MANUAL',
 motivo='Registro demostrativo revisado por Recursos Humanos.',id_revisor=@rrhh,fecha_revision=NOW(),revision_rrhh=1,
 observacion_sistema='Revision manual de datos demostrativos; no equivale a una consulta oficial en linea.',consentimiento_datos_at=COALESCE(consentimiento_datos_at,NOW())
WHERE id_usuario=@luis AND @rrhh IS NOT NULL;

INSERT INTO historial_verificaciones_conadis(id_verificacion,id_usuario,rui,carnet_archivo,estado,motivo,id_revisor,accion,fecha_evento)
SELECT v.id_verificacion,v.id_usuario,v.rui,v.carnet_archivo,v.estado,v.motivo,v.id_revisor,'DATOS_DEMO_INTEGRADOS',NOW()
FROM verificaciones_conadis v WHERE v.id_usuario IN (@sofia,@luis)
AND NOT EXISTS(SELECT 1 FROM historial_verificaciones_conadis h WHERE h.id_verificacion=v.id_verificacion AND h.accion='DATOS_DEMO_INTEGRADOS');

INSERT INTO perfiles_postulantes(id_usuario,dni,telefono,habilidades,adaptacion_requerida,titular,ubicacion,acerca_de,cv_nombre,cv_archivo,cv_actualizado)
SELECT @sofia,'70568033','999111222','Java, MySQL, HTML, CSS, Bootstrap, soporte TI, trabajo en equipo','Indicaciones escritas, acceso fisico y modalidad hibrida','Estudiante de Ingenieria de Sistemas | Java, MySQL y soporte TI','San Juan de Lurigancho, Lima','Estudiante de Ingenieria de Sistemas interesada en desarrollo web, bases de datos y soporte tecnologico. Busca aportar en proyectos accesibles mediante documentacion clara, pruebas funcionales y trabajo colaborativo.','CV_Sofia_Ramirez.pdf','demo:cv-sofia-ramirez.pdf',NOW()
WHERE @sofia IS NOT NULL ON DUPLICATE KEY UPDATE dni=VALUES(dni),telefono=VALUES(telefono),habilidades=VALUES(habilidades),adaptacion_requerida=VALUES(adaptacion_requerida),titular=VALUES(titular),ubicacion=VALUES(ubicacion),acerca_de=VALUES(acerca_de),cv_nombre=VALUES(cv_nombre),cv_archivo=VALUES(cv_archivo),cv_actualizado=NOW();
INSERT INTO perfiles_postulantes(id_usuario,dni,telefono,habilidades,adaptacion_requerida,titular,ubicacion,acerca_de,cv_nombre,cv_archivo,cv_actualizado)
SELECT @luis,'45687643','988777666','Diseno grafico, redes sociales, redaccion y comunicacion digital','Compatibilidad con lector de pantalla, documentos accesibles y comunicacion escrita','Asistente de comunicacion digital | Diseno grafico y redes sociales','Lima, Peru','Postulante orientado a la comunicacion digital, el diseno de piezas visuales accesibles y la gestion de contenidos para redes sociales. Destaca por su redaccion clara, organizacion y disposicion para aprender.','CV_Luis_Torres.pdf','demo:cv-luis-torres.pdf',NOW()
WHERE @luis IS NOT NULL ON DUPLICATE KEY UPDATE dni=VALUES(dni),telefono=VALUES(telefono),habilidades=VALUES(habilidades),adaptacion_requerida=VALUES(adaptacion_requerida),titular=VALUES(titular),ubicacion=VALUES(ubicacion),acerca_de=VALUES(acerca_de),cv_nombre=VALUES(cv_nombre),cv_archivo=VALUES(cv_archivo),cv_actualizado=NOW();

INSERT INTO experiencias_postulante(id_usuario,cargo,organizacion,fecha_inicio,fecha_fin,descripcion)
SELECT @luis,'Practicante de comunicacion digital','Proyecto academico IncluyeLab','May. 2026','Oct. 2026','Experiencia demostrativa en redaccion de contenidos, preparacion de piezas graficas accesibles y apoyo en la organizacion de publicaciones para redes sociales.'
WHERE @luis IS NOT NULL AND NOT EXISTS(SELECT 1 FROM experiencias_postulante WHERE id_usuario=@luis AND organizacion='Proyecto academico IncluyeLab');
INSERT INTO educacion_postulante(id_usuario,institucion,carrera,fecha_inicio,fecha_fin,descripcion)
SELECT @luis,'Programa academico de demostracion IncluyeLab','Comunicacion digital y diseno grafico','Mar. 2025','Actualidad','Formacion demostrativa en redaccion digital, composicion visual, contenidos para redes sociales y accesibilidad de documentos.'
WHERE @luis IS NOT NULL AND NOT EXISTS(SELECT 1 FROM educacion_postulante WHERE id_usuario=@luis AND institucion='Programa academico de demostracion IncluyeLab');
INSERT INTO certificaciones_postulante(id_usuario,nombre,emisor,fecha_emision,credencial_url)
SELECT @luis,'Diseno de contenido digital accesible','IncluyeLab - contenido demostrativo','Sep. 2026',''
WHERE @luis IS NOT NULL AND NOT EXISTS(SELECT 1 FROM certificaciones_postulante WHERE id_usuario=@luis AND nombre='Diseno de contenido digital accesible');

-- Registros operativos ficticios para recorrer RR. HH. y Soporte desde una instalación nueva.
SET @rrhh_demo=(SELECT id_usuario FROM usuarios WHERE correo='marco.salcedo@incluyelab.com' AND rol='RECURSOS_HUMANOS' LIMIT 1);
SET @soporte_demo=(SELECT id_usuario FROM usuarios WHERE correo='daniel.advincula@incluyelab.com' AND rol='SOPORTE_TECNICO' LIMIT 1);
SET @postulacion_demo=(SELECT p.id_postulacion FROM postulaciones p JOIN usuarios u ON u.id_usuario=p.id_usuario WHERE u.correo='luis@correo.com' ORDER BY p.id_postulacion LIMIT 1);
INSERT INTO evaluaciones_rrhh(id_postulacion,id_evaluador,observaciones,retroalimentacion,resultado,estado,etapa,puntaje_cv,puntaje_entrevista,puntaje_desempeno,porcentaje_compatibilidad)
SELECT @postulacion_demo,@rrhh_demo,'Evaluación académica inicial del CV.','Completar entrevista y registrar evidencias antes de publicar un resultado.','PENDIENTE','BORRADOR','REVISION_CV',75,0,0,60
WHERE @postulacion_demo IS NOT NULL AND @rrhh_demo IS NOT NULL
AND NOT EXISTS(SELECT 1 FROM evaluaciones_rrhh WHERE id_postulacion=@postulacion_demo AND id_evaluador=@rrhh_demo);
INSERT INTO incidencias_soporte(id_creador,id_responsable,correo,titulo,descripcion,origen,categoria,prioridad,decision,estado,solucion,numero_ticket)
SELECT @soporte_demo,@soporte_demo,'daniel.advincula@incluyelab.com','Comprobar acceso al portal de demostración','Ticket académico interno para practicar el CRUD de Soporte Técnico. No corresponde a una persona real.','INTERNA','TECNICO','BAJA','PENDIENTE','PENDIENTE','','DEMO-SOPORTE-001'
WHERE @soporte_demo IS NOT NULL
AND NOT EXISTS(SELECT 1 FROM incidencias_soporte WHERE numero_ticket='DEMO-SOPORTE-001');

INSERT IGNORE INTO esquema_version(version) VALUES ('2026.11.03');

-- Procedimientos almacenados requeridos por los cinco CRUD de la T2.
-- Incluidos aquí para que una instalación nueva necesite un solo script.
USE portal_empleo_inclusivo;

-- T2: cinco CRUD reales implementados mediante Stored Procedures.
-- Las validaciones de formato y rol se mantienen tambien en los DAO/Servlets.
DROP PROCEDURE IF EXISTS sp_usuario_listar;
DROP PROCEDURE IF EXISTS sp_usuario_crear_interno;
DROP PROCEDURE IF EXISTS sp_usuario_actualizar_interno;
DROP PROCEDURE IF EXISTS sp_usuario_eliminar;
DROP PROCEDURE IF EXISTS sp_usuario_desactivar;
DROP PROCEDURE IF EXISTS sp_oferta_listar_empresa;
DROP PROCEDURE IF EXISTS sp_oferta_listar_todas;
DROP PROCEDURE IF EXISTS sp_oferta_listar_publicas;
DROP PROCEDURE IF EXISTS sp_oferta_crear;
DROP PROCEDURE IF EXISTS sp_oferta_actualizar;
DROP PROCEDURE IF EXISTS sp_oferta_cerrar;
DROP PROCEDURE IF EXISTS sp_postulacion_listar;
DROP PROCEDURE IF EXISTS sp_postulacion_crear;
DROP PROCEDURE IF EXISTS sp_postulacion_actualizar_empresa;
DROP PROCEDURE IF EXISTS sp_postulacion_eliminar_usuario;
DROP PROCEDURE IF EXISTS sp_postulacion_eliminar_empresa;
DROP PROCEDURE IF EXISTS sp_evaluacion_listar;
DROP PROCEDURE IF EXISTS sp_evaluacion_crear;
DROP PROCEDURE IF EXISTS sp_evaluacion_actualizar;
DROP PROCEDURE IF EXISTS sp_evaluacion_eliminar;
DROP PROCEDURE IF EXISTS sp_incidencia_listar;
DROP PROCEDURE IF EXISTS sp_incidencia_crear_interna;
DROP PROCEDURE IF EXISTS sp_incidencia_crear_externa;
DROP PROCEDURE IF EXISTS sp_incidencia_actualizar;
DROP PROCEDURE IF EXISTS sp_incidencia_eliminar;

DELIMITER $$

CREATE PROCEDURE sp_usuario_listar()
BEGIN
  SELECT id_usuario,nombre,correo,rol,estado,requiere_cambio_clave,correo_verificado
  FROM usuarios ORDER BY id_usuario DESC;
END$$

CREATE PROCEDURE sp_usuario_crear_interno(IN p_nombre VARCHAR(120),IN p_correo VARCHAR(150),IN p_hash VARCHAR(255),IN p_rol VARCHAR(40),IN p_estado VARCHAR(10),OUT p_id INT)
BEGIN
  INSERT INTO usuarios(nombre,correo,contrasena,rol,estado) VALUES(p_nombre,p_correo,p_hash,p_rol,p_estado);
  SET p_id=LAST_INSERT_ID();
END$$

CREATE PROCEDURE sp_usuario_actualizar_interno(IN p_id INT,IN p_nombre VARCHAR(120),IN p_correo VARCHAR(150),IN p_hash VARCHAR(255),IN p_rol VARCHAR(40),IN p_estado VARCHAR(10))
BEGIN
  IF NOT EXISTS(SELECT 1 FROM usuarios WHERE id_usuario=p_id) THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='La cuenta ya no existe.'; END IF;
  UPDATE usuarios SET nombre=p_nombre,correo=p_correo,rol=p_rol,estado=p_estado,
    contrasena=IF(p_hash IS NULL OR p_hash='',contrasena,p_hash),
    intentos_fallidos=IF(p_hash IS NULL OR p_hash='',intentos_fallidos,0),
    bloqueado_hasta=IF(p_hash IS NULL OR p_hash='',bloqueado_hasta,NULL)
  WHERE id_usuario=p_id;
END$$

CREATE PROCEDURE sp_usuario_eliminar(IN p_id INT)
BEGIN
  IF NOT EXISTS(SELECT 1 FROM usuarios WHERE id_usuario=p_id) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='La cuenta ya no existe.';
  END IF;

  IF EXISTS(SELECT 1 FROM verificaciones_conadis WHERE id_usuario=p_id AND estado='PENDIENTE' AND id_revisor IS NULL)
     AND NOT EXISTS(SELECT 1 FROM historial_verificaciones_conadis WHERE id_usuario=p_id AND id_revisor IS NOT NULL)
     AND NOT EXISTS(SELECT 1 FROM postulaciones WHERE id_usuario=p_id)
     AND NOT EXISTS(SELECT 1 FROM perfiles_postulantes WHERE id_usuario=p_id)
     AND NOT EXISTS(SELECT 1 FROM empresas WHERE id_usuario=p_id)
     AND NOT EXISTS(SELECT 1 FROM evaluaciones_rrhh WHERE id_evaluador=p_id)
     AND NOT EXISTS(SELECT 1 FROM auditoria_soporte WHERE id_usuario_afectado=p_id OR id_responsable=p_id)
     AND NOT EXISTS(SELECT 1 FROM incidencias_soporte WHERE id_responsable=p_id OR id_creador=p_id OR id_usuario_afectado=p_id) THEN
    DELETE FROM historial_verificaciones_conadis WHERE id_usuario=p_id;
    DELETE FROM verificaciones_conadis WHERE id_usuario=p_id;
  END IF;

  DELETE FROM usuarios WHERE id_usuario=p_id;
  IF ROW_COUNT()<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='La cuenta ya no existe.'; END IF;
END$$

CREATE PROCEDURE sp_usuario_desactivar(IN p_id INT)
BEGIN
  UPDATE usuarios SET estado='inactivo',bloqueado_hasta=NULL WHERE id_usuario=p_id AND estado='activo';
  IF ROW_COUNT()<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='La cuenta ya esta inactiva o no existe.'; END IF;
END$$

CREATE PROCEDURE sp_oferta_listar_empresa(IN p_empresa INT)
BEGIN
  SELECT o.id_oferta,o.id_empresa,e.razon_social empresa,e.logo_url,o.titulo,o.modalidad,o.ubicacion,o.adaptaciones,o.apoyos,o.descripcion,o.salario,o.estado
  FROM ofertas o JOIN empresas e ON e.id_empresa=o.id_empresa WHERE o.id_empresa=p_empresa ORDER BY o.id_oferta DESC;
END$$

CREATE PROCEDURE sp_oferta_listar_todas()
BEGIN
  SELECT o.id_oferta,o.id_empresa,e.razon_social empresa,e.logo_url,o.titulo,o.modalidad,o.ubicacion,o.adaptaciones,o.apoyos,o.descripcion,o.salario,o.estado
  FROM ofertas o JOIN empresas e ON e.id_empresa=o.id_empresa ORDER BY o.id_oferta DESC;
END$$

CREATE PROCEDURE sp_oferta_listar_publicas()
BEGIN
  SELECT o.id_oferta,o.id_empresa,e.razon_social empresa,e.logo_url,o.titulo,o.modalidad,o.ubicacion,
         o.adaptaciones,o.apoyos,o.descripcion,o.salario,o.estado
  FROM ofertas o JOIN empresas e ON e.id_empresa=o.id_empresa JOIN usuarios u ON u.id_usuario=e.id_usuario
  WHERE o.estado='activa' AND o.fecha_publicacion<=NOW() AND e.estado_revision='aprobada'
    AND u.estado='activo' AND u.rol='EMPRESA'
  ORDER BY o.id_oferta DESC;
END$$

CREATE PROCEDURE sp_oferta_crear(IN p_empresa INT,IN p_titulo VARCHAR(150),IN p_modalidad VARCHAR(80),IN p_ubicacion VARCHAR(120),IN p_adaptaciones VARCHAR(255),IN p_descripcion TEXT,IN p_salario DECIMAL(10,2),IN p_apoyos VARCHAR(500))
BEGIN
  INSERT INTO ofertas(id_empresa,titulo,modalidad,ubicacion,adaptaciones,descripcion,salario,apoyos,estado)
  SELECT p_empresa,p_titulo,p_modalidad,p_ubicacion,p_adaptaciones,p_descripcion,p_salario,p_apoyos,'activa'
  FROM empresas e JOIN usuarios u ON u.id_usuario=e.id_usuario
  WHERE e.id_empresa=p_empresa AND e.estado_revision='aprobada' AND u.estado='activo' AND u.rol='EMPRESA';
  IF ROW_COUNT()<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='La empresa requiere aprobacion antes de publicar.'; END IF;
END$$

CREATE PROCEDURE sp_oferta_actualizar(IN p_id INT,IN p_empresa INT,IN p_titulo VARCHAR(150),IN p_modalidad VARCHAR(80),IN p_ubicacion VARCHAR(120),IN p_adaptaciones VARCHAR(255),IN p_descripcion TEXT,IN p_salario DECIMAL(10,2),IN p_apoyos VARCHAR(500),IN p_estado VARCHAR(10))
BEGIN
  IF NOT EXISTS(SELECT 1 FROM ofertas o JOIN empresas e ON e.id_empresa=o.id_empresa JOIN usuarios u ON u.id_usuario=e.id_usuario WHERE o.id_oferta=p_id AND o.id_empresa=p_empresa AND e.estado_revision='aprobada' AND u.estado='activo' AND u.rol='EMPRESA') THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='La oferta no existe o no pertenece a la empresa.'; END IF;
  UPDATE ofertas o JOIN empresas e ON e.id_empresa=o.id_empresa JOIN usuarios u ON u.id_usuario=e.id_usuario
  SET o.titulo=p_titulo,o.modalidad=p_modalidad,o.ubicacion=p_ubicacion,o.adaptaciones=p_adaptaciones,o.descripcion=p_descripcion,o.salario=p_salario,o.apoyos=p_apoyos,o.estado=p_estado
  WHERE o.id_oferta=p_id AND o.id_empresa=p_empresa AND e.estado_revision='aprobada' AND u.estado='activo' AND u.rol='EMPRESA';
END$$

CREATE PROCEDURE sp_oferta_cerrar(IN p_id INT,IN p_empresa INT)
BEGIN
  IF NOT EXISTS(SELECT 1 FROM ofertas WHERE id_oferta=p_id AND id_empresa=p_empresa AND estado='activa') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='La oferta no existe, no pertenece a la empresa o ya esta cerrada.';
  END IF;
  INSERT INTO notificaciones(id_usuario,tipo,titulo,mensaje)
  SELECT p.id_usuario,'OFERTA_ELIMINADA','Oferta cerrada',CONCAT('La empresa cerro una oferta a la que habias postulado. Tu historial se conserva. Puesto: ',o.titulo)
  FROM postulaciones p JOIN ofertas o ON o.id_oferta=p.id_oferta WHERE p.id_oferta=p_id;
  UPDATE ofertas SET estado='cerrada' WHERE id_oferta=p_id AND id_empresa=p_empresa;
END$$

CREATE PROCEDURE sp_postulacion_listar(IN p_modo VARCHAR(20),IN p_id1 INT,IN p_id2 INT)
BEGIN
  SELECT p.id_postulacion,p.id_usuario,p.id_oferta,u.nombre postulante,u.correo,o.titulo oferta,e.razon_social empresa,p.estado,
    DATE_FORMAT(p.fecha_postulacion,'%d/%m/%Y %H:%i') fecha_postulacion,COALESCE(pp.titular,'') titular,
    COALESCE(pp.ubicacion,'') ubicacion,COALESCE(pp.habilidades,'') habilidades,COALESCE(pp.cv_nombre,'') cv_nombre
  FROM postulaciones p JOIN usuarios u ON u.id_usuario=p.id_usuario JOIN ofertas o ON o.id_oferta=p.id_oferta
  JOIN empresas e ON e.id_empresa=o.id_empresa LEFT JOIN perfiles_postulantes pp ON pp.id_usuario=u.id_usuario
  WHERE p_modo='TODAS' OR (p_modo='USUARIO' AND p.id_usuario=p_id1) OR (p_modo='EMPRESA' AND e.id_usuario=p_id1)
    OR (p_modo='ID' AND p.id_postulacion=p_id1) OR (p_modo='EMPRESA_ID' AND p.id_postulacion=p_id1 AND e.id_usuario=p_id2)
  ORDER BY p.id_postulacion DESC;
END$$

CREATE PROCEDURE sp_postulacion_crear(IN p_usuario INT,IN p_oferta INT)
BEGIN
  INSERT INTO postulaciones(id_usuario,id_oferta,estado)
  SELECT p_usuario,o.id_oferta,'pendiente' FROM ofertas o JOIN empresas e ON e.id_empresa=o.id_empresa
  JOIN usuarios ue ON ue.id_usuario=e.id_usuario JOIN usuarios up ON up.id_usuario=p_usuario AND up.rol='POSTULANTE' AND up.estado='activo'
  JOIN verificaciones_conadis vc ON vc.id_usuario=up.id_usuario AND vc.estado='APROBADA' AND (vc.fecha_caducidad IS NULL OR vc.fecha_caducidad>=CURDATE())
  WHERE o.id_oferta=p_oferta AND o.estado='activa' AND e.estado_revision='aprobada' AND ue.estado='activo' AND ue.rol='EMPRESA'
    AND NOT EXISTS(SELECT 1 FROM postulaciones p WHERE p.id_usuario=p_usuario AND p.id_oferta=o.id_oferta);
  IF ROW_COUNT()<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='La oferta no esta disponible o ya existe la postulacion.'; END IF;
END$$

CREATE PROCEDURE sp_postulacion_actualizar_empresa(IN p_id INT,IN p_empresa_usuario INT,IN p_estado VARCHAR(20))
BEGIN
  IF NOT EXISTS(SELECT 1 FROM postulaciones p JOIN ofertas o ON o.id_oferta=p.id_oferta JOIN empresas e ON e.id_empresa=o.id_empresa WHERE p.id_postulacion=p_id AND e.id_usuario=p_empresa_usuario) THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Postulacion no disponible.'; END IF;
  UPDATE postulaciones p JOIN ofertas o ON o.id_oferta=p.id_oferta JOIN empresas e ON e.id_empresa=o.id_empresa
  SET p.estado=p_estado WHERE p.id_postulacion=p_id AND e.id_usuario=p_empresa_usuario;
END$$

CREATE PROCEDURE sp_postulacion_eliminar_usuario(IN p_id INT,IN p_usuario INT)
BEGIN
  IF NOT EXISTS(SELECT 1 FROM postulaciones WHERE id_postulacion=p_id AND id_usuario=p_usuario) THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Postulacion no disponible.'; END IF;
  DELETE FROM evaluaciones_rrhh WHERE id_postulacion=p_id;
  DELETE FROM postulaciones WHERE id_postulacion=p_id;
END$$

CREATE PROCEDURE sp_postulacion_eliminar_empresa(IN p_id INT,IN p_empresa_usuario INT)
BEGIN
  IF NOT EXISTS(SELECT 1 FROM postulaciones p JOIN ofertas o ON o.id_oferta=p.id_oferta JOIN empresas e ON e.id_empresa=o.id_empresa WHERE p.id_postulacion=p_id AND e.id_usuario=p_empresa_usuario) THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Postulacion no disponible.'; END IF;
  INSERT INTO notificaciones(id_usuario,tipo,titulo,mensaje)
  SELECT p.id_usuario,'POSTULACION_ELIMINADA','Postulacion eliminada',CONCAT('La empresa ',e.razon_social,' elimino tu postulacion a ',o.titulo,'.')
  FROM postulaciones p JOIN ofertas o ON o.id_oferta=p.id_oferta JOIN empresas e ON e.id_empresa=o.id_empresa WHERE p.id_postulacion=p_id;
  DELETE FROM evaluaciones_rrhh WHERE id_postulacion=p_id;
  DELETE FROM postulaciones WHERE id_postulacion=p_id;
END$$

CREATE PROCEDURE sp_evaluacion_listar(IN p_modo VARCHAR(10),IN p_actor INT)
BEGIN
  SELECT v.id_evaluacion,v.id_postulacion,v.id_evaluador,u.nombre nombre_postulante,ev.nombre nombre_evaluador,o.titulo titulo_oferta,
    e.razon_social razon_social_empresa,v.observaciones,v.retroalimentacion,v.resultado,v.estado,v.etapa,v.puntaje_cv,
    v.puntaje_entrevista,v.puntaje_desempeno,v.porcentaje_compatibilidad,v.fecha_creacion,v.fecha_actualizacion
  FROM evaluaciones_rrhh v JOIN postulaciones p ON p.id_postulacion=v.id_postulacion JOIN usuarios u ON u.id_usuario=p.id_usuario
  JOIN usuarios ev ON ev.id_usuario=v.id_evaluador JOIN ofertas o ON o.id_oferta=p.id_oferta JOIN empresas e ON e.id_empresa=o.id_empresa
  WHERE p_modo='TODAS' OR (p_modo='ACTOR' AND v.id_evaluador=p_actor) ORDER BY v.id_evaluacion DESC;
END$$

CREATE PROCEDURE sp_evaluacion_crear(IN p_postulacion INT,IN p_actor INT,IN p_observaciones VARCHAR(4000),IN p_retroalimentacion VARCHAR(4000),IN p_resultado VARCHAR(20),IN p_estado VARCHAR(20),IN p_etapa VARCHAR(30),IN p_cv INT,IN p_entrevista INT,IN p_desempeno INT,IN p_compatibilidad INT)
BEGIN
  INSERT INTO evaluaciones_rrhh(id_postulacion,id_evaluador,observaciones,retroalimentacion,resultado,estado,etapa,puntaje_cv,puntaje_entrevista,puntaje_desempeno,porcentaje_compatibilidad)
  VALUES(p_postulacion,p_actor,p_observaciones,p_retroalimentacion,p_resultado,p_estado,p_etapa,p_cv,p_entrevista,p_desempeno,p_compatibilidad);
END$$

CREATE PROCEDURE sp_evaluacion_actualizar(IN p_id INT,IN p_postulacion INT,IN p_actor INT,IN p_observaciones VARCHAR(4000),IN p_retroalimentacion VARCHAR(4000),IN p_resultado VARCHAR(20),IN p_estado VARCHAR(20),IN p_etapa VARCHAR(30),IN p_cv INT,IN p_entrevista INT,IN p_desempeno INT,IN p_compatibilidad INT)
BEGIN
  IF NOT EXISTS(SELECT 1 FROM evaluaciones_rrhh WHERE id_evaluacion=p_id AND id_evaluador=p_actor) THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Evaluacion no disponible.'; END IF;
  UPDATE evaluaciones_rrhh SET id_postulacion=p_postulacion,observaciones=p_observaciones,retroalimentacion=p_retroalimentacion,
    resultado=p_resultado,estado=p_estado,etapa=p_etapa,puntaje_cv=p_cv,puntaje_entrevista=p_entrevista,puntaje_desempeno=p_desempeno,porcentaje_compatibilidad=p_compatibilidad
  WHERE id_evaluacion=p_id AND id_evaluador=p_actor;
END$$

CREATE PROCEDURE sp_evaluacion_eliminar(IN p_id INT,IN p_actor INT)
BEGIN
  DELETE FROM evaluaciones_rrhh WHERE id_evaluacion=p_id AND id_evaluador=p_actor AND estado='BORRADOR';
  IF ROW_COUNT()<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Solo se eliminan evaluaciones propias en borrador.'; END IF;
END$$

CREATE PROCEDURE sp_incidencia_listar(IN p_modo VARCHAR(10),IN p_actor INT)
BEGIN
  SELECT i.*,ua.nombre nombre_usuario_afectado,ur.nombre nombre_responsable,ua.estado estado_cuenta,
    COALESCE(ua.intentos_fallidos,0) intentos_fallidos,ua.bloqueado_hasta,COALESCE(ua.motivo_bloqueo,'') motivo_bloqueo
  FROM incidencias_soporte i LEFT JOIN usuarios ua ON ua.id_usuario=i.id_usuario_afectado JOIN usuarios ur ON ur.id_usuario=i.id_responsable
  WHERE p_modo='TODAS' OR (p_modo='ACTOR' AND i.id_responsable=p_actor)
  ORDER BY FIELD(i.prioridad,'URGENTE','ALTA','MEDIA','BAJA'),i.id_incidencia DESC;
END$$

CREATE PROCEDURE sp_incidencia_crear_interna(IN p_actor INT,IN p_categoria VARCHAR(20),IN p_titulo VARCHAR(150),IN p_descripcion VARCHAR(4000),IN p_prioridad VARCHAR(10))
BEGIN
  INSERT INTO incidencias_soporte(id_creador,id_responsable,correo,titulo,descripcion,origen,categoria,prioridad,decision,estado,numero_ticket)
  SELECT id_usuario,id_usuario,correo,p_titulo,p_descripcion,'INTERNA',p_categoria,p_prioridad,'PENDIENTE','PENDIENTE',CONCAT('TMP-',LEFT(REPLACE(UUID(),'-',''),26))
  FROM usuarios WHERE id_usuario=p_actor AND rol='SOPORTE_TECNICO' AND estado='activo';
  IF ROW_COUNT()<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='La cuenta no tiene acceso de Soporte.'; END IF;
  UPDATE incidencias_soporte SET numero_ticket=CONCAT('INC-',LPAD(id_incidencia,8,'0')) WHERE id_incidencia=LAST_INSERT_ID();
END$$

CREATE PROCEDURE sp_incidencia_crear_externa(IN p_creador INT,IN p_correo VARCHAR(150),IN p_categoria VARCHAR(20),IN p_titulo VARCHAR(150),IN p_descripcion VARCHAR(4000),OUT p_id INT)
BEGIN
  INSERT INTO incidencias_soporte(id_creador,id_responsable,id_usuario_afectado,correo,titulo,descripcion,origen,categoria,prioridad,decision,estado,numero_ticket)
  SELECT p_creador,s.id_usuario,(SELECT u.id_usuario FROM usuarios u WHERE LOWER(u.correo)=LOWER(p_correo) LIMIT 1),
         p_correo,p_titulo,p_descripcion,'EXTERNA',p_categoria,'MEDIA','PENDIENTE','PENDIENTE',CONCAT('TMP-',LEFT(REPLACE(UUID(),'-',''),26))
  FROM usuarios s WHERE s.rol='SOPORTE_TECNICO' AND s.estado='activo' ORDER BY s.id_usuario LIMIT 1;
  IF ROW_COUNT()<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='No hay personal de soporte disponible.'; END IF;
  SET p_id=LAST_INSERT_ID();
  UPDATE incidencias_soporte SET numero_ticket=CONCAT('INC-',LPAD(id_incidencia,8,'0')) WHERE id_incidencia=p_id;
  INSERT INTO notificaciones(id_usuario,tipo,titulo,mensaje)
  SELECT id_responsable,'REPORTE_SOPORTE','Nuevo reporte recibido',CONCAT('Ticket ',numero_ticket,' · Categoría: ',categoria,' · ',titulo)
  FROM incidencias_soporte WHERE id_incidencia=p_id;
END$$

CREATE PROCEDURE sp_incidencia_actualizar(IN p_actor INT,IN p_id INT,IN p_titulo VARCHAR(150),IN p_descripcion VARCHAR(4000),IN p_categoria VARCHAR(20),IN p_prioridad VARCHAR(10),IN p_decision VARCHAR(20),IN p_estado VARCHAR(20),IN p_solucion VARCHAR(4000))
BEGIN
  IF NOT EXISTS(SELECT 1 FROM incidencias_soporte WHERE id_incidencia=p_id AND id_responsable=p_actor) THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Incidencia no disponible.'; END IF;
  UPDATE incidencias_soporte SET titulo=p_titulo,descripcion=p_descripcion,categoria=p_categoria,prioridad=p_prioridad,decision=p_decision,estado=p_estado,solucion=p_solucion
  WHERE id_incidencia=p_id AND id_responsable=p_actor;
END$$

CREATE PROCEDURE sp_incidencia_eliminar(IN p_actor INT,IN p_id INT)
BEGIN
  DELETE FROM incidencias_soporte WHERE id_incidencia=p_id AND id_creador=p_actor AND id_responsable=p_actor AND origen='INTERNA' AND estado='PENDIENTE' AND identidad_verificada=0;
  IF ROW_COUNT()<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Solo se eliminan incidencias internas propias, pendientes y sin auditoria.'; END IF;
END$$

DELIMITER ;

INSERT INTO esquema_version(version) VALUES ('2026.11.04')
ON DUPLICATE KEY UPDATE fecha_aplicacion=CURRENT_TIMESTAMP;

-- Modulos administrativos: Configuracion del sistema y CRUD de catalogo de discapacidades (2026-11-29).
CREATE TABLE IF NOT EXISTS configuracion_sistema (
    id_config INT AUTO_INCREMENT PRIMARY KEY,
    clave VARCHAR(60) NOT NULL UNIQUE,
    valor VARCHAR(255) NOT NULL,
    tipo ENUM('ENTERO','TEXTO','BOOLEANO') NOT NULL,
    descripcion VARCHAR(255) NOT NULL,
    valor_minimo INT NULL,
    valor_maximo INT NULL,
    fecha_actualizacion DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    id_actualizado_por INT NULL,
    CONSTRAINT fk_config_actualizado_por FOREIGN KEY (id_actualizado_por)
        REFERENCES usuarios(id_usuario) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Correccion idempotente para BD donde ya existia clave_temporal.horas_vigencia.
UPDATE configuracion_sistema
SET clave = 'clave_temporal.minutos_vigencia',
    valor = '30',
    valor_minimo = 10,
    valor_maximo = 1440,
    descripcion = 'Minutos de vigencia de las contraseñas temporales emitidas por Soporte'
WHERE clave = 'clave_temporal.horas_vigencia'
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT clave FROM configuracion_sistema) t
      WHERE t.clave = 'clave_temporal.minutos_vigencia'
  );
DELETE FROM configuracion_sistema WHERE clave = 'clave_temporal.horas_vigencia';

INSERT IGNORE INTO configuracion_sistema (clave, valor, tipo, descripcion, valor_minimo, valor_maximo) VALUES
    ('login.max_intentos', '3', 'ENTERO', 'Intentos fallidos máximos antes de bloquear el acceso', 1, 10),
    ('login.minutos_bloqueo', '60', 'ENTERO', 'Minutos de bloqueo tras superar los intentos fallidos de inicio de sesión', 5, 1440),
    ('otp.minutos_vigencia', '5', 'ENTERO', 'Minutos de vigencia de los códigos OTP de verificación y 2FA', 1, 60),
    ('otp.max_intentos', '5', 'ENTERO', 'Intentos máximos permitidos para validar un código OTP', 1, 10),
    ('sesion.minutos_inactividad', '30', 'ENTERO', 'Minutos de inactividad antes de cerrar la sesión automáticamente', 5, 480),
    ('clave_temporal.minutos_vigencia', '30', 'ENTERO', 'Minutos de vigencia de las contraseñas temporales emitidas por Soporte', 10, 1440),
    ('portal.nombre', 'IncluyeLab', 'TEXTO', 'Nombre visible del portal de empleo inclusivo', NULL, NULL),
    ('portal.correo_contacto', 'soporte@incluyelab.pe', 'TEXTO', 'Correo electrónico institucional de contacto del portal', NULL, NULL),
    ('portal.registro_empresas_abierto', 'true', 'BOOLEANO', 'Permite el registro público de nuevas cuentas de empresa', NULL, NULL),
    ('portal.registro_postulantes_abierto', 'true', 'BOOLEANO', 'Permite el registro público de nuevas cuentas de postulante', NULL, NULL);

DROP PROCEDURE IF EXISTS sp_config_listar;
DROP PROCEDURE IF EXISTS sp_config_obtener;
DROP PROCEDURE IF EXISTS sp_config_actualizar;
DROP PROCEDURE IF EXISTS sp_discapacidad_listar;
DROP PROCEDURE IF EXISTS sp_discapacidad_crear;
DROP PROCEDURE IF EXISTS sp_discapacidad_actualizar;
DROP PROCEDURE IF EXISTS sp_discapacidad_eliminar;

DELIMITER $$

CREATE PROCEDURE sp_config_listar()
BEGIN
    SELECT c.id_config, c.clave, c.valor, c.tipo, c.descripcion,
           c.valor_minimo, c.valor_maximo, c.fecha_actualizacion,
           c.id_actualizado_por, COALESCE(u.nombre, '') AS nombre_actualizado_por
    FROM configuracion_sistema c
    LEFT JOIN usuarios u ON u.id_usuario = c.id_actualizado_por
    ORDER BY c.id_config ASC;
END$$

CREATE PROCEDURE sp_config_obtener(IN p_clave VARCHAR(60))
BEGIN
    SELECT c.id_config, c.clave, c.valor, c.tipo, c.descripcion,
           c.valor_minimo, c.valor_maximo, c.fecha_actualizacion,
           c.id_actualizado_por, COALESCE(u.nombre, '') AS nombre_actualizado_por
    FROM configuracion_sistema c
    LEFT JOIN usuarios u ON u.id_usuario = c.id_actualizado_por
    WHERE c.clave = p_clave;
END$$

CREATE PROCEDURE sp_config_actualizar(IN p_id INT, IN p_valor VARCHAR(255), IN p_id_admin INT)
BEGIN
    DECLARE v_tipo VARCHAR(20);
    DECLARE v_min INT;
    DECLARE v_max INT;
    DECLARE v_limpio VARCHAR(255);
    DECLARE v_num BIGINT;
    DECLARE v_msg VARCHAR(128);

    IF NOT EXISTS(SELECT 1 FROM usuarios WHERE id_usuario = p_id_admin AND rol = 'ADMIN' AND estado = 'activo') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Solo un Administrador Central activo puede modificar la configuración.';
    END IF;

    SELECT tipo, valor_minimo, valor_maximo
      INTO v_tipo, v_min, v_max
    FROM configuracion_sistema
    WHERE id_config = p_id
    FOR UPDATE;

    IF v_tipo IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'El parámetro de configuración no existe.';
    END IF;

    SET v_limpio = TRIM(COALESCE(p_valor, ''));
    IF v_limpio = '' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'El valor del parámetro es obligatorio.';
    END IF;

    IF v_tipo = 'ENTERO' THEN
        IF v_limpio NOT REGEXP '^-?[0-9]{1,9}$' THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'El valor debe ser un número entero válido.';
        END IF;
        SET v_num = CAST(v_limpio AS SIGNED);
        IF (v_min IS NOT NULL AND v_num < v_min) OR (v_max IS NOT NULL AND v_num > v_max) THEN
            SET v_msg = CONCAT('El valor debe estar entre ', COALESCE(v_min, 0), ' y ', COALESCE(v_max, 0), '.');
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_msg;
        END IF;
        SET v_limpio = CAST(v_num AS CHAR);
    ELSEIF v_tipo = 'BOOLEANO' THEN
        SET v_limpio = LOWER(v_limpio);
        IF v_limpio NOT IN ('true', 'false') THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'El valor booleano debe ser true o false.';
        END IF;
    ELSE
        IF CHAR_LENGTH(v_limpio) > 255 THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'El texto supera el máximo de 255 caracteres.';
        END IF;
    END IF;

    UPDATE configuracion_sistema
    SET valor = v_limpio,
        id_actualizado_por = p_id_admin
    WHERE id_config = p_id;
END$$

CREATE PROCEDURE sp_discapacidad_listar()
BEGIN
    SELECT d.id_discapacidad, d.codigo, d.nombre,
           ((SELECT COUNT(*) FROM perfiles_postulantes p WHERE p.id_discapacidad = d.id_discapacidad)
            + (SELECT COUNT(*) FROM verificaciones_conadis v WHERE v.id_discapacidad = d.id_discapacidad)) AS total_usos
    FROM discapacidades d
    ORDER BY d.id_discapacidad ASC;
END$$

CREATE PROCEDURE sp_discapacidad_crear(IN p_codigo VARCHAR(40), IN p_nombre VARCHAR(180), OUT p_id INT)
BEGIN
    DECLARE v_codigo VARCHAR(40);
    DECLARE v_nombre VARCHAR(180);
    DECLARE v_next INT;

    SET v_codigo = LOWER(TRIM(COALESCE(p_codigo, '')));
    SET v_nombre = TRIM(COALESCE(p_nombre, ''));

    IF v_codigo = '' OR v_codigo NOT REGEXP '^[a-z0-9_]{2,40}$' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'El código debe tener entre 2 y 40 caracteres (minúsculas, números y guion bajo).';
    END IF;
    IF v_nombre = '' OR CHAR_LENGTH(v_nombre) < 2 OR CHAR_LENGTH(v_nombre) > 180 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'El nombre debe tener entre 2 y 180 caracteres.';
    END IF;
    IF EXISTS(SELECT 1 FROM discapacidades WHERE LOWER(codigo) = v_codigo) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Ya existe una discapacidad con ese código.';
    END IF;
    IF EXISTS(SELECT 1 FROM discapacidades WHERE LOWER(nombre) = LOWER(v_nombre)) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Ya existe una discapacidad con ese nombre.';
    END IF;

    SELECT COALESCE(MAX(id_discapacidad), 0) + 1 INTO v_next FROM discapacidades FOR UPDATE;
    IF v_next > 255 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Se alcanzó el límite máximo de registros en el catálogo.';
    END IF;

    INSERT INTO discapacidades (id_discapacidad, codigo, nombre)
    VALUES (v_next, v_codigo, v_nombre);
    SET p_id = v_next;
END$$

CREATE PROCEDURE sp_discapacidad_actualizar(IN p_id INT, IN p_codigo VARCHAR(40), IN p_nombre VARCHAR(180))
BEGIN
    DECLARE v_codigo VARCHAR(40);
    DECLARE v_nombre VARCHAR(180);

    IF NOT EXISTS(SELECT 1 FROM discapacidades WHERE id_discapacidad = p_id) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'La discapacidad seleccionada ya no existe.';
    END IF;

    SET v_codigo = LOWER(TRIM(COALESCE(p_codigo, '')));
    SET v_nombre = TRIM(COALESCE(p_nombre, ''));

    IF v_codigo = '' OR v_codigo NOT REGEXP '^[a-z0-9_]{2,40}$' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'El código debe tener entre 2 y 40 caracteres (minúsculas, números y guion bajo).';
    END IF;
    IF v_nombre = '' OR CHAR_LENGTH(v_nombre) < 2 OR CHAR_LENGTH(v_nombre) > 180 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'El nombre debe tener entre 2 y 180 caracteres.';
    END IF;
    IF EXISTS(SELECT 1 FROM discapacidades WHERE LOWER(codigo) = v_codigo AND id_discapacidad <> p_id) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Ya existe otra discapacidad con ese código.';
    END IF;
    IF EXISTS(SELECT 1 FROM discapacidades WHERE LOWER(nombre) = LOWER(v_nombre) AND id_discapacidad <> p_id) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Ya existe otra discapacidad con ese nombre.';
    END IF;

    UPDATE discapacidades
    SET codigo = v_codigo, nombre = v_nombre
    WHERE id_discapacidad = p_id;

    UPDATE perfiles_postulantes
    SET tipo_discapacidad = v_nombre
    WHERE id_discapacidad = p_id;
END$$

CREATE PROCEDURE sp_discapacidad_eliminar(IN p_id INT)
BEGIN
    IF NOT EXISTS(SELECT 1 FROM discapacidades WHERE id_discapacidad = p_id) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'La discapacidad seleccionada ya no existe.';
    END IF;

    IF EXISTS(SELECT 1 FROM perfiles_postulantes WHERE id_discapacidad = p_id)
       OR EXISTS(SELECT 1 FROM verificaciones_conadis WHERE id_discapacidad = p_id) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'No se puede eliminar: está en uso';
    END IF;

    DELETE FROM discapacidades WHERE id_discapacidad = p_id;
END$$

DELIMITER ;

INSERT INTO esquema_version(version) VALUES ('2026.11.29')
ON DUPLICATE KEY UPDATE fecha_aplicacion=CURRENT_TIMESTAMP;
