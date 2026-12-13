package service;

import domain.CererePrietenie;
import domain.FriendRequestStatus;
import domain.Prietenie;
import domain.Utilizator;
import repository.Repository;
import repository.db.CererePrietenieDbRepository;
import repository.db.PrietenieDbRepository;
import util.observer.Observable;
import util.observer.Observer;
import util.paging.Page;
import util.paging.Pageable;
import util.paging.PagingRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

/**
 * Service layer managing users, friendships, friend requests, and observer notifications.
 */
public class SocialNetworkService implements Observable<String> {
    private final Repository<Long, Utilizator> repoUtilizatori;
    private final Repository<Long, Prietenie> repoPrietenii;
    private final Repository<Long, CererePrietenie> repoCereri;
    private final Set<Observer<String>> observers = new LinkedHashSet<>();

    public SocialNetworkService(Repository<Long, Utilizator> repoUtilizatori,
                                Repository<Long, Prietenie> repoPrietenii,
                                Repository<Long, CererePrietenie> repoCereri) {
        this.repoUtilizatori = repoUtilizatori;
        this.repoPrietenii = repoPrietenii;
        this.repoCereri = repoCereri;

        if (!(repoPrietenii instanceof PrietenieDbRepository)) {
            repoPrietenii.findAll().forEach(p -> {
                Utilizator u1 = repoUtilizatori.findOne(p.getIdUser1())
                        .orElseThrow(() -> new IllegalArgumentException("Utilizatorul nu a fost gasit!"));
                Utilizator u2 = repoUtilizatori.findOne(p.getIdUser2())
                        .orElseThrow(() -> new IllegalArgumentException("Utilizatorul nu a fost gasit!"));
                u1.addFriend(u2);
                u2.addFriend(u1);
            });
        }
    }

    @Override
    public void addObserver(Observer<String> observer) {
        observers.add(observer);
    }

    @Override
    public void removeObserver(Observer<String> observer) {
        observers.remove(observer);
    }

    @Override
    public void notifyObservers(String event) {
        observers.forEach(o -> o.update(event));
    }

    public Utilizator adaugaUtilizator(String prenume, String nume) {
        Utilizator user = new Utilizator(prenume, nume);
        repoUtilizatori.save(user);
        notifyObservers("USER_ADDED");
        return user;
    }

    public Utilizator modificaUtilizator(Long id, String prenume, String nume) {
        if (id == null) {
            throw new IllegalArgumentException("ID-ul utilizatorului nu poate fi null!");
        }
        repoUtilizatori.findOne(id)
                .orElseThrow(() -> new IllegalArgumentException("Utilizatorul cu ID-ul " + id + " nu exista!"));

        Utilizator updated = new Utilizator(prenume, nume);
        updated.setId(id);
        repoUtilizatori.update(updated);
        notifyObservers("USER_UPDATED");
        return updated;
    }

    public void stergeUtilizator(Long id) {
        Utilizator sters = repoUtilizatori.delete(id)
                .orElseThrow(() -> new IllegalArgumentException("Utilizatorul nu a fost gasit!"));

        if (repoPrietenii instanceof PrietenieDbRepository dbPrietenii) {
            dbPrietenii.deleteAllForUser(id);
        } else {
            List<Prietenie> prieteniiDeSters = repoPrietenii.findAll(p ->
                    p.getIdUser1().equals(id) || p.getIdUser2().equals(id));
            prieteniiDeSters.forEach(p -> {
                Long idPrieten = p.getIdUser1().equals(id) ? p.getIdUser2() : p.getIdUser1();
                repoUtilizatori.findOne(idPrieten).ifPresent(prieten -> prieten.removeFriend(sters));
                repoPrietenii.delete(p.getId());
            });
        }
        notifyObservers("USER_DELETED");
    }

