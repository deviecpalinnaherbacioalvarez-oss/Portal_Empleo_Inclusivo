package com.incluyelab.dao;

import com.incluyelab.model.EvaluacionRRHH;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;

/**
 * DAO para la entidad {@link EvaluacionRRHH} (tabla {@code evaluaciones_rrhh}).
 * Administra la creación, actualización, consulta y eliminación de evaluaciones de Recursos Humanos.
 */
public class EvaluacionRrhhDAO extends BaseDAO<EvaluacionRRHH> implements CrudDAO<EvaluacionRRHH> {

    // ==================== CRUD (interfaz CrudDAO) ====================
    // guardar() inserta si la evaluación es nueva y actualiza si ya tiene id.

    @Override
    public void create(EvaluacionRRHH obj, int actorId) throws SQLException {
        guardar(obj, actorId);
    }

    @Override
    public EvaluacionRRHH read(int id) throws SQLException {
        return buscarPorId(id);
    }

    @Override
    public void update(EvaluacionRRHH obj, int actorId) throws SQLException {
        guardar(obj, actorId);
    }

    @Override
    public void delete(int id, int actorId) throws SQLException {
        eliminar(id, actorId);
    }

    @Override
    public List<EvaluacionRRHH> listar() throws SQLException {
        return listarTodos();
    }

    private static final String SELECT_BASE =
            "SELECT v.id_evaluacion, v.id_postulacion, v.id_evaluador, "
            + "u.nombre AS nombre_postulante, ev.nombre AS nombre_evaluador, "
            + "o.titulo AS titulo_oferta, e.razon_social AS razon_social_empresa, "
            + "v.observaciones, v.retroalimentacion, v.resultado, v.estado, v.etapa, "
            + "v.puntaje_cv, v.puntaje_entrevista, v.puntaje_desempeno, v.porcentaje_compatibilidad, "
            + "v.fecha_creacion, v.fecha_actualizacion "
            + "FROM evaluaciones_rrhh v "
            + "JOIN postulaciones p ON p.id_postulacion = v.id_postulacion "
            + "JOIN usuarios u ON u.id_usuario = p.id_usuario "
            + "JOIN usuarios ev ON ev.id_usuario = v.id_evaluador "
            + "JOIN ofertas o ON o.id_oferta = p.id_oferta "
            + "JOIN empresas e ON e.id_empresa = o.id_empresa ";

    // ==================== CREATE & UPDATE ====================

