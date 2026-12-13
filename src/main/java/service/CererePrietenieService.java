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

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Service layer managing friend requests, validation rules, and observer notifications.
 */
public class CererePrietenieService implements Observable<String> {
    private final Repository<Long, Utilizator> repoUtilizatori;
    private final Repository<Long, Prietenie> repoPrietenii;
    private final Repository<Long, CererePrietenie> repoCereri;
    private final Set<Observer<String>> observers = new LinkedHashSet<>();

    /**
     * Constructs the friend request service with its required repositories.
     *
     * @param repoUtilizatori the user repository
     * @param repoPrietenii   the friendship repository
     * @param repoCereri      the friend request repository
     */
    public CererePrietenieService(Repository<Long, Utilizator> repoUtilizatori,
                                  Repository<Long, Prietenie> repoPrietenii,
                                  Repository<Long, CererePrietenie> repoCereri) {
        this.repoUtilizatori = repoUtilizatori;
        this.repoPrietenii = repoPrietenii;
        this.repoCereri = repoCereri;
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

    /**
     * Sends a friend request after validating self-requests, existing friendships,
     * and duplicate pending requests in either direction.
     *
     * @param fromId the sender user ID
     * @param toId   the recipient user ID
     * @throws IllegalArgumentException if any business rule is violated
     */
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

        boolean alreadyFriends = (repoPrietenii instanceof PrietenieDbRepository dbPrietenii)
                ? dbPrietenii.existsFriendship(fromId, toId)
                : repoPrietenii.exists(p ->
                (p.getIdUser1().equals(fromId) && p.getIdUser2().equals(toId)) ||
                        (p.getIdUser1().equals(toId) && p.getIdUser2().equals(fromId)));

        if (alreadyFriends) {
            throw new IllegalArgumentException("Utilizatorii sunt deja prieteni!");
        }

        boolean hasPending = (repoCereri instanceof CererePrietenieDbRepository dbCereri)
                ? dbCereri.existsPendingBetween(fromId, toId)
                : repoCereri.exists(req ->
                req.getStatus() == FriendRequestStatus.PENDING &&
                        ((req.getFrom().equals(fromId) && req.getTo().equals(toId)) ||
                                (req.getFrom().equals(toId) && req.getTo().equals(fromId))));

        if (hasPending) {
            throw new IllegalArgumentException("Exista deja o cerere de prietenie PENDING intre acesti utilizatori!");
        }

        CererePrietenie cerere = new CererePrietenie(fromId, toId, FriendRequestStatus.PENDING, LocalDateTime.now());
        repoCereri.save(cerere);
        notifyObservers("REQUEST_SENT");
    }

    /**
     * Responds once to a pending friend request; only the recipient may respond.
     * Approving persists the friendship in the repository.
     *
     * @param requestId   the friend request ID
     * @param responderId the ID of the user responding
     * @param accept      {@code true} to approve, {@code false} to reject
     * @throws IllegalArgumentException if the request is missing, already answered, or responder is not the recipient
     */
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

            Utilizator u1 = repoUtilizatori.findOne(cerere.getFrom())
                    .orElseThrow(() -> new IllegalArgumentException("Expeditorul nu mai exista!"));
            Utilizator u2 = repoUtilizatori.findOne(cerere.getTo())
                    .orElseThrow(() -> new IllegalArgumentException("Destinatarul nu mai exista!"));

            Prietenie prietenie = new Prietenie(cerere.getFrom(), cerere.getTo());
            repoPrietenii.save(prietenie);

            u1.addFriend(u2);
            u2.addFriend(u1);
            notifyObservers("REQUEST_APPROVED");
        } else {
            cerere.setStatus(FriendRequestStatus.REJECTED);
            repoCereri.update(cerere);
            notifyObservers("REQUEST_REJECTED");
        }
    }

    /**
     * Retrieves all friend requests received by a given user.
     *
     * @param userId the recipient user ID
     * @return list of received {@link CererePrietenie} entities
     */
    public List<CererePrietenie> getCereriPrimite(Long userId) {
        if (userId == null) {
            throw new IllegalArgumentException("ID-ul utilizatorului nu poate fi null!");
        }
        return (repoCereri instanceof CererePrietenieDbRepository dbCereri)
                ? dbCereri.findReceivedByUser(userId)
                : repoCereri.findAll(req -> req.getTo().equals(userId));
    }
}