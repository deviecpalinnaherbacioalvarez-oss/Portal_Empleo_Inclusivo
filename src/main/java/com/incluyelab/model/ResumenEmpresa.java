package com.incluyelab.model;

/** Totales del dashboard de Empresa. Los calcula ResumenPanelService; la vista solo los muestra. */
public class ResumenEmpresa {
    private int ofertas;
    private int candidatos;
    private int candidatosPorRevisar;
    private int candidatosAdmitidos;
    private int notificacionesNuevas;

    public int getOfertas() { return ofertas; }
    public void setOfertas(int ofertas) { this.ofertas = ofertas; }
    public int getCandidatos() { return candidatos; }
    public void setCandidatos(int candidatos) { this.candidatos = candidatos; }
    public int getCandidatosPorRevisar() { return candidatosPorRevisar; }
    public void setCandidatosPorRevisar(int candidatosPorRevisar) { this.candidatosPorRevisar = candidatosPorRevisar; }
    public int getCandidatosAdmitidos() { return candidatosAdmitidos; }
    public void setCandidatosAdmitidos(int candidatosAdmitidos) { this.candidatosAdmitidos = candidatosAdmitidos; }
    public int getNotificacionesNuevas() { return notificacionesNuevas; }
    public void setNotificacionesNuevas(int notificacionesNuevas) { this.notificacionesNuevas = notificacionesNuevas; }
}
