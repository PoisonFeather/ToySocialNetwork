package service;

import domain.CererePrietenie;
import domain.FriendRequestStatus;
import domain.Prietenie;
import domain.Utilizator;
import repository.Repository;
import repository.db.CererePrietenieDbRepository;
import repository.db.PrietenieDbRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Service computing user and network reports using SQL-pushed filters/aggregations
 * and Java Streams into record DTOs.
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

    public RaportService(Repository<Long, Utilizator> repoUtilizatori,
                         Repository<Long, Prietenie> repoPrietenii,
                         Repository<Long, CererePrietenie> repoCereri) {
        this.repoUtilizatori = repoUtilizatori;
        this.repoPrietenii = repoPrietenii;
        this.repoCereri = repoCereri;
    }

    public List<ActivitateItem> getIstoricPerioada(Long userId, LocalDate from, LocalDate to) {
        if (userId == null) throw new IllegalArgumentException("Selecteaza un utilizator!");
        if (from == null || to == null) throw new IllegalArgumentException("Selecteaza ambele date (De la / Pana la)!");
        if (from.isAfter(to)) throw new IllegalArgumentException("Data de inceput nu poate fi dupa data de sfarsit!");

        List<Prietenie> prietenii = (repoPrietenii instanceof PrietenieDbRepository dbP)
                ? dbP.findFriendshipsForUserInPeriod(userId, from, to)
                : StreamSupport.stream(repoPrietenii.findAll().spliterator(), false)
                .filter(p -> p.getIdUser1().equals(userId) || p.getIdUser2().equals(userId))
                .filter(p -> p.getDate() != null
                        && !p.getDate().toLocalDate().isBefore(from)
                        && !p.getDate().toLocalDate().isAfter(to))
                .toList();

        List<CererePrietenie> cereri = (repoCereri instanceof CererePrietenieDbRepository dbC)
                ? dbC.findRequestsForUserInPeriod(userId, from, to)
                : StreamSupport.stream(repoCereri.findAll().spliterator(), false)
                .filter(c -> c.getFrom().equals(userId) || c.getTo().equals(userId))
                .filter(c -> c.getDate() != null
                        && !c.getDate().toLocalDate().isBefore(from)
                        && !c.getDate().toLocalDate().isAfter(to))
                .toList();

        Map<Long, String> userNames = Stream.concat(
                        prietenii.stream().map(p -> p.getIdUser1().equals(userId) ? p.getIdUser2() : p.getIdUser1()),
                        cereri.stream().map(c -> c.getFrom().equals(userId) ? c.getTo() : c.getFrom())
                )
                .distinct()
                .collect(Collectors.toMap(
                        Function.identity(),
                        id -> repoUtilizatori.findOne(id)
                                .map(u -> u.getFirstName() + " " + u.getLastName())
                                .orElse("ID " + id)
                ));

        Stream<ActivitateItem> pStream = prietenii.stream().map(p -> {
            Long otherId = p.getIdUser1().equals(userId) ? p.getIdUser2() : p.getIdUser1();
            return new ActivitateItem("PRIETENIE", "Prietenie cu " + userNames.get(otherId), p.getDate());
        });

        Stream<ActivitateItem> cStream = cereri.stream().map(c -> {
            boolean sent = c.getFrom().equals(userId);
            Long otherId = sent ? c.getTo() : c.getFrom();
            String dir = sent ? "Cerere trimisa catre " : "Cerere primita de la ";
            return new ActivitateItem("CERERE (" + c.getStatus() + ")", dir + userNames.get(otherId), c.getDate());
        });

        return Stream.concat(pStream, cStream)
                .sorted(Comparator.comparing(ActivitateItem::data))
                .collect(Collectors.toList());
    }

    public List<UserStat> getTopNUtilizatori(int n) {
        if (n <= 0) throw new IllegalArgumentException("Valoarea lui N trebuie sa fie cel putin 1!");

        if (repoPrietenii instanceof PrietenieDbRepository dbP) {
            return dbP.findTopNUsersByFriends(n).stream()
                    .map(e -> new UserStat(e.getKey(), e.getValue()))
                    .collect(Collectors.toList());
        }

        Map<Long, Set<Long>> adj = buildAdjacencyMap();
        return StreamSupport.stream(repoUtilizatori.findAll().spliterator(), false)
                .map(u -> new UserStat(u, adj.getOrDefault(u.getId(), Set.of()).size()))
                .sorted(Comparator.comparingLong(UserStat::nrPrieteni).reversed()
                        .thenComparing(s -> s.user().getLastName() + " " + s.user().getFirstName(), String.CASE_INSENSITIVE_ORDER))
                .limit(n)
                .collect(Collectors.toList());
    }

    public List<SugestiePrieten> getSugestiiPrietenie(Long userId) {
        if (userId == null) throw new IllegalArgumentException("Selecteaza un utilizator!");

        if (repoPrietenii instanceof PrietenieDbRepository dbP) {
            return dbP.findFriendSuggestions(userId).stream()
                    .map(e -> new SugestiePrieten(e.getKey(), e.getValue()))
                    .collect(Collectors.toList());
        }

        Map<Long, Utilizator> usersById = StreamSupport.stream(repoUtilizatori.findAll().spliterator(), false)
                .collect(Collectors.toMap(Utilizator::getId, Function.identity()));
        Map<Long, Set<Long>> adj = buildAdjacencyMap();
        Set<Long> directFriends = adj.getOrDefault(userId, Set.of());

        return directFriends.stream()
                .flatMap(fid -> adj.getOrDefault(fid, Set.of()).stream())
                .filter(cid -> !cid.equals(userId) && !directFriends.contains(cid))
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
                .entrySet().stream()
                .filter(e -> usersById.containsKey(e.getKey()))
                .map(e -> new SugestiePrieten(usersById.get(e.getKey()), e.getValue()))
                .sorted(Comparator.comparingLong(SugestiePrieten::prieteniComuni).reversed()
                        .thenComparing(s -> s.user().getLastName() + " " + s.user().getFirstName(), String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toList());
    }

    public StatisticiRaport getStatistici(Long userId) {
        if (userId == null) throw new IllegalArgumentException("Selecteaza un utilizator!");

        Map<FriendRequestStatus, Long> statusCounts = (repoCereri instanceof CererePrietenieDbRepository dbC)
                ? dbC.countRequestsByStatusForUser(userId)
                : StreamSupport.stream(repoCereri.findAll().spliterator(), false)
                .filter(c -> c.getFrom().equals(userId) || c.getTo().equals(userId))
                .collect(Collectors.groupingBy(CererePrietenie::getStatus, Collectors.counting()));

        Map<YearMonth, Long> monthCounts = (repoPrietenii instanceof PrietenieDbRepository dbP)
                ? dbP.countFriendshipsByMonth(userId)
                : StreamSupport.stream(repoPrietenii.findAll().spliterator(), false)
                .filter(p -> p.getIdUser1().equals(userId) || p.getIdUser2().equals(userId))
                .filter(p -> p.getDate() != null)
                .collect(Collectors.groupingBy(p -> YearMonth.from(p.getDate()), Collectors.counting()));

        List<StatusStat> cereriPeStatus = Arrays.stream(FriendRequestStatus.values())
                .map(s -> new StatusStat(s, statusCounts.getOrDefault(s, 0L)))
                .collect(Collectors.toList());

        List<LunaPrieteniiStat> prieteniiPeLuni = monthCounts.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> new LunaPrieteniiStat(e.getKey(), e.getValue()))
                .collect(Collectors.toList());

        return new StatisticiRaport(cereriPeStatus, prieteniiPeLuni);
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
}