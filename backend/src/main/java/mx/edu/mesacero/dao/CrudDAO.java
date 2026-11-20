package mx.edu.mesacero.dao;

import java.sql.SQLException;
import java.util.List;

/** Contrato CRUD común para los DAOs respaldados por HikariCP (DatabasePool). */
public interface CrudDAO<T> {
    List<T> listar(int limit, int offset) throws SQLException;
    T buscarPorId(long id) throws SQLException;
    T crear(T entity) throws SQLException;
    T actualizar(long id, T entity) throws SQLException;
    boolean eliminar(long id) throws SQLException;
}
