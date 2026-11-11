package com.incluyelab.model;

import java.util.HashSet;
import java.util.Set;

/** Totales del dashboard de Recursos Humanos. Los calcula ResumenPanelService; la vista solo los muestra. */
public class ResumenRrhh {
    private int totalCandidatos;
    private int totalEvaluaciones;
    private int recomendados;
    private int promedioCompatibilidad;
    private int conadisPendientes;
    private int conadisAprobadas;
    private int conadisRechazadas;
    private int conadisVencidas;
    private Set<Integer> expedientesAsignados = new HashSet<Integer>();

    public int getTotalCandidatos() { return totalCandidatos; }
    public void setTotalCandidatos(int totalCandidatos) { this.totalCandidatos = totalCandidatos; }
    public int getTotalEvaluaciones() { return totalEvaluaciones; }
    public void setTotalEvaluaciones(int totalEvaluaciones) { this.totalEvaluaciones = totalEvaluaciones; }
    public int getRecomendados() { return recomendados; }
    public void setRecomendados(int recomendados) { this.recomendados = recomendados; }
    public int getPromedioCompatibilidad() { return promedioCompatibilidad; }
    public void setPromedioCompatibilidad(int promedioCompatibilidad) { this.promedioCompatibilidad = promedioCompatibilidad; }
    public int getConadisPendientes() { return conadisPendientes; }
    public void setConadisPendientes(int conadisPendientes) { this.conadisPendientes = conadisPendientes; }
    public int getConadisAprobadas() { return conadisAprobadas; }
    public void setConadisAprobadas(int conadisAprobadas) { this.conadisAprobadas = conadisAprobadas; }
    public int getConadisRechazadas() { return conadisRechazadas; }
    public void setConadisRechazadas(int conadisRechazadas) { this.conadisRechazadas = conadisRechazadas; }
    public int getConadisVencidas() { return conadisVencidas; }
    public void setConadisVencidas(int conadisVencidas) { this.conadisVencidas = conadisVencidas; }
    /** Ids de postulaciones que ya tienen una evaluación registrada por Recursos Humanos. */
    public Set<Integer> getExpedientesAsignados() { return expedientesAsignados; }
    public void setExpedientesAsignados(Set<Integer> expedientesAsignados) { this.expedientesAsignados = expedientesAsignados; }
}
