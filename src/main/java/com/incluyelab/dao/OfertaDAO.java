package com.incluyelab.dao;

import com.incluyelab.model.FiltroOfertaPublica;
import com.incluyelab.model.Oferta;
import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DAO para la entidad {@link Oferta}.
 * Gestiona creación, consulta pública/empresarial con filtros, actualización y cierre lógico mediante
 * procedimientos almacenados y consultas parametrizadas.
 */
public class OfertaDAO extends BaseDAO<Oferta> implements CrudDAO<Oferta> {

    private static final String SELECT_BASE =
            "SELECT o.id_oferta, o.id_empresa, e.razon_social AS empresa, e.logo_url, "
            + "o.titulo, o.modalidad, o.ubicacion, o.adaptaciones, o.apoyos, "
            + "o.descripcion, o.salario, o.estado "
            + "FROM ofertas o "
            + "JOIN empresas e ON e.id_empresa = o.id_empresa ";

    private static final Map<String, List<String>> CODIGOS_ADAPTACION = new LinkedHashMap<>();
    static {
        CODIGOS_ADAPTACION.put("movilidad", Arrays.asList("rampas", "ascensores", "escritorios", "perifericos"));
        CODIGOS_ADAPTACION.put("visual", Arrays.asList("lector", "macrotipos", "contraste", "braille"));
        CODIGOS_ADAPTACION.put("auditiva", Arrays.asList("escrita", "subtitulos", "lsp"));
        CODIGOS_ADAPTACION.put("flexible", Arrays.asList("flexible"));
        CODIGOS_ADAPTACION.put("pausas", Arrays.asList("pausas"));
    }

    // ==================== CRUD (interfaz CrudDAO) ====================
    // La empresa propietaria viaja en oferta.idEmpresa; actorId es la cuenta de esa empresa.

    @Override
    public void create(Oferta obj, int actorId) throws SQLException {
        guardar(obj);
    }

    @Override
    public Oferta read(int id) throws SQLException {
        return buscarPorId(id);
    }

    @Override
    public void update(Oferta obj, int actorId) throws SQLException {
        if (!actualizar(obj)) {
            throw new IllegalArgumentException("La oferta no existe o no pertenece a tu empresa.");
        }
    }

    @Override
    public void delete(int id, int actorId) throws SQLException {
        // Una oferta no se borra: se cierra y se conserva el historial de postulaciones.
        com.incluyelab.model.Empresa empresa = DAOFactory.empresa().buscarPorUsuario(actorId);
        if (empresa == null) {
            throw new IllegalArgumentException("La cuenta no tiene una empresa asociada.");
        }
        cerrar(id, empresa.getIdEmpresa());
    }

    @Override
    public List<Oferta> listar() throws SQLException {
        return listarTodos();
    }

    // ==================== CREATE ====================

    public void guardar(Oferta oferta) throws SQLException {
        try (Connection cn = obtenerConexion();
             CallableStatement cs = cn.prepareCall("{CALL sp_oferta_crear(?, ?, ?, ?, ?, ?, ?, ?)}")) {
            cs.setInt(1, oferta.getIdEmpresa());
            cs.setString(2, oferta.getTitulo());
            cs.setString(3, oferta.getModalidad());
            cs.setString(4, oferta.getUbicacion());
            cs.setString(5, oferta.getAdaptaciones());
            cs.setString(6, oferta.getDescripcion());
            cs.setBigDecimal(7, oferta.getSalario() == null ? BigDecimal.ZERO : oferta.getSalario());
            cs.setString(8, oferta.getApoyos());
            cs.execute();
        }
    }

    // ==================== READ ====================

    public List<Oferta> listarTodos() throws SQLException {
        return listarPorProcedimiento("{CALL sp_oferta_listar_todas()}");
    }

    public List<Oferta> listarActivas() throws SQLException {
        return listarPorProcedimiento("{CALL sp_oferta_listar_publicas()}");
    }

