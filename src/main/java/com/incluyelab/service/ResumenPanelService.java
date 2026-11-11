package com.incluyelab.service;

import com.incluyelab.model.AccionSoporte;
import com.incluyelab.model.EvaluacionRRHH;
import com.incluyelab.model.IncidenciaSoporte;
import com.incluyelab.model.Notificacion;
import com.incluyelab.model.Oferta;
import com.incluyelab.model.Postulacion;
import com.incluyelab.model.ResumenEmpresa;
import com.incluyelab.model.ResumenRrhh;
import com.incluyelab.model.ResumenSoporte;
import com.incluyelab.model.Usuario;
import com.incluyelab.model.VerificacionConadis;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Capa de servicio: calcula los totales de los dashboards a partir de listas ya cargadas por los DAO.
 * Así los JSP (vista) solo muestran valores y no recorren listas ni aplican reglas.
 * Todos los métodos aceptan listas nulas y las tratan como vacías.
 */
public final class ResumenPanelService {
    private ResumenPanelService() { }

    public static ResumenEmpresa empresa(List<Oferta> ofertas, List<Postulacion> candidatos, List<Notificacion> notificaciones) {
        ResumenEmpresa r = new ResumenEmpresa();
        r.setOfertas(tamano(ofertas));
        r.setCandidatos(tamano(candidatos));
        int admitidos = 0, porRevisar = 0;
        if (candidatos != null) {
            for (Postulacion c : candidatos) {
                if ("aceptado".equals(c.getEstado())) admitidos++; else porRevisar++;
            }
        }
        r.setCandidatosAdmitidos(admitidos);
        r.setCandidatosPorRevisar(porRevisar);
        r.setNotificacionesNuevas(noLeidas(notificaciones));
        return r;
    }

    public static ResumenRrhh rrhh(List<Postulacion> candidatos, List<EvaluacionRRHH> evaluaciones, List<VerificacionConadis> solicitudes) {
        ResumenRrhh r = new ResumenRrhh();
        r.setTotalCandidatos(tamano(candidatos));
        r.setTotalEvaluaciones(tamano(evaluaciones));
        int recomendados = 0, suma = 0;
        Set<Integer> asignados = new HashSet<Integer>();
        if (evaluaciones != null) {
            for (EvaluacionRRHH ev : evaluaciones) {
                asignados.add(ev.getIdPostulacion());
                if ("APROBADO".equals(ev.getResultado())) recomendados++;
                suma += ev.getPorcentajeCompatibilidad();
            }
        }
        r.setRecomendados(recomendados);
        r.setExpedientesAsignados(asignados);
        r.setPromedioCompatibilidad(r.getTotalEvaluaciones() > 0 ? Math.round((float) suma / r.getTotalEvaluaciones()) : 0);
        int pendientes = 0, aprobadas = 0, rechazadas = 0, vencidas = 0;
        if (solicitudes != null) {
            for (VerificacionConadis s : solicitudes) {
                String estado = s.getEstadoEfectivo();
                if ("PENDIENTE".equals(estado)) pendientes++;
                else if ("APROBADA".equals(estado)) aprobadas++;
                else if ("RECHAZADA".equals(estado)) rechazadas++;
                else if ("VENCIDA".equals(estado)) vencidas++;
            }
        }
        r.setConadisPendientes(pendientes);
        r.setConadisAprobadas(aprobadas);
        r.setConadisRechazadas(rechazadas);
        r.setConadisVencidas(vencidas);
        return r;
    }

    public static ResumenSoporte soporte(List<IncidenciaSoporte> incidencias, List<Notificacion> notificaciones, List<AccionSoporte> historial) {
        ResumenSoporte r = new ResumenSoporte();
        r.setTickets(tamano(incidencias));
        int abiertos = 0, urgentes = 0, verificadas = 0;
        if (incidencias != null) {
            for (IncidenciaSoporte i : incidencias) {
                if (!"RESUELTA".equals(i.getEstado())) abiertos++;
                if ("URGENTE".equals(i.getPrioridad())) urgentes++;
                if (i.isIdentidadVerificada()) verificadas++;
            }
        }
        r.setTicketsAbiertos(abiertos);
        r.setTicketsUrgentes(urgentes);
        r.setIdentidadesVerificadas(verificadas);
        r.setNotificacionesNuevas(noLeidas(notificaciones));
        r.setAcciones(tamano(historial));
        return r;
    }

    /** Cuentas internas: todas las que no son de rol EMPRESA (las empresas se gestionan aparte). */
    public static List<Usuario> cuentasPersonales(List<Usuario> usuarios) {
        List<Usuario> personales = new ArrayList<Usuario>();
        if (usuarios != null) {
            for (Usuario cuenta : usuarios) {
                if (!"EMPRESA".equals(cuenta.getRol())) personales.add(cuenta);
            }
        }
        return personales;
    }

    private static int tamano(List<?> lista) { return lista == null ? 0 : lista.size(); }

    private static int noLeidas(List<Notificacion> notificaciones) {
        int nuevas = 0;
        if (notificaciones != null) {
            for (Notificacion n : notificaciones) { if (!n.isLeida()) nuevas++; }
        }
        return nuevas;
    }
}