    public void guardar(EvaluacionRRHH evaluacion, int actorId) throws SQLException {
        if (evaluacion == null) {
            throw new IllegalArgumentException("Completa los datos de la evaluación.");
        }
        String obs = evaluacion.getObservaciones() == null ? "" : evaluacion.getObservaciones().trim();
        String retro = evaluacion.getRetroalimentacion() == null ? "" : evaluacion.getRetroalimentacion().trim();
        validarTexto(obs, 4000, "observaciones");
        validarOpcional(retro, 4000, "retroalimentacion");

        if (!Arrays.asList("PENDIENTE", "APROBADO", "NO_APROBADO").contains(evaluacion.getResultado())
                || !Arrays.asList("BORRADOR", "PUBLICADO").contains(evaluacion.getEstado())
                || !Arrays.asList("REVISION_CV", "ENTREVISTA", "DESEMPENO", "FINAL").contains(evaluacion.getEtapa())) {
            throw new IllegalArgumentException("Selecciona una etapa, veredicto y estado válidos.");
        }

        validarPorcentaje(evaluacion.getPuntajeCv(), "CV");
        validarPorcentaje(evaluacion.getPuntajeEntrevista(), "entrevista");
        validarPorcentaje(evaluacion.getPuntajeDesempeno(), "desempeño");
        validarPorcentaje(evaluacion.getPorcentajeCompatibilidad(), "compatibilidad");

        ejecutarEnTransaccionVoid(cn -> {
            autorizarEvaluador(cn, actorId);

            try (PreparedStatement ps = cn.prepareStatement(
                    "SELECT estado FROM postulaciones WHERE id_postulacion = ? FOR UPDATE")) {
                ps.setInt(1, evaluacion.getIdPostulacion());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("La postulación ya no existe.");
                    }
                    if ("DESEMPENO".equals(evaluacion.getEtapa()) && !"aceptado".equals(rs.getString(1))) {
                        throw new IllegalArgumentException("La evaluación de desempeño requiere una postulación aceptada.");
                    }
                }
            }

            if (evaluacion.getIdEvaluacion() == 0) {
                llamarProcedimiento(cn,
                        "{CALL sp_evaluacion_crear(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)}",
                        evaluacion.getIdPostulacion(), actorId, obs, retro,
                        evaluacion.getResultado(), evaluacion.getEstado(), evaluacion.getEtapa(),
                        evaluacion.getPuntajeCv(), evaluacion.getPuntajeEntrevista(),
                        evaluacion.getPuntajeDesempeno(), evaluacion.getPorcentajeCompatibilidad());
            } else {
                llamarProcedimiento(cn,
                        "{CALL sp_evaluacion_actualizar(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)}",
                        evaluacion.getIdEvaluacion(), evaluacion.getIdPostulacion(), actorId, obs, retro,
                        evaluacion.getResultado(), evaluacion.getEstado(), evaluacion.getEtapa(),
                        evaluacion.getPuntajeCv(), evaluacion.getPuntajeEntrevista(),
                        evaluacion.getPuntajeDesempeno(), evaluacion.getPorcentajeCompatibilidad());
            }
        });
    }

    // ==================== READ ====================

    public List<EvaluacionRRHH> listarTodos() throws SQLException {
        return listarPorProcedimiento("{CALL sp_evaluacion_listar(?, ?)}", "TODAS", 0);
    }

    public List<EvaluacionRRHH> listarPorEvaluador(int actorId) throws SQLException {
        return listarPorProcedimiento("{CALL sp_evaluacion_listar(?, ?)}", "ACTOR", actorId);
    }

    public EvaluacionRRHH buscarPorId(int idEvaluacion) throws SQLException {
        return consultarUno(SELECT_BASE + "WHERE v.id_evaluacion = ?", idEvaluacion);
    }

    public List<EvaluacionRRHH> listarPublicadasPorEmpresa(int usuarioEmpresa) throws SQLException {
        String sql = SELECT_BASE
                + "WHERE e.id_usuario = ? AND v.estado = 'PUBLICADO' "
                + "ORDER BY v.fecha_actualizacion DESC";
        return consultarLista(sql, usuarioEmpresa);
    }

    public List<EvaluacionRRHH> listarPublicadasPorPostulacion(int idPostulacion, int usuarioEmpresa) throws SQLException {
        String sql = SELECT_BASE
                + "WHERE p.id_postulacion = ? AND e.id_usuario = ? AND v.estado = 'PUBLICADO' "
                + "ORDER BY v.fecha_actualizacion DESC";
        return consultarLista(sql, idPostulacion, usuarioEmpresa);
    }

    public boolean puedeConsultarExpediente(int actorId, int idPostulacion) throws SQLException {
        String sql = "SELECT 1 FROM evaluaciones_rrhh v "
                + "JOIN usuarios u ON u.id_usuario = v.id_evaluador "
                + "WHERE v.id_evaluador = ? AND v.id_postulacion = ? "
                + "AND u.rol = 'RECURSOS_HUMANOS' AND u.estado = 'activo'";
        try (Connection cn = obtenerConexion()) {
            return existe(cn, sql, actorId, idPostulacion);
        }
    }

    // ==================== DELETE ====================

    public void eliminar(int idEvaluacion, int actorId) throws SQLException {
        ejecutarEnTransaccionVoid(cn -> {
            autorizarEvaluador(cn, actorId);
            llamarProcedimiento(cn, "{CALL sp_evaluacion_eliminar(?, ?)}", idEvaluacion, actorId);
        });
    }

    // ==================== MAPPER ====================

    @Override
    protected EvaluacionRRHH mapear(ResultSet rs) throws SQLException {
        EvaluacionRRHH e = new EvaluacionRRHH();
        e.setIdEvaluacion(rs.getInt("id_evaluacion"));
        e.setIdPostulacion(rs.getInt("id_postulacion"));
        e.setIdEvaluador(rs.getInt("id_evaluador"));
        e.setNombrePostulante(rs.getString("nombre_postulante"));
        e.setNombreEvaluador(rs.getString("nombre_evaluador"));
        e.setTituloOferta(rs.getString("titulo_oferta"));
        e.setRazonSocialEmpresa(rs.getString("razon_social_empresa"));
        e.setObservaciones(rs.getString("observaciones"));
        e.setRetroalimentacion(rs.getString("retroalimentacion"));
        e.setResultado(rs.getString("resultado"));
        e.setEstado(rs.getString("estado"));
        e.setEtapa(rs.getString("etapa"));
        e.setPuntajeCv(rs.getInt("puntaje_cv"));
        e.setPuntajeEntrevista(rs.getInt("puntaje_entrevista"));
        e.setPuntajeDesempeno(rs.getInt("puntaje_desempeno"));
        e.setPorcentajeCompatibilidad(rs.getInt("porcentaje_compatibilidad"));
        e.setFechaCreacion(fechaHora(rs, "fecha_creacion"));
        e.setFechaActualizacion(fechaHora(rs, "fecha_actualizacion"));
        return e;
    }

    private void autorizarEvaluador(Connection cn, int actorId) throws SQLException {
        String sql = "SELECT 1 FROM usuarios WHERE id_usuario = ? AND rol = 'RECURSOS_HUMANOS' AND estado = 'activo' FOR UPDATE";
        if (!existe(cn, sql, actorId)) {
            throw new IllegalArgumentException("Tu cuenta no tiene acceso a Recursos Humanos.");
        }
    }

    private void validarTexto(String valor, int max, String campo) {
        if (valor == null || valor.trim().isEmpty() || valor.length() > max) {
            throw new IllegalArgumentException("Completa " + campo + ".");
        }
    }

    private void validarOpcional(String valor, int max, String campo) {
        if (valor == null || valor.length() > max) {
            throw new IllegalArgumentException("Revisa " + campo + ".");
        }
    }

    private void validarPorcentaje(int valor, String campo) {
        if (valor < 0 || valor > 100) {
            throw new IllegalArgumentException("El porcentaje de " + campo + " debe estar entre 0 y 100.");
        }
    }
}