    public List<Oferta> listarPorEmpresa(int idEmpresa) throws SQLException {
        return listarPorProcedimiento("{CALL sp_oferta_listar_empresa(?)}", idEmpresa);
    }

    public Oferta buscarPorId(int idOferta) throws SQLException {
        return consultarUno(SELECT_BASE + "WHERE o.id_oferta = ?", idOferta);
    }

    public Oferta obtenerPorEmpresa(int idOferta, int idEmpresa) throws SQLException {
        return consultarUno(SELECT_BASE + "WHERE o.id_oferta = ? AND o.id_empresa = ?", idOferta, idEmpresa);
    }

    public Oferta obtenerPublica(int idOferta) throws SQLException {
        String sql = SELECT_BASE
                + "JOIN usuarios u ON u.id_usuario = e.id_usuario "
                + "WHERE o.id_oferta = ? AND o.estado = 'activa' "
                + "AND o.fecha_publicacion <= NOW() AND e.estado_revision = 'aprobada' "
                + "AND u.estado = 'activo' AND u.rol = 'EMPRESA'";
        return consultarUno(sql, idOferta);
    }

    public List<Oferta> listarPublicasPorEmpresa(int idEmpresa) throws SQLException {
        FiltroOfertaPublica filtro = new FiltroOfertaPublica();
        filtro.setIdEmpresa(idEmpresa);
        filtro.setTamanoPagina(24);
        return buscarPublicas(filtro);
    }

    public List<Oferta> buscarPublicas(FiltroOfertaPublica filtro) throws SQLException {
        ConsultaPublica consulta = construirConsultaPublica(filtro);
        String orden = "salary".equals(filtro.getOrden()) ? "o.salario DESC, o.id_oferta DESC"
                : "title".equals(filtro.getOrden()) ? "o.titulo ASC, o.id_oferta DESC"
                : "o.fecha_publicacion DESC, o.id_oferta DESC";
        String sql = SELECT_BASE
                + "JOIN usuarios u ON u.id_usuario = e.id_usuario "
                + consulta.where
                + " ORDER BY " + orden + " LIMIT ? OFFSET ?";

        List<Object> params = new ArrayList<>(consulta.parametros);
        params.add(filtro.getTamanoPagina());
        params.add(filtro.getOffset());
        return consultarLista(sql, params.toArray());
    }

