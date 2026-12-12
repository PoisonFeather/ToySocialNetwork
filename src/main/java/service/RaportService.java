package service;

import domain.CererePrietenie;
import domain.FriendRequestStatus;
import domain.Prietenie;
import domain.Utilizator;
import repository.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Service computing user and network reports using pure Java Streams and record DTOs.
 */
public class RaportService {
    private final Repository<Long, Utilizator> repoUtilizatori;
    private final Repository<Long, Prietenie> repoPrietenii;
    private final Repository<Long, CererePrietenie> repoCereri;

    public record ActivitateItem(String tip, String detalii, LocalDateTime data) {}
    public record UserStat(Utilizator user, long nrPrieteni) {}
    public record SugestiePrieten(Utilizator user, long prieteniComuni) {}
    public record StatusStat(FriendRequestStatus status, long count) {}
    public record LunaPrieteniiStat(YearMonth luna, long count) {}
    public record StatisticiRaport(List<StatusStat> cereriPeStatus, List<LunaPrieteniiStat> prieteniiPeLuni) {}

    /**
     * Constructs the report service with the required repositories.
     *
     * @param repoUtilizatori user repository
     * @param repoPrietenii   friendship repository
     * @param repoCereri      friend request repository
     */
    public RaportService(Repository<Long, Utilizator> repoUtilizatori,
                         Repository<Long, Prietenie> repoPrietenii,
                         Repository<Long, CererePrietenie> repoCereri) {
        this.repoUtilizatori = repoUtilizatori;
        this.repoPrietenii = repoPrietenii;
        this.repoCereri = repoCereri;
    }

    /**
     * R1: Chronological history of friendships created and friend requests sent/received
     * by a user within [from, to].
     *
     * @param userId target user ID
     * @param from   start date (inclusive)
     * @param to     end date (inclusive)
     * @return chronologically sorted list of activity records
     */
    public List<ActivitateItem> getIstoricPerioada(Long userId, LocalDate from, LocalDate to) {
        if (userId == null) {
            throw new IllegalArgumentException("Selecteaza un utilizator!");
        }
        if (from == null || to == null) {
            throw new IllegalArgumentException("Selecteaza ambele date (De la / Pana la)!");
        }
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("Data de inceput nu poate fi dupa data de sfarsit!");
        }

        Map<Long, Utilizator> usersById = getUsersMap();

        Stream<ActivitateItem> prieteniiStream = StreamSupport.stream(repoPrietenii.findAll().spliterator(), false)
                .filter(p -> p.getIdUser1().equals(userId) || p.getIdUser2().equals(userId))
                .filter(p -> p.getDate() != null
                        && !p.getDate().toLocalDate().isBefore(from)
                        && !p.getDate().toLocalDate().isAfter(to))
                .map(p -> {
                    Long otherId = p.getIdUser1().equals(userId) ? p.getIdUser2() : p.getIdUser1();
                    String nume = formatUserName(usersById.get(otherId), otherId);
                    return new ActivitateItem("PRIETENIE", "Prietenie cu " + nume, p.getDate());
                });

        Stream<ActivitateItem> cereriStream = StreamSupport.stream(repoCereri.findAll().spliterator(), false)
                .filter(c -> c.getFrom().equals(userId) || c.getTo().equals(userId))
                .filter(c -> c.getDate() != null
                        && !c.getDate().toLocalDate().isBefore(from)
                        && !c.getDate().toLocalDate().isAfter(to))
                .map(c -> {
                    boolean sent = c.getFrom().equals(userId);
                    Long otherId = sent ? c.getTo() : c.getFrom();
                    String nume = formatUserName(usersById.get(otherId), otherId);
                    String dir = sent ? "Cerere trimisa catre " : "Cerere primita de la ";
                    return new ActivitateItem("CERERE (" + c.getStatus() + ")", dir + nume, c.getDate());
                });

