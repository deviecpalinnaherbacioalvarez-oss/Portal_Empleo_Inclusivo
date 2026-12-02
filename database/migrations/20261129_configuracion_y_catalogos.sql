-- Migracion idempotente (2026-11-29):
-- Modulo 1: tabla configuracion_sistema + parametros iniciales + 3 stored procedures.
-- Modulo 2: 4 stored procedures CRUD para el catalogo de discapacidades.
SET NAMES utf8mb4;
USE portal_empleo_inclusivo;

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
ON DUPLICATE KEY UPDATE fecha_aplicacion = CURRENT_TIMESTAMP;
