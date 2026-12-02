package com.incluyelab.dao;

import com.incluyelab.model.ConfiguracionSistema;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/**
 * DAO para {@link ConfiguracionSistema} mediante procedimientos almacenados
 * ({@code sp_config_listar}, {@code sp_config_obtener}, {@code sp_config_actualizar}).
 */
public class ConfiguracionDAO extends BaseDAO<ConfiguracionSistema> {

    public List<ConfiguracionSistema> listarTodos() throws SQLException {
        return listarPorProcedimiento("{CALL sp_config_listar()}");
    }

    public ConfiguracionSistema obtenerPorClave(String clave) throws SQLException {
        if (clave == null || clave.trim().isEmpty()) {
            return null;
        }
        List<ConfiguracionSistema> lista = listarPorProcedimiento("{CALL sp_config_obtener(?)}", clave.trim());
        return lista.isEmpty() ? null : lista.get(0);
    }

    public ConfiguracionSistema buscarPorId(int idConfig) throws SQLException {
        if (idConfig <= 0) {
            return null;
        }
        String sql = "SELECT c.id_config, c.clave, c.valor, c.tipo, c.descripcion, "
                + "c.valor_minimo, c.valor_maximo, c.fecha_actualizacion, "
                + "c.id_actualizado_por, COALESCE(u.nombre, '') AS nombre_actualizado_por "
                + "FROM configuracion_sistema c "
                + "LEFT JOIN usuarios u ON u.id_usuario = c.id_actualizado_por "
                + "WHERE c.id_config = ?";
        return consultarUno(sql, idConfig);
    }

    public void actualizar(int idConfig, String valor, int idAdmin) throws SQLException {
        if (idConfig <= 0) {
            throw new IllegalArgumentException("Selecciona un parámetro de configuración válido.");
        }
        String limpio = valor == null ? "" : valor.trim();
        if (limpio.isEmpty() || limpio.length() > 255) {
            throw new IllegalArgumentException("Ingresa un valor válido (entre 1 y 255 caracteres).");
        }
        ejecutarEnTransaccionVoid(cn ->
                llamarProcedimiento(cn, "{CALL sp_config_actualizar(?, ?, ?)}", idConfig, limpio, idAdmin));
    }

    @Override
    protected ConfiguracionSistema mapear(ResultSet rs) throws SQLException {
        ConfiguracionSistema c = new ConfiguracionSistema();
        c.setIdConfig(rs.getInt("id_config"));
        c.setClave(rs.getString("clave"));
        c.setValor(rs.getString("valor"));
        c.setTipo(rs.getString("tipo"));
        c.setDescripcion(rs.getString("descripcion"));
        c.setValorMinimo(enteroNullable(rs, "valor_minimo"));
        c.setValorMaximo(enteroNullable(rs, "valor_maximo"));
        c.setFechaActualizacion(fechaHora(rs, "fecha_actualizacion"));
        c.setIdActualizadoPor(enteroNullable(rs, "id_actualizado_por"));
        c.setNombreActualizadoPor(rs.getString("nombre_actualizado_por"));
        return c;
    }
}
