package com.incluyelab.dao;

import com.incluyelab.model.Postulacion;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;

/**
 * DAO para la entidad {@link Postulacion}.
 * Gestiona el ciclo de vida de las postulaciones para postulantes, empresas y Recursos Humanos.
 */
public class PostulacionDAO extends BaseDAO<Postulacion> implements CrudDAO<Postulacion> {

    // ==================== CRUD (interfaz CrudDAO) ====================
    // Crear y eliminar los hace el postulante (actorId); actualizar es la decisión de la empresa (actorId).

    @Override
    public void create(Postulacion obj, int actorId) throws SQLException {
        registrar(actorId, obj.getIdOferta());
    }

    @Override
    public Postulacion read(int id) throws SQLException {
        return buscarPorId(id);
    }

    @Override
    public void update(Postulacion obj, int actorId) throws SQLException {
        actualizarEstadoEmpresa(obj.getIdPostulacion(), actorId, obj.getEstado());
    }

    @Override
    public void delete(int id, int actorId) throws SQLException {
        eliminarPorUsuario(id, actorId);
    }

    @Override
    public List<Postulacion> listar() throws SQLException {
        return listarTodos();
    }

    // ==================== CREATE ====================

    public void registrar(int idUsuario, int idOferta) throws SQLException {
        try (Connection cn = obtenerConexion();
             CallableStatement cs = cn.prepareCall("{CALL sp_postulacion_crear(?, ?)}")) {
            asignarParametros(cs, idUsuario, idOferta);
            cs.execute();
        }
    }

    // ==================== READ ====================

    public List<Postulacion> listarTodos() throws SQLException {
        return listarPorProcedimiento("{CALL sp_postulacion_listar(?, ?, ?)}", "TODAS", 0, 0);
    }

    public List<Postulacion> listarPorUsuario(int idUsuario) throws SQLException {
        return listarPorProcedimiento("{CALL sp_postulacion_listar(?, ?, ?)}", "USUARIO", idUsuario, 0);
    }

    public List<Postulacion> listarPorEmpresa(int idUsuarioEmpresa) throws SQLException {
        return listarPorProcedimiento("{CALL sp_postulacion_listar(?, ?, ?)}", "EMPRESA", idUsuarioEmpresa, 0);
    }

    public List<Postulacion> listarCandidatos() throws SQLException {
        String sql = "SELECT p.id_postulacion, p.id_usuario, p.id_oferta, "
                + "u.nombre AS postulante, u.correo, o.titulo AS oferta, "
                + "e.razon_social AS empresa, p.estado, "
                + "DATE_FORMAT(p.fecha_postulacion, '%d/%m/%Y %H:%i') AS fecha_postulacion, "
                + "COALESCE(pp.cv_nombre, '') AS cv_nombre, "
                + "COALESCE(pp.titular, '') AS titular, "
                + "COALESCE(pp.ubicacion, '') AS ubicacion, "
                + "COALESCE(pp.habilidades, '') AS habilidades "
                + "FROM postulaciones p "
                + "JOIN usuarios u ON u.id_usuario = p.id_usuario "
                + "JOIN ofertas o ON o.id_oferta = p.id_oferta "
                + "JOIN empresas e ON e.id_empresa = o.id_empresa "
                + "LEFT JOIN perfiles_postulantes pp ON pp.id_usuario = u.id_usuario "
                + "ORDER BY p.id_postulacion DESC";
        return consultarLista(sql);
    }

    public Postulacion buscarPorId(int idPostulacion) throws SQLException {
        List<Postulacion> lista = listarPorProcedimiento(
                "{CALL sp_postulacion_listar(?, ?, ?)}", "ID", idPostulacion, 0);
        return lista.isEmpty() ? null : lista.get(0);
    }

    public Postulacion obtenerParaEmpresa(int idPostulacion, int idUsuarioEmpresa) throws SQLException {
        List<Postulacion> lista = listarPorProcedimiento(
                "{CALL sp_postulacion_listar(?, ?, ?)}", "EMPRESA_ID", idPostulacion, idUsuarioEmpresa);
        return lista.isEmpty() ? null : lista.get(0);
    }

    public Integer obtenerIdUsuarioPorPostulacion(int idPostulacion) throws SQLException {
        String sql = "SELECT id_usuario FROM postulaciones WHERE id_postulacion = ?";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setInt(1, idPostulacion);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : null;
            }
        }
    }

    public boolean empresaTieneAccesoPostulante(int idPostulante, int idUsuarioEmpresa) throws SQLException {
        String sql = "SELECT 1 FROM postulaciones p "
                + "JOIN ofertas o ON o.id_oferta = p.id_oferta "
                + "JOIN empresas e ON e.id_empresa = o.id_empresa "
                + "WHERE p.id_usuario = ? AND e.id_usuario = ?";
        try (Connection cn = obtenerConexion()) {
            return existe(cn, sql, idPostulante, idUsuarioEmpresa);
        }
    }

    public boolean tienePostulacionUsuario(int idPostulante) throws SQLException {
        try (Connection cn = obtenerConexion()) {
            return existe(cn, "SELECT 1 FROM postulaciones WHERE id_usuario = ?", idPostulante);
        }
    }

    // ==================== UPDATE ====================

    public void actualizarEstadoEmpresa(int idPostulacion, int idUsuarioEmpresa, String estado) throws SQLException {
        // "rechazado" cierra el proceso sin borrar la postulación, así se conserva el historial.
        if (!Arrays.asList("en revision", "aceptado", "contratado", "rechazado").contains(estado)) {
            throw new IllegalArgumentException("Estado no valido.");
        }
        try (Connection cn = obtenerConexion();
             CallableStatement cs = cn.prepareCall("{CALL sp_postulacion_actualizar_empresa(?, ?, ?)}")) {
            asignarParametros(cs, idPostulacion, idUsuarioEmpresa, estado);
            cs.execute();
        }
    }

    // ==================== DELETE ====================

    public void eliminarPorEmpresa(int idPostulacion, int idUsuarioEmpresa) throws SQLException {
        ejecutarEnTransaccionVoid(cn ->
                llamarProcedimiento(cn, "{CALL sp_postulacion_eliminar_empresa(?, ?)}", idPostulacion, idUsuarioEmpresa));
    }

    public void eliminarPorUsuario(int idPostulacion, int idUsuario) throws SQLException {
        ejecutarEnTransaccionVoid(cn ->
                llamarProcedimiento(cn, "{CALL sp_postulacion_eliminar_usuario(?, ?)}", idPostulacion, idUsuario));
    }

    // ==================== MAPPER ====================

    @Override
    protected Postulacion mapear(ResultSet rs) throws SQLException {
        Postulacion p = new Postulacion();
        p.setIdPostulacion(rs.getInt("id_postulacion"));
        p.setIdUsuario(rs.getInt("id_usuario"));
        p.setIdOferta(rs.getInt("id_oferta"));
        p.setPostulante(rs.getString("postulante"));
        p.setOferta(rs.getString("oferta"));
        p.setEmpresa(rs.getString("empresa"));
        p.setEstado(rs.getString("estado"));
        p.setFechaPostulacion(rs.getString("fecha_postulacion"));
        p.setCorreo(rs.getString("correo"));
        p.setTitular(rs.getString("titular"));
        p.setUbicacion(rs.getString("ubicacion"));
        p.setHabilidades(rs.getString("habilidades"));
        p.setCvNombre(rs.getString("cv_nombre"));
        return p;
    }
}