        return Stream.concat(prieteniiStream, cereriStream)
                .sorted(Comparator.comparing(ActivitateItem::data))
                .collect(Collectors.toList());
    }

    /**
     * R2: Top N users ordered by friend count descending, then by name ascending.
     *
     * @param n maximum number of users to return
     * @return list of top user statistics
     */
    public List<UserStat> getTopNUtilizatori(int n) {
        if (n <= 0) {
            throw new IllegalArgumentException("Valoarea lui N trebuie sa fie cel putin 1!");
        }

        Map<Long, Set<Long>> adj = buildAdjacencyMap();

        return StreamSupport.stream(repoUtilizatori.findAll().spliterator(), false)
                .map(u -> new UserStat(u, adj.getOrDefault(u.getId(), Set.of()).size()))
                .sorted(Comparator.comparingLong(UserStat::nrPrieteni).reversed()
                        .thenComparing(stat -> stat.user().getLastName() + " " + stat.user().getFirstName(),
                                String.CASE_INSENSITIVE_ORDER))
                .limit(n)
                .collect(Collectors.toList());
    }

    /**
     * R3: Friends of friends not already friends with userId, ordered by mutual friends descending.
     *
     * @param userId target user ID
     * @return list of friend suggestions with mutual friend counts
     */
    public List<SugestiePrieten> getSugestiiPrietenie(Long userId) {
        if (userId == null) {
            throw new IllegalArgumentException("Selecteaza un utilizator!");
        }

        Map<Long, Utilizator> usersById = getUsersMap();
        Map<Long, Set<Long>> adj = buildAdjacencyMap();
        Set<Long> directFriends = adj.getOrDefault(userId, Set.of());

        Map<Long, Long> mutualCounts = directFriends.stream()
                .flatMap(friendId -> adj.getOrDefault(friendId, Set.of()).stream())
                .filter(candidateId -> !candidateId.equals(userId) && !directFriends.contains(candidateId))
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));

        return mutualCounts.entrySet().stream()
                .filter(e -> usersById.containsKey(e.getKey()))
                .map(e -> new SugestiePrieten(usersById.get(e.getKey()), e.getValue()))
                .sorted(Comparator.comparingLong(SugestiePrieten::prieteniComuni).reversed()
                        .thenComparing(s -> s.user().getLastName() + " " + s.user().getFirstName(),
                                String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toList());
    }

    /**
     * R4: Request counts grouped by status and new friendships grouped by month.
     *
     * @param userId target user ID
     * @return aggregated statistics record
     */
    public StatisticiRaport getStatistici(Long userId) {
        if (userId == null) {
            throw new IllegalArgumentException("Selecteaza un utilizator!");
        }

        Map<FriendRequestStatus, Long> statusCounts = StreamSupport.stream(repoCereri.findAll().spliterator(), false)
                .filter(c -> c.getFrom().equals(userId) || c.getTo().equals(userId))
                .collect(Collectors.groupingBy(CererePrietenie::getStatus, Collectors.counting()));

        List<StatusStat> cereriPeStatus = Arrays.stream(FriendRequestStatus.values())
                .map(status -> new StatusStat(status, statusCounts.getOrDefault(status, 0L)))
                .collect(Collectors.toList());

        List<LunaPrieteniiStat> prieteniiPeLuni = StreamSupport.stream(repoPrietenii.findAll().spliterator(), false)
                .filter(p -> p.getIdUser1().equals(userId) || p.getIdUser2().equals(userId))
                .filter(p -> p.getDate() != null)
                .collect(Collectors.groupingBy(p -> YearMonth.from(p.getDate()), Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> new LunaPrieteniiStat(e.getKey(), e.getValue()))
                .collect(Collectors.toList());

        return new StatisticiRaport(cereriPeStatus, prieteniiPeLuni);
    }

    private Map<Long, Utilizator> getUsersMap() {
        return StreamSupport.stream(repoUtilizatori.findAll().spliterator(), false)
                .collect(Collectors.toMap(Utilizator::getId, Function.identity()));
    }

    private Map<Long, Set<Long>> buildAdjacencyMap() {
        return StreamSupport.stream(repoPrietenii.findAll().spliterator(), false)
                .flatMap(p -> Stream.of(
                        Map.entry(p.getIdUser1(), p.getIdUser2()),
                        Map.entry(p.getIdUser2(), p.getIdUser1())
                ))
                .collect(Collectors.groupingBy(
                        Map.Entry::getKey,
                        Collectors.mapping(Map.Entry::getValue, Collectors.toSet())
                ));
    }

    private String formatUserName(Utilizator u, Long fallbackId) {
        return u != null ? u.getFirstName() + " " + u.getLastName() : "ID " + fallbackId;
    }
}