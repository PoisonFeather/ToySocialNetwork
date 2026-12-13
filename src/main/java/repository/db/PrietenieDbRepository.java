package repository.db;

import domain.Prietenie;
import domain.validators.Validator;
import repository.Repository;
import repository.RepositoryException;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class PrietenieDbRepository implements Repository<Long,Prietenie> {
    private String url;
    private String username;
    private String password;
    private Validator<Prietenie> validator;

    /**
     * Construieste un repository pentru DB
     * @param url url-ul pentru jdbc
     * @param username username-ul pentru db
     * @param password parola pentru db
     * @param validator validator pentru entitatile de prietenie
     */

    public PrietenieDbRepository(String url, String username, String password, Validator<Prietenie> validator){
        this.url = url;
        this.username = username;
        this.password = password;
        this.validator = validator;

    }

    private Connection getConnection() throws SQLException{
        return DriverManager.getConnection(url,username,password);
    }

    private long packId(long id1,long id2){
        return (id1<<32)  | (id2 & 0xFFFFFFFFL);
    }
    private long[] unpackId(long packedId){
        long id1 = packedId>>>32;
        long id2 = packedId & 0xFFFFFFFFL;
        return new long[]{id1,id2};
    }

    private Prietenie extractEntity(ResultSet rs) throws SQLException{
        long id1 = rs.getLong("id1");
        long id2 = rs.getLong("id2");
        Timestamp friendsFrom = rs.getTimestamp("friends_from");

        Prietenie prietenie = new Prietenie(id1,id2);
        prietenie.setId(packId(id1,id2));
        if(friendsFrom!=null){
            prietenie.setDate(friendsFrom.toLocalDateTime());
        }
        return prietenie;
    }
    @Override public Optional<Prietenie> findOne(Long id){
        if(id == null) throw new IllegalArgumentException("Id-ul nu poate fi null!");
        long[] ids = unpackId(id);
        String sql = "SELECT id1, id2, friends_from FROM friendships WHERE id1=? AND id2=?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, ids[0]);
            ps.setLong(2, ids[1]);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(extractEntity(rs));
                }
            }
        } catch (SQLException e) {
            throw new RepositoryException("Database error while finding friendship: " + e.getMessage(), e);
        }
        return Optional.empty();
    }
    @Override public Optional<Prietenie> save(Prietenie prieten){
        if(prieten == null){
            throw new IllegalArgumentException("Entitatea nu poate fii null!");
        }
        validator.validate(prieten);
        long id1 = Math.min(prieten.getIdUser1(),prieten.getIdUser2());
        long id2 = Math.max(prieten.getIdUser1(),prieten.getIdUser2());
        LocalDateTime date =prieten.getDate() != null ? prieten.getDate(): LocalDateTime.now();
        String sql = "INSERT INTO friendships (id1,id2,friends_from) VALUES (?,?,?)";
        try(Connection conn = getConnection();
            PreparedStatement ps = conn.prepareStatement(sql)){
            ps.setLong(1,id1);
            ps.setLong(2,id2);
            ps.setTimestamp(3,Timestamp.valueOf(date));

            int affectedRows = ps.executeUpdate();
            if(affectedRows > 0){
                prieten.setId(packId(id1,id2));
                prieten.setDate(date);
                return Optional.empty();
            }
        }catch(SQLException e){
            throw new RepositoryException("Eroare la db incercand sa salvez prietenia: " + e.getMessage(), e);
        }
        return Optional.of(prieten);
    }
    @Override public Optional<Prietenie> delete(Long id){
        if(id == null) throw new IllegalArgumentException("Id-ul nu poate fi null!");
        Optional<Prietenie> existing  =findOne(id);
        if(existing.isEmpty()) return Optional.empty();

        long[] ids = unpackId(id);
        String sql = "DELETE FROM friendships WHERE id1= ? AND id2=?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)){
            ps.setLong(1,ids[0]);
            ps.setLong(2,ids[1]);
            int affectedRows = ps.executeUpdate();
            if(affectedRows > 0){
                return existing;
            }
        }catch(SQLException e){
            throw new RepositoryException("Eroare la db incercand sa sterg prietenie: "+e.getMessage(),e);
        }
        return Optional.empty();
    }
    @Override public Optional<Prietenie> update(Prietenie prieten){
            if(prieten == null){
                throw new IllegalArgumentException("Entity-ul nu poate fi null!");
            }

            validator.validate(prieten);

            long id1 = Math.min(prieten.getIdUser1(), prieten.getIdUser2());
            long id2 = Math.max(prieten.getIdUser1(),prieten.getIdUser2());
            LocalDateTime date = prieten.getDate() !=null? prieten.getDate() : LocalDateTime.now();

            String sql = "UPDATE friendships SET friends_from = ? WHERE id1 = ? AND id2 = ?";
            try( Connection conn = getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)){
                ps.setTimestamp(1,Timestamp.valueOf(date));
                ps.setLong(2,id1);
                ps.setLong(3,id2);

                int affectedRows = ps.executeUpdate(sql);
                if(affectedRows >0){
                    return Optional.empty();
                }
            }catch(SQLException e){
                throw new RepositoryException("Eroare la db pentru update prietenie: " + e.getMessage(),e);
            }
            return Optional.of(prieten);

    };
    @Override
    public Iterable<Prietenie> findAll() {
        List<Prietenie> friendships = new ArrayList<>();
        String sql = "SELECT id1, id2, friends_from FROM friendships ORDER BY id1, id2";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                friendships.add(extractEntity(rs));
            }
        } catch (SQLException e) {
            throw new RepositoryException("Database error while retrieving all friendships: " + e.getMessage(), e);
        }
        return friendships;
    }
    /**
     * Retrieves a paginated list of friends for a specific user using a single SQL query
     * with {@code JOIN} and window function {@code COUNT(*) OVER()}.
     *
     * @param userId   the ID of the user whose friends are queried
     * @param pageable the pagination parameters (page number and page size)
     * @return a {@link util.paging.Page} of {@link domain.Utilizator} representing the user's friends on the requested page
     * @throws IllegalArgumentException if {@code userId} or {@code pageable} is null
     * @throws RepositoryException      if a database access error occurs
     */
    public util.paging.Page<domain.Utilizator> findFriendsOnPage(Long userId, util.paging.Pageable pageable) {
        if (userId == null) {
            throw new IllegalArgumentException("ID-ul utilizatorului nu poate fi null!");
        }
        if (pageable == null) {
            throw new IllegalArgumentException("Pageable nu poate fi null!");
        }

        List<domain.Utilizator> friends = new ArrayList<>();
        int totalCount = 0;

        String sql = """
                SELECT u.id, u.first_name, u.last_name, COUNT(*) OVER() AS total_count
                FROM friendships f
                JOIN users u ON (f.id1 = ? AND u.id = f.id2) OR (f.id2 = ? AND u.id = f.id1)
                ORDER BY u.id
                LIMIT ? OFFSET ?
                """;

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setLong(1, userId);
            ps.setLong(2, userId);
            ps.setInt(3, pageable.getPageSize());
            ps.setInt(4, pageable.getPageNumber() * pageable.getPageSize());

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long id = rs.getLong("id");
                    String firstName = rs.getString("first_name");
                    String lastName = rs.getString("last_name");
                    totalCount = rs.getInt("total_count");

                    domain.Utilizator friend = new domain.Utilizator(firstName, lastName);
                    friend.setId(id);
                    friends.add(friend);
                }
            }
        } catch (SQLException e) {
            throw new RepositoryException("Database error while retrieving paginated friends: " + e.getMessage(), e);
        }

        return new util.paging.Page<>(friends, totalCount);
    }
    /**
     * Checks directly in PostgreSQL whether a friendship exists between two users.
     *
     * @param userId1 first user ID
     * @param userId2 second user ID
     * @return {@code true} if the friendship exists, {@code false} otherwise
     */
    public boolean existsFriendship(Long userId1, Long userId2) {
        long minId = Math.min(userId1, userId2);
        long maxId = Math.max(userId1, userId2);
        String sql = "SELECT 1 FROM friendships WHERE id1 = ? AND id2 = ? LIMIT 1";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, minId);
            ps.setLong(2, maxId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new RepositoryException("Eroare la verificarea prieteniei in DB: " + e.getMessage(), e);
        }
    }

    public boolean deleteFriendship(Long userId1, Long userId2) {
        long minId = Math.min(userId1, userId2);
        long maxId = Math.max(userId1, userId2);
        String sql = "DELETE FROM friendships WHERE id1 = ? AND id2 = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, minId);
            ps.setLong(2, maxId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RepositoryException("Eroare la stergerea prieteniei: " + e.getMessage(), e);
        }
    }

    public void deleteAllForUser(Long userId) {
        String sql = "DELETE FROM friendships WHERE id1 = ? OR id2 = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setLong(2, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RepositoryException("Eroare la stergerea prieteniilor utilizatorului: " + e.getMessage(), e);
        }
    }

    public List<Prietenie> findFriendshipsForUserInPeriod(Long userId, java.time.LocalDate from, java.time.LocalDate to) {
        List<Prietenie> list = new ArrayList<>();
        String sql = """
                SELECT id1, id2, friends_from FROM friendships
                WHERE (id1 = ? OR id2 = ?)
                  AND friends_from >= ? AND friends_from < ?
                """;
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setLong(2, userId);
            ps.setTimestamp(3, Timestamp.valueOf(from.atStartOfDay()));
            ps.setTimestamp(4, Timestamp.valueOf(to.plusDays(1).atStartOfDay()));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(extractEntity(rs));
                }
            }
        } catch (SQLException e) {
            throw new RepositoryException("Eroare SQL raport R1 prietenii: " + e.getMessage(), e);
        }
        return list;
    }

    public List<java.util.Map.Entry<domain.Utilizator, Long>> findTopNUsersByFriends(int n) {
        List<java.util.Map.Entry<domain.Utilizator, Long>> result = new ArrayList<>();
        String sql = """
                SELECT u.id, u.first_name, u.last_name, COALESCE(c.cnt, 0) AS cnt
                FROM users u
                LEFT JOIN (
                    SELECT uid, COUNT(*) AS cnt
                    FROM (
                        SELECT id1 AS uid FROM friendships
                        UNION ALL
                        SELECT id2 AS uid FROM friendships
                    ) all_f
                    GROUP BY uid
                ) c ON u.id = c.uid
                ORDER BY cnt DESC, u.last_name ASC, u.first_name ASC
                LIMIT ?
                """;
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, n);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    domain.Utilizator u = new domain.Utilizator(rs.getString("first_name"), rs.getString("last_name"));
                    u.setId(rs.getLong("id"));
                    result.add(java.util.Map.entry(u, rs.getLong("cnt")));
                }
            }
        } catch (SQLException e) {
            throw new RepositoryException("Eroare SQL raport R2 Top N: " + e.getMessage(), e);
        }
        return result;
    }

    public List<java.util.Map.Entry<domain.Utilizator, Long>> findFriendSuggestions(Long userId) {
        List<java.util.Map.Entry<domain.Utilizator, Long>> result = new ArrayList<>();
        String sql = """
                WITH direct_friends AS (
                    SELECT id2 AS fid FROM friendships WHERE id1 = ?
                    UNION ALL
                    SELECT id1 AS fid FROM friendships WHERE id2 = ?
                ),
                fof AS (
                    SELECT f.id2 AS cid FROM friendships f JOIN direct_friends df ON f.id1 = df.fid
                    UNION ALL
                    SELECT f.id1 AS cid FROM friendships f JOIN direct_friends df ON f.id2 = df.fid
                )
                SELECT u.id, u.first_name, u.last_name, COUNT(*) AS mutual
                FROM fof
                JOIN users u ON u.id = fof.cid
                WHERE fof.cid <> ?
                  AND fof.cid NOT IN (SELECT fid FROM direct_friends)
                GROUP BY u.id, u.first_name, u.last_name
                ORDER BY mutual DESC, u.last_name ASC, u.first_name ASC
                LIMIT 50
                """;
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setLong(2, userId);
            ps.setLong(3, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    domain.Utilizator u = new domain.Utilizator(rs.getString("first_name"), rs.getString("last_name"));
                    u.setId(rs.getLong("id"));
                    result.add(java.util.Map.entry(u, rs.getLong("mutual")));
                }
            }
        } catch (SQLException e) {
            throw new RepositoryException("Eroare SQL raport R3 sugestii: " + e.getMessage(), e);
        }
        return result;
    }

    public java.util.Map<java.time.YearMonth, Long> countFriendshipsByMonth(Long userId) {
        java.util.Map<java.time.YearMonth, Long> map = new java.util.TreeMap<>();
        String sql = """
                SELECT TO_CHAR(friends_from, 'YYYY-MM') AS ym, COUNT(*) AS cnt
                FROM friendships
                WHERE id1 = ? OR id2 = ?
                GROUP BY ym
                ORDER BY ym
                """;
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setLong(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    map.put(java.time.YearMonth.parse(rs.getString("ym")), rs.getLong("cnt"));
                }
            }
        } catch (SQLException e) {
            throw new RepositoryException("Eroare SQL raport R4 luni: " + e.getMessage(), e);
        }
        return map;
    }


}
