package com.incluyelab.dao;

import com.incluyelab.model.Discapacidad;
import com.incluyelab.model.NecesidadesAccesibilidad;
import com.incluyelab.model.VerificacionConadis;
import com.incluyelab.security.ConadisValidator;
import com.incluyelab.service.VerificadorConadisNoConfigurado;
import com.incluyelab.service.VerificadorConadisOficial;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * DAO para la entidad {@link VerificacionConadis}.
 * Gestiona solicitudes de acreditación CONADIS, consulta documental,
 * revisión manual por Recursos Humanos y coordinación de historial y notificaciones.
 */
public class VerificacionConadisDAO extends BaseDAO<VerificacionConadis> {

    public static final String ESTADO_SQL =
            "CASE WHEN u.rol <> 'POSTULANTE' THEN 'NO_APLICA' "
            + "WHEN v.id_verificacion IS NULL THEN 'SIN_ENVIAR' "
            + "WHEN v.estado = 'APROBADA' AND v.fecha_caducidad < CURDATE() THEN 'VENCIDA' "
            + "ELSE v.estado END";

    private static final String SELECT_BASE =
            "SELECT v.*, u.nombre AS nombre_cuenta, u.correo AS correo_cuenta, "
            + "r.nombre AS nombre_revisor, d.nombre AS nombre_discapacidad "
            + "FROM verificaciones_conadis v "
            + "JOIN usuarios u ON u.id_usuario = v.id_usuario "
            + "LEFT JOIN usuarios r ON r.id_usuario = v.id_revisor "
            + "LEFT JOIN discapacidades d ON d.id_discapacidad = v.id_discapacidad ";

    private static final List<String> ESTADOS_VALIDOS =
            Arrays.asList("PENDIENTE", "APROBADA", "RECHAZADA", "VENCIDA");

    private final VerificadorConadisOficial verificadorOficial;
    private final HistorialConadisDAO historialDao;
    private final NotificacionDAO notificacionDao;

    public VerificacionConadisDAO() {
        this(new VerificadorConadisNoConfigurado(), new HistorialConadisDAO(), new NotificacionDAO());
    }

    public VerificacionConadisDAO(VerificadorConadisOficial verificadorOficial) {
        this(verificadorOficial, new HistorialConadisDAO(), new NotificacionDAO());
    }

    public VerificacionConadisDAO(
            VerificadorConadisOficial verificadorOficial,
            HistorialConadisDAO historialDao,
            NotificacionDAO notificacionDao) {
        this.verificadorOficial = verificadorOficial;
        this.historialDao = historialDao;
        this.notificacionDao = notificacionDao;
    }

    public static final class DiscapacidadOpcion {
        private final int id;
        private final String nombre;

        public DiscapacidadOpcion(int id, String nombre) {
            this.id = id;
            this.nombre = nombre;
        }

        public int getId() {
            return id;
        }

        public String getNombre() {
            return nombre;
        }
    }

    public static final class ResultadoEnvio {
        private final String estado;

        ResultadoEnvio(String estado) {
            this.estado = estado;
        }

        public String getEstado() {
            return estado;
        }
    }

    // ==================== CREATE ====================

    public ResultadoEnvio enviarSolicitud(int idUsuario, String rui, String archivo) throws SQLException {
        return ejecutarEnTransaccion(cn -> enviarSolicitud(cn, idUsuario, rui, archivo));
    }

