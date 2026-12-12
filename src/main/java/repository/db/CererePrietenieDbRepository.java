package repository.db;

import domain.CererePrietenie;
import domain.FriendRequestStatus;
import repository.Repository;
import repository.RepositoryException;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * PostgreSQL JDBC repository for managing {@link CererePrietenie} entities.
 */
public class CererePrietenieDbRepository implements Repository<Long, CererePrietenie> {
    private final String url;
    private final String username;
    private final String password;

    public CererePrietenieDbRepository(String url, String username, String password) {
        this.url = url;
        this.username = username;
        this.password = password;
    }

    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, username, password);
    }

    private CererePrietenie extractEntity(ResultSet rs) throws SQLException {
        Long id = rs.getLong("id");
        Long fromId = rs.getLong("from_id");
        Long toId = rs.getLong("to_id");
        FriendRequestStatus status = FriendRequestStatus.valueOf(rs.getString("status"));
        LocalDateTime date = rs.getTimestamp("date").toLocalDateTime();

        CererePrietenie req = new CererePrietenie(fromId, toId, status, date);
        req.setId(id);
        return req;
    }

    @Override
    public Optional<CererePrietenie> findOne(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("ID-ul nu poate fi null!");
        }
        String sql = "SELECT id, from_id, to_id, status, date FROM friend_requests WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(extractEntity(rs));
                }
            }
        } catch (SQLException e) {
            throw new RepositoryException("Database error finding friend request: " + e.getMessage(), e);
        }
        return Optional.empty();
    }

    @Override
    public Iterable<CererePrietenie> findAll() {
        List<CererePrietenie> list = new ArrayList<>();
        String sql = "SELECT id, from_id, to_id, status, date FROM friend_requests ORDER BY date DESC";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(extractEntity(rs));
            }
        } catch (SQLException e) {
            throw new RepositoryException("Database error reading friend requests: " + e.getMessage(), e);
        }
        return list;
    }

    @Override
    public Optional<CererePrietenie> save(CererePrietenie entity) {
        if (entity == null) {
            throw new IllegalArgumentException("Cererea nu poate fi null!");
        }
        String sql = "INSERT INTO friend_requests (from_id, to_id, status, date) VALUES (?, ?, ?, ?) RETURNING id";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, entity.getFrom());
            ps.setLong(2, entity.getTo());
            ps.setString(3, entity.getStatus().name());
            ps.setTimestamp(4, Timestamp.valueOf(entity.getDate()));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    entity.setId(rs.getLong("id"));
                    return Optional.empty();
                }
            }
        } catch (SQLException e) {
            throw new RepositoryException("Database error saving friend request: " + e.getMessage(), e);
        }
        return Optional.of(entity);
    }

    @Override
    public Optional<CererePrietenie> delete(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("ID-ul nu poate fi null!");
        }
        Optional<CererePrietenie> existing = findOne(id);
        if (existing.isEmpty()) {
            return Optional.empty();
        }
        String sql = "DELETE FROM friend_requests WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            ps.executeUpdate();
            return existing;
        } catch (SQLException e) {
            throw new RepositoryException("Database error deleting friend request: " + e.getMessage(), e);
        }
    }

    @Override
    public Optional<CererePrietenie> update(CererePrietenie entity) {
        if (entity == null || entity.getId() == null) {
            throw new IllegalArgumentException("Cererea si ID-ul nu pot fi null!");
        }
        String sql = "UPDATE friend_requests SET status = ? WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, entity.getStatus().name());
            ps.setLong(2, entity.getId());
            int rows = ps.executeUpdate();
            return rows > 0 ? Optional.empty() : Optional.of(entity);
        } catch (SQLException e) {
            throw new RepositoryException("Database error updating friend request: " + e.getMessage(), e);
        }
    }
    /**
     * Checks directly in PostgreSQL whether a PENDING friend request exists between two users in either direction.
     *
     * @param userId1 first user ID
     * @param userId2 second user ID
     * @return {@code true} if a pending request exists, {@code false} otherwise
     */
    public boolean existsPendingBetween(Long userId1, Long userId2) {
        String sql = "SELECT 1 FROM friend_requests WHERE status = 'PENDING' AND ((from_id = ? AND to_id = ?) OR (from_id = ? AND to_id = ?)) LIMIT 1";
        try (Connection conn = DriverManager.getConnection(url, username, password);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId1);
            ps.setLong(2, userId2);
            ps.setLong(3, userId2);
            ps.setLong(4, userId1);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new RepositoryException("Eroare la verificarea cererii in DB: " + e.getMessage());
        }
    }
}