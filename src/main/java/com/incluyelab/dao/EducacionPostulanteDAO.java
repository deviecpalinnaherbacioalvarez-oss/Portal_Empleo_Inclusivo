package com.incluyelab.dao;

import com.incluyelab.model.PerfilPostulante.Educacion;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/**
 * DAO para la entidad {@link Educacion} (tabla {@code educacion_postulante}).
 */
public class EducacionPostulanteDAO extends BaseDAO<Educacion> {

    // ==================== CREATE ====================

    public void guardar(int idUsuario, Educacion educacion) throws SQLException {
        validar(educacion);
        String sql = "INSERT INTO educacion_postulante"
                + "(id_usuario, institucion, carrera, fecha_inicio, fecha_fin, descripcion) "
                + "VALUES(?, ?, ?, ?, ?, ?)";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            asignarParametros(ps, idUsuario, educacion.getInstitucion(), educacion.getCarrera(),
                    educacion.getInicio(), educacion.getFin(), educacion.getDescripcion());
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    educacion.setId(rs.getInt(1));
                }
            }
        }
    }

    // ==================== READ ====================

    public List<Educacion> listarPorUsuario(int idUsuario) throws SQLException {
        String sql = "SELECT id_educacion, institucion, carrera, fecha_inicio, fecha_fin, descripcion "
                + "FROM educacion_postulante WHERE id_usuario = ? ORDER BY id_educacion DESC";
        return consultarLista(sql, idUsuario);
    }

    public Educacion buscarPorId(int idEducacion, int idUsuario) throws SQLException {
        String sql = "SELECT id_educacion, institucion, carrera, fecha_inicio, fecha_fin, descripcion "
                + "FROM educacion_postulante WHERE id_educacion = ? AND id_usuario = ?";
        return consultarUno(sql, idEducacion, idUsuario);
    }

    // ==================== UPDATE ====================

    public boolean actualizar(int idUsuario, Educacion educacion) throws SQLException {
        if (educacion == null || educacion.getId() < 1) {
            throw new IllegalArgumentException("Elemento no válido.");
        }
        validar(educacion);
        String sql = "UPDATE educacion_postulante "
                + "SET institucion = ?, carrera = ?, fecha_inicio = ?, fecha_fin = ?, descripcion = ? "
                + "WHERE id_educacion = ? AND id_usuario = ?";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, educacion.getInstitucion(), educacion.getCarrera(),
                    educacion.getInicio(), educacion.getFin(), educacion.getDescripcion(),
                    educacion.getId(), idUsuario);
            if (ps.executeUpdate() != 1) {
                throw new IllegalArgumentException("El elemento no existe o no pertenece a tu perfil.");
            }
            return true;
        }
    }

    // ==================== DELETE ====================

    public boolean eliminar(int idEducacion, int idUsuario) throws SQLException {
        String sql = "DELETE FROM educacion_postulante WHERE id_educacion = ? AND id_usuario = ?";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, idEducacion, idUsuario);
            if (ps.executeUpdate() != 1) {
                throw new IllegalArgumentException("Elemento no encontrado.");
            }
            return true;
        }
    }

    // ==================== MAPPER ====================

    @Override
    protected Educacion mapear(ResultSet rs) throws SQLException {
        Educacion e = new Educacion();
        e.setId(rs.getInt("id_educacion"));
        e.setInstitucion(rs.getString("institucion"));
        e.setCarrera(rs.getString("carrera"));
        e.setInicio(rs.getString("fecha_inicio"));
        e.setFin(rs.getString("fecha_fin"));
        e.setDescripcion(rs.getString("descripcion"));
        return e;
    }

    private void validar(Educacion e) {
        if (e == null) {
            throw new IllegalArgumentException("Completa los datos de formación académica.");
        }
        validarTexto(e.getInstitucion(), 180, "institucion");
        validarTexto(e.getCarrera(), 180, "carrera");
        validarTexto(e.getInicio(), 30, "inicio");
        validarTexto(e.getFin(), 30, "fin");
        validarTexto(e.getDescripcion(), 2000, "descripcion");
    }

    private void validarTexto(String valor, int max, String campo) {
        if (valor == null || valor.trim().isEmpty() || valor.length() > max) {
            throw new IllegalArgumentException("Revisa el campo " + campo + ".");
        }
    }
}
