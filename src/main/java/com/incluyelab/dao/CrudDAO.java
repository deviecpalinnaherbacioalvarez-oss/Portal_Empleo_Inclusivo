package com.incluyelab.dao;

import java.sql.SQLException;
import java.util.List;

/**
 * Interfaz del patrón DAO (interfaz + clase concreta) para los cinco CRUD del sistema:
 * usuarios internos, ofertas, postulaciones, evaluaciones de RR. HH. e incidencias de Soporte.
 *
 * Sigue la misma forma que la interfaz Crud vista en clase (create, read, update, delete, listar).
 * Se agrega actorId porque cada operación valida quién la ejecuta: el rol y la propiedad del registro.
 *
 * @param <T> entidad del modelo que administra el DAO.
 */
public interface CrudDAO<T> {

    /** Registra un nuevo elemento a nombre del usuario actorId. */
    void create(T obj, int actorId) throws SQLException;

    /** Devuelve un elemento por su identificador o null si no existe. */
    T read(int id) throws SQLException;

    /** Modifica un elemento existente a nombre del usuario actorId. */
    void update(T obj, int actorId) throws SQLException;

    /** Da de baja un elemento a nombre del usuario actorId. */
    void delete(int id, int actorId) throws SQLException;

    /** Lista todos los elementos. */
    List<T> listar() throws SQLException;
}