    ResultadoEnvio enviarSolicitud(Connection cn, int idUsuario, String rui, String archivo) throws SQLException {
        String ruiValidado = ConadisValidator.rui(rui);
        if (archivo == null || !archivo.matches("[a-f0-9-]{36}\\.jpg")) {
            throw new IllegalArgumentException("Adjunta una fotografía válida del carnet.");
        }

        String sqlUsuario = "SELECT 1 FROM usuarios WHERE id_usuario = ? AND rol = 'POSTULANTE' AND estado = 'activo' FOR UPDATE";
        if (!existe(cn, sqlUsuario, idUsuario)) {
            throw new IllegalArgumentException("La cuenta postulante no está disponible.");
        }

        String sqlRuiDuplicado = "SELECT 1 FROM verificaciones_conadis WHERE id_usuario <> ? AND rui = ? LIMIT 1";
        if (existe(cn, sqlRuiDuplicado, idUsuario, ruiValidado)) {
            throw new IllegalArgumentException("El RUI ingresado ya está asociado a otra cuenta.");
        }

        Integer idVerificacion = null;
        String estadoActual = null;
        LocalDate caducidad = null;
        String sqlActual = "SELECT id_verificacion, estado, fecha_caducidad FROM verificaciones_conadis WHERE id_usuario = ? FOR UPDATE";
        try (PreparedStatement ps = cn.prepareStatement(sqlActual)) {
            ps.setInt(1, idUsuario);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    idVerificacion = rs.getInt(1);
                    estadoActual = rs.getString(2);
                    caducidad = rs.getObject(3, LocalDate.class);
                }
            }
        }

        if ("APROBADA".equals(estadoActual) && caducidad != null && caducidad.isBefore(LocalDate.now())) {
            estadoActual = "VENCIDA";
        }
        if (idVerificacion != null && !"RECHAZADA".equals(estadoActual) && !"VENCIDA".equals(estadoActual)) {
            throw new IllegalArgumentException("Tu solicitud está pendiente o aprobada y no admite un nuevo envío.");
        }

        if (idVerificacion == null) {
            String sqlInsert = "INSERT INTO verificaciones_conadis"
                    + "(id_usuario, rui, carnet_archivo, estado, observacion_sistema, revision_rrhh, fecha_envio, consentimiento_datos_at) "
                    + "VALUES(?, ?, ?, 'PENDIENTE', 'Pendiente de revisión manual por Recursos Humanos.', 1, NOW(), NOW())";
            try (PreparedStatement ps = cn.prepareStatement(sqlInsert, Statement.RETURN_GENERATED_KEYS)) {
                asignarParametros(ps, idUsuario, ruiValidado, archivo);
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (!rs.next()) {
                        throw new SQLException("No se generó la solicitud.");
                    }
                    idVerificacion = rs.getInt(1);
                }
            }
        } else {
            historialDao.registrar(cn, idVerificacion, estadoActual,
                    "Solicitud anterior conservada antes del reenvío", null, "ARCHIVADA_POR_REENVIO");
            String sqlReenvio = "UPDATE verificaciones_conadis "
                    + "SET rui = ?, carnet_archivo = ?, dni = NULL, apellidos = NULL, nombres = NULL, "
                    + "fecha_caducidad = NULL, id_discapacidad = NULL, estado = 'PENDIENTE', metodo = NULL, "
                    + "motivo = '', observacion_sistema = 'Pendiente de revisión manual por Recursos Humanos.', "
                    + "id_revisor = NULL, fecha_revision = NULL, envios = envios + 1, "
                    + "fecha_envio = NOW(), consentimiento_datos_at = NOW(), revision_rrhh = 1 "
                    + "WHERE id_verificacion = ?";
            try (PreparedStatement ps = cn.prepareStatement(sqlReenvio)) {
                asignarParametros(ps, ruiValidado, archivo, idVerificacion);
                ps.executeUpdate();
            }
        }

        historialDao.registrar(cn, idVerificacion, "PENDIENTE", "", null, "SOLICITUD_ENVIADA");
        return new ResultadoEnvio("PENDIENTE");
    }

    // ==================== READ ====================

    public String estado(int idUsuario) throws SQLException {
        String sql = "SELECT " + ESTADO_SQL + " "
                + "FROM usuarios u "
                + "LEFT JOIN verificaciones_conadis v ON v.id_usuario = u.id_usuario "
                + "WHERE u.id_usuario = ?";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setInt(1, idUsuario);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : "SIN_ENVIAR";
            }
        }
    }

    public VerificacionConadis buscarPorId(int idVerificacion) throws SQLException {
        return consultarUno(SELECT_BASE + "WHERE v.id_verificacion = ?", idVerificacion);
    }

    public VerificacionConadis buscarPorUsuario(int idUsuario) throws SQLException {
        return consultarUno(SELECT_BASE + "WHERE v.id_usuario = ?", idUsuario);
    }

    public String obtenerArchivoCarnet(int idUsuario) throws SQLException {
        String sql = "SELECT carnet_archivo FROM verificaciones_conadis WHERE id_usuario = ?";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setInt(1, idUsuario);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    public List<VerificacionConadis> listarTodos() throws SQLException {
        return listar("", "");
    }

    public List<VerificacionConadis> listar(String estado, String busqueda) throws SQLException {
        String filtroEstado = estado == null ? "" : estado.trim().toUpperCase();
        if (!filtroEstado.isEmpty() && !ESTADOS_VALIDOS.contains(filtroEstado)) {
            throw new IllegalArgumentException("Estado de verificación no válido.");
        }
        String texto = busqueda == null ? "" : busqueda.trim();
        if (texto.length() > 120) {
            throw new IllegalArgumentException("La búsqueda es demasiado extensa.");
        }

        StringBuilder sql = new StringBuilder(SELECT_BASE).append("WHERE 1 = 1 ");
        List<Object> valores = new ArrayList<>();
        if (!filtroEstado.isEmpty()) {
            sql.append("AND ").append(ESTADO_SQL).append(" = ? ");
            valores.add(filtroEstado);
        }
        if (!texto.isEmpty()) {
            sql.append("AND (u.nombre LIKE ? OR u.correo LIKE ? OR COALESCE(v.dni, '') LIKE ? OR v.rui LIKE ?) ");
            String like = "%" + texto + "%";
            for (int i = 0; i < 4; i++) {
                valores.add(like);
            }
        }
        sql.append("ORDER BY FIELD(").append(ESTADO_SQL)
                .append(", 'PENDIENTE', 'RECHAZADA', 'VENCIDA', 'APROBADA'), "
                        + "COALESCE(v.fecha_revision, v.fecha_envio) DESC LIMIT 500");

        return consultarLista(sql.toString(), valores.toArray());
    }

    public int contarPendientes() throws SQLException {
        String sql = "SELECT COUNT(*) FROM verificaciones_conadis WHERE estado = 'PENDIENTE'";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public List<DiscapacidadOpcion> listarDiscapacidades() {
        List<DiscapacidadOpcion> lista = new ArrayList<>();
        try {
            for (Discapacidad d : DAOFactory.discapacidad().listarTodos()) {
                lista.add(new DiscapacidadOpcion(d.getIdDiscapacidad(), d.getNombre()));
            }
        } catch (Exception ex) {
            int idx = 1;
            for (NecesidadesAccesibilidad.Necesidad n : NecesidadesAccesibilidad.catalogo()) {
                lista.add(new DiscapacidadOpcion(idx++, n.getNombre()));
            }
        }
        return lista;
    }

    // ==================== UPDATE ====================

    public void revisar(
            int idUsuario,
            String decision,
            String motivo,
            int idRevisor,
            String rui,
            String dni,
            String apellidos,
            String nombres,
            String fecha,
            Integer idDiscapacidad) throws SQLException {

        boolean aprobar = "aprobar".equals(decision);
        boolean rechazar = "rechazar".equals(decision);
        boolean vencer = "vencer".equals(decision);
        if (!aprobar && !rechazar && !vencer) {
            throw new IllegalArgumentException("Selecciona una decisión válida.");
        }

        String observacion = motivo == null ? "" : motivo.trim();
        if (observacion.length() > 1000 || ((rechazar || vencer) && observacion.length() < 10)) {
            throw new IllegalArgumentException("Explica el rechazo o vencimiento con entre 10 y 1000 caracteres.");
        }

        LocalDate caducidad = null;
        String ruiValidado = rui;
        String dniValidado = dni;
        String apellidosValidados = apellidos;
        String nombresValidados = nombres;
        if (aprobar) {
            ruiValidado = ConadisValidator.rui(rui);
            dniValidado = ConadisValidator.dni(dni);
            apellidosValidados = ConadisValidator.nombre(apellidos, "Apellidos");
            nombresValidados = ConadisValidator.nombre(nombres, "Nombres");
            caducidad = ConadisValidator.caducidad(fecha);
            if (idDiscapacidad == null || idDiscapacidad < 1) {
                throw new IllegalArgumentException("Selecciona el tipo de discapacidad acreditado en el carnet CONADIS.");
            }
        }

        final String ruiFinal = ruiValidado;
        final String dniFinal = dniValidado;
        final String apellidosFinal = apellidosValidados;
        final String nombresFinal = nombresValidados;
        final LocalDate caducidadFinal = caducidad;

        ejecutarEnTransaccionVoid(cn -> {
            autorizarRevisor(cn, idRevisor);

            int idVerificacion;
            String ruiRegistrado;
            String estadoActual;
            String archivo;
            String sqlSolicitud = "SELECT v.id_verificacion, v.rui, v.estado, v.carnet_archivo "
                    + "FROM verificaciones_conadis v "
                    + "JOIN usuarios u ON u.id_usuario = v.id_usuario "
                    + "WHERE v.id_usuario = ? AND u.rol = 'POSTULANTE' AND u.estado = 'activo' FOR UPDATE";
            try (PreparedStatement ps = cn.prepareStatement(sqlSolicitud)) {
                ps.setInt(1, idUsuario);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("La solicitud no está disponible.");
                    }
                    idVerificacion = rs.getInt(1);
                    ruiRegistrado = rs.getString(2);
                    estadoActual = rs.getString(3);
                    archivo = rs.getString(4);
                }
            }

            if ((aprobar || rechazar) && !"PENDIENTE".equals(estadoActual)) {
                throw new IllegalArgumentException("La solicitud ya fue resuelta.");
            }
            if (vencer && !"PENDIENTE".equals(estadoActual) && !"APROBADA".equals(estadoActual)) {
                throw new IllegalArgumentException("Solo una solicitud pendiente o aprobada puede marcarse como vencida.");
            }

            if (aprobar) {
                if (archivo == null || archivo.isEmpty()) {
                    throw new IllegalArgumentException("No se puede aprobar sin fotografía del carnet.");
                }
                if (!ruiFinal.equals(ruiRegistrado)) {
                    throw new IllegalArgumentException("El RUI revisado no coincide con el enviado por el postulante.");
                }
                String sqlDuplicado = "SELECT 1 FROM verificaciones_conadis WHERE id_usuario <> ? AND (rui = ? OR dni = ?) LIMIT 1";
                if (existe(cn, sqlDuplicado, idUsuario, ruiFinal, dniFinal)) {
                    throw new IllegalArgumentException("El RUI o DNI ya está asociado a otra cuenta.");
                }
                if (verificadorOficial.estaDisponible()
                        && verificadorOficial.verificar(ruiFinal, dniFinal) == VerificadorConadisOficial.Resultado.NO_COINCIDE) {
                    throw new IllegalArgumentException("El servicio oficial configurado no confirmó los datos. No se puede aprobar.");
                }

                String nombreDiscapacidad = obtenerNombreDiscapacidad(cn, idDiscapacidad);
                if (nombreDiscapacidad == null || nombreDiscapacidad.trim().isEmpty()) {
                    throw new IllegalArgumentException("El tipo de discapacidad seleccionado no existe en el catálogo.");
                }
                String sqlPerfil = "INSERT INTO perfiles_postulantes(id_usuario, dni, id_discapacidad, tipo_discapacidad) "
                        + "VALUES(?, ?, ?, ?) "
                        + "ON DUPLICATE KEY UPDATE dni = VALUES(dni), id_discapacidad = VALUES(id_discapacidad), "
                        + "tipo_discapacidad = COALESCE(VALUES(tipo_discapacidad), tipo_discapacidad)";
                try (PreparedStatement ps = cn.prepareStatement(sqlPerfil)) {
                    asignarParametros(ps, idUsuario, dniFinal, idDiscapacidad, nombreDiscapacidad);
                    ps.executeUpdate();
                }

                try (PreparedStatement ps = cn.prepareStatement("UPDATE usuarios SET nombre = ? WHERE id_usuario = ?")) {
                    asignarParametros(ps, nombresFinal + " " + apellidosFinal, idUsuario);
                    ps.executeUpdate();
                }

                String sqlAprobar = "UPDATE verificaciones_conadis "
                        + "SET dni = ?, apellidos = ?, nombres = ?, fecha_caducidad = ?, id_discapacidad = ?, "
                        + "estado = 'APROBADA', metodo = 'MANUAL', motivo = ?, id_revisor = ?, fecha_revision = NOW(), "
                        + "revision_rrhh = 1, "
                        + "observacion_sistema = 'Revisión manual completada por Recursos Humanos; no equivale a una consulta oficial en línea.' "
                        + "WHERE id_verificacion = ?";
                try (PreparedStatement ps = cn.prepareStatement(sqlAprobar)) {
                    ps.setString(1, dniFinal);
                    ps.setString(2, apellidosFinal);
                    ps.setString(3, nombresFinal);
                    ps.setObject(4, caducidadFinal);
                    ps.setInt(5, idDiscapacidad);
                    ps.setString(6, observacion);
                    ps.setInt(7, idRevisor);
                    ps.setInt(8, idVerificacion);
                    ps.executeUpdate();
                }
                historialDao.registrar(cn, idVerificacion, "APROBADA", observacion, idRevisor, "REVISION_MANUAL");
            } else {
                String nuevoEstado = rechazar ? "RECHAZADA" : "VENCIDA";
                String observacionSistema = rechazar
                        ? "RRHH solicitó corregir y reenviar los datos."
                        : "RRHH marcó la verificación como vencida; se requiere un nuevo envío.";
                String sqlResolver = "UPDATE verificaciones_conadis "
                        + "SET estado = ?, metodo = 'MANUAL', motivo = ?, id_revisor = ?, fecha_revision = NOW(), "
                        + "revision_rrhh = 1, observacion_sistema = ? WHERE id_verificacion = ?";
                try (PreparedStatement ps = cn.prepareStatement(sqlResolver)) {
                    asignarParametros(ps, nuevoEstado, observacion, idRevisor, observacionSistema, idVerificacion);
                    ps.executeUpdate();
                }
                historialDao.registrar(cn, idVerificacion, nuevoEstado, observacion, idRevisor, "REVISION_MANUAL");
            }

            String mensajeNotificacion = aprobar
                    ? "RRHH aprobó tu verificación CONADIS."
                    : (rechazar ? "RRHH rechazó tu verificación. Motivo: " : "Tu verificación fue marcada como vencida. Motivo: ")
                            + observacion;
            if (mensajeNotificacion.length() > 1000) {
                mensajeNotificacion = mensajeNotificacion.substring(0, 1000);
            }
            notificacionDao.registrar(cn, idUsuario, "CONADIS_ESTADO",
                    "Estado de verificación CONADIS", mensajeNotificacion);
        });
    }

    // ==================== MAPPER ====================

    @Override
    protected VerificacionConadis mapear(ResultSet rs) throws SQLException {
        VerificacionConadis v = new VerificacionConadis();
        v.setIdVerificacion(rs.getInt("id_verificacion"));
        v.setIdUsuario(rs.getInt("id_usuario"));
        v.setIdDiscapacidad(rs.getInt("id_discapacidad"));
        v.setDiscapacidad(rs.getString("nombre_discapacidad"));
        v.setRevisionRrhh(rs.getBoolean("revision_rrhh"));
        v.setNombreCuenta(rs.getString("nombre_cuenta"));
        v.setCorreoCuenta(rs.getString("correo_cuenta"));
        v.setRui(rs.getString("rui"));
        v.setDni(rs.getString("dni"));
        v.setApellidos(rs.getString("apellidos"));
        v.setNombres(rs.getString("nombres"));
        v.setFechaCaducidad(rs.getObject("fecha_caducidad", LocalDate.class));
        v.setCarnetArchivo(rs.getString("carnet_archivo"));
        v.setEstado(rs.getString("estado"));
        v.setMetodo(rs.getString("metodo"));
        v.setObservacionSistema(rs.getString("observacion_sistema"));
        v.setMotivo(rs.getString("motivo"));
        v.setNombreRevisor(rs.getString("nombre_revisor"));
        v.setEnvios(rs.getInt("envios"));
        v.setFechaEnvio(rs.getObject("fecha_envio", LocalDateTime.class));
        v.setFechaRevision(rs.getObject("fecha_revision", LocalDateTime.class));
        return v;
    }

    private void autorizarRevisor(Connection cn, int revisor) throws SQLException {
        String sql = "SELECT 1 FROM usuarios WHERE id_usuario = ? AND rol = 'RECURSOS_HUMANOS' AND estado = 'activo' FOR UPDATE";
        if (!existe(cn, sql, revisor)) {
            throw new IllegalArgumentException("Solo Recursos Humanos activo puede resolver verificaciones CONADIS.");
        }
    }

    private String obtenerNombreDiscapacidad(Connection cn, int idDiscapacidad) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement("SELECT nombre FROM discapacidades WHERE id_discapacidad = ?")) {
            ps.setInt(1, idDiscapacidad);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }
}
