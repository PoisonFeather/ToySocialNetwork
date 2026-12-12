package service;

import domain.CererePrietenie;
import domain.FriendRequestStatus;
import domain.Prietenie;
import domain.Utilizator;
import repository.Repository;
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

    /**
     * Constructs the service, initializes in-memory friend references, and binds repositories.
     *
     * @param repoUtilizatori the repository for {@link Utilizator} entities
     * @param repoPrietenii   the repository for {@link Prietenie} entities
     * @param repoCereri      the repository for {@link CererePrietenie} entities
     */
    public SocialNetworkService(Repository<Long, Utilizator> repoUtilizatori,
                                Repository<Long, Prietenie> repoPrietenii,
                                Repository<Long, CererePrietenie> repoCereri) {
        this.repoUtilizatori = repoUtilizatori;
        this.repoPrietenii = repoPrietenii;
        this.repoCereri = repoCereri;

        repoPrietenii.findAll().forEach(p -> {
            Utilizator u1 = repoUtilizatori.findOne(p.getIdUser1())
                    .orElseThrow(() -> new IllegalArgumentException("Utilizatorul nu a fost gasit!"));
            Utilizator u2 = repoUtilizatori.findOne(p.getIdUser2())
                    .orElseThrow(() -> new IllegalArgumentException("Utilizatorul nu a fost gasit!"));
            u1.addFriend(u2);
            u2.addFriend(u1);
        });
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
     * Creates and persists a new user, returning the saved entity with its storage-generated ID.
     *
     * @param prenume the user's first name
     * @param nume    the user's last name
     * @return the persisted {@link Utilizator} with its assigned ID
     */
    public Utilizator adaugaUtilizator(String prenume, String nume) {
        Utilizator user = new Utilizator(prenume, nume);
        repoUtilizatori.save(user);
        notifyObservers("USER_ADDED");
        return user;
    }

    /**
     * Updates an existing user's first and last name and notifies observers.
     *
     * @param id      the ID of the user to update
     * @param prenume the new first name
     * @param nume    the new last name
     * @return the updated {@link Utilizator}
     * @throws IllegalArgumentException if the ID is null or the user does not exist
     */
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

    /**
     * Deletes a user by ID and removes all associated friendships.
     *
     * @param id the ID of the user to delete
     * @throws IllegalArgumentException if the user does not exist
     */
    public void stergeUtilizator(Long id) {
        Utilizator sters = repoUtilizatori.delete(id)
                .orElseThrow(() -> new IllegalArgumentException("Utilizatorul nu a fost gasit!"));

        List<Prietenie> prieteniiDeSters = repoPrietenii.findAll(p ->
                p.getIdUser1().equals(id) || p.getIdUser2().equals(id));

        prieteniiDeSters.forEach(p -> {
            Long idPrieten = p.getIdUser1().equals(id) ? p.getIdUser2() : p.getIdUser1();
            repoUtilizatori.findOne(idPrieten).ifPresent(prieten -> prieten.removeFriend(sters));
            repoPrietenii.delete(p.getId());
        });
        notifyObservers("USER_DELETED");
    }

    /**
     * Retrieves all registered users as a list.
     *
     * @return a {@link List} containing all users
     */
    public List<Utilizator> getTotiUtilizatorii() {
        return StreamSupport.stream(repoUtilizatori.findAll().spliterator(), false)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * Retrieves all registered friendships as a list.
     *
     * @return a {@link List} containing all friendships
     */
    public List<Prietenie> getToatePrieteniile() {
        return StreamSupport.stream(repoPrietenii.findAll().spliterator(), false)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * Creates and persists a bidirectional friendship between two existing users.
     *
     * @param id1 the ID of the first user
     * @param id2 the ID of the second user
     * @throws IllegalArgumentException if either user does not exist
     */
    public void adaugaPrietenie(Long id1, Long id2) {
        Utilizator u1 = repoUtilizatori.findOne(id1)
                .orElseThrow(() -> new IllegalArgumentException("Utilizatorul 1 nu exista!"));
        Utilizator u2 = repoUtilizatori.findOne(id2)
                .orElseThrow(() -> new IllegalArgumentException("Utilizatorul 2 nu exista!"));

        Long newId = StreamSupport.stream(repoPrietenii.findAll().spliterator(), false)
                .map(Prietenie::getId)
                .max(Long::compareTo)
                .orElse(0L);
        Prietenie p = new Prietenie(id1, id2);
        p.setId(newId + 1);
        repoPrietenii.save(p);
        u1.addFriend(u2);
        u2.addFriend(u1);
        notifyObservers("FRIENDSHIP_ADDED");
    }

    /**
     * Removes the friendship between two users if it exists.
     *
     * @param id1 the ID of the first user
     * @param id2 the ID of the second user
     */
    public void stergePrietenie(Long id1, Long id2) {
        List<Prietenie> prieteniiDeSters = repoPrietenii.findAll(p ->
                (p.getIdUser1().equals(id1) && p.getIdUser2().equals(id2)) ||
                        (p.getIdUser1().equals(id2) && p.getIdUser2().equals(id1))
        );
        prieteniiDeSters.forEach(p -> repoPrietenii.delete(p.getId()));

        repoUtilizatori.findOne(id1).ifPresent(u1 ->
                repoUtilizatori.findOne(id2).ifPresent(u2 -> {
                    u1.removeFriend(u2);
                    u2.removeFriend(u1);
                })
        );
        notifyObservers("FRIENDSHIP_DELETED");
    }

    /**
     * Sends a friend request after validating self-requests, existing friendships,
     * and duplicate pending requests in either direction.
     *
     * @param fromId the sender user ID
     * @param toId   the recipient user ID
     * @throws IllegalArgumentException if any domain rule is violated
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

        for (Prietenie p : repoPrietenii.findAll()) {
            boolean alreadyFriends = (p.getIdUser1().equals(fromId) && p.getIdUser2().equals(toId))
                    || (p.getIdUser1().equals(toId) && p.getIdUser2().equals(fromId));
            if (alreadyFriends) {
                throw new IllegalArgumentException("Utilizatorii sunt deja prieteni!");
            }
        }

        for (CererePrietenie req : repoCereri.findAll()) {
            boolean samePair = (req.getFrom().equals(fromId) && req.getTo().equals(toId))
                    || (req.getFrom().equals(toId) && req.getTo().equals(fromId));
            if (samePair && req.getStatus() == FriendRequestStatus.PENDING) {
                throw new IllegalArgumentException("Exista deja o cerere de prietenie PENDING intre acesti utilizatori!");
            }
        }

        CererePrietenie cerere = new CererePrietenie(fromId, toId, FriendRequestStatus.PENDING, LocalDateTime.now());
        repoCereri.save(cerere);
        notifyObservers("REQUEST_SENT");
    }

    /**
     * Responds once to a pending friend request; only the recipient may respond.
     * Approving automatically persists the friendship.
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
            adaugaPrietenie(cerere.getFrom(), cerere.getTo());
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
     * @return a {@link List} of received {@link CererePrietenie} entities
     * @throws IllegalArgumentException if {@code userId} is null
     */
    public List<CererePrietenie> getCereriPrimite(Long userId) {
        if (userId == null) {
            throw new IllegalArgumentException("ID-ul utilizatorului nu poate fi null!");
        }
        List<CererePrietenie> result = new ArrayList<>();
        for (CererePrietenie req : repoCereri.findAll()) {
            if (req.getTo().equals(userId)) {
                result.add(req);
            }
        }
        return result;
    }

    /**
     * Retrieves a paginated slice of users from a {@link PagingRepository}.
     *
     * @param pageNumber zero-based page index (must be {@code >= 0})
     * @param pageSize   number of elements per page (must be {@code > 0})
     * @return a {@link Page} of {@link Utilizator}
     * @throws IllegalArgumentException      if {@code pageNumber < 0} or {@code pageSize <= 0}
     * @throws UnsupportedOperationException if the configured repository does not support pagination
     */
    public Page<Utilizator> getUtilizatoriOnPage(int pageNumber, int pageSize) {
        Pageable pageable = new Pageable(pageNumber, pageSize);
        if (repoUtilizatori instanceof PagingRepository<Long, Utilizator> pagingRepo) {
            return pagingRepo.findAllOnPage(pageable);
        }
        throw new UnsupportedOperationException("Paging is only supported by repository.type=DATABASE!");
    }

    /**
     * Retrieves a paginated slice of friends for a given user.
     *
     * @param userId     the ID of the user whose friends are requested
     * @param pageNumber zero-based page index (must be {@code >= 0})
     * @param pageSize   number of elements per page (must be {@code > 0})
     * @return a {@link Page} of {@link Utilizator} representing the user's friends
     * @throws IllegalArgumentException      if {@code userId} does not exist or pagination params are invalid
     * @throws UnsupportedOperationException if the configured repository does not support pagination
     */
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