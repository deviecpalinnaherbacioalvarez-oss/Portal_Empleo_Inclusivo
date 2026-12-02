package com.incluyelab.dao;

/**
 * Fábrica centralizada para instanciar los objetos de acceso a datos (DAO) del dominio.
 * Permite a los servlets y filtros obtener cada DAO sin acoplarse a detalles de construcción.
 */
public final class DAOFactory {

    private DAOFactory() {
    }

    public static UsuarioDAO usuario() {
        return new UsuarioDAO();
    }

    public static EmpresaDAO empresa() {
        return new EmpresaDAO();
    }

    public static OfertaDAO oferta() {
        return new OfertaDAO();
    }

    public static PostulacionDAO postulacion() {
        return new PostulacionDAO();
    }

    public static EvaluacionRrhhDAO evaluacionRrhh() {
        return new EvaluacionRrhhDAO();
    }

    public static IncidenciaSoporteDAO incidenciaSoporte() {
        return new IncidenciaSoporteDAO();
    }

    public static AuditoriaSoporteDAO auditoriaSoporte() {
        return new AuditoriaSoporteDAO();
    }

    public static PerfilPostulanteDAO perfilPostulante() {
        return new PerfilPostulanteDAO();
    }

    public static ExperienciaPostulanteDAO experienciaPostulante() {
        return new ExperienciaPostulanteDAO();
    }

    public static EducacionPostulanteDAO educacionPostulante() {
        return new EducacionPostulanteDAO();
    }

    public static CertificacionPostulanteDAO certificacionPostulante() {
        return new CertificacionPostulanteDAO();
    }

    public static VerificacionConadisDAO verificacionConadis() {
        return new VerificacionConadisDAO();
    }

    public static HistorialConadisDAO historialConadis() {
        return new HistorialConadisDAO();
    }

    public static MensajePostulacionDAO mensajePostulacion() {
        return new MensajePostulacionDAO();
    }

    public static NotificacionDAO notificacion() {
        return new NotificacionDAO();
    }

    public static CodigoOtpDAO codigoOtp() {
        return new CodigoOtpDAO();
    }

    public static ConfiguracionDAO configuracion() {
        return new ConfiguracionDAO();
    }

    public static DiscapacidadDAO discapacidad() {
        return new DiscapacidadDAO();
    }
}