    public int contarPublicas(FiltroOfertaPublica filtro) throws SQLException {
        ConsultaPublica consulta = construirConsultaPublica(filtro);
        String sql = "SELECT COUNT(*) "
                + "FROM ofertas o "
                + "JOIN empresas e ON e.id_empresa = o.id_empresa "
                + "JOIN usuarios u ON u.id_usuario = e.id_usuario "
                + consulta.where;
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametrosLista(ps, consulta.parametros);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    // ==================== UPDATE & CLOSE ====================

    public boolean actualizar(Oferta oferta) throws SQLException {
        try (Connection cn = obtenerConexion();
             CallableStatement cs = cn.prepareCall("{CALL sp_oferta_actualizar(?, ?, ?, ?, ?, ?, ?, ?, ?, ?)}")) {
            cs.setInt(1, oferta.getIdOferta());
            cs.setInt(2, oferta.getIdEmpresa());
            cs.setString(3, oferta.getTitulo());
            cs.setString(4, oferta.getModalidad());
            cs.setString(5, oferta.getUbicacion());
            cs.setString(6, oferta.getAdaptaciones());
            cs.setString(7, oferta.getDescripcion());
            cs.setBigDecimal(8, oferta.getSalario());
            cs.setString(9, oferta.getApoyos());
            cs.setString(10, oferta.getEstado());
            cs.execute();
            return true;
        }
    }

    public void cerrar(int idOferta, int idEmpresa) throws SQLException {
        ejecutarEnTransaccionVoid(cn ->
                llamarProcedimiento(cn, "{CALL sp_oferta_cerrar(?, ?)}", idOferta, idEmpresa));
    }

    // ==================== MAPPER ====================

    @Override
    protected Oferta mapear(ResultSet rs) throws SQLException {
        Oferta o = new Oferta();
        o.setIdOferta(rs.getInt("id_oferta"));
        o.setIdEmpresa(rs.getInt("id_empresa"));
        o.setEmpresa(rs.getString("empresa"));
        o.setLogoUrl(rs.getString("logo_url"));
        o.setTitulo(rs.getString("titulo"));
        o.setModalidad(rs.getString("modalidad"));
        o.setUbicacion(rs.getString("ubicacion"));
        o.setAdaptaciones(rs.getString("adaptaciones"));
        o.setApoyos(rs.getString("apoyos"));
        o.setDescripcion(rs.getString("descripcion"));
        o.setSalario(rs.getBigDecimal("salario"));
        o.setEstado(rs.getString("estado"));
        return o;
    }

    private ConsultaPublica construirConsultaPublica(FiltroOfertaPublica filtro) {
        StringBuilder where = new StringBuilder("WHERE o.estado = 'activa' AND o.fecha_publicacion <= NOW() ")
                .append("AND e.estado_revision = 'aprobada' AND u.estado = 'activo' AND u.rol = 'EMPRESA'");
        List<Object> parametros = new ArrayList<>();

        if (!filtro.getTexto().isEmpty()) {
            where.append(" AND (o.titulo LIKE ? ESCAPE '!' OR e.razon_social LIKE ? ESCAPE '!' ")
                    .append("OR o.descripcion LIKE ? ESCAPE '!' OR o.adaptaciones LIKE ? ESCAPE '!')");
            String valor = like(filtro.getTexto());
            for (int i = 0; i < 4; i++) {
                parametros.add(valor);
            }
        }
        if (!filtro.getUbicacion().isEmpty()) {
            where.append(" AND o.ubicacion LIKE ? ESCAPE '!'");
            parametros.add(like(filtro.getUbicacion()));
        }
        if (!filtro.getIdsEmpresa().isEmpty()) {
            where.append(" AND o.id_empresa IN (");
            for (int i = 0; i < filtro.getIdsEmpresa().size(); i++) {
                if (i > 0) {
                    where.append(',');
                }
                where.append('?');
                parametros.add(filtro.getIdsEmpresa().get(i));
            }
            where.append(')');
        }
        if (!filtro.getModalidades().isEmpty()) {
            where.append(" AND (");
            for (int i = 0; i < filtro.getModalidades().size(); i++) {
                if (i > 0) {
                    where.append(" OR ");
                }
                where.append("LOWER(o.modalidad) LIKE ? ESCAPE '!'");
                parametros.add(like(filtro.getModalidades().get(i).toLowerCase()));
            }
            where.append(')');
        }
        for (String categoria : filtro.getAdaptaciones()) {
            List<String> codigos = CODIGOS_ADAPTACION.get(categoria);
            if (codigos == null) {
                continue;
            }
            where.append(" AND (");
            for (int i = 0; i < codigos.size(); i++) {
                if (i > 0) {
                    where.append(" OR ");
                }
                where.append("FIND_IN_SET(?, REPLACE(o.apoyos, ' ', '')) > 0");
                parametros.add(codigos.get(i));
            }
            where.append(')');
        }
        return new ConsultaPublica(where.toString(), parametros);
    }

    private void asignarParametrosLista(PreparedStatement ps, List<Object> parametros) throws SQLException {
        int indice = 1;
        for (Object parametro : parametros) {
            if (parametro instanceof Integer) {
                ps.setInt(indice++, (Integer) parametro);
            } else {
                ps.setString(indice++, String.valueOf(parametro));
            }
        }
    }

    private String like(String value) {
        return "%" + value.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    private static final class ConsultaPublica {
        private final String where;
        private final List<Object> parametros;

        private ConsultaPublica(String where, List<Object> parametros) {
            this.where = where;
            this.parametros = parametros;
        }
    }
}
