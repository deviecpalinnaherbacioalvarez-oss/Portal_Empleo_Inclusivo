package com.incluyelab.dao;

import com.incluyelab.model.Empresa;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO para la entidad {@link Empresa}.
 * Gestiona consultas administrativas, directorio público, actualización de ficha con bloqueo optimista
 * y proceso de revisión/aprobación.
 */
public class EmpresaDAO extends BaseDAO<Empresa> {

    // Condiciones de visibilidad pública: empresa aprobada con cuenta EMPRESA activa
    // y ofertas activas cuya fecha de publicación ya llegó.
    private static final String EMPRESA_PUBLICA =
            "FROM empresas e JOIN usuarios u ON u.id_usuario = e.id_usuario "
            + "WHERE e.estado_revision = 'aprobada' AND u.estado = 'activo' AND u.rol = 'EMPRESA' ";

    private static final String CON_OFERTA_VIGENTE =
            "AND EXISTS (SELECT 1 FROM ofertas o WHERE o.id_empresa = e.id_empresa "
            + "AND o.estado = 'activa' AND o.fecha_publicacion <= NOW()) ";

    // ==================== READ ====================

    public List<Empresa> listarTodos() throws SQLException {
        List<Empresa> empresas = new ArrayList<>();
        String sql = "SELECT e.*, u.correo AS correo_cuenta, u.estado AS estado_cuenta "
                + "FROM empresas e JOIN usuarios u ON u.id_usuario = e.id_usuario "
                + "ORDER BY e.id_empresa DESC";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Empresa empresa = mapear(rs);
                empresa.setCorreoCuenta(rs.getString("correo_cuenta"));
                empresa.setEstadoCuenta(rs.getString("estado_cuenta"));
                empresas.add(empresa);
            }
        }
        return empresas;
    }

    public Empresa buscarPorId(int idEmpresa) throws SQLException {
        return consultarUno("SELECT * FROM empresas WHERE id_empresa = ?", idEmpresa);
    }

    public Empresa buscarPorUsuario(int idUsuario) throws SQLException {
        return consultarUno("SELECT * FROM empresas WHERE id_usuario = ?", idUsuario);
    }

    /**
     * Ficha pública: solo columnas visibles públicamente (sin RUC, correo ni datos internos de revisión).
     */
    public Empresa obtenerPublica(int idEmpresa) throws SQLException {
        if (idEmpresa <= 0) {
            return null;
        }
        String sql = "SELECT e.id_empresa, e.razon_social, e.sector, e.logo_url, e.sello_inclusivo, "
                + "e.presentacion, e.anio_inicio, e.logros, e.sitio_oficial, e.pais, "
                + "(SELECT COUNT(*) FROM ofertas o WHERE o.id_empresa = e.id_empresa AND o.estado = 'activa' "
                + "AND o.fecha_publicacion <= NOW()) AS total_ofertas "
                + EMPRESA_PUBLICA + "AND e.id_empresa = ?";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapearPublica(rs) : null;
            }
        }
    }

    /**
     * Directorio público paginado: empresas aprobadas con al menos una oferta vigente.
     */
    public List<Empresa> listarDirectorioPublico(int limite, int offset) throws SQLException {
        List<Empresa> lista = new ArrayList<>();
        String sql = "SELECT e.id_empresa, e.razon_social, e.sector, e.logo_url, e.pais, t.total_ofertas "
                + "FROM empresas e JOIN usuarios u ON u.id_usuario = e.id_usuario "
                + "JOIN (SELECT o.id_empresa, COUNT(*) AS total_ofertas FROM ofertas o "
                + "WHERE o.estado = 'activa' AND o.fecha_publicacion <= NOW() GROUP BY o.id_empresa) t "
                + "ON t.id_empresa = e.id_empresa "
                + "WHERE e.estado_revision = 'aprobada' AND u.estado = 'activo' AND u.rol = 'EMPRESA' "
                + "ORDER BY e.razon_social, e.id_empresa LIMIT ? OFFSET ?";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setInt(1, Math.max(1, Math.min(48, limite)));
            ps.setInt(2, Math.max(0, offset));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Empresa e = new Empresa();
                    e.setIdEmpresa(rs.getInt("id_empresa"));
                    e.setRazonSocial(rs.getString("razon_social"));
                    e.setSector(rs.getString("sector"));
                    e.setLogoUrl(rs.getString("logo_url"));
                    e.setPais(rs.getString("pais"));
                    e.setTotalOfertas(rs.getInt("total_ofertas"));
                    lista.add(e);
                }
            }
        }
        return lista;
    }

    public int contarDirectorioPublico() throws SQLException {
        String sql = "SELECT COUNT(*) " + EMPRESA_PUBLICA + CON_OFERTA_VIGENTE;
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    /**
     * Lista liviana (id y razón social) para el filtro por empresa del buscador público.
     */
    public List<Empresa> listarOpcionesFiltroPublico() throws SQLException {
        List<Empresa> lista = new ArrayList<>();
        String sql = "SELECT e.id_empresa, e.razon_social " + EMPRESA_PUBLICA + CON_OFERTA_VIGENTE
                + "ORDER BY e.razon_social, e.id_empresa";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Empresa e = new Empresa();
                e.setIdEmpresa(rs.getInt("id_empresa"));
                e.setRazonSocial(rs.getString("razon_social"));
                lista.add(e);
            }
        }
        return lista;
    }

    // ==================== UPDATE ====================

    public void guardarFicha(int idUsuario, Empresa empresa) throws SQLException {
        if (!empresa.isFichaCompleta()
                || empresa.getRazonSocial() == null
                || empresa.getRazonSocial().trim().isEmpty()
                || empresa.getRazonSocial().length() > 150
                || empresa.getSector().length() > 100
                || empresa.getPresentacion().length() > 5000
                || empresa.getLogros().length() > 5000) {
            throw new IllegalArgumentException(
                    "Completa la presentacion, RUC de 11 digitos, sector, ano de inicio y logros. Si no hay logros registrados, indicalo.");
        }

        // La versión optimista evita sobrescribir una decisión administrativa o ediciones concurrentes.
        String sql = "UPDATE empresas SET razon_social = ?, ruc = ?, sector = ?, presentacion = ?, "
                + "anio_inicio = ?, logros = ?, estado_revision = 'pendiente', motivo_revision = '', "
                + "fecha_revision = NULL, revisor_id = NULL, version_revision = version_revision + 1 "
                + "WHERE id_usuario = ? AND version_revision = ?";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps,
                    empresa.getRazonSocial(),
                    empresa.getRuc(),
                    empresa.getSector(),
                    empresa.getPresentacion(),
                    empresa.getAnioInicio(),
                    empresa.getLogros(),
                    idUsuario,
                    empresa.getVersionRevision());
            if (ps.executeUpdate() != 1) {
                throw new IllegalArgumentException("La ficha cambio. Recarga la pagina antes de enviarla nuevamente.");
            }
        }
    }

    public void revisar(int idEmpresa, int version, int actorId, String decision, String motivo) throws SQLException {
        if (!"aprobada".equals(decision) && !"rechazada".equals(decision)) {
            throw new IllegalArgumentException("Decision no valida.");
        }
        if (motivo == null || motivo.length() > 1000 || ("rechazada".equals(decision) && motivo.trim().isEmpty())) {
            throw new IllegalArgumentException("Indica un motivo para rechazar la solicitud (maximo 1000 caracteres).");
        }

        ejecutarEnTransaccionVoid(cn -> {
            String sqlAdmin = "SELECT 1 FROM usuarios WHERE id_usuario = ? AND rol = 'ADMIN' AND estado = 'activo' FOR UPDATE";
            if (!existe(cn, sqlAdmin, actorId)) {
                throw new IllegalArgumentException("Acceso no autorizado.");
            }

            Empresa empresa;
            try (PreparedStatement ps = cn.prepareStatement("SELECT * FROM empresas WHERE id_empresa = ? FOR UPDATE")) {
                ps.setInt(1, idEmpresa);
                try (ResultSet rs = ps.executeQuery()) {
                    empresa = rs.next() ? mapear(rs) : null;
                }
            }

            if (empresa == null || empresa.getVersionRevision() != version || !"pendiente".equals(empresa.getEstadoRevision())) {
                throw new IllegalArgumentException("La solicitud ya fue revisada o modificada. Recarga la pagina.");
            }
            if ("aprobada".equals(decision) && !empresa.isFichaCompleta()) {
                throw new IllegalArgumentException("La empresa debe completar su ficha antes de ser aprobada.");
            }

            String sqlUpdate = "UPDATE empresas SET estado_revision = ?, motivo_revision = ?, "
                    + "revisor_id = ?, fecha_revision = NOW(), version_revision = version_revision + 1 "
                    + "WHERE id_empresa = ?";
            try (PreparedStatement ps = cn.prepareStatement(sqlUpdate)) {
                asignarParametros(ps, decision, motivo.trim(), actorId, idEmpresa);
                ps.executeUpdate();
            }
        });
    }

    // ==================== MAPPER ====================

    @Override
    protected Empresa mapear(ResultSet rs) throws SQLException {
        Empresa e = new Empresa();
        e.setIdEmpresa(rs.getInt("id_empresa"));
        e.setIdUsuario(rs.getInt("id_usuario"));
        e.setRazonSocial(rs.getString("razon_social"));
        e.setRuc(rs.getString("ruc"));
        e.setSector(rs.getString("sector"));
        e.setLogoUrl(rs.getString("logo_url"));
        e.setSelloInclusivo(rs.getString("sello_inclusivo"));
        e.setEstadoRevision(rs.getString("estado_revision"));
        e.setPresentacion(rs.getString("presentacion"));
        e.setAnioInicio((Integer) rs.getObject("anio_inicio"));
        e.setLogros(rs.getString("logros"));
        e.setMotivoRevision(rs.getString("motivo_revision"));
        e.setVersionRevision(rs.getInt("version_revision"));
        e.setSitioOficial(rs.getString("sitio_oficial"));
        e.setPais(rs.getString("pais"));
        return e;
    }

    private Empresa mapearPublica(ResultSet rs) throws SQLException {
        Empresa e = new Empresa();
        e.setIdEmpresa(rs.getInt("id_empresa"));
        e.setRazonSocial(rs.getString("razon_social"));
        e.setSector(rs.getString("sector"));
        e.setLogoUrl(rs.getString("logo_url"));
        e.setSelloInclusivo(rs.getString("sello_inclusivo"));
        e.setPresentacion(rs.getString("presentacion"));
        e.setAnioInicio((Integer) rs.getObject("anio_inicio"));
        e.setLogros(rs.getString("logros"));
        e.setSitioOficial(rs.getString("sitio_oficial"));
        e.setPais(rs.getString("pais"));
        e.setTotalOfertas(rs.getInt("total_ofertas"));
        return e;
    }
}
