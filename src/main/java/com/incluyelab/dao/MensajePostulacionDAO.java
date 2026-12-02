package com.incluyelab.dao;

import com.incluyelab.model.MensajePostulacion;
import com.incluyelab.model.Postulacion;
import com.incluyelab.model.Usuario;
import com.incluyelab.security.Roles;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/**
 * DAO para la entidad {@link MensajePostulacion} (tabla {@code mensajes_postulacion}).
 * Gestiona las conversaciones directas entre empresas y candidatos contratados/admitidos.
 */
public class MensajePostulacionDAO extends BaseDAO<MensajePostulacion> {

    private final NotificacionDAO notificacionDao;

    public MensajePostulacionDAO() {
        this(new NotificacionDAO());
    }

    public MensajePostulacionDAO(NotificacionDAO notificacionDao) {
        this.notificacionDao = notificacionDao;
    }

    // ==================== CREATE ====================

    public void enviar(int idPostulacion, Usuario actor, String texto) throws SQLException {
        String mensaje = texto == null ? "" : texto.trim();
        if (mensaje.isEmpty() || mensaje.length() > 2000) {
            throw new IllegalArgumentException("El mensaje debe contener entre 1 y 2000 caracteres.");
        }
        Postulacion postulacion = obtenerPostulacionPermitida(idPostulacion, actor);
        if (postulacion == null) {
            throw new SecurityException("Conversación no disponible.");
        }
        if (!postulacion.isContratado()) {
            throw new IllegalStateException("La conversación solo está habilitada para postulantes contratados.");
        }

        ejecutarEnTransaccionVoid(cn -> {
            int destinatario = obtenerDestinatario(cn, idPostulacion, actor);
            if (destinatario == 0) {
                throw new SecurityException("Conversación no disponible.");
            }

            String sqlMensaje = "INSERT INTO mensajes_postulacion(id_postulacion, id_remitente, mensaje) "
                    + "VALUES(?, ?, ?)";
            try (PreparedStatement ps = cn.prepareStatement(sqlMensaje)) {
                asignarParametros(ps, idPostulacion, actor.getIdUsuario(), mensaje);
                ps.executeUpdate();
            }

            String notifTexto = Roles.EMPRESA.equals(actor.getRol())
                    ? "La empresa te ha enviado un mensaje de coordinación sobre tu contratación."
                    : "El colaborador contratado te ha enviado un nuevo mensaje.";
            notificacionDao.registrar(cn, destinatario, "NUEVO_MENSAJE",
                    "Nuevo mensaje en postulación contratada", notifTexto);
        });
    }

    // ==================== READ ====================

    public Postulacion obtenerPostulacionPermitida(int idPostulacion, Usuario actor) throws SQLException {
        String sql = "SELECT p.id_postulacion, p.id_usuario, p.id_oferta, "
                + "u.nombre AS postulante, u.correo, o.titulo AS oferta, "
                + "e.razon_social AS empresa, p.estado, "
                + "DATE_FORMAT(p.fecha_postulacion, '%d/%m/%Y %H:%i') AS fecha_postulacion "
                + "FROM postulaciones p "
                + "JOIN usuarios u ON u.id_usuario = p.id_usuario "
                + "JOIN ofertas o ON o.id_oferta = p.id_oferta "
                + "JOIN empresas e ON e.id_empresa = o.id_empresa "
                + "WHERE p.id_postulacion = ? "
                + "AND ((? = 'POSTULANTE' AND p.id_usuario = ?) OR (? = 'EMPRESA' AND e.id_usuario = ?))";

        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, idPostulacion, actor.getRol(), actor.getIdUsuario(),
                    actor.getRol(), actor.getIdUsuario());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                Postulacion p = new Postulacion();
                p.setIdPostulacion(rs.getInt("id_postulacion"));
                p.setIdUsuario(rs.getInt("id_usuario"));
                p.setIdOferta(rs.getInt("id_oferta"));
                p.setPostulante(rs.getString("postulante"));
                p.setCorreo(rs.getString("correo"));
                p.setOferta(rs.getString("oferta"));
                p.setEmpresa(rs.getString("empresa"));
                p.setEstado(rs.getString("estado"));
                p.setFechaPostulacion(rs.getString("fecha_postulacion"));
                return p;
            }
        }
    }

    public List<MensajePostulacion> listarPorPostulacion(int idPostulacion, Usuario actor) throws SQLException {
        Postulacion postulacion = obtenerPostulacionPermitida(idPostulacion, actor);
        if (postulacion == null) {
            throw new SecurityException("Conversación no disponible.");
        }
        if (!postulacion.isContratado()) {
            throw new IllegalStateException("La conversación solo está habilitada para postulantes contratados.");
        }

        String sql = "SELECT m.id_mensaje, m.id_postulacion, m.id_remitente, "
                + "u.nombre AS nombre_remitente, u.rol AS rol_remitente, "
                + "m.mensaje, m.leido, m.fecha_creacion "
                + "FROM mensajes_postulacion m "
                + "JOIN usuarios u ON u.id_usuario = m.id_remitente "
                + "WHERE m.id_postulacion = ? ORDER BY m.id_mensaje";

        return ejecutarEnTransaccion(cn -> {
            String sqlLeer = "UPDATE mensajes_postulacion SET leido = 1 "
                    + "WHERE id_postulacion = ? AND id_remitente <> ? AND leido = 0";
            try (PreparedStatement leer = cn.prepareStatement(sqlLeer)) {
                asignarParametros(leer, idPostulacion, actor.getIdUsuario());
                leer.executeUpdate();
            }

            List<MensajePostulacion> mensajes = new java.util.ArrayList<>();
            try (PreparedStatement ps = cn.prepareStatement(sql)) {
                ps.setInt(1, idPostulacion);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        mensajes.add(mapear(rs));
                    }
                }
            }
            return mensajes;
        });
    }

    // ==================== MAPPER ====================

    @Override
    protected MensajePostulacion mapear(ResultSet rs) throws SQLException {
        MensajePostulacion m = new MensajePostulacion();
        m.setIdMensaje(rs.getLong("id_mensaje"));
        m.setIdPostulacion(rs.getInt("id_postulacion"));
        m.setIdRemitente(rs.getInt("id_remitente"));
        m.setNombreRemitente(rs.getString("nombre_remitente"));
        m.setRolRemitente(rs.getString("rol_remitente"));
        m.setMensaje(rs.getString("mensaje"));
        m.setLeido(rs.getBoolean("leido"));
        m.setFechaCreacion(fechaHora(rs, "fecha_creacion"));
        return m;
    }

    private int obtenerDestinatario(Connection cn, int idPostulacion, Usuario actor) throws SQLException {
        String sql = "SELECT CASE "
                + "WHEN ? = 'POSTULANTE' AND p.id_usuario = ? THEN e.id_usuario "
                + "WHEN ? = 'EMPRESA' AND e.id_usuario = ? THEN p.id_usuario ELSE 0 END AS destinatario "
                + "FROM postulaciones p "
                + "JOIN ofertas o ON o.id_oferta = p.id_oferta "
                + "JOIN empresas e ON e.id_empresa = o.id_empresa "
                + "WHERE p.id_postulacion = ? AND p.estado IN ('aceptado', 'contratado')";
        try (PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, actor.getRol(), actor.getIdUsuario(),
                    actor.getRol(), actor.getIdUsuario(), idPostulacion);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt("destinatario") : 0;
            }
        }
    }
}
