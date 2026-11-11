package com.incluyelab.model;

/** Totales del dashboard de Soporte Técnico. Los calcula ResumenPanelService; la vista solo los muestra. */
public class ResumenSoporte {
    private int tickets;
    private int ticketsAbiertos;
    private int ticketsUrgentes;
    private int identidadesVerificadas;
    private int notificacionesNuevas;
    private int acciones;

    public int getTickets() { return tickets; }
    public void setTickets(int tickets) { this.tickets = tickets; }
    public int getTicketsAbiertos() { return ticketsAbiertos; }
    public void setTicketsAbiertos(int ticketsAbiertos) { this.ticketsAbiertos = ticketsAbiertos; }
    public int getTicketsUrgentes() { return ticketsUrgentes; }
    public void setTicketsUrgentes(int ticketsUrgentes) { this.ticketsUrgentes = ticketsUrgentes; }
    public int getIdentidadesVerificadas() { return identidadesVerificadas; }
    public void setIdentidadesVerificadas(int identidadesVerificadas) { this.identidadesVerificadas = identidadesVerificadas; }
    public int getNotificacionesNuevas() { return notificacionesNuevas; }
    public void setNotificacionesNuevas(int notificacionesNuevas) { this.notificacionesNuevas = notificacionesNuevas; }
    /** Cantidad de acciones registradas en el historial de auditoría. */
    public int getAcciones() { return acciones; }
    public void setAcciones(int acciones) { this.acciones = acciones; }
}
