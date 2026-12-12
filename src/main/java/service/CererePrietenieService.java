package service;

import domain.CererePrietenie;
import domain.FriendRequestStatus;
import domain.Prietenie;
import domain.Utilizator;
import repository.Repository;
import util.observer.Observable;
import util.observer.Observer;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.StreamSupport;


/**
 * Service layer managing friend requests, valdiation, and observer notifications
 */

public class CererePrietenieService {
    private final Repository<Long, Utilizator> repoUtilizatori;
    private final Repository<Long, Prietenie> repoPrietenii;
    private final Repository<Long, CererePrietenie> repoCereri;
    private final Set<Observer<String>> observers = new LinkedHashSet<>();


    /**
     * Constructs the friend request service with its required repositories
     *
     * @param repoUtilizatori the user repo
     * @param repoPrietenii the friendship repo
     * @param repoCereri the friend request repo
     */

    public CererePrietenieService(Repository<Long, Utilizator> repoUtilizatori,
                                  Repository<Long, Prietenie> repoPrietenii,
                                  Repository<Long,CererePrietenie> repoCereri){
        this.repoUtilizatori = repoUtilizatori;
        this.repoPrietenii = repoPrietenii;
        this.repoCereri = repoCereri;
    }

    @Override
    public void addObserver(Observer<String> observer){
        observers.add(observer);
    }

    @Override
    public void removeObserver(Observer<String> observer){
        observers.remove(observer);
    }

    @Override
    public void notifyObservers(String event){
        observers.forEach(o-> o.update(event));
    }

    /**
     * Sends a friend request after validating self-requests, existing firendships
     * and duplicate pending requests in either direction
     *
     * @param fromId the sender user ID
     * @param toId the recipient user ID
     * @throws IllegalArgumentException if any business rule
     * is violated
     */

    public void trimiterereCererePrietenie(Long fromId, Long toId){
        if(fromId == null || toId == null){
            throw new IllegalArgumentException("ID-urile utilizatorilor nu pot fi null!");
        }
        if(fromId.equals(toId)){
            throw new IllegalArgumentException("Nu iti poti trimite singur o cerere de prietenie ...");
        }

        repoUtilizatori.findOne(fromId)
                .orElseThrow(() -> new IllegalArgumentException("Expeditorul nu exista!"));

        repoUtilizatori.findOne(toId)
                .orElseThrow(() -> new IllegalArgumentException("Destinatarul cu ID-ul " + toId +" nu exista!"));
    }
    for(Prietenie p: repoPrietenii.findAll())
}