    public List<Utilizator> getTotiUtilizatorii() {
        return StreamSupport.stream(repoUtilizatori.findAll().spliterator(), false)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    public List<Prietenie> getToatePrieteniile() {
        return StreamSupport.stream(repoPrietenii.findAll().spliterator(), false)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    public void adaugaPrietenie(Long id1, Long id2) {
        Utilizator u1 = repoUtilizatori.findOne(id1)
                .orElseThrow(() -> new IllegalArgumentException("Utilizatorul 1 nu exista!"));
        Utilizator u2 = repoUtilizatori.findOne(id2)
                .orElseThrow(() -> new IllegalArgumentException("Utilizatorul 2 nu exista!"));

        Prietenie p = new Prietenie(id1, id2);
        if (!(repoPrietenii instanceof PrietenieDbRepository)) {
            Long newId = StreamSupport.stream(repoPrietenii.findAll().spliterator(), false)
                    .map(Prietenie::getId)
                    .max(Long::compareTo)
                    .orElse(0L);
            p.setId(newId + 1);
        }
        repoPrietenii.save(p);
        u1.addFriend(u2);
        u2.addFriend(u1);
        notifyObservers("FRIENDSHIP_ADDED");
    }

    public void stergePrietenie(Long id1, Long id2) {
        if (repoPrietenii instanceof PrietenieDbRepository dbPrietenii) {
            dbPrietenii.deleteFriendship(id1, id2);
        } else {
            List<Prietenie> prieteniiDeSters = repoPrietenii.findAll(p ->
                    (p.getIdUser1().equals(id1) && p.getIdUser2().equals(id2)) ||
                            (p.getIdUser1().equals(id2) && p.getIdUser2().equals(id1))
            );
            prieteniiDeSters.forEach(p -> repoPrietenii.delete(p.getId()));
        }

        repoUtilizatori.findOne(id1).ifPresent(u1 ->
                repoUtilizatori.findOne(id2).ifPresent(u2 -> {
                    u1.removeFriend(u2);
                    u2.removeFriend(u1);
                })
        );
        notifyObservers("FRIENDSHIP_DELETED");
    }

    public void trimiteCererePrietenie(Long fromId, Long toId) {
        if (fromId == null || toId == null) {
            throw new IllegalArgumentException("ID-urile utilizatorilor nu pot fi null!");
        }
        if (fromId.equals(toId)) {
            throw new IllegalArgumentException("Nu iti poti trimite singur o cerere de prietenie!");
        }
        repoUtilizatori.findOne(fromId)
                .orElseThrow(() -> new IllegalArgumentException("Expeditorul nu exista!"));
        repoUtilizatori.findOne(toId)
                .orElseThrow(() -> new IllegalArgumentException("Destinatarul cu ID-ul " + toId + " nu exista!"));

        boolean alreadyFriends = (repoPrietenii instanceof PrietenieDbRepository dbP)
                ? dbP.existsFriendship(fromId, toId)
                : StreamSupport.stream(repoPrietenii.findAll().spliterator(), false)
                .anyMatch(p -> (p.getIdUser1().equals(fromId) && p.getIdUser2().equals(toId))
                        || (p.getIdUser1().equals(toId) && p.getIdUser2().equals(fromId)));
        if (alreadyFriends) {
            throw new IllegalArgumentException("Utilizatorii sunt deja prieteni!");
        }

        boolean pendingExists = (repoCereri instanceof CererePrietenieDbRepository dbC)
                ? dbC.existsPendingBetween(fromId, toId)
                : StreamSupport.stream(repoCereri.findAll().spliterator(), false)
                .anyMatch(req -> req.getStatus() == FriendRequestStatus.PENDING
                        && ((req.getFrom().equals(fromId) && req.getTo().equals(toId))
                        || (req.getFrom().equals(toId) && req.getTo().equals(fromId))));
        if (pendingExists) {
            throw new IllegalArgumentException("Exista deja o cerere de prietenie PENDING intre acesti utilizatori!");
        }

        CererePrietenie cerere = new CererePrietenie(fromId, toId, FriendRequestStatus.PENDING, LocalDateTime.now());
        repoCereri.save(cerere);
        notifyObservers("REQUEST_SENT");
    }

    public void raspundeCererePrietenie(Long requestId, Long responderId, boolean accept) {
        if (requestId == null || responderId == null) {
            throw new IllegalArgumentException("ID-ul cererii si al utilizatorului nu pot fi null!");
        }
        CererePrietenie cerere = repoCereri.findOne(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Cererea de prietenie nu exista!"));

        if (!cerere.getTo().equals(responderId)) {
            throw new IllegalArgumentException("Doar destinatarul poate raspunde la aceasta cerere!");
        }
        if (cerere.getStatus() != FriendRequestStatus.PENDING) {
            throw new IllegalArgumentException("S-a raspuns deja la aceasta cerere (" + cerere.getStatus() + ")!");
        }

        if (accept) {
            cerere.setStatus(FriendRequestStatus.APPROVED);
            repoCereri.update(cerere);
            adaugaPrietenie(cerere.getFrom(), cerere.getTo());
        } else {
            cerere.setStatus(FriendRequestStatus.REJECTED);
            repoCereri.update(cerere);
            notifyObservers("REQUEST_REJECTED");
        }
    }

    public List<CererePrietenie> getCereriPrimite(Long userId) {
        if (userId == null) {
            throw new IllegalArgumentException("ID-ul utilizatorului nu poate fi null!");
        }
        if (repoCereri instanceof CererePrietenieDbRepository dbC) {
            return dbC.findReceivedByUser(userId);
        }
        List<CererePrietenie> result = new ArrayList<>();
        for (CererePrietenie req : repoCereri.findAll()) {
            if (req.getTo().equals(userId)) {
                result.add(req);
            }
        }
        return result;
    }

    public Page<Utilizator> getUtilizatoriOnPage(int pageNumber, int pageSize) {
        Pageable pageable = new Pageable(pageNumber, pageSize);
        if (repoUtilizatori instanceof PagingRepository<Long, Utilizator> pagingRepo) {
            return pagingRepo.findAllOnPage(pageable);
        }
        throw new UnsupportedOperationException("Paging is only supported by repository.type=DATABASE!");
    }

    public Page<Utilizator> getPrieteniOnPage(Long userId, int pageNumber, int pageSize) {
        if (userId == null) {
            throw new IllegalArgumentException("User ID must not be null!");
        }
        repoUtilizatori.findOne(userId)
                .orElseThrow(() -> new IllegalArgumentException("Utilizatorul cu ID-ul " + userId + " nu exista!"));
        Pageable pageable = new Pageable(pageNumber, pageSize);
        if (repoPrietenii instanceof PrietenieDbRepository prietenieDbRepo) {
            return prietenieDbRepo.findFriendsOnPage(userId, pageable);
        }
        throw new UnsupportedOperationException("Friendship paging is only supported by repository.type=DATABASE!");
    }
}