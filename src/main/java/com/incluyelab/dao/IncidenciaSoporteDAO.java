package com.incluyelab.dao;

import com.incluyelab.model.IncidenciaSoporte;
import com.incluyelab.model.UsuarioSoporte;
import com.incluyelab.security.Passwords;
import com.incluyelab.security.Roles;
import com.incluyelab.service.Configuracion;
import com.incluyelab.service.CorreoOtpService;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * DAO para la entidad {@link IncidenciaSoporte} (tabla {@code incidencias_soporte}).
 * Gestiona tickets externos/internos, verificación de identidad, recuperación de cuentas
 * y coordina trazabilidad mediante {@link AuditoriaSoporteDAO} y {@link NotificacionDAO}.
 */
public class IncidenciaSoporteDAO extends BaseDAO<IncidenciaSoporte> implements CrudDAO<IncidenciaSoporte> {

    // ==================== CRUD (interfaz CrudDAO) ====================
    // CRUD de incidencias internas que registra el personal de Soporte Técnico.

    @Override
    public void create(IncidenciaSoporte obj, int actorId) throws SQLException {
        crearInterna(obj, actorId);
    }

    @Override
    public IncidenciaSoporte read(int id) throws SQLException {
        return buscarPorId(id);
    }

    @Override
    public void update(IncidenciaSoporte obj, int actorId) throws SQLException {
        actualizar(obj, actorId);
    }

    @Override
    public void delete(int id, int actorId) throws SQLException {
        eliminar(id, actorId);
    }

    @Override
    public List<IncidenciaSoporte> listar() throws SQLException {
        return listarTodos();
    }

    private static final String SELECT_BASE =
            "SELECT i.id_incidencia, i.id_creador, i.id_responsable, i.id_usuario_afectado, "
            + "i.correo, i.titulo, i.descripcion, i.origen, i.categoria, i.prioridad, "
            + "i.decision, i.estado, i.solucion, i.fecha_creacion, i.fecha_actualizacion, "
            + "i.numero_ticket, i.identidad_verificada, i.metodo_verificacion, "
            + "i.motivo_accion, i.fecha_verificacion, "
            + "COALESCE(u.nombre, '') AS nombre_usuario_afectado, "
            + "COALESCE(resp.nombre, '') AS nombre_responsable, "
            + "COALESCE(u.estado, '') AS estado_cuenta, "
            + "COALESCE(u.intentos_fallidos, 0) AS intentos_fallidos, "
            + "u.bloqueado_hasta, "
            + "COALESCE(u.motivo_bloqueo, '') AS motivo_bloqueo "
            + "FROM incidencias_soporte i "
            + "LEFT JOIN usuarios u ON u.id_usuario = i.id_usuario_afectado "
            + "LEFT JOIN usuarios resp ON resp.id_usuario = i.id_responsable ";

    private final AuditoriaSoporteDAO auditoriaDao;
    private final NotificacionDAO notificacionDao;

    public IncidenciaSoporteDAO() {
        this(new AuditoriaSoporteDAO(), new NotificacionDAO());
    }

    public IncidenciaSoporteDAO(AuditoriaSoporteDAO auditoriaDao, NotificacionDAO notificacionDao) {
        this.auditoriaDao = auditoriaDao;
        this.notificacionDao = notificacionDao;
    }

    // ==================== CREATE ====================

    public int registrarExterna(IncidenciaSoporte incidencia) throws SQLException {
        if (incidencia == null) {
            throw new IllegalArgumentException("Completa los campos requeridos.");
        }
        String correo = incidencia.getCorreo();
        String titulo = incidencia.getTitulo();
        String descripcion = incidencia.getDescripcion();
        String categoria = incidencia.getCategoria();

        validarTexto(correo, 150);
        validarTexto(titulo, 150);
        validarTexto(descripcion, 4000);
        validarCategoria(categoria);
        if (!correo.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {
            throw new IllegalArgumentException("Ingresa un correo válido.");
        }

        return ejecutarEnTransaccion(cn -> {
            try (CallableStatement cs = cn.prepareCall("{CALL sp_incidencia_crear_externa(?, ?, ?, ?, ?, ?)}")) {
                if (incidencia.getIdCreador() == null) {
                    cs.setNull(1, Types.INTEGER);
                } else {
                    cs.setInt(1, incidencia.getIdCreador());
                }
                cs.setString(2, correo.trim());
                cs.setString(3, categoria);
                cs.setString(4, titulo.trim());
                cs.setString(5, descripcion.trim());
                cs.registerOutParameter(6, Types.INTEGER);
                cs.execute();
                int nuevoId = cs.getInt(6);
                incidencia.setIdIncidencia(nuevoId);
                return nuevoId;
            }
        });
    }

    public void crearInterna(IncidenciaSoporte incidencia, int actorId) throws SQLException {
        if (incidencia == null) {
            throw new IllegalArgumentException("Completa los campos requeridos.");
        }
        validarTexto(incidencia.getTitulo(), 150);
        validarTexto(incidencia.getDescripcion(), 4000);
        validarCategoria(incidencia.getCategoria());
        validarPrioridad(incidencia.getPrioridad());

        ejecutarEnTransaccionVoid(cn -> {
            autorizarSoporte(cn, actorId);
            llamarProcedimiento(cn, "{CALL sp_incidencia_crear_interna(?, ?, ?, ?, ?)}",
                    actorId,
                    incidencia.getCategoria(),
                    incidencia.getTitulo().trim(),
                    incidencia.getDescripcion().trim(),
                    incidencia.getPrioridad());
        });
    }

    // ==================== READ ====================

    public List<IncidenciaSoporte> listarTodos() throws SQLException {
        return listarPorProcedimiento("{CALL sp_incidencia_listar(?, ?)}", "TODAS", 0);
    }

    public List<IncidenciaSoporte> listarPorResponsable(int actorId) throws SQLException {
        return listarPorProcedimiento("{CALL sp_incidencia_listar(?, ?)}", "ACTOR", actorId);
    }

    public IncidenciaSoporte buscarPorId(int idIncidencia) throws SQLException {
        return consultarUno(SELECT_BASE + "WHERE i.id_incidencia = ?", idIncidencia);
    }

    public List<UsuarioSoporte> buscarUsuariosAfectados(int actorId, String termino) throws SQLException {
        String q = termino == null ? "" : termino.trim();
        if (q.length() > 120) {
            throw new IllegalArgumentException("La búsqueda es demasiado extensa.");
        }

        List<UsuarioSoporte> lista = new ArrayList<>();
        String sql = "SELECT u.id_usuario, u.nombre, u.correo, u.rol, u.estado, "
                + "u.intentos_fallidos, u.bloqueado_hasta, u.motivo_bloqueo, "
                + "u.requiere_cambio_clave, u.clave_temporal_expira "
                + "FROM usuarios u "
                + "WHERE EXISTS (SELECT 1 FROM usuarios s WHERE s.id_usuario = ? AND s.rol = 'SOPORTE_TECNICO' AND s.estado = 'activo') "
                + "AND u.rol IN ('POSTULANTE', 'EMPRESA') "
                + "AND (? = '' OR u.nombre LIKE CONCAT('%', ?, '%') OR u.correo LIKE CONCAT('%', ?, '%') OR CAST(u.id_usuario AS CHAR) = ?) "
                + "ORDER BY (u.bloqueado_hasta > NOW()) DESC, u.id_usuario DESC LIMIT 30";

        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, actorId, q, q, q, q);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    UsuarioSoporte u = new UsuarioSoporte();
                    u.setIdUsuario(rs.getInt(1));
                    u.setNombre(rs.getString(2));
                    u.setCorreoOculto(ocultarCorreo(rs.getString(3)));
                    u.setRol(rs.getString(4));
                    u.setEstado(rs.getString(5));
                    u.setIntentosFallidos(rs.getInt(6));
                    u.setBloqueadoHasta(fechaHora(rs.getTimestamp(7)));
                    u.setMotivoBloqueo(rs.getString(8));
                    u.setRequiereCambioClave(rs.getBoolean(9));
                    u.setClaveTemporalExpira(fechaHora(rs.getTimestamp(10)));
                    lista.add(u);
                }
            }
        }
        return lista;
    }

    // ==================== UPDATE & ACTIONS ====================

    public void actualizar(IncidenciaSoporte incidencia, int actorId) throws SQLException {
        if (incidencia == null) {
            throw new IllegalArgumentException("Completa los campos requeridos.");
        }
        String titulo = incidencia.getTitulo();
        String descripcion = incidencia.getDescripcion();
        String solucion = incidencia.getSolucion();
        String categoria = incidencia.getCategoria();
        String prioridad = incidencia.getPrioridad();
        String decision = incidencia.getDecision();
        String estado = incidencia.getEstado();

        validarTexto(titulo, 150);
        validarTexto(descripcion, 4000);
        validarOpcional(solucion, 4000);
        validarCategoria(categoria);
        validarPrioridad(prioridad);

        if (!Arrays.asList("PENDIENTE", "ACEPTADA", "RECHAZADA").contains(decision)
                || !Arrays.asList("PENDIENTE", "EN_PROCESO", "RESUELTA").contains(estado)) {
            throw new IllegalArgumentException("Selecciona estados válidos.");
        }

        try (Connection cn = obtenerConexion()) {
            autorizarSoporte(cn, actorId);
            llamarProcedimiento(cn, "{CALL sp_incidencia_actualizar(?, ?, ?, ?, ?, ?, ?, ?, ?)}",
                    actorId,
                    incidencia.getIdIncidencia(),
                    titulo.trim(),
                    descripcion.trim(),
                    categoria,
                    prioridad,
                    decision,
                    estado,
                    solucion.trim());
        }
    }

    public void verificarIdentidad(
            int actorId,
            int idIncidencia,
            int idUsuario,
            String metodo,
            String motivo,
            String correoConfirmado,
            boolean confirmada) throws SQLException {

        validarTexto(motivo, 1000);
        validarMetodo(metodo);
        validarTexto(correoConfirmado, 150);

        boolean coincide = ejecutarEnTransaccion(cn -> {
            autorizarSoporte(cn, actorId);
            asegurarTicketAsignado(cn, actorId, idIncidencia);

            String correoReal;
            String rolObjetivo;
            try (PreparedStatement ps = cn.prepareStatement(
                    "SELECT correo, rol FROM usuarios WHERE id_usuario = ? FOR UPDATE")) {
                ps.setInt(1, idUsuario);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("La cuenta seleccionada no existe.");
                    }
                    correoReal = rs.getString(1);
                    rolObjetivo = rs.getString(2);
                }
            }
            if (Roles.esInterno(rolObjetivo) || idUsuario == actorId) {
                throw new IllegalArgumentException(
                        "Soporte Técnico no puede verificar ni recuperar cuentas administrativas o internas.");
            }

            boolean resultado = confirmada && correoReal.equalsIgnoreCase(correoConfirmado.trim());
            auditoriaDao.registrar(cn,
                    idIncidencia,
                    idUsuario,
                    actorId,
                    resultado ? "IDENTIDAD_VERIFICADA" : "IDENTIDAD_RECHAZADA",
                    motivo,
                    resultado ? "EXITO" : "RECHAZADO",
                    metodo);

            if (resultado) {
                String sqlUpdate = "UPDATE incidencias_soporte "
                        + "SET id_usuario_afectado = ?, correo = ?, identidad_verificada = 1, "
                        + "metodo_verificacion = ?, motivo_accion = ?, fecha_verificacion = NOW(), "
                        + "decision = 'ACEPTADA', estado = 'EN_PROCESO' "
                        + "WHERE id_incidencia = ? AND id_responsable = ? AND identidad_verificada = 0";
                try (PreparedStatement ps = cn.prepareStatement(sqlUpdate)) {
                    asignarParametros(ps, idUsuario, correoReal, metodo, motivo, idIncidencia, actorId);
                    if (ps.executeUpdate() != 1) {
                        throw new IllegalArgumentException("La identidad ya fue verificada o la incidencia no está disponible.");
                    }
                }
            }
            return resultado;
        });

        if (!coincide) {
            throw new IllegalArgumentException(
                    "La identidad no fue verificada: el correo confirmado no coincide con la cuenta seleccionada.");
        }
    }

    public void desbloquearCuenta(int actorId, int idIncidencia) throws SQLException {
        ejecutarEnTransaccionVoid(cn -> {
            CuentaTicket c = obtenerCuentaVerificada(cn, actorId, idIncidencia);
            asegurarAccionNueva(cn, idIncidencia, "CUENTA_DESBLOQUEADA");
            if (!"activo".equals(c.estado)) {
                throw new IllegalArgumentException(
                        "La cuenta está deshabilitada administrativamente. Solo el Administrador Central puede reactivarla.");
            }

            String sqlDesbloqueo = "UPDATE usuarios SET intentos_fallidos = 0, bloqueado_hasta = NULL, "
                    + "motivo_bloqueo = '' WHERE id_usuario = ? AND estado = 'activo'";
            try (PreparedStatement ps = cn.prepareStatement(sqlDesbloqueo)) {
                ps.setInt(1, c.usuario);
                if (ps.executeUpdate() != 1) {
                    throw new IllegalArgumentException("No se pudo desbloquear la cuenta.");
                }
            }

            String sqlIncidencia = "UPDATE incidencias_soporte "
                    + "SET solucion = CONCAT(solucion, IF(solucion = '', '', '\\n'), "
                    + "'Cuenta desbloqueada después de verificar identidad.'), estado = 'RESUELTA' "
                    + "WHERE id_incidencia = ?";
            try (PreparedStatement ps = cn.prepareStatement(sqlIncidencia)) {
                ps.setInt(1, idIncidencia);
                ps.executeUpdate();
            }

            notificacionDao.registrar(cn, c.usuario, "CUENTA_DESBLOQUEADA", "Cuenta desbloqueada",
                    "Soporte Técnico desbloqueó tu cuenta mediante el ticket " + c.ticket
                            + ". Si no solicitaste esta acción, repórtala de inmediato.");
            auditoriaDao.registrar(cn, idIncidencia, c.usuario, actorId,
                    "CUENTA_DESBLOQUEADA", c.motivo, "EXITO", c.metodo);
        });
    }

    public String restablecerClave(int actorId, int idIncidencia, String temporal) throws SQLException {
        Passwords.requireStrong(temporal);

        return ejecutarEnTransaccion(cn -> {
            CuentaTicket c = obtenerCuentaVerificada(cn, actorId, idIncidencia);
            asegurarAccionNueva(cn, idIncidencia, "CLAVE_TEMPORAL_GENERADA");
            if (!"activo".equals(c.estado)) {
                throw new IllegalArgumentException(
                        "La cuenta está deshabilitada administrativamente. Solo el Administrador Central puede reactivarla.");
            }

            int minutosVigencia = Math.max(10,
                    Configuracion.getInt(Configuracion.CLAVE_TEMPORAL_MINUTOS_VIGENCIA, 30));
            String textoVigencia = minutosVigencia + " minutos";
            String sqlUsuario = "UPDATE usuarios SET contrasena = ?, intentos_fallidos = 0, "
                    + "bloqueado_hasta = NULL, motivo_bloqueo = '', requiere_cambio_clave = 1, "
                    + "clave_temporal_expira = DATE_ADD(NOW(), INTERVAL ? MINUTE) "
                    + "WHERE id_usuario = ? AND estado = 'activo'";
            try (PreparedStatement ps = cn.prepareStatement(sqlUsuario)) {
                ps.setString(1, Passwords.hash(temporal));
                ps.setInt(2, minutosVigencia);
                ps.setInt(3, c.usuario);
                if (ps.executeUpdate() != 1) {
                    throw new IllegalArgumentException("No se pudo generar la clave temporal.");
                }
            }

            String sqlIncidencia = "UPDATE incidencias_soporte "
                    + "SET solucion = CONCAT(solucion, IF(solucion = '', '', '\\n'), ?), "
                    + "estado = 'RESUELTA' WHERE id_incidencia = ?";
            try (PreparedStatement ps = cn.prepareStatement(sqlIncidencia)) {
                asignarParametros(ps,
                        "Clave temporal enviada al correo registrado del titular (vigencia " + textoVigencia + "; cambio obligatorio).",
                        idIncidencia);
                ps.executeUpdate();
            }

            notificacionDao.registrar(cn, c.usuario, "CLAVE_TEMPORAL", "Contraseña temporal generada",
                    "Soporte Técnico envió una contraseña temporal a tu correo registrado para el ticket " + c.ticket
                            + ". Vence en " + textoVigencia + " y deberás cambiarla al ingresar.");
            auditoriaDao.registrar(cn, idIncidencia, c.usuario, actorId,
                    "CLAVE_TEMPORAL_GENERADA", c.motivo, "EXITO", c.metodo);
            // Se envía directamente al titular antes del commit: si el correo falla, se revierte el cambio.
            new CorreoOtpService().enviarClaveTemporal(c.correo, temporal, c.ticket, minutosVigencia);
            return ocultarCorreo(c.correo);
        });
    }

    public void enviarNotificacion(int actorId, int idIncidencia, String mensaje) throws SQLException {
        validarTexto(mensaje, 1000);

        ejecutarEnTransaccionVoid(cn -> {
            CuentaTicket c = obtenerCuentaVerificada(cn, actorId, idIncidencia);
            notificacionDao.registrar(cn, c.usuario, "MENSAJE_SOPORTE", "Actualización de Soporte",
                    mensaje.trim() + " · Ticket " + c.ticket);
            auditoriaDao.registrar(cn, idIncidencia, c.usuario, actorId,
                    "NOTIFICACION_ENVIADA", c.motivo, "EXITO", c.metodo);
        });
    }

    // ==================== DELETE ====================

    public void eliminar(int idIncidencia, int actorId) throws SQLException {
        try (Connection cn = obtenerConexion()) {
            autorizarSoporte(cn, actorId);
            llamarProcedimiento(cn, "{CALL sp_incidencia_eliminar(?, ?)}", actorId, idIncidencia);
        }
    }

    // ==================== MAPPER ====================

    @Override
    protected IncidenciaSoporte mapear(ResultSet rs) throws SQLException {
        IncidenciaSoporte i = new IncidenciaSoporte();
        i.setIdIncidencia(rs.getInt("id_incidencia"));
        i.setIdCreador(enteroNullable(rs, "id_creador"));
        i.setIdResponsable(rs.getInt("id_responsable"));
        i.setIdUsuarioAfectado(enteroNullable(rs, "id_usuario_afectado"));
        i.setCorreo(rs.getString("correo"));
        i.setCorreoOculto(ocultarCorreo(rs.getString("correo")));
        i.setTitulo(rs.getString("titulo"));
        i.setDescripcion(rs.getString("descripcion"));
        i.setOrigen(rs.getString("origen"));
        i.setCategoria(rs.getString("categoria"));
        i.setPrioridad(rs.getString("prioridad"));
        i.setDecision(rs.getString("decision"));
        i.setEstado(rs.getString("estado"));
        i.setSolucion(rs.getString("solucion"));
        i.setNombreUsuarioAfectado(rs.getString("nombre_usuario_afectado"));
        i.setNombreResponsable(rs.getString("nombre_responsable"));
        i.setFechaCreacion(fechaHora(rs, "fecha_creacion"));
        i.setFechaActualizacion(fechaHora(rs, "fecha_actualizacion"));
        i.setNumeroTicket(rs.getString("numero_ticket"));
        i.setIdentidadVerificada(rs.getBoolean("identidad_verificada"));
        i.setMetodoVerificacion(rs.getString("metodo_verificacion"));
        i.setMotivoAccion(rs.getString("motivo_accion"));
        i.setFechaVerificacion(fechaHora(rs, "fecha_verificacion"));
        i.setEstadoCuenta(rs.getString("estado_cuenta"));
        i.setIntentosFallidos(rs.getInt("intentos_fallidos"));
        i.setBloqueadoHasta(fechaHora(rs, "bloqueado_hasta"));
        i.setMotivoBloqueo(rs.getString("motivo_bloqueo"));
        return i;
    }

    private CuentaTicket obtenerCuentaVerificada(Connection cn, int actorId, int idIncidencia) throws SQLException {
        autorizarSoporte(cn, actorId);
        String sql = "SELECT i.id_usuario_afectado, i.numero_ticket, i.metodo_verificacion, "
                + "i.motivo_accion, u.estado, u.correo, u.rol "
                + "FROM incidencias_soporte i "
                + "JOIN usuarios u ON u.id_usuario = i.id_usuario_afectado "
                + "WHERE i.id_incidencia = ? AND i.id_responsable = ? "
                + "AND i.identidad_verificada = 1 AND i.categoria IN ('ACCESO', 'SEGURIDAD') FOR UPDATE";
        try (PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, idIncidencia, actorId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalArgumentException(
                            "Verifica la identidad en un ticket de Acceso o Seguridad antes de continuar.");
                }
                CuentaTicket c = new CuentaTicket();
                c.usuario = rs.getInt(1);
                c.ticket = rs.getString(2);
                c.metodo = rs.getString(3);
                c.motivo = rs.getString(4);
                c.estado = rs.getString(5);
                c.correo = rs.getString(6);
                c.rol = rs.getString(7);
                if (Roles.esInterno(c.rol) || c.usuario == actorId) {
                    throw new IllegalArgumentException(
                            "Soporte Técnico no puede gestionar ni recuperar cuentas administrativas o internas.");
                }
                return c;
            }
        }
    }

    private void asegurarTicketAsignado(Connection cn, int actorId, int idIncidencia) throws SQLException {
        String sql = "SELECT 1 FROM incidencias_soporte WHERE id_incidencia = ? AND id_responsable = ? FOR UPDATE";
        if (!existe(cn, sql, idIncidencia, actorId)) {
            throw new IllegalArgumentException("El ticket no existe o no está asignado a tu cuenta.");
        }
    }

    private void autorizarSoporte(Connection cn, int actorId) throws SQLException {
        String sql = "SELECT 1 FROM usuarios WHERE id_usuario = ? AND rol = 'SOPORTE_TECNICO' AND estado = 'activo'";
        if (!existe(cn, sql, actorId)) {
            throw new IllegalArgumentException("La cuenta ya no tiene permisos de Soporte Técnico.");
        }
    }

    private void asegurarAccionNueva(Connection cn, int idIncidencia, String accion) throws SQLException {
        if (auditoriaDao.existeAccionExitosa(cn, idIncidencia, accion)) {
            throw new IllegalArgumentException(
                    "Esta acción ya fue realizada para el ticket. Crea una nueva incidencia si necesitas repetirla.");
        }
    }

    private static String ocultarCorreo(String correo) {
        if (correo == null || correo.isEmpty()) {
            return "";
        }
        int arroba = correo.indexOf('@');
        if (arroba < 1) {
            return "***";
        }
        String local = correo.substring(0, arroba);
        String dominio = correo.substring(arroba);
        return local.substring(0, 1) + "***" + (local.length() > 1 ? local.substring(local.length() - 1) : "") + dominio;
    }

    private void validarTexto(String valor, int max) {
        if (valor == null || valor.trim().isEmpty() || valor.length() > max) {
            throw new IllegalArgumentException("Completa los campos requeridos.");
        }
    }

    private void validarOpcional(String valor, int max) {
        if (valor == null || valor.length() > max) {
            throw new IllegalArgumentException("El texto es demasiado extenso.");
        }
    }

    private void validarPrioridad(String prioridad) {
        if (!Arrays.asList("BAJA", "MEDIA", "ALTA", "URGENTE").contains(prioridad)) {
            throw new IllegalArgumentException("Prioridad no válida.");
        }
    }

    private void validarCategoria(String categoria) {
        if (!Arrays.asList("SEGURIDAD", "ACCESO", "INFRACCION", "TECNICO", "OTRO").contains(categoria)) {
            throw new IllegalArgumentException("Categoría no válida.");
        }
    }

    private void validarMetodo(String metodo) {
        if (!Arrays.asList("CORREO_REGISTRADO", "DOCUMENTO_REGISTRADO", "VIDEOLLAMADA", "OTRO").contains(metodo)) {
            throw new IllegalArgumentException("Selecciona un método de verificación válido.");
        }
    }

    private static final class CuentaTicket {
        int usuario;
        String ticket;
        String metodo;
        String motivo;
        String estado;
        String correo;
        String rol;
    }
}
